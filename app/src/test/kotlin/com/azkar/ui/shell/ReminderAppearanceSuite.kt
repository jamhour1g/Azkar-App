package com.azkar.ui.shell

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.azkar.i18n.ENGLISH
import com.azkar.settings.withInMemorySettings
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.NotificationSettingsState
import com.azkar.ui.notifications.presentation.NotificationPresentationSettings
import com.azkar.ui.notifications.presentation.OverlayCardSizing
import com.azkar.ui.notifications.presentation.OverlayPlacement
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val ReminderAppearanceSuite by testSuite("Reminder card appearance") {
    test("fixed duration is restored after a return to reading time") {
        withReminderAppearance { preferences ->
            onNodeWithContentDescription("More").performClick()
            onNodeWithText("Reading time").performClick()
            onNodeWithText("Fixed time").performClick()
            onNodeWithText("On screen for 8 seconds").assertIsDisplayed()
            // Fixed mode inserts the duration stepper above the stack size.
            onAllNodes(hasContentDescription("More"))[0].performClick()
            onNodeWithText("On screen for 9 seconds").assertIsDisplayed()
            onNodeWithText("Fixed time").performClick()
            onNodeWithText("Reading time").performClick()
            onNodeWithText("On screen for 9 seconds").assertDoesNotExist()
            onNodeWithText("Reading time").performClick()
            onNodeWithText("Fixed time").performClick()
            onNodeWithText("On screen for 9 seconds").assertIsDisplayed()
            assertThat(preferences.presentation.value.maxVisible).isEqualTo(4)
        }
    }

    test("a preset updates both dimensions and fitting the passage retains custom height") {
        withReminderAppearance { preferences ->
            onNodeWithText("Height").assertDoesNotExist()
            onNodeWithText("Comfortable").performClick()
            onNodeWithText("Roomy").performClick()
            onNodeWithText("Fit to text").performClick()
            onNodeWithText("Fixed size").performClick()
            onNode(hasSetTextAction() and hasText("480")).performTextReplacement("29")
            waitForIdle()
            assertThat(preferences.presentation.value.cardWidthDp).isEqualTo(480)
            onNode(hasSetTextAction() and hasText("29")).performTextReplacement("550")
            onNode(hasSetTextAction() and hasText("250")).performTextReplacement("280")
            onNodeWithText("Fixed size").performClick()
            onNodeWithText("Fit to text").performClick()
            onNodeWithText("Height").assertDoesNotExist()
            onNodeWithText("Fit to text").performClick()
            onNodeWithText("Fixed size").performClick()
            onNode(hasSetTextAction() and hasText("280")).assertIsDisplayed()
            assertThat(preferences.presentation.value).isEqualTo(
                NotificationPresentationSettings(
                    cardSizing = OverlayCardSizing.FIXED,
                    cardWidthDp = 550,
                    cardHeightDp = 280,
                ),
            )
        }
    }

    test("language and placement affect reminders independently of the settings interface") {
        withReminderAppearance { preferences ->
            onNodeWithText("Top right").performClick()
            onNodeWithText("Bottom left").performClick()
            onNodeWithText("Same as app language").performClick()
            onNodeWithText("Arabic").performClick()
            onNodeWithText("Reminder language").assertIsDisplayed()
            onNodeWithText("Bottom left").assertIsDisplayed()
            assertThat(preferences.presentation.value).isEqualTo(
                NotificationPresentationSettings(
                    placement = OverlayPlacement.BOTTOM_START,
                    notificationLanguageTag = "ar",
                ),
            )
            onNodeWithText("Arabic").performClick()
            onNodeWithText("Same as app language").performClick()
            waitForIdle()
            assertThat(preferences.presentation.value.notificationLanguageTag).isEmpty()
        }
    }

    test("preview shows and hides sample content without changing persisted preferences") {
        withReminderAppearance { preferences ->
            val preview = onNode(hasText("Preview") and hasClickAction())
            val sample = onNodeWithText("Whoever says", substring = true)
            sample.assertDoesNotExist()
            preview.performClick()
            sample.assertIsDisplayed()
            preview.performClick()
            sample.assertDoesNotExist()
            assertThat(preferences.presentation.value).isEqualTo(NotificationPresentationSettings())
        }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun withReminderAppearance(block: SkikoComposeUiTest.(NotificationPreferencesRepository) -> Unit) {
    withInMemorySettings { scope, store, _ ->
        val preferences = NotificationPreferencesRepository(store)
        val settings = NotificationSettingsState(scope, preferences)
        runSkikoComposeUiTest(size = Size(900f, 1450f), density = Density(1f)) {
            setContent {
                AzkarTheme(uiLocale = ENGLISH) {
                    SettingsReminderCardSection(preferences.presentation.collectAsState().value, settings)
                }
            }
            block(preferences)
        }
    }
}
