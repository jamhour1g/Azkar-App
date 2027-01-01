package com.azkar.background

import com.azkar.domain.notifications.PrayerLocationSettings
import com.azkar.domain.notifications.PrayerTimeCalculator
import com.azkar.domain.notifications.ReminderPauseDuration
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.settings.SettingsStore
import com.azkar.settings.withInMemorySettings
import com.azkar.ui.notifications.NotificationAction
import com.azkar.ui.notifications.NotificationActionRouter
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.flow.first
import org.assertj.core.api.Assertions.assertThat
import java.time.Instant
import java.time.ZoneId

@Suppress("unused")
val BackgroundModeSuite by testSuite("Desktop background mode") {
    val location = PrayerLocationSettings(zoneId = "Asia/Hebron")
    val zone = ZoneId.of(location.zoneId)
    val before = Instant.parse("2026-12-31T07:59:30Z")

    test("the portable tray resumes at the exact boundary and recovers after clock rollback") {
        val plan = BackgroundPlan(100, 200, "Fajr", "Open", "Quit", emptyList())
        assertThat(wakeDue(plan, 100)).isFalse()
        assertThat(wakeDue(plan, 199)).isFalse()
        assertThat(wakeDue(plan, 200)).isTrue()
        assertThat(wakeDue(plan, 99)).isTrue()
        assertThat(TrayWake::class.java.getResource("/background-tray.png")).isNotNull()
    }

    test("existing profiles keep fast reopening and either choice survives restart") {
        withInMemorySettings { scope, store, data ->
            val choice = BackgroundPreference(store)
            assertThat(choice.enabled.first()).isFalse()
            assertThat(choice.setEnabled(true)).isTrue()
            val next = BackgroundPreference(SettingsStore(data, scope))
            assertThat(next.enabled.first()).isTrue()
            assertThat(next.setEnabled(false)).isTrue()
            assertThat(choice.enabled.first()).isFalse()
        }
    }

    test("the next reminder wins over a later prayer and never replays the same boundary") {
        val queue = ReminderQueueConfig()
        val slot = nextBackgroundWake(before, zone, queue, location).wake
        assertThat(slot).isEqualTo(Instant.parse("2026-12-31T08:00:00Z"))
        assertThat(nextBackgroundWake(slot, zone, queue, location).wake).isEqualTo(slot.plusSeconds(600))
    }

    test("the wake plan respects timed pauses and differing queue and prayer time zones") {
        val queue = ReminderQueueConfig().pausedFor(ReminderPauseDuration.HALF_HOUR, before)
        val result = nextBackgroundWake(before, ZoneId.of("Asia/Kathmandu"), queue, location)
        assertThat(result.wake).isEqualTo(Instant.parse("2026-12-31T08:35:00Z"))
    }

    test("a paused queue still updates at the prayer boundary and at midnight") {
        val off = ReminderQueueConfig(enabled = false)
        val prayer = PrayerTimeCalculator.nextPrayer(before.atZone(zone), location)
        assertThat(nextBackgroundWake(before, zone, off, location).wake).isEqualTo(prayer.at.toInstant())
        val late = Instant.parse("2026-12-31T21:59:59Z")
        assertThat(nextBackgroundWake(late, zone, off, location).wake).isEqualTo(late.plusSeconds(1))
    }

    test("a cold notification click is consumed by the first navigator only") {
        val router = NotificationActionRouter()
        val events = mutableListOf<NotificationAction>()
        router.initialPassage = 42L
        repeat(2) { router.setNavigator { action -> events.add(action) } }
        assertThat(events).containsExactly(NotificationAction.Remembrance(42))
    }
}
