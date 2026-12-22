package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import com.azkar.ui.notifications.NotificationPreferencesRepository

internal fun platformPrayerPanel(): DesktopPrayerPanel? = null

@Composable
internal fun PlatformPrayerPanelSetting(
    panel: DesktopPrayerPanel,
    preferences: NotificationPreferencesRepository,
) = Unit
