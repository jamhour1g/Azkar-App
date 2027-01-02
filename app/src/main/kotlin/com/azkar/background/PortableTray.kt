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
    createDirectory: () -> Path = { Files.createTempDirectory("azkar-tray-") },
    command: () -> ProcessBuilder = { ProcessBuilder(System.getProperty("jpackage.app-path"), TRAY_FLAG) },
    timeoutMillis: Long = 15_000L,
    stillIdle: () -> Boolean,
): Boolean {
    val directory = createDirectory()
    var child: Process? = null
    var committed = false
    try {
        val ready =
            withTimeoutOrNull(timeoutMillis) {
                withContext(io) {
                    val builder = command()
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

internal suspend fun awaitWake(
    plan: BackgroundPlan,
    wake: CompletableDeferred<TrayWake>,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    now: () -> Long = System::currentTimeMillis,
    listen: suspend (() -> Unit) -> Unit = { DesktopRelaunch.listen(it) },
): TrayWake =
    // A menu click completes the deferred on the AWT thread. Resume off it before removing the icon.
    withContext(dispatcher) {
        val activation = launch { listen { wake.complete(TrayWake.OPEN) } }
        try {
            while (!wake.isCompleted && !wakeDue(plan, now())) {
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
    finishPortableTray(
        directory = directory,
        parentAlive = { parent.isAlive },
        startListener = { DesktopRelaunch.start(hidden = true) },
        awaitReason = { awaitWake(plan, wake) },
        removeTray = { EventQueue.invokeAndWait { SystemTray.getSystemTray().remove(icon) } },
    )
}

internal suspend fun finishPortableTray(
    directory: Path,
    parentAlive: () -> Boolean,
    startListener: () -> Boolean,
    awaitReason: suspend () -> TrayWake,
    removeTray: () -> Unit,
    launch: suspend (Array<String>) -> Unit = { launchDesktop(it) },
) {
    val reason =
        try {
            Files.createFile(directory.resolve("ready"))
            while (parentAlive()) delay(50L)
            if (!Files.deleteIfExists(directory.resolve("commit"))) return
            Files.deleteIfExists(directory.resolve("ready"))
            Files.deleteIfExists(directory)
            if (!startListener()) return
            awaitReason()
        } finally {
            removeTray()
        }
    when (reason) {
        TrayWake.OPEN -> launch(emptyArray())
        TrayWake.SCHEDULE -> launch(arrayOf("--start-hidden"))
        TrayWake.QUIT -> Unit
    }
}
