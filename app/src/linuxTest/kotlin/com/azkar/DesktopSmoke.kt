package com.azkar

import com.azkar.data.config.LibraryBootstrapper
import com.azkar.ui.shell.trayAvailable
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import java.awt.EventQueue
import java.awt.Frame
import java.awt.event.WindowEvent
import javax.swing.Timer
import kotlin.system.exitProcess

/** Run only in the dedicated desktopSmoke JVM, on a virtual display without a tray. */
internal object DesktopSmoke {
    @JvmStatic
    fun main(args: Array<String>) {
        runSmoke()
    }

    private fun runSmoke(io: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.IO) =
        kotlinx.coroutines.runBlocking<Unit> {
            check(isolatedProfile && !trayAvailable())
            var overlayShown = false
            val deadline = System.nanoTime() + 60_000_000_000L
            val timer =
                Timer(100) { event ->
                    if (System.nanoTime() > deadline) {
                        KotlinLogging.logger {}.error { "Desktop did not show both windows" }
                        exitProcess(1)
                    }
                    val frames = Frame.getFrames().filter { it.isShowing && it.width > 0 && it.height > 0 }
                    if (!overlayShown && frames.any { it.isAlwaysOnTop && !it.focusableWindowState }) {
                        overlayShown = true
                        DesktopRelaunch.requestWindow()
                    } else if (overlayShown) {
                        val main = frames.firstOrNull { it.title.isNotBlank() && !it.isAlwaysOnTop } ?: return@Timer
                        (event.source as Timer).stop()
                        launch(io) {
                            GlobalContext.get().get<LibraryBootstrapper>().bootstrap()
                            EventQueue.invokeLater {
                                main.dispatchEvent(WindowEvent(main, WindowEvent.WINDOW_CLOSING))
                            }
                        }
                    }
                }
            EventQueue.invokeLater { timer.start() }
            com.azkar.main(arrayOf("--overlay-poc", "--update-notification-preview"))
        }
}
