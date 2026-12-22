package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.settingsPrayerTrayMenu
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.PrayerMenuSurface

internal fun platformPrayerPanel(): DesktopPrayerPanel? = NoDesktopPrayerPanel

private object NoDesktopPrayerPanel : DesktopPrayerPanel(Res.string.settingsPrayerTrayMenu) {
    @Composable
    override fun Show(
        status: androidx.compose.runtime.State<DesktopPrayerStatus?>,
        appState: AzkarAppState,
        tray: ReminderTrayContent,
        mode: DesktopPrayerPanelMode,
    ): Boolean = false
}

@Composable
internal fun PlatformPrayerPanelSetting(
    @Suppress("UNUSED_PARAMETER") panel: DesktopPrayerPanel,
    preferences: NotificationPreferencesRepository,
) {
    PrayerMenuLayoutSetting(preferences, PrayerMenuSurface.TRAY, Res.string.settingsPrayerTrayMenu)
}
