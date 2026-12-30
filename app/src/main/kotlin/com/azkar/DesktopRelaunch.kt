package com.azkar

import com.azkar.ui.notifications.DesktopPlatform
import kotlinx.coroutines.channels.Channel
import java.awt.Desktop
import java.awt.desktop.AppReopenedListener
import java.nio.file.Path

internal object DesktopRelaunch {
    // A launch can arrive before Compose has created the window.
    private val requests = Channel<Unit>(Channel.CONFLATED)

    suspend fun listen(showWindow: () -> Unit) {
        while (true) {
            requests.receive()
            showWindow()
        }
    }

    fun requestWindow() {
        requests.trySend(Unit)
    }

    fun start(hidden: Boolean): Boolean =
        when (DesktopPlatform.current) {
            DesktopPlatform.WINDOWS -> {
                WindowsRelaunch.start(hidden)
            }

            DesktopPlatform.LINUX, DesktopPlatform.MACOS -> {
                val directory = Path.of(System.getProperty("user.home"), ".azkar", "run")
                val primary = startUnixInstance(directory, hidden, ::requestWindow)
                if (primary && DesktopPlatform.current == DesktopPlatform.MACOS) listenForDockReopen()
                primary
            }

            DesktopPlatform.UNKNOWN -> {
                true
            }
        }

    private fun listenForDockReopen() {
        if (!Desktop.isDesktopSupported()) return
        val desktop = Desktop.getDesktop()
        if (desktop.isSupported(Desktop.Action.APP_EVENT_REOPENED)) {
            desktop.addAppEventListener(AppReopenedListener { requestWindow() })
        }
    }
}
