package com.azkar.ui.shell

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.azkar.i18n.ENGLISH
import com.azkar.settings.withInMemorySettings
import com.azkar.ui.theme.AzkarTheme
import com.azkar.updates.MockUpdateFixture
import com.azkar.updates.UpdateChannel
import com.azkar.updates.UpdateManager
import com.azkar.updates.UpdateStatus
import de.infix.testBalloon.framework.core.testSuite
import dev.nucleusframework.updater.provider.GenericProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import org.assertj.core.api.Assertions.assertThat

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val UpdateSettingsSuite by testSuite("Desktop update settings") {
    test("the same button retries a failed check, downloads and simulates restart") {
        withUpdateFeed("check-failed") { fixture, manager, _ ->
            runSkikoComposeUiTest {
                setContent { AzkarTheme(uiLocale = ENGLISH) { UpdateSettingsSection(manager) } }
                onNodeWithText("1.0.0").assertIsDisplayed()
                onNodeWithContentDescription("Check for updates").performClick()
                waitUntil(timeoutMillis = FEED_TIMEOUT_MS) { manager.status.value is UpdateStatus.Failed }
                val failure = manager.status.value as UpdateStatus.Failed
                onNodeWithText(failure.message).assertIsDisplayed()

                fixture.clearFaults()
                onNodeWithContentDescription("Check for updates").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = FEED_TIMEOUT_MS) { manager.status.value is UpdateStatus.Available }
                onNodeWithText(failure.message).assertDoesNotExist()
                onNodeWithText("Latest Stable version: 2.0.0").assertIsDisplayed()
                onNodeWithContentDescription("Download update").performClick()
                waitUntil(timeoutMillis = FEED_TIMEOUT_MS) { manager.status.value is UpdateStatus.ReadyToInstall }
                val packageFile = (manager.status.value as UpdateStatus.ReadyToInstall).file
                assertThat(packageFile).isRegularFile()

                onNodeWithContentDescription("Install and restart").performClick()
                waitUntil(timeoutMillis = FEED_TIMEOUT_MS) { manager.status.value == UpdateStatus.Current }
                onNodeWithText("2.0.0").assertIsDisplayed()
                onNodeWithContentDescription("Check for updates").assertIsEnabled()
                assertThat(packageFile).doesNotExist()
            }
        }
    }

    test("switching tracks offers the selected feed and survives reopening settings") {
        withUpdateFeed("success") { _, manager, reopen ->
            runSkikoComposeUiTest {
                setContent { AzkarTheme(uiLocale = ENGLISH) { UpdateSettingsSection(manager) } }
                onNodeWithText("Stable").performClick()
                onNodeWithText("Dev").performClick()
                waitUntil(timeoutMillis = FEED_TIMEOUT_MS) { manager.status.value is UpdateStatus.Available }
                onNodeWithText("Latest Dev version: 2.0.0").assertIsDisplayed()
                onNodeWithContentDescription("Download update").assertIsEnabled()
            }
            assertThat(reopen().channel.value).isEqualTo(UpdateChannel.DEV)
        }
    }

    test("repository-managed installations explain manual updates without opening the browser") {
        withPackageManager("deb") { manager ->
            runSkikoComposeUiTest {
                setContent { AzkarTheme(uiLocale = ENGLISH) { UpdateSettingsSection(manager) } }
                onNodeWithContentDescription("Linux package update options").performClick()
                onNodeWithText("Get Azkar updates through your package manager").assertIsDisplayed()
                onNodeWithText("Copy repository setup commands").assertIsEnabled()
                onNodeWithText("Linux repository instructions on GitHub").assertIsEnabled()
                onNodeWithText("Close").performClick()
                onNodeWithText("Copy repository setup commands").assertDoesNotExist()
            }
        }
    }

    test("Debian instructions pin a prerelease downgrade and leave standard installation unpinned") {
        withPackageManager("deb") { manager ->
            val dev = manager.packageManagerCommands(UpdateChannel.DEV, "1.0.0-beta.4", downgrade = true)
            assertThat(dev).contains("/apt dev main").endsWith("sudo apt install --allow-downgrades azkar=1.0.0~beta.4")
            val stable = manager.packageManagerCommands(UpdateChannel.STABLE, null, downgrade = false)
            assertThat(stable).contains("/apt stable main").endsWith("sudo apt install azkar")
        }
    }

    test("RPM instructions use the selected repository and distinguish downgrade from upgrade") {
        withPackageManager("rpm") { manager ->
            val stable = manager.packageManagerCommands(UpdateChannel.STABLE, "1.0.0", downgrade = true)
            assertThat(stable).contains("[azkar-stable]", "/rpm/stable/").endsWith("sudo dnf downgrade azkar")
            val dev = manager.packageManagerCommands(UpdateChannel.DEV, null, downgrade = false)
            assertThat(dev).contains("[azkar-dev]", "/rpm/dev/").endsWith("sudo dnf upgrade azkar")
        }
    }

    test("portable apps do not offer repository setup") {
        withPackageManager("appimage") { manager ->
            assertThat(manager.packageManagerCommands(UpdateChannel.STABLE, null, downgrade = false)).isEmpty()
            runSkikoComposeUiTest {
                setContent { AzkarTheme(uiLocale = ENGLISH) { UpdateSettingsSection(manager) } }
                onNodeWithContentDescription("Linux package update options").assertDoesNotExist()
                onNodeWithContentDescription("Check for updates").assertIsEnabled()
            }
        }
    }
}

private const val FEED_TIMEOUT_MS = 10_000L

private fun withUpdateFeed(
    scenario: String,
    block: (fixture: MockUpdateFixture, manager: UpdateManager, reopen: () -> UpdateManager) -> Unit,
) {
    MockUpdateFixture(scenario, null, "1.0.0").use { fixture ->
        withOfflineClient { client ->
            withInMemorySettings { scope, settings, _ ->
                fun open() = fixture.manager(settings, client, scope)
                block(fixture, open(), ::open)
            }
        }
    }
}

private inline fun withOfflineClient(block: (HttpClient) -> Unit) {
    HttpClient(MockEngine { error("Update settings must not contact GitHub") }).use(block)
}

private fun withPackageManager(
    format: String,
    block: (UpdateManager) -> Unit,
) {
    withOfflineClient { client ->
        withInMemorySettings { scope, settings, _ ->
            block(
                UpdateManager(
                    settings,
                    client,
                    scope,
                    provider = GenericProvider("https://example.invalid"),
                    packageFormat = format,
                    initialVersion = "1.0.0",
                ),
            )
        }
    }
}
