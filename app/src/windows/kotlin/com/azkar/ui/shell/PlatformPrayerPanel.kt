package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.settingsDesktopPrayerTaskbar
import com.azkar.generated.resources.settingsPrayerTrayMenu
import com.azkar.ui.components.AzkarToggleSwitch
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.PrayerMenuSurface
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal fun platformPrayerPanel(): DesktopPrayerPanel? = windowsPrayerPanel(System.getProperty("os.name"))

@Composable
internal fun PlatformPrayerPanelSetting(
    panel: DesktopPrayerPanel,
    preferences: NotificationPreferencesRepository,
) {
    val enabled by preferences.desktopPrayerEnabled.collectAsState()
    val scope = rememberCoroutineScope { CoroutineName("PlatformPrayerPanelSetting") }
    SettingsSectionBlock(
        title = stringResource(Res.string.settingsDesktopPrayerTaskbar),
        subtitle = stringResource(panel.settingHint),
        headingAction = {
            AzkarToggleSwitch(
                checked = enabled,
                onCheckedChange = { checked -> scope.launch { preferences.setDesktopPrayerEnabled(checked) } },
            )
        },
    )
    PrayerMenuLayoutSetting(preferences, PrayerMenuSurface.TRAY, Res.string.settingsPrayerTrayMenu)
}
