package com.azkar.background

import com.azkar.DesktopRelaunch
import com.azkar.launchDesktop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.awt.EventQueue
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO

internal const val TRAY_FLAG = "--background-tray"

internal enum class TrayWake { OPEN, SCHEDULE, QUIT }

/** Windows GUI launchers need not expose standard streams. Exchange readiness through a private directory. */
internal suspend fun transferToTray(
    plan: BackgroundPlan,
    io: CoroutineDispatcher,
    stillIdle: () -> Boolean,
): Boolean {
    val directory = Files.createTempDirectory("azkar-tray-")
    var child: Process? = null
    var committed = false
    try {
        val ready =
            withTimeoutOrNull(15_000L) {
                withContext(io) {
                    val builder = ProcessBuilder(System.getProperty("jpackage.app-path"), TRAY_FLAG)
                    builder.environment().apply {
                        put("AZKAR_TRAY_DIR", directory.toString())
                        put("AZKAR_TRAY_PLAN", Json.encodeToString(plan))
                        put("AZKAR_RESUME_SINCE", plan.since.toString())
                        put("AZKAR_TRAY_PARENT", ProcessHandle.current().pid().toString())
                    }
                    val process = builder.start()
                    child = process
                    while (process.isAlive && !Files.exists(directory.resolve("ready"))) delay(50L)
                    process.isAlive
                }
            }
        if (ready == true && stillIdle()) {
            Files.createFile(directory.resolve("commit"))
            committed = true
        }
    } finally {
        if (!committed) {
            child?.destroyForcibly()
            Files.deleteIfExists(directory.resolve("ready"))
            Files.deleteIfExists(directory)
        }
    }
    return committed
}

private fun createTray(
    plan: BackgroundPlan,
    action: (TrayWake) -> Unit,
): TrayIcon {
    val icon = ImageIO.read(checkNotNull(TrayWake::class.java.getResource("/background-tray.png")))
    val menu = PopupMenu()
    menu.add(MenuItem(plan.prayer).apply { isEnabled = false })
    menu.add(MenuItem(plan.open).apply { addActionListener { action(TrayWake.OPEN) } })
    menu.add(MenuItem(plan.quit).apply { addActionListener { action(TrayWake.QUIT) } })
    return TrayIcon(icon, "Azkar · ${plan.prayer}", menu).apply {
        isImageAutoSize = true
        addActionListener { action(TrayWake.OPEN) }
        SystemTray.getSystemTray().add(this)
    }
}

internal fun wakeDue(
    plan: BackgroundPlan,
    now: Long,
): Boolean = now >= plan.wake || now < plan.since

private suspend fun awaitWake(
    plan: BackgroundPlan,
    wake: CompletableDeferred<TrayWake>,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): TrayWake =
    // A menu click completes the deferred on the AWT thread. Resume off it before removing the icon.
    withContext(dispatcher) {
        val activation = launch { DesktopRelaunch.listen { wake.complete(TrayWake.OPEN) } }
        try {
            while (!wake.isCompleted && !wakeDue(plan, System.currentTimeMillis())) {
                withTimeoutOrNull(2_000L) { wake.await() }
            }
            wake.complete(TrayWake.SCHEDULE)
            wake.await()
        } finally {
            activation.cancel()
        }
    }

/** Reuse the tray JVM and its single-instance handler when starting the full desktop. */
internal suspend fun runPortableTray() {
    val directory = Path.of(requireNotNull(System.getenv("AZKAR_TRAY_DIR")))
    val parent = ProcessHandle.of(requireNotNull(System.getenv("AZKAR_TRAY_PARENT")).toLong()).orElseThrow()
    val plan = Json.decodeFromString<BackgroundPlan>(requireNotNull(System.getenv("AZKAR_TRAY_PLAN")))
    val wake = CompletableDeferred<TrayWake>()
    lateinit var icon: TrayIcon
    EventQueue.invokeAndWait { icon = createTray(plan) { wake.complete(it) } }
    val reason =
        try {
            Files.createFile(directory.resolve("ready"))
            while (parent.isAlive) delay(50L)
            if (!Files.deleteIfExists(directory.resolve("commit"))) return
            Files.deleteIfExists(directory.resolve("ready"))
            Files.deleteIfExists(directory)
            if (!DesktopRelaunch.start(hidden = true)) return
            awaitWake(plan, wake)
        } finally {
            EventQueue.invokeAndWait { SystemTray.getSystemTray().remove(icon) }
        }
    when (reason) {
        TrayWake.OPEN -> launchDesktop(emptyArray())
        TrayWake.SCHEDULE -> launchDesktop(arrayOf("--start-hidden"))
        TrayWake.QUIT -> Unit
    }
}
