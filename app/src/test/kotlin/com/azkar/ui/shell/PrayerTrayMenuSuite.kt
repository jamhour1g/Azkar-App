package com.azkar.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.azkar.domain.notifications.ReminderPauseDuration
import com.azkar.ui.notifications.DesktopPlatform
import com.azkar.ui.notifications.PrayerMenuLayout
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val PrayerTrayMenuSuite by testSuite("The desktop prayer tray menu model") {
    test("extended shows today's ordered read-only schedule and compact shows the countdown") {
        runSkikoComposeUiTest {
            lateinit var schedule: List<TrayMenuEntry>
            lateinit var emptySchedule: List<TrayMenuEntry>
            lateinit var unavailableSchedule: List<TrayMenuEntry>
            lateinit var prayerLabels: List<String>
            setContent {
                AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
                    val status = previewPrayerStatus()
                    val rows = prayerTraySchedule(status) { error("Schedule rows are read-only") }
                    val empty = prayerTraySchedule(status.copy(today = emptyList())) {}
                    val unavailable = prayerTraySchedule(null) {}
                    SideEffect {
                        schedule = rows
                        emptySchedule = empty
                        unavailableSchedule = unavailable
                        prayerLabels = status.today.map { "${it.name} · ${it.value}" }
                    }
                }
            }
            runOnIdle {
                val extended = trayMenu(schedule = schedule, layout = PrayerMenuLayout.EXTENDED)
                assertThat(extended.summary(PrayerMenuLayout.EXTENDED).map(TrayMenuEntry::label))
                    .containsExactlyElementsOf(listOf("Today's Prayer Times") + prayerLabels)
                assertThat(schedule).allMatch { !it.isEnabled }
                assertThat(extended.summary(PrayerMenuLayout.COMPACT)).containsExactly(extended.countdown)
                assertThat(extended.entries.take(schedule.size)).containsExactlyElementsOf(schedule)
                assertThat(emptySchedule).isEmpty()
                assertThat(unavailableSchedule).isEmpty()
                val fallback = trayMenu(layout = PrayerMenuLayout.EXTENDED)
                assertThat(fallback.summary(PrayerMenuLayout.EXTENDED)).containsExactly(fallback.countdown)
            }
        }
    }

    test("actions preserve menu order, and timed pauses come before the indefinite action") {
        val clicks = mutableListOf<String>()
        val panel = TrayMenuEntry("Hide panel", Icons.Default.Home, { clicks += "panel" })
        val timedChoices =
            ReminderPauseDuration.entries.associateWith { duration ->
                TrayMenuEntry(duration.name, Icons.Default.Home, { clicks += duration.name })
            }
        val base = trayMenu()
        val menu =
            base.copy(
                panelVisibility = panel,
                reminders = base.reminders.copy(onClick = { clicks += "pause" }),
                pauseMenu = ReminderPauseMenu("Pause reminders", timedChoices),
            )

        assertThat(menu.entries)
            .containsExactly(menu.countdown, null, menu.openApp, panel, menu.reminders, null, menu.quit)
        assertThat(base.actions).containsExactly(base.openApp, base.reminders, base.quit)
        assertThat(base.pauseChoices).containsExactly(base.reminders)
        menu.pauseChoices.forEach { it.onClick() }
        menu.actions[1].onClick()
        assertThat(clicks).containsExactly("HALF_HOUR", "ONE_HOUR", "EIGHT_HOURS", "pause", "panel")
    }
}

private fun trayMenu(
    schedule: List<TrayMenuEntry> = emptyList(),
    layout: PrayerMenuLayout = PrayerMenuLayout.COMPACT,
): PrayerTrayMenuContent =
    PrayerTrayMenuContent(
        countdown = TrayMenuEntry("Next prayer", Icons.Default.Home, {}, isEnabled = false),
        openApp = TrayMenuEntry("Open", Icons.Default.Home, {}),
        reminders = TrayMenuEntry("Pause", Icons.Default.Home, {}),
        quit = TrayMenuEntry("Quit", Icons.Default.Home, {}),
        iconRenderProperties = trayIconRenderProperties(DesktopPlatform.LINUX),
        trayLayout = layout,
        schedule = schedule,
    )
