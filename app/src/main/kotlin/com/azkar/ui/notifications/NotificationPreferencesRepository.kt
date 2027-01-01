package com.azkar.ui.notifications

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.azkar.background.BackgroundPreference
import com.azkar.data.notifications.SchedulePreferences
import com.azkar.domain.notifications.PrayerKey
import com.azkar.domain.notifications.PrayerLocationSettings
import com.azkar.domain.notifications.PrayerNotificationProgress
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.domain.notifications.ReminderQueueProgress
import com.azkar.settings.SettingsStore
import com.azkar.ui.notifications.presentation.NotificationPresentationSettings
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.IOException

internal enum class GnomePrayerDisplay {
    EXTENSION,
    PANEL,
    TRAY,
}

internal enum class PrayerMenuLayout {
    COMPACT,
    EXTENDED,
}

internal enum class PrayerMenuSurface(
    val defaultLayout: PrayerMenuLayout,
) {
    PANEL(PrayerMenuLayout.EXTENDED),
    TRAY(PrayerMenuLayout.COMPACT),
}

/** Owns the persisted settings shared by the manager UI and the process notification service. */
class NotificationPreferencesRepository(
    private val settings: SettingsStore,
    private val installAudioDefaults: suspend () -> Pair<String, String> = {
        BundledAudioDefaults.install(ioDispatcher = AudioIoDispatcher.default).let { it.notification to it.prayer }
    },
) {
    internal val background = BackgroundPreference(settings)
    private val schedule = SchedulePreferences(settings)
    val queue = schedule.queue
    val queueProgress = schedule.queueProgress
    val prayerLocation = schedule.prayerLocation
    val prayerProgress = schedule.prayerProgress
    val prayerFlags = schedule.prayerFlags

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val windowsTaskbarPositionState = MutableStateFlow<Int?>(null)
    private val prayerPanelMenuLayoutState = MutableStateFlow(PrayerMenuSurface.PANEL.defaultLayout)
    private val prayerTrayMenuLayoutState = MutableStateFlow(PrayerMenuSurface.TRAY.defaultLayout)
    private val gnomePrayerDisplayState = MutableStateFlow(GnomePrayerDisplay.EXTENSION)
    private val _desktopPrayerEnabled = MutableStateFlow(DEFAULT_DESKTOP_PRAYER_ENABLED)
    private val _startOnLogin = MutableStateFlow(false)
    private val _presentation = MutableStateFlow(NotificationPresentationSettings())
    private val _audio = MutableStateFlow(AudioPreferences())

    internal val windowsTaskbarPosition = windowsTaskbarPositionState.asStateFlow()
    internal val prayerPanelMenuLayout = prayerPanelMenuLayoutState.asStateFlow()
    internal val prayerTrayMenuLayout = prayerTrayMenuLayoutState.asStateFlow()
    internal val gnomePrayerDisplay = gnomePrayerDisplayState.asStateFlow()
    val desktopPrayerEnabled: StateFlow<Boolean> = _desktopPrayerEnabled.asStateFlow()

    /** Last successful choice, retained for migrating old launch files; the UI reads the OS state. */
    val startOnLogin: StateFlow<Boolean> = _startOnLogin.asStateFlow()

    /**
     * How fired reminders are shown, as opposed to when they are due.
     *
     * Its own key rather than a field on [queue], so that changing a notification's duration cannot
     * rewrite the queue document and so that the manager screen's presentation controls and the
     * manager screen's schedule controls can be edited independently without either one clobbering
     * the other's pending write.
     */
    val presentation: StateFlow<NotificationPresentationSettings> = _presentation.asStateFlow()
    val audio: StateFlow<AudioPreferences> = _audio.asStateFlow()

    /** Begins following the DataStore once; safe to call from both the process service and a screen. */
    fun observe(scope: CoroutineScope) {
        schedule.observe(scope)
        scope.launch(CoroutineName("NotificationPreferencesObserver")) {
            settings.changes.collect { stored ->
                _desktopPrayerEnabled.value = stored[DESKTOP_PRAYER_KEY] ?: DEFAULT_DESKTOP_PRAYER_ENABLED
                gnomePrayerDisplayState.value = stored.gnomePrayerDisplay()
                prayerPanelMenuLayoutState.value = stored.prayerMenuLayout(PrayerMenuSurface.PANEL)
                prayerTrayMenuLayoutState.value = stored.prayerMenuLayout(PrayerMenuSurface.TRAY)
                windowsTaskbarPositionState.value = stored[WINDOWS_TASKBAR_POSITION_KEY]?.takeIf { it in 0..100 }
                _startOnLogin.value = stored[START_ON_LOGIN_KEY] ?: false
                _presentation.value =
                    json.decodePreference(stored[PRESENTATION_KEY], NotificationPresentationSettings())
                loadAudioPreferences(stored[AUDIO_KEY])
            }
        }
    }

    suspend fun refresh() {
        val stored = schedule.refresh()
        _desktopPrayerEnabled.value = stored[DESKTOP_PRAYER_KEY] ?: DEFAULT_DESKTOP_PRAYER_ENABLED
        gnomePrayerDisplayState.value = stored.gnomePrayerDisplay()
        prayerPanelMenuLayoutState.value = stored.prayerMenuLayout(PrayerMenuSurface.PANEL)
        prayerTrayMenuLayoutState.value = stored.prayerMenuLayout(PrayerMenuSurface.TRAY)
        windowsTaskbarPositionState.value = stored[WINDOWS_TASKBAR_POSITION_KEY]?.takeIf { it in 0..100 }
        _startOnLogin.value = stored[START_ON_LOGIN_KEY] ?: false
        _presentation.value = json.decodePreference(stored[PRESENTATION_KEY], NotificationPresentationSettings())
        loadAudioPreferences(stored[AUDIO_KEY])
    }

    suspend fun updateQueue(transform: (ReminderQueueConfig) -> ReminderQueueConfig) = schedule.updateQueue(transform)

    suspend fun initializeQueueDefaults(collectionIds: suspend () -> List<Long>) =
        schedule.initializeQueueDefaults(collectionIds)

    suspend fun setQueueCollectionEnabled(
        collectionId: Long,
        enabled: Boolean,
    ) = schedule.setQueueCollectionEnabled(collectionId, enabled)

    internal suspend fun commitQueueSlot(
        expected: ReminderQueueConfig,
        progress: ReminderQueueProgress,
    ) = schedule.commitQueueSlot(expected, progress)

    suspend fun savePrayerLocation(location: PrayerLocationSettings) = schedule.savePrayerLocation(location)

    suspend fun savePrayerProgress(progress: PrayerNotificationProgress) = schedule.savePrayerProgress(progress)

    suspend fun setPrayerEnabled(
        key: PrayerKey,
        enabled: Boolean,
    ) = schedule.setPrayerEnabled(key, enabled)

    internal suspend fun setWindowsTaskbarPosition(position: Int?) {
        settings.edit {
            if (position == null) {
                remove(WINDOWS_TASKBAR_POSITION_KEY)
            } else {
                this[WINDOWS_TASKBAR_POSITION_KEY] = position.coerceIn(0, 100)
            }
        }
    }

    internal suspend fun setPrayerMenuLayout(
        surface: PrayerMenuSurface,
        layout: PrayerMenuLayout,
    ) {
        settings.edit { this[surface.extendedMenuKey] = layout == PrayerMenuLayout.EXTENDED }
    }

    internal suspend fun setGnomePrayerDisplay(display: GnomePrayerDisplay) {
        settings.edit {
            this[DESKTOP_PRAYER_KEY] = display != GnomePrayerDisplay.TRAY
            if (display != GnomePrayerDisplay.TRAY) {
                this[GNOME_PRAYER_EXTENSION_KEY] = display == GnomePrayerDisplay.EXTENSION
            }
        }
    }

    suspend fun setDesktopPrayerEnabled(enabled: Boolean) {
        settings.edit { this[DESKTOP_PRAYER_KEY] = enabled }
    }

    suspend fun updatePresentation(transform: (NotificationPresentationSettings) -> NotificationPresentationSettings) =
        mutex.withLock {
            val next = transform(_presentation.value).validated()
            _presentation.value = next
            settings.edit { this[PRESENTATION_KEY] = json.encodeToString(next) }
        }

    suspend fun updateAudio(transform: (AudioPreferences) -> AudioPreferences) =
        mutex.withLock {
            val current = json.decodePreference(settings.read(AUDIO_KEY), _audio.value).validated()
            val next = transform(current).validated()
            _audio.value = next
            settings.edit { this[AUDIO_KEY] = json.encodeToString(next) }
        }

    suspend fun setPrayerSoundEnabled(
        key: PrayerKey,
        enabled: Boolean,
    ) = updateAudio { current ->
        val sounds = current.prayerSoundsEnabled + (key.id to enabled)
        current.copy(prayerEnabled = sounds.values.any { it }, prayerSoundsEnabled = sounds)
    }

    suspend fun setAllPrayerSoundsEnabled(enabled: Boolean) =
        updateAudio {
            it.copy(
                prayerEnabled = enabled,
                prayerSoundsEnabled = PrayerKey.entries.associate { key -> key.id to enabled },
            )
        }

    suspend fun setStartOnLogin(enabled: Boolean) =
        mutex.withLock {
            _startOnLogin.value = enabled
            settings.edit { this[START_ON_LOGIN_KEY] = enabled }
        }

    private suspend fun loadAudioPreferences(serialized: String?) {
        val stored = json.decodePreference(serialized, AudioPreferences())
        val defaults =
            if (stored.notificationFile.isBlank() || stored.prayerFile.isBlank()) {
                try {
                    installAudioDefaults()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: IOException) {
                    logAudioDefaultFailure(failure)
                    null
                } catch (failure: IllegalStateException) {
                    logAudioDefaultFailure(failure)
                    null
                } catch (failure: SecurityException) {
                    logAudioDefaultFailure(failure)
                    null
                }
            } else {
                null
            }
        mutex.withLock {
            val current = json.decodePreference(settings.read(AUDIO_KEY), AudioPreferences())
            val resolved =
                current
                    .copy(
                        notificationFile = current.notificationFile.ifBlank { defaults?.first.orEmpty() },
                        prayerFile = current.prayerFile.ifBlank { defaults?.second.orEmpty() },
                    ).validated()
            _audio.value = resolved
            if (resolved != current) {
                settings.edit { this[AUDIO_KEY] = json.encodeToString(resolved) }
            }
        }
    }

    private fun logAudioDefaultFailure(failure: Exception) {
        val audioDirectory = SettingsStore.appDataDirectory().resolve("audio")
        logger.error(failure) {
            "Unable to install bundled audio defaults into '$audioDirectory'; " +
                "audio paths will remain unset until configured"
        }
    }

    private companion object {
        const val DEFAULT_DESKTOP_PRAYER_ENABLED = true
        val logger = KotlinLogging.logger {}
        val WINDOWS_TASKBAR_POSITION_KEY = intPreferencesKey("prayer.desktop.windows.position")
        val START_ON_LOGIN_KEY = booleanPreferencesKey("notifications.startOnLogin.enabled")
        val PRESENTATION_KEY = stringPreferencesKey("notifications.presentation.v1")
        val AUDIO_KEY = stringPreferencesKey("audio.preferences.v1")
    }
}

