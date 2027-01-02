package com.azkar.ui.notifications.presentation

import com.azkar.domain.notifications.PrayerKey
import com.azkar.ui.notifications.AudioPreferences
import com.azkar.ui.notifications.AudioSession
import com.azkar.ui.notifications.DesktopAudioPlayer
import com.azkar.ui.notifications.NotificationAction
import com.azkar.ui.notifications.NotificationContent
import com.azkar.ui.notifications.NotificationNotice
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import java.io.File

/**
 * The dispatcher's contract with the scheduler: every notice reaches the overlay, and the last one's
 * action is remembered for the tray.
 *
 * The overlay's own rules — the stack cap, de-duplication, expiry — are `OverlayPresenterSuite`'s.
 * What is pinned here is only what the dispatcher adds on top of forwarding, which is the one thing
 * that is not the presenter's: where the last notice wanted to go.
 */
val NotificationDispatcherSuite by testSuite("The notification dispatcher") {
    test("the overlay gets every notice") {
        val harness = Harness()

        harness.dispatcher.publish(harness.notice)

        assertThat(harness.overlay.accepted).containsExactly(harness.notice)
    }

    test("the tray's primary click can find where the last notice wanted to go") {
        val harness = Harness()

        harness.dispatcher.publish(harness.notice)

        assertThat(harness.dispatcher.latestAction)
            .isEqualTo(NotificationAction.Remembrance(42L))
    }

    test("a notice the overlay refused is still where the tray would go next") {
        // The tray is not a second channel, so a refusal does not hide the notice from it: the
        // passage was still announced — an identical card is already on screen for it — and opening
        // it is what the icon is there to do.
        val harness = Harness(overlayAccepts = false)

        harness.dispatcher.publish(harness.notice)

        assertThat(harness.overlay.accepted).isEmpty()
        assertThat(harness.dispatcher.latestAction)
            .isEqualTo(NotificationAction.Remembrance(42L))
    }

    test("each notice uses its own audio channel and the latest sound preferences") {
        runTest {
            val overlay = RecordingOverlayPresenter(accepts = true)
            val audio =
                MutableStateFlow(
                    AudioPreferences(
                        notificationFile = "reminder.mp3",
                        notificationVolume = 0.2f,
                        prayerFile = "prayer.mp3",
                        prayerVolume = 0.8f,
                        prayerSoundsEnabled = mapOf(PrayerKey.FAJR.id to false),
                    ),
                )
            val sessions = mutableListOf<RecordingAudioSession>()
            val player =
                DesktopAudioPlayer(StandardTestDispatcher(testScheduler)) {
                    RecordingAudioSession().also(sessions::add)
                }
            val dispatcher = NotificationDispatcher(overlay, audio, player, this)
            val prayer =
                NotificationNotice(
                    "Fajr",
                    "05:00",
                    NotificationAction.PrayerTimes,
                    NotificationContent.Prayer("Fajr", "05:00", "Hebron", PrayerKey.FAJR),
                )
            val reminder =
                NotificationNotice(
                    "Reminder",
                    "Passage",
                    NotificationAction.Remembrance(42L),
                    NotificationContent.Remembrance("Passage", 1, 1),
                )

            dispatcher.publish(prayer)
            dispatcher.publish(reminder)
            testScheduler.advanceUntilIdle()

            val reminderSession = sessions.single()
            assertThat(reminderSession.uri).isEqualTo(File("reminder.mp3").toURI().toString())
            assertThat(reminderSession.volume).isEqualTo(0.2f)

            audio.value = audio.value.copy(prayerSoundsEnabled = emptyMap(), notificationFile = "")
            dispatcher.publish(prayer)
            dispatcher.publish(reminder)
            testScheduler.advanceUntilIdle()

            assertThat(sessions).hasSize(2)
            val prayerSession = sessions.last()
            assertThat(prayerSession.uri).isEqualTo(File("prayer.mp3").toURI().toString())
            assertThat(prayerSession.volume).isEqualTo(0.8f)
            assertThat(reminderSession.released).isFalse()
            assertThat(overlay.accepted).containsExactly(prayer, reminder, prayer, reminder)

            dispatcher.dispose()
            assertThat(prayerSession.released).isTrue()
            assertThat(reminderSession.released).isTrue()
        }
    }

    test("an audio startup failure leaves the overlay available and releases the failed session") {
        runTest {
            val overlay = RecordingOverlayPresenter(accepts = true)
            val session = RecordingAudioSession(IllegalStateException("playback unavailable"))
            val player = DesktopAudioPlayer(StandardTestDispatcher(testScheduler)) { session }
            val dispatcher =
                NotificationDispatcher(
                    overlay,
                    MutableStateFlow(AudioPreferences(notificationFile = "reminder.mp3")),
                    player,
                    this,
                )
            val reminder =
                NotificationNotice(
                    "Reminder",
                    "Passage",
                    NotificationAction.Remembrance(42L),
                    NotificationContent.Remembrance("Passage", 1, 1),
                )

            dispatcher.publish(reminder)
            testScheduler.advanceUntilIdle()

            assertThat(overlay.accepted).containsExactly(reminder)
            assertThat(dispatcher.latestAction).isEqualTo(reminder.action)
            assertThat(session.released).isTrue()
            dispatcher.dispose()
        }
    }

    test("quitting releases the overlay and forgets the last notice") {
        runTest {
            val harness = Harness()
            harness.dispatcher.publish(harness.notice)

            harness.dispatcher.dispose()

            assertThat(harness.overlay.disposed).isTrue()
            assertThat(harness.dispatcher.latestAction).isEqualTo(NotificationAction.OpenApp)
        }
    }
}

private class Harness(
    overlayAccepts: Boolean = true,
) {
    val notice =
        NotificationNotice(
            title = "Fajr",
            message = "Say it once, slowly.",
            action = NotificationAction.Remembrance(42L),
        )
    val overlay = RecordingOverlayPresenter(accepts = overlayAccepts)
    val dispatcher = NotificationDispatcher(overlay = overlay)
}

/** A presenter that answers with a verdict instead of drawing anything. */
private class RecordingOverlayPresenter(
    private val accepts: Boolean,
) : NotificationPresenter {
    val accepted = mutableListOf<NotificationNotice>()
    var disposed = false

    private val flow = MutableStateFlow<List<PresentedNotice>>(emptyList())
    override val notices: StateFlow<List<PresentedNotice>> = flow

    override fun present(notice: NotificationNotice): Long? {
        if (!accepts) return null
        accepted += notice
        return accepted.size.toLong()
    }

    override fun dismiss(id: Long) = Unit

    override fun setPaused(
        id: Long,
        paused: Boolean,
    ) = Unit

    override fun clear() = Unit

    override fun dispose() {
        disposed = true
    }
}

private class RecordingAudioSession(
    private val startupFailure: IllegalStateException? = null,
) : AudioSession {
    var released = false
        private set
    lateinit var uri: String
        private set
    var volume = 0f
        private set

    override fun start(
        uri: String,
        volume: Float,
        finished: (Throwable?) -> Unit,
    ) {
        startupFailure?.let { throw it }
        this.uri = uri
        this.volume = volume
    }

    override fun release() {
        released = true
    }
}
