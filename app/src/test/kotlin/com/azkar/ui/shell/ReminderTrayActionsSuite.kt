package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.azkar.domain.notifications.PrayerKey
import com.azkar.domain.notifications.ReminderPauseDuration
import com.azkar.settings.FakePreferencesDataStore
import com.azkar.settings.SettingsStore
import com.azkar.ui.home.PrayerRowState
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.PrayerMenuLayout
import com.azkar.ui.notifications.PrayerMenuSurface
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import java.time.Instant
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val ReminderTrayActionsSuite by testSuite("Desktop prayer tray actions") {
    test("updates the summary and dispatches the latest callbacks through existing menu entries") {
        withTrayPreferences { preferences ->
            val status = mutableStateOf<DesktopPrayerStatus?>(null)
            val prayerStatus =
                DesktopPrayerStatus(
                    prayerName = "Asr",
                    timeLabel = "15:30",
                    remainingLabel = "5 min",
                    countdownLabel = "Asr in 5 min",
                    today = listOf(PrayerRowState(PrayerKey.ASR, "Asr", "15:30", "15:30", true, true)),
                    nextIsTomorrow = false,
                )
            val generation = mutableStateOf("initial")
            val clicks = mutableListOf<String>()
            trayContentTest(
                preferences,
                status = { status.value },
                primaryAction = {
                    val current = generation.value
                    val activate: () -> Unit = { clicks += "activate $current" }
                    activate
                },
                menuActions = {
                    val current = generation.value
                    TrayMenuActions({ clicks += "open $current" }, { clicks += "quit $current" }, {})
                },
            ) { content ->
                lateinit var original: ReminderTrayContent
                runOnIdle {
                    original = content()
                    assertThat(original.tooltip).isEqualTo("Azkar - Your Spiritual Companion")
                    assertThat(original.menu.countdown.label).isEqualTo("Next prayer")
                    assertThat(original.menu.countdown.isEnabled).isFalse()
                    assertThat(original.menu.schedule).isEmpty()
                    assertThat(original.menu.openApp.label).isEqualTo("Open Azkar")
                    assertThat(original.menu.quit.label).isEqualTo("Quit")
                    original.primaryAction()
                    status.value = prayerStatus
                    generation.value = "updated"
                }
                runOnIdle {
                    assertThat(content().tooltip).isEqualTo(prayerStatus.countdownLabel)
                    assertThat(content().menu.countdown.label).isEqualTo(prayerStatus.countdownLabel)
                    assertThat(content().menu.schedule.map(TrayMenuEntry::label))
                        .containsExactly("Today's Prayer Times", "Asr · 15:30")
                    val layout = if (prayerTrayLayoutAvailable) PrayerMenuLayout.EXTENDED else PrayerMenuLayout.COMPACT
                    assertThat(content().menu.trayLayout).isEqualTo(layout)

                    original.primaryAction()
                    original.menu.openApp.onClick()
                    original.menu.quit.onClick()
                    assertThat(
                        clicks,
                    ).containsExactly("activate initial", "activate updated", "open updated", "quit updated")
                }
            }
        }
    }

    test("pauses indefinitely and resumes through the recomposed menu") {
        withTrayPreferences { preferences ->
            trayContentTest(preferences) { content ->
                runOnIdle {
                    val menu = content().menu
                    assertThat(menu.remindersPaused).isFalse()
                    assertThat(menu.reminders.label).isEqualTo("Pause until I resume")
                    menu.pauseChoices.last().onClick()
                }
                waitUntil(timeoutMillis = 5_000) { content().menu.remindersPaused }
                runOnIdle {
                    val menu = content().menu
                    assertThat(preferences.queue.value.enabled).isFalse()
                    assertThat(preferences.queue.value.pausedUntilEpochMillis).isNull()
                    assertThat(menu.pauseMenu).isNull()
                    assertThat(menu.reminders.label).isEqualTo("Resume reminders")
                    menu.reminders.onClick()
                }
                waitUntil(timeoutMillis = 5_000) { !content().menu.remindersPaused }
                runOnIdle {
                    assertThat(preferences.queue.value.enabled).isTrue()
                    assertThat(content().menu.pauseMenu).isNotNull()
                }
            }
        }
    }

    test("each timed choice stores its deadline and can be resumed early") {
        withTrayPreferences { preferences ->
            trayContentTest(preferences) { content ->
                ReminderPauseDuration.entries.forEach { duration ->
                    val clickedAt = Instant.now()
                    runOnIdle {
                        val menu = content().menu
                        val pauseMenu = requireNotNull(menu.pauseMenu)
                        assertThat(pauseMenu.label).isEqualTo("Pause reminders")
                        assertThat(pauseMenu.timedChoices.keys).containsExactlyElementsOf(ReminderPauseDuration.entries)
                        assertThat(menu.pauseChoices.map(TrayMenuEntry::label))
                            .containsExactly("30 minutes", "1 hour", "8 hours", "Pause until I resume")
                        pauseMenu.timedChoices.getValue(duration).onClick()
                    }
                    waitUntil(timeoutMillis = 5_000) { content().menu.remindersPaused }
                    runOnIdle {
                        val queue = preferences.queue.value
                        val durationMillis = duration.minutes * 60_000L
                        assertThat(queue.enabled).isTrue()
                        assertThat(requireNotNull(queue.pausedUntilEpochMillis))
                            .isBetween(
                                clickedAt.toEpochMilli() + durationMillis,
                                System.currentTimeMillis() + durationMillis,
                            )
                        val menu = content().menu
                        assertThat(menu.pauseMenu).isNull()
                        assertThat(menu.reminders.label).startsWith("Resume reminders (")
                        menu.reminders.onClick()
                    }
                    waitUntil(timeoutMillis = 5_000) { !content().menu.remindersPaused }
                    runOnIdle {
                        assertThat(preferences.queue.value.activePauseUntil(Instant.now())).isNull()
                    }
                }
            }
        }
    }

    test("switches the panel visibility action and formats all timed resume labels") {
        runSkikoComposeUiTest {
            val hidden = mutableStateOf(false)
            lateinit var visibility: TrayMenuEntry
            lateinit var labels: List<String>
            setContent {
                AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
                    val entry = panelVisibilityAction(hidden.value) { hidden.value = it }
                    val resumeLabels = listOf(timedResumeLabel(30), timedResumeLabel(480), timedResumeLabel(61))
                    SideEffect {
                        visibility = entry
                        labels = resumeLabels
                    }
                }
            }
            runOnIdle {
                assertThat(labels).containsExactly(
                    "Resume reminders (30 min)",
                    "Resume reminders (8 hr)",
                    "Resume reminders (1 hr 1 min)",
                )
                assertThat(visibility.label).isEqualTo("Hide panel")
                visibility.onClick()
            }
            runOnIdle {
                assertThat(visibility.label).isEqualTo("Show panel")
                visibility.onClick()
            }
            runOnIdle { assertThat(visibility.label).isEqualTo("Hide panel") }
        }
    }
}