private val PRAYER_PANEL_EXTENDED_MENU_KEY = booleanPreferencesKey("prayer.desktop.extended.menu")
private val PRAYER_TRAY_EXTENDED_MENU_KEY = booleanPreferencesKey("prayer.desktop.tray.extended.menu")

private val PrayerMenuSurface.extendedMenuKey
    get() =
        when (this) {
            PrayerMenuSurface.PANEL -> PRAYER_PANEL_EXTENDED_MENU_KEY
            PrayerMenuSurface.TRAY -> PRAYER_TRAY_EXTENDED_MENU_KEY
        }
private val GNOME_PRAYER_EXTENSION_KEY = booleanPreferencesKey("prayer.desktop.gnome.extension.enabled")
private val DESKTOP_PRAYER_KEY = booleanPreferencesKey("prayer.desktop.enabled")

private fun Preferences.prayerMenuLayout(surface: PrayerMenuSurface): PrayerMenuLayout =
    when (this[surface.extendedMenuKey]) {
        true -> PrayerMenuLayout.EXTENDED
        false -> PrayerMenuLayout.COMPACT
        null -> surface.defaultLayout
    }

private fun Preferences.gnomePrayerDisplay(): GnomePrayerDisplay =
    when {
        this[DESKTOP_PRAYER_KEY] == false -> GnomePrayerDisplay.TRAY
        this[GNOME_PRAYER_EXTENSION_KEY] == false -> GnomePrayerDisplay.PANEL
        else -> GnomePrayerDisplay.EXTENSION
    }

private inline fun <reified T> Json.decodePreference(
    value: String?,
    fallback: T,
): T = value?.let { runCatching { decodeFromString<T>(it) }.getOrNull() } ?: fallback
