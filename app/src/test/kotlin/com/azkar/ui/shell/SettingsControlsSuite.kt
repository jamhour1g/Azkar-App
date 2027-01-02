package com.azkar.ui.shell

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.azkar.domain.notifications.PrayerCalculationMethod
import com.azkar.ui.notifications.DesktopAudioPlayer
import com.azkar.ui.notifications.GeocodingClient
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.NotificationSettingsState
import com.azkar.ui.notifications.testHttpClient
import com.azkar.ui.preview.previewAzkarAppState
import com.azkar.ui.theme.AppTypography
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.LocalWindowSizeClass
import com.azkar.ui.theme.windowSizeClassFor
import de.infix.testBalloon.framework.core.testSuite
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.koin.compose.koinInject
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val SettingsControlsSuite by testSuite("Settings controls") {
    test("manual location validates both inputs and saves the corrected draft") {
        settingsControlsTest(content = { preferences, settings ->
            val location by preferences.prayerLocation.collectAsState()
            SettingsPrayerLocationSection(location, settings)
        }) {
            onNodeWithText("Latitude").assertDoesNotExist()
            clickLabel("Auto-detect")
            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(hasText("Could not detect your location.")).fetchSemanticsNodes().isNotEmpty()
            }
            clickLabel("Enter manually")
            val fields = onAllNodes(hasSetTextAction())
            fields[1].performTextReplacement("Hebron")
            fields[2].performTextReplacement("north")
            fields[3].performTextReplacement("35.1")
            fields[4].performTextReplacement("Invalid/Zone")

            clickLabel("Save location")
            onNodeWithText("Enter valid coordinates.").assertIsDisplayed()
            fields[2].performTextReplacement("31.5")
            clickLabel("Save location")
            onNodeWithText("Enter a valid time zone.").assertIsDisplayed()
            fields[4].performTextReplacement("Asia/Hebron")
            clickLabel("Save location")
            waitUntil(
                timeoutMillis = 5_000,
            ) { onAllNodes(hasText("Location saved")).fetchSemanticsNodes().isNotEmpty() }

            clickLabel("Enter manually")
            onNodeWithText("Latitude").assertDoesNotExist()
            onNodeWithText("Hebron").assertIsDisplayed()
            onNodeWithText("Asia/Hebron").assertIsDisplayed()
        }
    }

    test("city search displays pending results and saves the selected suggestion") {
        val response = CompletableDeferred<Unit>()
        val engine =
            MockEngine {
                response.await()
                respond(
                    """
                    {"results":[
                      {"name":"Hebron","country":"Palestine","latitude":31.5,"longitude":35.1,"timezone":"Asia/Hebron"},
                      {"name":"London","country":"United Kingdom","latitude":51.5,"longitude":-0.1,"timezone":"Europe/London"}
                    ]}
                    """.trimIndent(),
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        testHttpClient(engine).use { client ->
            settingsControlsTest(
                geocodingClient = GeocodingClient(client),
                content = { preferences, settings ->
                    val location by preferences.prayerLocation.collectAsState()
                    SettingsPrayerLocationSection(location, settings)
                },
            ) {
                onNode(hasSetTextAction()).performTextReplacement("Heb")
                waitUntil(
                    timeoutMillis = 5_000,
                ) { onAllNodes(hasText("Searching…")).fetchSemanticsNodes().isNotEmpty() }
                response.complete(Unit)
                waitUntil(
                    timeoutMillis = 5_000,
                ) { onAllNodes(hasText("Hebron, Palestine")).fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("London, United Kingdom").assertIsDisplayed()
                clickLabel("Hebron, Palestine")
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodes(hasText("Location set to Hebron, Palestine")).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithText("Asia/Hebron").assertIsDisplayed()
                onNodeWithText("London, United Kingdom").assertDoesNotExist()
            }
        }
    }

    test("calculation method choices replace the selected value") {
        lateinit var repository: NotificationPreferencesRepository
        settingsControlsTest(content = { preferences, settings ->
            repository = preferences
            val location by preferences.prayerLocation.collectAsState()
            SettingsPrayerCalculationSection(location, settings)
        }) {
            val choices =
                mapOf(
                    PrayerCalculationMethod.MUSLIM_WORLD_LEAGUE to "Muslim World League",
                    PrayerCalculationMethod.EGYPTIAN to "Egyptian General Authority",
                    PrayerCalculationMethod.KARACHI to "University of Islamic Sciences, Karachi",
                    PrayerCalculationMethod.UMM_AL_QURA to "Umm al-Qura (Makkah)",
                    PrayerCalculationMethod.NORTH_AMERICA to "ISNA / North America",
                )
            val initialMethod = repository.prayerLocation.value.method
            var selected = choices.getValue(initialMethod)
            for ((method, choice) in choices.filterKeys { it != initialMethod }) {
                clickLabel(selected)
                clickLabel(choice)
                waitUntil(timeoutMillis = 5_000) { repository.prayerLocation.value.method == method }
                selected = choice
            }
            onNode(hasText(selected) and hasClickAction()).assertIsDisplayed()
        }
    }

    test("theme tiles select a preference and the font picker restores the bundled family") {
        val missingFamily = "Azkar Settings Test Missing Family"
        val state =
            previewAzkarAppState(
                themePreference = ThemePreference.LIGHT,
                typography = AppTypography(family = missingFamily),
            )
        desktopShellTest(size = Size(460f, 980f), content = {
            AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
                Column {
                    SettingsThemeSection(state)
                    SettingsTypographySection(state)
                }
            }
        }) {
            clickLabel("Dark")
            onNode(hasText("Dark") and hasClickAction()).assertIsSelected()
            clickLabel("System")
            runOnIdle { assertEquals(ThemePreference.SYSTEM, state.themePreference) }
            onNodeWithText("That typeface is no longer installed, so the app is falling back to Azkar.")
                .assertIsDisplayed()
            clickLabel(missingFamily)
            clickLabel("Azkar (Inter + Amiri)")
            clickLabel("100%")
            clickLabel("125%")
            runOnIdle {
                assertEquals(AppTypography.AZKAR_FONT, state.typography.family)
                assertEquals(125, state.typography.scalePercent)
            }
        }
    }

    test("both sound cards save their own switch, path, and volume") {
        lateinit var repository: NotificationPreferencesRepository
        settingsControlsTest(content = { preferences, settings ->
            repository = preferences
            val audio by preferences.audio.collectAsState()
            SettingsAudioSection(audio, settings, remember { DesktopAudioPlayer() })
        }) {
            onAllNodes(hasContentDescription("Preview sound"))[0].assertIsNotEnabled()
            val initial = runOnIdle { repository.audio.value }
            val toggles = onAllNodes(isToggleable())
            val paths = onAllNodes(hasSetTextAction())
            val sliders = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))

            toggles[0].performClick()
            waitUntil(timeoutMillis = 5_000) {
                repository.audio.value.notificationsEnabled !=
                    initial.notificationsEnabled
            }
            toggles[1].performClick()
            waitUntil(timeoutMillis = 5_000) { repository.audio.value.prayerEnabled != initial.prayerEnabled }
            paths[0].performTextReplacement("/fixture/reminder.wav")
            waitUntil(timeoutMillis = 5_000) { repository.audio.value.notificationFile == "/fixture/reminder.wav" }
            paths[1].performTextReplacement("/fixture/prayer.wav")
            waitUntil(timeoutMillis = 5_000) { repository.audio.value.prayerFile == "/fixture/prayer.wav" }
            sliders[0].performSemanticsAction(SemanticsActions.SetProgress) { check(it(0.25f)) }
            waitUntil(timeoutMillis = 5_000) { repository.audio.value.notificationVolume == 0.25f }
            sliders[1].performSemanticsAction(SemanticsActions.SetProgress) { check(it(0.75f)) }
            waitUntil(timeoutMillis = 5_000) { repository.audio.value.prayerVolume == 0.75f }
        }
    }

    test("audio preview reports a playback failure and clears it on retry") {
        var attempts = 0
        var stops = 0
        desktopShellTest(content = {
            AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
                AudioChoice(
                    choice =
                        AudioChoiceModel(
                            title = "Test sound",
                            pathLabel = "Audio file",
                            enabled = true,
                            path = "/fixture/test.wav",
                            volume = 0.5f,
                            onEnabled = {},
                            onPath = {},
                            onVolume = {},
                            onPreview = { onError ->
                                attempts++
                                if (attempts == 1) onError(IllegalStateException("Fixture playback error"))
                            },
                            onChoose = {},
                            onStop = { stops++ },
                        ),
                )
            }
        }) {
            val errorMessage = "Unable to play this audio file. Check that it exists and uses a supported audio format."
            onNodeWithContentDescription("Preview sound").performClick()
            onNodeWithText(errorMessage).assertIsDisplayed()
            onNodeWithContentDescription("Preview sound").performClick()
            onNodeWithText(errorMessage).assertDoesNotExist()
            onNodeWithContentDescription("Stop prayer sound").performClick()
            runOnIdle {
                assertEquals(2, attempts)
                assertEquals(1, stops)
            }
        }
    }

    test("compact settings navigates between groups and closes through the toolbar") {
        val state = previewAzkarAppState(themePreference = ThemePreference.LIGHT)
        var closed = false
        desktopShellTest(size = Size(580f, 900f), content = {
            AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
                CompositionLocalProvider(LocalWindowSizeClass provides windowSizeClassFor(580.dp, 900.dp)) {
                    SettingsScreen(state, onClose = { closed = true }, initialGroup = SettingsGroup.PRAYER)
                }
            }
        }) {
            clickLabel("Calculation")
            clickLabel("General  /  Theme")
            onNodeWithText("Dark").assertIsDisplayed()
            onNodeWithContentDescription("Close").performClick()
            runOnIdle { assertEquals(true, closed) }
        }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun settingsControlsTest(
    geocodingClient: GeocodingClient? = null,
    content: @Composable (NotificationPreferencesRepository, NotificationSettingsState) -> Unit,
    block: SkikoComposeUiTest.() -> Unit,
) {
    desktopShellTest(size = Size(1440f, 1600f), content = {
        val preferences = koinInject<NotificationPreferencesRepository>()
        val scope = rememberCoroutineScope()
        val settings =
            remember(preferences, scope) {
                NotificationSettingsState(
                    scope,
                    preferences,
                    geocodingClient = geocodingClient,
                )
            }
        AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
            content(preferences, settings)
        }
    }, block = block)
}

@OptIn(ExperimentalTestApi::class)
private fun SkikoComposeUiTest.clickLabel(label: String) {
    onNode(hasText(label) and hasClickAction()).performClick()
}
