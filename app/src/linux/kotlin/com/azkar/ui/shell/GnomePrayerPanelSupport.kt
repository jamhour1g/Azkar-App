package com.azkar.ui.shell

import com.azkar.isolatedProfile
import java.nio.file.Files
import java.nio.file.Path

internal fun gnomePanelAvailable(): Boolean {
    if (isolatedProfile && !java.lang.Boolean.getBoolean("azkar.nestedGnome")) return false
    val desktop = System.getenv("XDG_CURRENT_DESKTOP").orEmpty()
    val osRelease = runCatching { Files.readString(Path.of("/etc/os-release")) }.getOrDefault("")
    return isGnomePrayerPanelSupported(desktop, osRelease)
}

internal fun isGnomePrayerPanelSupported(
    desktop: String,
    osRelease: String,
): Boolean {
    if (desktop.split(':').none { it.equals("GNOME", ignoreCase = true) }) return false
    val fields =
        osRelease
            .lineSequence()
            .mapNotNull { line ->
                val separator = line.indexOf('=')
                if (separator < 1) null else line.take(separator) to line.substring(separator + 1).trim('"', '\'')
            }.toMap()
    return when (fields["ID"]) {
        "fedora" -> true
        "ubuntu" -> (fields["VERSION_ID"]?.substringBefore('.')?.toIntOrNull() ?: 0) >= 24
        else -> false
    }
}
