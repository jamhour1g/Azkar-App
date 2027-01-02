package com.azkar.data.notifications

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.azkar.domain.notifications.PrayerKey
import com.azkar.domain.notifications.PrayerLocationSettings
import com.azkar.domain.notifications.PrayerNotificationProgress
import com.azkar.domain.notifications.QueueMode
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.domain.notifications.ReminderQueueProgress
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat

@OptIn(ExperimentalCoroutinesApi::class)
val SchedulePreferencesSuite by testSuite("Persisted schedules") {
    test("default sources are seeded once, even when the user later removes every source") {
        val store = MemoryScheduleStore(preferencesOf())
        val schedule = SchedulePreferences(store)
        schedule.initializeQueueDefaults { listOf(4L, 0L, 7L, 4L, -1L) }
        assertThat(schedule.queue.value.collectionIds).containsExactly(4L, 7L)

        schedule.setQueueCollectionEnabled(4L, false)
        schedule.setQueueCollectionEnabled(7L, false)
        val nextLaunch = SchedulePreferences(store)
        nextLaunch.initializeQueueDefaults { error("Existing sources must not be re-seeded") }
        nextLaunch.refresh()
        assertThat(nextLaunch.queue.value.collectionIds).isEmpty()
    }

    test("a library edit before the first refresh keeps the stored pause, order and weights") {
        val store = MemoryScheduleStore(preferencesOf())
        val saved =
            ReminderQueueConfig(
                mode = QueueMode.WEIGHTED,
                collectionIds = listOf(9L, 2L),
                collectionDropChances = mapOf("9" to 60),
                pausedUntilEpochMillis = 1_800_000_000_000L,
            )
        SchedulePreferences(store).updateQueue { saved }

        val library = SchedulePreferences(store)
        library.setQueueCollectionEnabled(7L, true)
        library.setQueueCollectionEnabled(9L, true)
        library.setQueueCollectionEnabled(2L, false)
        val restored = SchedulePreferences(store)
        restored.refresh()
        assertThat(restored.queue.value).isEqualTo(saved.copy(collectionIds = listOf(9L, 7L)))
    }

    test("malformed settings fall back independently and leave newer delivery records readable") {
        val store =
            MemoryScheduleStore(
                preferencesOf(
                    stringPreferencesKey("notifications.queue.v1") to """{"intervalMinutes":1}""",
                    stringPreferencesKey("notifications.queue.progress.v1") to "{",
                    stringPreferencesKey("prayer.location.v1") to """{"latitude":91}""",
                    stringPreferencesKey("prayer.notification.progress.v1") to
                        """{"lastDeliveredLocalDates":{"fajr":"2026-01-01"},"future":true}""",
                ),
            )
        val schedule = SchedulePreferences(store)
        schedule.refresh()
        assertThat(schedule.queue.value).isEqualTo(ReminderQueueConfig())
        assertThat(schedule.queueProgress.value).isEqualTo(ReminderQueueProgress())
        assertThat(schedule.prayerLocation.value).isEqualTo(PrayerLocationSettings())
        assertThat(schedule.prayerProgress.value.lastDeliveredLocalDates).containsEntry("fajr", "2026-01-01")
    }

    test("observers pick up edits from a second writer without resetting the queue on prayer changes") {
        runTest {
            val store = MemoryScheduleStore(preferencesOf())
            val writer = SchedulePreferences(store)
            val observer = SchedulePreferences(store)
            observer.observe(backgroundScope)
            runCurrent()

            writer.updateQueue { it.copy(pausedUntilEpochMillis = 1_800_000_000_000L) }
            runCurrent()
            assertThat(observer.queue.value.pausedUntilEpochMillis).isEqualTo(1_800_000_000_000L)

            val location = PrayerLocationSettings(city = "Hebron", autoDetect = false)
            writer.savePrayerLocation(location)
            store.edit { setAllPrayerFlags(false) }
            writer.setPrayerEnabled(PrayerKey.FAJR, true)
            runCurrent()
            assertThat(observer.prayerLocation.value).isEqualTo(location)
            assertThat(observer.prayerFlags.value).isEqualTo(PrayerKey.entries.associateWith { it == PrayerKey.FAJR })
            assertThat(observer.queue.value).isEqualTo(writer.queue.value)
        }
    }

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
