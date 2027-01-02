package com.azkar.ui.shell

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.azkar.domain.notifications.QueueCadence
import com.azkar.domain.notifications.QueueMode
import com.azkar.domain.notifications.ReminderPauseDuration
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.i18n.ENGLISH
import com.azkar.settings.withInMemorySettings
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.ReminderScheduleEditor
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import java.time.DayOfWeek
import java.time.Instant
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val ReminderScheduleSuite by testSuite("Reminder schedule settings") {
    test("a timed pause replaces the picker and resuming preserves the schedule") {
        val original = ReminderQueueConfig(collectionIds = listOf(23L), intervalMinutes = 90)
        withScheduleCard(original) { preferences ->
            onNodeWithText("Duration").performClick()
            onNodeWithText("30 minutes").assertIsDisplayed()
            onNodeWithText("1 hour").assertIsDisplayed()
            val before = Instant.now().truncatedTo(ChronoUnit.MILLIS)
            onNodeWithText("8 hours").performClick()
            onNodeWithText("Duration").assertDoesNotExist()
            onNodeWithText("Reminders paused until", substring = true).assertIsDisplayed()
            val deadline = checkNotNull(preferences.queue.value.activePauseUntil(Instant.now()))
            assertThat(deadline).isBetween(before.plus(8, ChronoUnit.HOURS), Instant.now().plus(8, ChronoUnit.HOURS))

            onNodeWithText("Resume reminders").performClick()
            onNodeWithText("Duration").assertIsDisplayed()
            val resumed = preferences.queue.value
            assertThat(resumed.activePauseUntil(Instant.now())).isNull()
            assertThat(resumed.copy(pausedUntilEpochMillis = null)).isEqualTo(original)
        }
    }

    test("switching cadence hides only the window and keeps the chosen gap and hours") {
        val original =
            ReminderQueueConfig(cadence = QueueCadence.INTERVAL, windowStartMinute = 780, windowEndMinute = 90)
        withScheduleCard(original) { preferences ->
            onNodeWithText("Window").assertIsDisplayed()
            onNodeWithText("On an interval").performClick()
            onNodeWithText("Keep running").performClick()
            onNodeWithText("Window").assertDoesNotExist()
            onNodeWithText("10 minutes").performClick()
            onNodeWithText("90 minutes").performClick()
            onNodeWithText("Keep running").performClick()
            onNodeWithText("On an interval").performClick()
            onNodeWithText("Window").assertIsDisplayed()
            onNodeWithText("90 minutes").assertIsDisplayed()
            assertThat(preferences.queue.value).isEqualTo(original.copy(intervalMinutes = 90))
        }
    }

    test("the last active weekday stays selected until another one is enabled") {
        val original = ReminderQueueConfig(activeDays = setOf(DayOfWeek.MONDAY))
        withScheduleCard(original) { preferences ->
            onNodeWithText("Mon").performClick()
            waitForIdle()
            assertThat(preferences.queue.value).isEqualTo(original)
            onNodeWithText("Tue").performClick()
            onNodeWithText("Mon").performClick()
            onNodeWithText("Random").performClick()
            onNodeWithText("Weighted").performClick()
            onNodeWithText("Default drop chance").assertIsDisplayed()
            assertThat(preferences.queue.value)
                .isEqualTo(original.copy(mode = QueueMode.WEIGHTED, activeDays = setOf(DayOfWeek.TUESDAY)))
        }
    }

    test("a disabled queue cannot be paused or reconfigured from the card") {
        withScheduleCard(ReminderQueueConfig(enabled = false)) {
            onNodeWithText("Duration").assertDoesNotExist()
            onNodeWithText("Random").assertIsNotEnabled()
            onNodeWithText("Keep running").assertIsNotEnabled()
            onNodeWithText("10 minutes").assertIsNotEnabled()
        }
    }

    test("colliding start and end edits preserve a one-minute window across midnight") {
        withInMemorySettings { scope, store, _ ->
            val preferences = NotificationPreferencesRepository(store)
            val editor = ReminderScheduleEditor(scope, preferences)
            editor.setCadence(QueueCadence.INTERVAL)
            editor.setWindowEnd(1439)
            editor.setWindowStart(1439)
            assertThat(preferences.queue.value.windowEndMinute).isZero()
            editor.setWindowEnd(60)
            editor.setWindowStart(0)
            editor.setWindowEnd(0)
            val restored = NotificationPreferencesRepository(store) { "notification" to "prayer" }
            restored.refresh()
            assertThat(restored.queue.value).isEqualTo(
                ReminderQueueConfig(cadence = QueueCadence.INTERVAL, windowStartMinute = 1439, windowEndMinute = 0),
            )
        }
    }

    test("out-of-range edits are bounded and the master switch clears a timed pause") {
        withInMemorySettings { scope, store, _ ->
            val preferences = NotificationPreferencesRepository(store)
            val editor = ReminderScheduleEditor(scope, preferences)
            editor.setMode(QueueMode.WEIGHTED)
            editor.setIntervalMinutes(0)
            editor.setDefaultDropChance(120)
            assertThat(preferences.queue.value.intervalMinutes).isEqualTo(5)
            assertThat(preferences.queue.value.defaultDropChance).isEqualTo(100)
            editor.setIntervalMinutes(1500)
            editor.setDefaultDropChance(-1)
            editor.pauseFor(ReminderPauseDuration.ONE_HOUR)
            assertThat(preferences.queue.value.pausedUntilEpochMillis).isNotNull()
            editor.setEnabled(false)
            assertThat(preferences.queue.value.enabled).isFalse()
            assertThat(preferences.queue.value.pausedUntilEpochMillis).isNull()
            editor.setEnabled(true)
            assertThat(preferences.queue.value)
                .isEqualTo(ReminderQueueConfig(mode = QueueMode.WEIGHTED, intervalMinutes = 1440))
        }
    }
}

@OptIn(ExperimentalTestApi::class)
private suspend fun withScheduleCard(
    initial: ReminderQueueConfig,
    block: SkikoComposeUiTest.(NotificationPreferencesRepository) -> Unit,
) {
    withInMemorySettings { scope, store, _ ->
        val preferences = NotificationPreferencesRepository(store)
        preferences.updateQueue { initial }
        val editor = ReminderScheduleEditor(scope, preferences)
        runSkikoComposeUiTest(size = Size(850f, 1150f), density = Density(1f)) {
            setContent {
                AzkarTheme(uiLocale = ENGLISH) {
                    ReminderScheduleCard(preferences.queue.collectAsState().value, editor)
                }
            }
            block(preferences)
        }
    }
}
