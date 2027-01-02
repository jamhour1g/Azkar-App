package azkar.buildlogic

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IsolatedProfileTest {
    @Test
    fun launcherKeepsPathsWithSpacesIntact() {
        val home = Files.createTempDirectory("Azkar profile ").toFile()
        try {
            val java = Path.of(System.getProperty("java.home"), "bin", "java")
            val builder = ProcessBuilder(java.toString(), "-XshowSettings:properties", "-version")
            builder.environment().putAll(launcherEnvironment(home))
            val process = builder.redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            assertEquals(0, process.waitFor(), output)
            val properties = output.lines().map(String::trim)
            assertTrue("user.home = $home" in properties, output)
            assertTrue("azkar.settings.home = ${home.resolve(".azkar")}" in properties, output)
            assertTrue("azkar.isolated = true" in properties, output)
        } finally {
            home.deleteRecursively()
        }
    }
}
