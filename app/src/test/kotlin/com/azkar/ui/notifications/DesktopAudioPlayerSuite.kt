package com.azkar.ui.notifications

import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import java.io.File

val DesktopAudioPlayerSuite by testSuite("Desktop audio playback") {
    test("a replacement ignores stale callbacks and leaves prayer playback alone") {
        runTest {
            val sessions = mutableListOf<FakeAudioSession>()
            val player =
                DesktopAudioPlayer(StandardTestDispatcher(testScheduler)) { FakeAudioSession().also(sessions::add) }
            val errors = mutableListOf<Throwable>()
            player.playNotification("first.mp3", 1f, errors::add)
            player.playPrayer("prayer.mp3", -1f)
            player.playNotification("new sound.mp3", 2f)
            val (first, prayer, replacement) = sessions
            first.finish(IllegalStateException("late"))
            assertThat(errors).isEmpty()
            assertThat(first.releases).isOne()
            assertThat(prayer.volume).isZero()
            assertThat(prayer.releases).isZero()
            assertThat(replacement.volume).isEqualTo(1f)
            assertThat(replacement.uri).isEqualTo(File("new sound.mp3").toURI().toString())
            player.stopPrayer()
            assertThat(prayer.releases).isOne()
            assertThat(replacement.releases).isZero()
            replacement.finish(null)
            assertThat(replacement.releases).isOne()
            player.release()
            assertThat(sessions.map { it.releases }).containsExactly(1, 1, 1)
        }
    }

    test("failed previews report once and the player can be reused after release") {
        runTest {
            val sessions = mutableListOf<FakeAudioSession>()
            val player =
                DesktopAudioPlayer(StandardTestDispatcher(testScheduler)) { FakeAudioSession().also(sessions::add) }
            val errors = mutableListOf<Throwable>()
            player.playPrayer("missing.mp3", 0.4f, errors::add)
            val failed = sessions.single()
            val failure = IllegalStateException("missing")
            failed.finish(failure)
            failed.finish(failure)
            assertThat(errors).containsExactly(failure)
            assertThat(failed.releases).isOne()
            player.release()
            player.playNotification("next.mp3", 0.5f)
            player.playPrayer("prayer.mp3", 0.6f)
            player.release()
            player.release()
            assertThat(sessions.map { it.releases }).containsExactly(1, 1, 1)
        }
    }
}

private class FakeAudioSession : AudioSession {
    var releases = 0
    var volume = 0f
    lateinit var uri: String
    lateinit var finish: (Throwable?) -> Unit

    override fun start(
        uri: String,
        volume: Float,
        finished: (Throwable?) -> Unit,
    ) {
        this.uri = uri
        this.volume = volume
        finish = finished
    }

    override fun release() {
        releases++
    }
}
