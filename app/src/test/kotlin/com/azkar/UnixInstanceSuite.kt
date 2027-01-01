package com.azkar

import com.azkar.ui.notifications.DesktopPlatform
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.disable
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@Suppress("unused")
val UnixInstanceSuite by testSuite("Unix relaunch") {
    val supportsUnixSockets = DesktopPlatform.current in setOf(DesktopPlatform.LINUX, DesktopPlatform.MACOS)
    test(
        "a hidden owner receives interactive launches and a new owner replaces its stale socket",
        testConfig = if (supportsUnixSockets) TestConfig else TestConfig.disable(),
    ) {
        val directory = Files.createTempDirectory(Path.of("/tmp"), "azkar-")
        try {
            repeat(2) {
                val owner = startOwner(directory)
                try {
                    assertThat(owner.inputStream.read()).isEqualTo(1)
                    assertThat(startUnixInstance(directory, hidden = true) {}).isFalse()
                    assertThat(owner.waitFor(250, TimeUnit.MILLISECONDS)).isFalse()
                    assertThat(startUnixInstance(directory, hidden = false) {}).isFalse()
                    assertThat(owner.waitFor(10, TimeUnit.SECONDS)).isTrue()
                    assertThat(owner.exitValue()).isZero()
                } finally {
                    owner.destroyForcibly().waitFor()
                }
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}

private fun startOwner(directory: Path): Process {
    val classes = listOf(UnixOwner::class.java, DesktopPlatform::class.java, Unit::class.java)
    val classpath =
        classes.joinToString(
            File.pathSeparator,
        ) {
            File(
                it.protectionDomain.codeSource.location
                    .toURI(),
            ).path
        }
    return ProcessBuilder(
        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
        "-cp",
        classpath,
        UnixOwner::class.java.name,
        directory.toString(),
    ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
}

// File locks are process-scoped, so the owner runs in a separate JVM.
private object UnixOwner {
    @JvmStatic
    fun main(args: Array<String>) {
        val shown = CountDownLatch(1)
        check(startUnixInstance(Path.of(args.single()), hidden = true, shown::countDown))
        System.out.write(1)
        System.out.flush()
        check(shown.await(15, TimeUnit.SECONDS))
    }
}
