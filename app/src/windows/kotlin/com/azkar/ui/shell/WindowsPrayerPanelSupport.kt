package com.azkar.ui.shell

internal fun windowsPrayerPanel(osName: String?): WindowsPrayerPanel? =
    when (osName) {
        "Windows 10", "Windows 11" -> WindowsPrayerPanel()
        else -> null
    }
