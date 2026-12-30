package com.azkar.data.notifications

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.azkar.domain.notifications.PrayerKey
import com.azkar.domain.notifications.PrayerLocationSettings
import com.azkar.domain.notifications.PrayerNotificationProgress
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.domain.notifications.ReminderQueueProgress
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

interface ScheduleSettingsStore {
    val changes: Flow<Preferences>

    suspend fun <T> read(key: Preferences.Key<T>): T?

    suspend fun edit(block: MutablePreferences.() -> Unit)
}

class SchedulePreferences(
    private val settings: ScheduleSettingsStore,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val _queue = MutableStateFlow(ReminderQueueConfig())
    private val _queueProgress = MutableStateFlow(ReminderQueueProgress())
    private val _prayerLocation = MutableStateFlow(PrayerLocationSettings())
    private val _prayerProgress = MutableStateFlow(PrayerNotificationProgress())
    private val _prayerFlags = MutableStateFlow(PrayerKey.entries.associateWith { true })
    val queue: StateFlow<ReminderQueueConfig> = _queue.asStateFlow()
    val queueProgress: StateFlow<ReminderQueueProgress> = _queueProgress.asStateFlow()
    val prayerLocation: StateFlow<PrayerLocationSettings> = _prayerLocation.asStateFlow()
    val prayerProgress: StateFlow<PrayerNotificationProgress> = _prayerProgress.asStateFlow()
    val prayerFlags: StateFlow<Map<PrayerKey, Boolean>> = _prayerFlags.asStateFlow()

    fun observe(scope: CoroutineScope) {
        scope.launch(CoroutineName("QueueObserver")) {
            // Prayer progress and other unrelated writes must never replace an in-flight pause.
            settings.changes.distinctUntilChangedBy { it[QUEUE_KEY] }.collect {
                mutex.withLock {
                    // A newer queue write may have completed while the collector waited for the lock.
                    _queue.value = json.decodePreference(settings.read(QUEUE_KEY), ReminderQueueConfig())
                }
            }
        }
        scope.launch(CoroutineName("ScheduleObserver")) {
            settings.changes.collect { stored -> loadProgressAndLocation(stored) }
        }
    }

    suspend fun refresh(): Preferences =
        mutex.withLock {
            val stored = settings.changes.first()
            _queue.value = json.decodePreference(stored[QUEUE_KEY], ReminderQueueConfig())
            loadProgressAndLocation(stored)
            stored
        }

    private fun loadProgressAndLocation(stored: Preferences) {
        _queueProgress.value = json.decodePreference(stored[QUEUE_PROGRESS_KEY], ReminderQueueProgress())
        _prayerLocation.value = json.decodePreference(stored[PRAYER_LOCATION_KEY], PrayerLocationSettings())
        _prayerProgress.value = json.decodePreference(stored[PRAYER_PROGRESS_KEY], PrayerNotificationProgress())
        _prayerFlags.value = stored.prayerFlags()
    }

    suspend fun updateQueue(transform: (ReminderQueueConfig) -> ReminderQueueConfig) =
        mutex.withLock {
            val current = _queue.value
            val next = transform(current).validated()
            if (next.enabled != current.enabled || next.pausedUntilEpochMillis != current.pausedUntilEpochMillis) {
                logger.info {
                    "Reminder queue enabled=${next.enabled} pauseUntilEpochMillis=${next.pausedUntilEpochMillis}"
                }
            }
            _queue.value = next
            settings.edit { this[QUEUE_KEY] = json.encodeToString(next) }
        }

    /** Seeds the shipped reminder sources only when this installation has no saved queue yet. */
    suspend fun initializeQueueDefaults(collectionIds: suspend () -> List<Long>) =
        mutex.withLock {
            if (settings.read(QUEUE_KEY) != null) return@withLock
            val next = ReminderQueueConfig(collectionIds = collectionIds().distinct().filter { it > 0 })
            _queue.value = next
            settings.edit { this[QUEUE_KEY] = json.encodeToString(next) }
        }

    /**
     * Adds a collection to the queue's sources, or takes it out.
     *
     * Reads the *stored* document rather than the in-memory copy, and does it under the same lock
     * as [updateQueue], because this is the one write that can arrive before the first read has
     * landed: a user can open the library and click "add to reminders" before the settings file has
     * been read even once. Transforming the in-memory copy then would write a queue that had lost
     * every source the user already had.
     */
    suspend fun setQueueCollectionEnabled(
        collectionId: Long,
        enabled: Boolean,
    ) = mutex.withLock {
        val stored = json.decodePreference(settings.read(QUEUE_KEY), ReminderQueueConfig())
        val next =
            stored
                .copy(
                    collectionIds =
                        if (enabled) {
                            (stored.collectionIds + collectionId).distinct()
                        } else {
                            stored.collectionIds - collectionId
                        },
                ).validated()
        _queue.value = next
        settings.edit { this[QUEUE_KEY] = json.encodeToString(next) }
    }

    suspend fun commitQueueSlot(
        expected: ReminderQueueConfig,
        progress: ReminderQueueProgress,
    ): Boolean =
        mutex.withLock {
            if (_queue.value != expected) return@withLock false
            _queueProgress.value = progress
            settings.edit { this[QUEUE_PROGRESS_KEY] = json.encodeToString(progress) }
            true
        }

    suspend fun savePrayerLocation(location: PrayerLocationSettings) =
        mutex.withLock {
            _prayerLocation.value = location
            settings.edit { this[PRAYER_LOCATION_KEY] = json.encodeToString(location) }
        }

    suspend fun savePrayerProgress(progress: PrayerNotificationProgress) =
        mutex.withLock {
            _prayerProgress.value = progress
            settings.edit { this[PRAYER_PROGRESS_KEY] = json.encodeToString(progress) }
        }

    suspend fun setPrayerEnabled(
        key: PrayerKey,
        enabled: Boolean,
    ) {
        _prayerFlags.value += (key to enabled)
        settings.edit { setPrayerFlag(key, enabled) }
    }

    private companion object {
        val logger = KotlinLogging.logger {}
        val QUEUE_KEY = stringPreferencesKey("notifications.queue.v1")
        val QUEUE_PROGRESS_KEY = stringPreferencesKey("notifications.queue.progress.v1")
        val PRAYER_LOCATION_KEY = stringPreferencesKey("prayer.location.v1")
        val PRAYER_PROGRESS_KEY = stringPreferencesKey("prayer.notification.progress.v1")
    }
}

private inline fun <reified T> Json.decodePreference(
    value: String?,
    fallback: T,
): T = value?.let { runCatching { decodeFromString<T>(it) }.getOrNull() } ?: fallback

private fun prayerKey(key: PrayerKey) = booleanPreferencesKey("prayer.${key.id}.enabled")

fun Preferences.prayerFlags(): Map<PrayerKey, Boolean> =
    PrayerKey.entries.associateWith { key -> this[prayerKey(key)] ?: true }

fun MutablePreferences.setPrayerFlag(
    key: PrayerKey,
    enabled: Boolean,
) {
    this[prayerKey(key)] = enabled
}

fun MutablePreferences.setAllPrayerFlags(enabled: Boolean) {
    PrayerKey.entries.forEach { key -> setPrayerFlag(key, enabled) }
}
