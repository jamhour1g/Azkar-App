package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.azkar.data.storage.CoverStorage
import com.azkar.settings.FakePreferencesDataStore
import com.azkar.settings.SettingsStore
import com.azkar.ui.home.HomeGateway
import com.azkar.ui.library.CollectionSortStore
import com.azkar.ui.library.FakeTagGateway
import com.azkar.ui.library.data.CollectionsGateway
import com.azkar.ui.library.data.ReminderSources
import com.azkar.ui.library.data.TagGateway
import com.azkar.ui.notifications.DesktopAudioPlayer
import com.azkar.ui.notifications.GeocodingClient
import com.azkar.ui.notifications.LocationDetector
import com.azkar.ui.notifications.NotificationAction
import com.azkar.ui.notifications.NotificationActionRouter
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.StartupRegistration
import com.azkar.ui.preview.PreviewHomeGateway
import com.azkar.ui.preview.PreviewReminderSources
import com.azkar.ui.preview.previewAzkarAppState
import com.azkar.ui.preview.previewGateway
import com.azkar.updates.UpdateManager
import de.infix.testBalloon.framework.core.testSuite
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.assertj.core.api.Assertions.assertThat
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.nio.file.Path

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val AzkarAppNavigationSuite by testSuite("Navigation through the desktop shell") {
    test("closing settings restores the library and keeps the new theme selected") {
        val state = previewAzkarAppState(themePreference = ThemePreference.LIGHT)
        desktopShellTest(content = { AzkarApp(state) }) {
            onNode(hasText("Azkar Library") and hasClickAction()).performClick()
            onNodeWithText("My night route").assertIsDisplayed()

            onNodeWithContentDescription("Settings").performClick()
            onNode(hasText("Theme") and hasClickAction()).performClick()
            onNodeWithText("Dark").performClick()
            runOnIdle { assertThat(state.themePreference).isEqualTo(ThemePreference.DARK) }
            onNodeWithContentDescription("Close").performClick()

            onNode(hasText("Azkar Library") and hasClickAction()).assertIsSelected()
            onNodeWithText("My night route").assertIsDisplayed()
            onNodeWithContentDescription("Settings").performClick()
            onNode(hasText("Theme") and hasClickAction()).performClick()
            onNodeWithText("Dark").assertIsSelected()
        }
    }

    test("an update action opens About and closing it restores the library") {
        val router = NotificationActionRouter()
        val state = previewAzkarAppState(themePreference = ThemePreference.LIGHT)
        desktopShellTest(content = { AzkarApp(state, router) }) {
            onNode(hasText("Azkar Library") and hasClickAction()).performClick()
            onNodeWithText("My night route").assertIsDisplayed()

            runOnIdle { router.dispatch(NotificationAction.Update) }
            onNodeWithText("View the installed version and choose an update track.").assertIsDisplayed()
            onNodeWithContentDescription("Close").performClick()

            onNodeWithText("My night route").assertIsDisplayed()
            runOnIdle { router.dispatch(NotificationAction.PrayerTimes) }
            onNode(hasText("Home") and hasClickAction()).assertIsSelected()
            onNodeWithText("Today's Azkar").assertIsDisplayed()
        }
    }

    test("a passage action opens the reader and Open App returns to the dashboard") {
        val router = NotificationActionRouter()
        val state = previewAzkarAppState(themePreference = ThemePreference.LIGHT)
        desktopShellTest(content = { AzkarApp(state, router) }) {
            runOnIdle { router.dispatch(NotificationAction.Remembrance(Long.MAX_VALUE)) }
            onNodeWithText("This remembrance is gone").assertIsDisplayed()

            runOnIdle { router.dispatch(NotificationAction.OpenApp) }
            onNodeWithText("Today's Azkar").assertIsDisplayed()
        }
    }
}

@OptIn(ExperimentalTestApi::class)
internal fun desktopShellTest(
    homeGateway: HomeGateway = PreviewHomeGateway(),
    size: Size = Size(1440f, 900f),
    content: @Composable () -> Unit,
    block: SkikoComposeUiTest.() -> Unit,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    HttpClient(MockEngine { error("The shell scenario must not use the network") }).use { client ->
        val container =
            koinApplication {
                modules(
                    module {
                        single { SettingsStore(FakePreferencesDataStore(), scope) }
                        single { NotificationPreferencesRepository(get()) }
                        single { DesktopAudioPlayer() }
                        single { LocationDetector(client) }
                        single { GeocodingClient(client) }
                        single { StartupRegistration(legacyPaths = emptyList(), packaged = false) }
                        single {
                            UpdateManager(get(), client, scope, packageFormat = "dev", initialVersion = "1.0.0")
                        }
                        single<HomeGateway> { homeGateway }
                        single<CollectionsGateway> { previewGateway() }
                        single<ReminderSources> { PreviewReminderSources(emptySet()) }
                        single<TagGateway> { FakeTagGateway(tags = emptyList(), deleted = emptyList()) }
                        single { CollectionSortStore(get()) }
                        single {
                            CoverStorage(Path.of(System.getProperty("java.io.tmpdir"), "azkar-shell-fixture-covers"))
                        }
                    },
                )
            }
        try {
            runSkikoComposeUiTest(size = size, density = Density(1f)) {
                setContent { KoinIsolatedContext(container, content) }
                block()
            }
        } finally {
            container.close()
            scope.cancel()
        }
    }
}
