package com.azkar.data.notifications

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.azkar.domain.notifications.PrayerKey
import com.azkar.domain.notifications.PrayerNotificationProgress
import com.azkar.domain.notifications.QueueMode
import com.azkar.domain.notifications.ReminderQueueProgress
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.flow.MutableStateFlow
import org.assertj.core.api.Assertions.assertThat

val SchedulePreferencesSuite by testSuite("Persisted schedules") {
    test("v1 settings and delivery history survive the module migration") {
        val store =
            MemoryScheduleStore(
                preferencesOf(
                    stringPreferencesKey("notifications.queue.v1") to """{"mode":"MANUAL","intervalMinutes":30}""",
                    stringPreferencesKey("notifications.queue.progress.v1") to
                        """{"lastDeliveredSlot":"2026-01-01T12:00"}""",
                    stringPreferencesKey("prayer.location.v1") to """{"zoneId":"Europe/Berlin"}""",
                    stringPreferencesKey("prayer.notification.progress.v1") to
                        """{"lastDeliveredLocalDates":{"asr":"2026-01-01"}}""",
                    booleanPreferencesKey("prayer.isha.enabled") to false,
                ),
            )
        val schedule = SchedulePreferences(store)
        schedule.refresh()
        assertThat(schedule.queue.value.mode).isEqualTo(QueueMode.MANUAL)
        assertThat(schedule.queue.value.intervalMinutes).isEqualTo(30)
        assertThat(schedule.queueProgress.value.lastDeliveredSlot).isEqualTo("2026-01-01T12:00")
        assertThat(schedule.prayerLocation.value.zoneId).isEqualTo("Europe/Berlin")
        assertThat(schedule.prayerFlags.value[PrayerKey.ISHA]).isFalse()
        assertThat(schedule.prayerProgress.value.lastDeliveredLocalDates).containsEntry("asr", "2026-01-01")
    }

    test("a stale queue commit cannot replace saved progress") {
        val store = MemoryScheduleStore(preferencesOf())
        val schedule = SchedulePreferences(store)
        val initial = schedule.queue.value
        val progress = ReminderQueueProgress(lastDeliveredSlot = "2026-01-01T12:00")
        val prayers = PrayerNotificationProgress(mapOf("isha" to "2026-01-01"))
        assertThat(schedule.commitQueueSlot(initial, progress)).isTrue()
        schedule.updateQueue { it.copy(enabled = false) }
        assertThat(schedule.commitQueueSlot(initial, ReminderQueueProgress())).isFalse()
        schedule.savePrayerProgress(prayers)
        val restored = SchedulePreferences(store)
        restored.refresh()
        assertThat(restored.queueProgress.value).isEqualTo(progress)
        assertThat(restored.prayerProgress.value).isEqualTo(prayers)
    }
}

private class MemoryScheduleStore(
    initial: Preferences,
) : ScheduleSettingsStore {
    override val changes = MutableStateFlow(initial)

    override suspend fun <T> read(key: Preferences.Key<T>): T? = changes.value[key]

    override suspend fun edit(block: MutablePreferences.() -> Unit) {
        changes.value =
            changes.value
                .toMutablePreferences()
                .apply(block)
                .toPreferences()
    }
}
