package com.azkar.ui.notifications

import dev.nucleusframework.mediaplayer.InternalMediaPlayerApi
import dev.nucleusframework.mediaplayer.audio.AudioPlayer
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** A new sound replaces only the previous sound on the same channel. */
class DesktopAudioPlayer internal constructor(
    private val ioDispatcher: CoroutineDispatcher,
    private val createPlayer: () -> AudioSession,
) {
    constructor(
        ioDispatcher: CoroutineDispatcher = AudioIoDispatcher.default,
    ) : this(ioDispatcher, ::NucleusAudioSession)

    private val mutex = Mutex()
    private val notification = AtomicReference<AudioSession>()
    private val prayer = AtomicReference<AudioSession>()

    internal val isPlaying: Boolean get() = notification.get() != null || prayer.get() != null

    suspend fun playNotification(
        path: String,
        volume: Float,
        onError: ((Throwable) -> Unit)? = null,
    ) = play(notification, path, volume, onError)

    suspend fun playPrayer(
        path: String,
        volume: Float,
        onError: ((Throwable) -> Unit)? = null,
    ) = play(prayer, path, volume, onError)

    suspend fun stopPrayer() {
        mutex.withLock { prayer.getAndSet(null)?.release() }
    }

    suspend fun release() {
        mutex.withLock {
            notification.getAndSet(null)?.release()
            prayer.getAndSet(null)?.release()
        }
    }

    private suspend fun play(
        channel: AtomicReference<AudioSession>,
        path: String,
        volume: Float,
        onError: ((Throwable) -> Unit)?,
    ) = mutex.withLock {
        withContext(ioDispatcher + NonCancellable) {
            channel.getAndSet(null)?.release()
            val player = createPlayer()
            channel.set(player)
            var started = false
            try {
                player.start(File(path).toURI().toString(), volume.coerceIn(0f, 1f)) { failure ->
                    // A queued callback may arrive after replacement, stop or shutdown.
                    if (channel.compareAndSet(player, null)) {
                        player.release()
                        if (failure != null) {
                            logger.warn(failure) { "Audio playback failed for '$path'" }
                            onError?.invoke(failure)
                        }
                    }
                }
                started = true
            } finally {
                if (!started && channel.compareAndSet(player, null)) player.release()
            }
        }
    }

    private companion object {
        val logger = KotlinLogging.logger {}
    }
}

internal interface AudioSession {
    fun start(
        uri: String,
        volume: Float,
        finished: (Throwable?) -> Unit,
    )

    fun release()
}

private class NucleusAudioSession : AudioSession {
    private val player = AudioPlayer()

    // AudioPlayer exposes natural completion only through the underlying playback state.
    @OptIn(InternalMediaPlayerApi::class)
    override fun start(
        uri: String,
        volume: Float,
        finished: (Throwable?) -> Unit,
    ) {
        player.playback.onPlaybackEnded = { finished(null) }
        player.setOnErrorListener { message -> finished(IllegalStateException(message ?: "Audio playback failed")) }
        player.setVolume(volume)
        player.play(uri)
    }

    override fun release() = player.release()
}
