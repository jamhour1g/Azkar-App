package com.azkar.updates

import com.azkar.isolatedProfile
import com.azkar.ui.notifications.DesktopPlatform
import com.sun.jna.platform.linux.LibC
import dev.nucleusframework.updater.NucleusUpdater
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

internal fun installDesktopUpdate(
    updater: NucleusUpdater,
    file: Path,
) {
    check(!isolatedProfile) { "Installation is disabled in an isolated profile. Use :app:runMockUpdate." }
    if (DesktopPlatform.current == DesktopPlatform.LINUX) prepareLinuxUpdate()
    updater.installAndRestart(file.toFile())
}

/**
 * Nucleus forks a setsid installer and exits. systemd still kills the entire login
 * service's cgroup on exit, including that installer. Move the JVM before the fork
 * so the installer and the relaunched app inherit a scope with their own lifetime.
 */
private fun prepareLinuxUpdate() {
    // jpackage sets this even on a normal launch. If the next launcher inherits it,
    // it skips azkar.cfg and starts Java without a main class. Nucleus uses the
    // native process environment for its detached installer, then exits this JVM.
    check(LibC.INSTANCE.unsetenv("_JPACKAGE_LAUNCHER") == 0) { "Could not reset the Linux launcher environment" }
    detachFromLoginService(ProcessHandle.current().pid(), "update")
}

/** The installer and the memory saver must outlive the desktop login service. */
internal fun detachFromLoginService(
    pid: Long,
    purpose: String,
    processGroups: Path = Path.of("/proc/$pid/cgroup"),
    busctl: String = "busctl",
) {
    if (!Files.exists(processGroups) || !inUserService(Files.readString(processGroups))) return

    val scope = "azkar-$purpose-$pid.scope"
    val request =
        ProcessBuilder(
            busctl,
            "--user",
            "--quiet",
            "--timeout=5s",
            "call",
            "org.freedesktop.systemd1",
            "/org/freedesktop/systemd1",
            "org.freedesktop.systemd1.Manager",
            "StartTransientUnit",
            "ssa(sv)a(sa(sv))",
            scope,
            "fail",
            "1",
            "PIDs",
            "au",
            "1",
            pid.toString(),
            "0",
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    check(request.waitFor() == 0) { "Could not start the systemd $purpose scope" }

    // StartTransientUnit returns a job before systemd actually moves the process.
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
    while (Files.readAllLines(processGroups).none { it.endsWith("/$scope") }) {
        check(System.nanoTime() < deadline) { "Timed out joining the systemd $purpose scope" }
        Thread.sleep(20)
    }
}

internal fun inUserService(groups: String): Boolean =
    groups.lineSequence().any { it.contains("/user@") && it.endsWith(".service") }
