package com.azkar.background

import com.azkar.appModule
import com.azkar.data.config.DatabaseManager
import com.azkar.data.config.dataModule
import com.azkar.i18n.LocaleStore
import com.azkar.ui.notifications.NotificationAction
import com.azkar.ui.notifications.NotificationContent
import com.azkar.ui.notifications.NotificationNotice
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.NotificationRuntime
import com.azkar.ui.notifications.presentation.NotificationPublisher
import com.azkar.ui.notifications.presentation.noticeAudio
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.time.Instant

@Serializable
internal data class BackgroundNotice(
    val title: String,
    val message: String,
    val passage: Long?,
    val duration: Long,
    val audio: String?,
    val volume: Float,
)

private class BackgroundPublisher(
    private val preferences: NotificationPreferencesRepository,
) : NotificationPublisher {
    val notices = mutableListOf<BackgroundNotice>()
    override val latestAction: NotificationAction get() = NotificationAction.OpenApp

    override fun publish(notice: NotificationNotice) {
        val sound = notice.content?.noticeAudio(preferences.audio.value)
        notices +=
            BackgroundNotice(
                title = notice.title,
                message = (notice.content as? NotificationContent.Remembrance)?.text ?: notice.message,
                passage = (notice.action as? NotificationAction.Remembrance)?.id,
                duration = preferences.presentation.value.durationFor(notice),
                audio = sound?.path,
                volume = sound?.volume ?: 0f,
            )
    }

    override suspend fun dispose() = Unit
}

/** Only the helper that owns the single-instance lock runs a poll. No Compose or AWT application. */
internal suspend fun runBackgroundPoll(since: Instant) {
    val koin = startKoin { modules(dataModule, appModule) }.koin
    try {
        koin.get<LocaleStore>().readAndActivate()
        val preferences = koin.get<NotificationPreferencesRepository>()
        check(preferences.background.enabled.first())
        preferences.refresh()
        val publisher = BackgroundPublisher(preferences)
        val scheduler = NotificationRuntime(preferences, koin.get(), koin.get(), publisher)
        scheduler.tick(since)
        val plan = backgroundPlan(checkNotNull(scheduler.lastPoll.value), preferences, publisher.notices)
        // The helper reads this framed response from its private pipe, separately from logs.
        System.out.write(("AZKAR_PLAN " + Json.encodeToString(plan) + "\n").toByteArray())
        System.out.flush()
    } finally {
        DatabaseManager.default.close()
        stopKoin()
    }
}
