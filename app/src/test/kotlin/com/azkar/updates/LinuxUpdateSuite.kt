package com.azkar.updates

import com.azkar.ui.notifications.DesktopPlatform
import com.sun.jna.Native
import com.sun.jna.platform.linux.LibC
import de.infix.testBalloon.framework.core.testSuite
import dev.nucleusframework.core.runtime.ExecutableRuntime
import dev.nucleusframework.updater.NucleusUpdater
import dev.nucleusframework.updater.provider.GenericProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

@Suppress("unused")
val LinuxUpdateSuite by testSuite("Linux update") {
    test("only systemd user services need an independent installer scope") {
        val parent = "/user.slice/user-1000.slice/user@1000.service/app.slice"
        assertThat(inUserService("0::$parent/com.azkar.app.service\n")).isTrue()
        assertThat(inUserService("1:name=systemd:$parent/com.azkar.app.service")).isTrue()
        assertThat(inUserService("0::$parent/azkar-update-123.scope")).isFalse()
        assertThat(inUserService("0::$parent/app-gnome-azkar-1.scope")).isFalse()
        assertThat(inUserService("0::/system.slice/other.service")).isFalse()
        assertThat(inUserService("0::/")).isFalse()
    }

    if (DesktopPlatform.current == DesktopPlatform.LINUX) {
        test("Nucleus installs after exit and relaunches with a fresh jpackage environment") {
            val directory = Files.createTempDirectory("azkar-update-test-")
            try {
                val pkg = Files.createFile(directory.resolve("test package.deb"))
                // Exercise the actual Nucleus script, replacing only privilege escalation and the final launcher.
                directory.command("pkexec", $$"""printf '%s\n' "$@" > "$HOME/installed"""")
                directory.command(
                    "nohup",
                    $$"""
                    env | grep '^_JPACKAGE_LAUNCHER=' > "$HOME/launcher-environment"
                    echo "$1" > "$HOME/relaunched"
                    """.trimIndent(),
                )
                val service = startUpdateService(directory, pkg)
                try {
                    assertThat(service.waitFor(30, TimeUnit.SECONDS)).isTrue()
                    assertThat(service.exitValue()).isZero()
                    val marker = directory.resolve("relaunched")
                    withContext(Dispatchers.IO) {
                        withTimeout(10_000) {
                            while (!Files.exists(marker) || Files.size(marker) == 0L) delay(50)
                        }
                    }
                    assertThat(
                        Files.readAllLines(directory.resolve("installed")),
                    ).containsExactly("dpkg", "-i", pkg.toString())
                    assertThat(Files.readString(marker).trim()).isEqualTo(Path.of(javaCommand).toRealPath().toString())
                    assertThat(Files.readString(directory.resolve("launcher-environment"))).isEmpty()
                    assertThat(pkg).doesNotExist()
                } finally {
                    service.destroyForcibly().waitFor()
                }
            } finally {
                directory.toFile().deleteRecursively()
            }
        }
    }
}

private fun hasUserManager(): Boolean =
    System.getenv("XDG_RUNTIME_DIR")?.let { Files.exists(Path.of(it, "systemd/private")) } == true

private fun Path.command(
    name: String,
    body: String,
) {
    val command = Files.writeString(resolve(name), "#!/bin/sh\n$body\n")
    check(command.toFile().setExecutable(true))
}

private val javaCommand = Path.of(System.getProperty("java.home"), "bin", "java").toString()

private fun startUpdateService(
    directory: Path,
    pkg: Path,
): Process {
    val classes =
        listOf(
            UpdateService::class.java,
            DesktopPlatform::class.java,
            LibC::class.java,
            Native::class.java,
            NucleusUpdater::class.java,
            ExecutableRuntime::class.java,
            Job::class.java,
            Unit::class.java,
        )
    val classpath =
        classes.joinToString(File.pathSeparator) { type ->
            File(
                type.protectionDomain.codeSource.location
                    .toURI(),
            ).path
        }
    // Reproduce the login service on desktops. CI without a user manager still
    // exercises the detached installer and the environment of the next launch.
    val service =
        if (hasUserManager()) {
            listOf("systemd-run", "--user", "--wait", "--pipe", "--service-type=exec")
        } else {
            emptyList()
        }
    val command =
        listOf(
            "env",
            "_JPACKAGE_LAUNCHER=0",
            "PATH=$directory:/usr/bin:/bin",
            "HOME=$directory",
            "XDG_DATA_HOME=$directory",
            javaCommand,
            "--enable-native-access=ALL-UNNAMED",
            "-Djava.io.tmpdir=$directory",
            "-Duser.home=$directory",
            "-cp",
            classpath,
            UpdateService::class.java.name,
            pkg.toString(),
        )
    return ProcessBuilder(service + command).inheritIO().start()
}

// installAndRestart exits the JVM, just as it does in the packaged application.
private object UpdateService {
    @JvmStatic
    fun main(args: Array<String>) {
        val updater =
            NucleusUpdater {
                currentVersion = "1.0.0"
                executableType = "deb"
                provider = GenericProvider("https://example.invalid")
            }
        installDesktopUpdate(updater, Path.of(args.single()))
        error("Installer did not take over")
    }
}