private fun withTrayPreferences(block: (NotificationPreferencesRepository) -> Unit) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    try {
        val preferences = NotificationPreferencesRepository(SettingsStore(FakePreferencesDataStore(), scope))
        runBlocking {
            preferences.updateQueue { it.copy(enabled = true, pausedUntilEpochMillis = null) }
            preferences.setPrayerMenuLayout(PrayerMenuSurface.TRAY, PrayerMenuLayout.EXTENDED)
            preferences.refresh()
        }
        block(preferences)
    } finally {
        scope.cancel()
    }
}

@OptIn(ExperimentalTestApi::class)
private fun trayContentTest(
    preferences: NotificationPreferencesRepository,
    status: @Composable () -> DesktopPrayerStatus? = { null },
    primaryAction: @Composable () -> (() -> Unit) = { {} },
    menuActions: @Composable () -> TrayMenuActions = { TrayMenuActions({}, {}, {}) },
    block: SkikoComposeUiTest.(content: () -> ReminderTrayContent) -> Unit,
) {
    val latest = AtomicReference<ReminderTrayContent>()
    runSkikoComposeUiTest {
        setContent {
            AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
                val content = rememberTrayContent(status(), primaryAction(), preferences, menuActions())
                TrayBrandIcon(content.icon, content.menu.remindersPaused)
                SideEffect { latest.set(content) }
            }
        }
        waitForIdle()
        block { requireNotNull(latest.get()) }
    }
}
