package com.azkar.ui.shell

import de.infix.testBalloon.framework.core.testSuite
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("unused")
val GnomeExtensionProvisioningSuite by testSuite("GNOME prayer extension provisioning") {
    test("a system install is enabled once without copying the AppImage bundle") {
        withExtensionFixture {
            val systemExtension = system.resolve(extensionPath)
            Files.createDirectories(systemExtension)
            Files.writeString(systemExtension.resolve("metadata.json"), "{}")
            writeBundle()

            provision()
            assertEquals(listOf(disabledCommand, enableCommand), commands)
            assertTrue(Files.isRegularFile(enabledMarker))
            assertFalse(Files.exists(destination))

            provision()
            assertEquals(listOf(disabledCommand, enableCommand, disabledCommand), commands)
        }
    }

    test("explicitly disabled extensions and unavailable settings are left alone") {
        withExtensionFixture {
            Files.createDirectories(destination)
            Files.writeString(destination.resolve("metadata.json"), "{}")
            disabled = "['other@example.org', '$TEST_EXTENSION_UUID']"
            provision()
            assertEquals(listOf(disabledCommand), commands)
            assertFalse(Files.exists(enabledMarker))

            disabled = null
            provision()
            assertEquals(listOf(disabledCommand, disabledCommand), commands)
            assertFalse(Files.exists(enabledMarker))
        }
    }

    test("failed enable attempts are retried and only a success writes the marker") {
        withExtensionFixture {
            Files.createDirectories(destination)
            Files.writeString(destination.resolve("metadata.json"), "{}")
            enableResult = null
            provision()
            assertFalse(Files.exists(enabledMarker))

            enableResult = ""
            provision()
            assertEquals(listOf(disabledCommand, enableCommand, disabledCommand, enableCommand), commands)
            assertTrue(Files.isRegularFile(enabledMarker))
        }
    }

    test("AppImage installs complete bundles and replaces modified files of a managed copy") {
        withExtensionFixture {
            writeBundle()
            provision()
            assertTrue(Files.isRegularFile(destination.resolve(".azkar-bundle")))
            assertEquals(bundleNames + ".azkar-bundle", installedNames())
            assertEquals(listOf(disabledCommand, enableCommand), commands)
            bundleNames.forEach { name ->
                assertEquals("bundle: $name", Files.readString(destination.resolve(name)))
            }

            Files.writeString(source.resolve("extension.js"), "updated")
            provision()
            assertEquals("updated", Files.readString(destination.resolve("extension.js")))
            assertEquals(bundleNames + ".azkar-bundle", installedNames())
        }
    }

    test("AppImage preserves unmanaged installs and skips incomplete or unspecified bundles") {
        withExtensionFixture {
            writeBundle()
            Files.delete(source.resolve("metadata.json"))
            provision()
            assertFalse(Files.exists(destination))
            assertTrue(commands.isEmpty())

            writeBundle()
            properties.remove("compose.application.resources.dir")
            provision()
            assertFalse(Files.exists(destination))
            assertTrue(commands.isEmpty())

            properties["compose.application.resources.dir"] = resources.toString()
            Files.createDirectories(destination)
            Files.writeString(destination.resolve("metadata.json"), "personal metadata")
            Files.writeString(destination.resolve("extension.js"), "personal script")
            provision()
            assertEquals("personal metadata", Files.readString(destination.resolve("metadata.json")))
            assertEquals("personal script", Files.readString(destination.resolve("extension.js")))
            assertEquals(setOf("metadata.json", "extension.js"), installedNames())
        }
    }

    test("an existing install is found under the injected fallback home even outside AppImage") {
        withExtensionFixture {
            environment["XDG_DATA_HOME"] = " "
            environment.remove("APPIMAGE")
            val fallback = home.resolve(".local/share").resolve(extensionPath)
            Files.createDirectories(fallback)
            Files.writeString(fallback.resolve("metadata.json"), "{}")
            provision()
            assertEquals(listOf(disabledCommand, enableCommand), commands)
            assertTrue(Files.isRegularFile(enabledMarker))
        }
    }

    test("command execution returns stdout only when a process exits successfully") {
        assertEquals("ok", runGnomeCommand(listOf("/bin/sh", "-c", "printf ok; printf ignored >&2")))
        assertNull(runGnomeCommand(listOf("/bin/sh", "-c", "printf ignored; exit 7")))
    }
}

private const val TEST_EXTENSION_UUID = "azkar-prayers@azkar.app"
private val extensionPath = Path.of("gnome-shell", "extensions", TEST_EXTENSION_UUID)
private val disabledCommand = listOf("gsettings", "get", "org.gnome.shell", "disabled-extensions")
private val enableCommand = listOf("gnome-extensions", "enable", TEST_EXTENSION_UUID)
private val bundleNames =
    setOf(
        "panelState.js",
        "extension.js",
        "stylesheet.css",
        "azkar.png",
        "metadata.json",
        "bell-symbolic.svg",
        "bell-off-symbolic.svg",
        "calendar-symbolic.svg",
        "house-symbolic.svg",
        "moon-symbolic.svg",
        "sun-symbolic.svg",
        "sunrise-symbolic.svg",
        "sunset-symbolic.svg",
        "x-symbolic.svg",
        "auto-awesome-symbolic.svg",
        "open-with-symbolic.svg",
        "visibility-symbolic.svg",
        "visibility-off-symbolic.svg",
    )

private fun withExtensionFixture(block: ExtensionFixture.() -> Unit) {
    val root = Files.createTempDirectory("azkar-gnome-test-")
    try {
        ExtensionFixture(root).block()
    } finally {
        root.toFile().deleteRecursively()
    }
}

private class ExtensionFixture(
    root: Path,
) {
    val system: Path = root.resolve("system")
    val home: Path = root.resolve("home")
    val resources: Path = root.resolve("resources")
    val source: Path = resources.resolve("gnome").resolve(TEST_EXTENSION_UUID)
    val destination: Path = root.resolve("data").resolve(extensionPath)
    val enabledMarker: Path = root.resolve("settings/gnome-prayer-extension-enabled")
    val commands = mutableListOf<List<String>>()
    val environment =
        mutableMapOf(
            "XDG_DATA_DIRS" to "${root.resolve("empty")}:$system",
            "XDG_DATA_HOME" to root.resolve("data").toString(),
            "APPIMAGE" to root.resolve("Azkar.AppImage").toString(),
        )
    val properties =
        mutableMapOf(
            "user.home" to home.toString(),
            "compose.application.resources.dir" to resources.toString(),
        )
    var disabled: String? = "[]"
    var enableResult: String? = ""

    fun provision() {
        provisionGnomePrayerExtension(environment::get, properties::get, { enabledMarker.parent }) { command ->
            commands += command
            when (command) {
                disabledCommand -> disabled
                enableCommand -> enableResult
                else -> error("Unexpected command $command")
            }
        }
    }

    fun writeBundle() {
        Files.createDirectories(source)
        bundleNames.forEach { Files.writeString(source.resolve(it), "bundle: $it") }
    }

    fun installedNames(): Set<String> =
        Files.list(destination).use { files ->
            files.map { it.fileName.toString() }.toList().toSet()
        }
}
