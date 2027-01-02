package com.azkar.background

import com.azkar.isolatedProfile
import com.azkar.ui.notifications.DesktopPlatform
import com.azkar.updates.detachFromLoginService
import com.azkar.util.runCatchingCancellable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.awt.SystemTray
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

internal object BackgroundHelper {
    private const val TIMEOUT_MS = 5_000L

    private val portable get() = DesktopPlatform.current in setOf(DesktopPlatform.MACOS, DesktopPlatform.WINDOWS)

    private fun command(): ProcessBuilder? {
        if (isolatedProfile || DesktopPlatform.current != DesktopPlatform.LINUX) return null
        val launcher = System.getenv("APPIMAGE") ?: System.getProperty("jpackage.app-path")
        val script = System.getProperty("compose.application.resources.dir")?.let { Path.of(it, "azkar_background.py") }
        return if (launcher != null && script != null && Files.isRegularFile(script)) {
            ProcessBuilder("/usr/bin/python3", "-I", script.toString(), launcher, System.getProperty("user.home"))
                .redirectError(ProcessBuilder.Redirect.INHERIT)
        } else {
            null
        }
    }

    suspend fun available(
        io: CoroutineDispatcher = Dispatchers.IO,
        command: () -> ProcessBuilder? = ::command,
        portable: Boolean = this.portable,
        portableAvailable: () -> Boolean = {
            !isolatedProfile && System.getProperty("jpackage.app-path") != null && SystemTray.isSupported()
        },
        timeoutMillis: Long = TIMEOUT_MS,
    ): Boolean =
        withContext(io) {
            runCatchingCancellable {
                if (portable) return@runCatchingCancellable portableAvailable()
                val builder = command() ?: return@runCatchingCancellable false
                builder.command().add("--check")
                val probe = builder.start()
                try {
                    probe.waitFor(timeoutMillis, TimeUnit.MILLISECONDS) && probe.exitValue() == 0
                } finally {
                    if (probe.isAlive) probe.destroyForcibly()
                }
            }.getOrDefault(false)
        }

    /** The helper holds the startup lock before READY. It takes ownership only after COMMIT. */
    suspend fun transfer(
        plan: BackgroundPlan,
        io: CoroutineDispatcher = Dispatchers.IO,
        command: () -> ProcessBuilder? = ::command,
        detach: (Long) -> Unit = { detachFromLoginService(it, "background") },
        portable: Boolean = this.portable,
        timeoutMillis: Long = TIMEOUT_MS,
        stillIdle: () -> Boolean,
    ): Boolean {
        if (portable) return !isolatedProfile && transferToTray(plan, io, stillIdle = stillIdle)
        var process: Process? = null
        var committed = false
        try {
            val ready =
                withTimeoutOrNull(timeoutMillis) {
                    withContext(io) {
                        val child = command()?.start() ?: return@withContext false
                        process = child
                        detach(child.pid())
                        child.outputStream.write((Json.encodeToString(plan) + "\n").toByteArray())
                        child.outputStream.flush()
                        val input = child.inputStream.bufferedReader()
                        while (child.isAlive && !input.ready()) delay(25L)
                        child.isAlive && input.readLine() == "READY"
                    }
                }
            if (ready == true && stillIdle()) {
                checkNotNull(process).outputStream.use { it.write("COMMIT\n".toByteArray()) }
                committed = true
            }
        } finally {
            if (!committed) process?.destroyForcibly()
        }
        return committed
    }
}
