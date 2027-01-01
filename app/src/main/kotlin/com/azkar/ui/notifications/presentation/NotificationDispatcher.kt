package com.azkar.ui.notifications.presentation

import com.azkar.ui.notifications.AudioPreferences
import com.azkar.ui.notifications.DesktopAudioPlayer
import com.azkar.ui.notifications.NotificationAction
import com.azkar.ui.notifications.NotificationContent
import com.azkar.ui.notifications.NotificationNotice
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** A scheduler publishes each notice once, to either the live overlay or a background poll result. */
interface NotificationPublisher {
    /**
     * The action the most recently published notice carried.
     *
     * Read by the tray icon's primary click, which has no notion of what was last announced and so
     * needs somewhere to look it up.
     */
    val latestAction: NotificationAction

    /** Passes [notice] to the current delivery channel. */
    fun publish(notice: NotificationNotice)

    /** Releases audio and overlay resources. Called once, from the app's Quit path. */
    suspend fun dispose()
}

/** Routes notices to the live desktop overlay and remembers the latest action for the tray. */
class NotificationDispatcher(
    private val overlay: NotificationPresenter,
    private val audioPreferences: StateFlow<AudioPreferences>? = null,
    private val audioPlayer: DesktopAudioPlayer? = null,
    private val audioScope: CoroutineScope? = null,
) : NotificationPublisher {
    @Volatile
    private var action: NotificationAction = NotificationAction.OpenApp

    override val latestAction: NotificationAction
        get() = action

    override fun publish(notice: NotificationNotice) {
        action = notice.action
        notice.content?.noticeAudio(audioPreferences?.value)?.let { audio ->
            audioScope?.launch(CoroutineName("NotificationAudio")) { playAudio(audio) }
        }
        val overlayId = overlay.present(notice)
        logger.info { "Notification overlay action=${notice.action} accepted=${overlayId != null} id=$overlayId" }
    }

    private suspend fun playAudio(request: NoticeAudio) {
        if (request.path.isBlank() || audioPlayer == null) return
        try {
            if (request.prayer) {
                audioPlayer.playPrayer(request.path, request.volume)
            } else {
                audioPlayer.playNotification(request.path, request.volume)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IllegalArgumentException) {
            logAudioFailure(request, failure)
        } catch (failure: IllegalStateException) {
            logAudioFailure(request, failure)
        }
    }

    private fun logAudioFailure(
        request: NoticeAudio,
        failure: Exception,
    ) {
        logger.warn(failure) {
            "Unable to start ${if (request.prayer) "prayer" else "reminder"} audio (path='${request.path}')"
        }
    }

    override suspend fun dispose() {
        overlay.dispose()
        audioPlayer?.release()
        action = NotificationAction.OpenApp
    }

    private companion object {
        val logger = KotlinLogging.logger {}
    }
}

internal data class NoticeAudio(
    val path: String,
    val volume: Float,
    val prayer: Boolean,
)

internal fun NotificationContent.noticeAudio(settings: AudioPreferences?): NoticeAudio? {
    settings ?: return null
    return when (this) {
        is NotificationContent.Prayer -> {
            NoticeAudio(settings.prayerFile, settings.prayerVolume, true)
                .takeIf { settings.prayerEnabled && (prayerKey?.let(settings::isPrayerSoundEnabled) ?: true) }
        }

        is NotificationContent.Remembrance -> {
            NoticeAudio(settings.notificationFile, settings.notificationVolume, false)
                .takeIf { settings.notificationsEnabled }
        }
    }
}
