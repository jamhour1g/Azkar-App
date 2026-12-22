package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.settingsDesktopPrayer
import com.azkar.generated.resources.settingsDesktopPrayerExtension
import com.azkar.generated.resources.settingsDesktopPrayerStandardPanel
import com.azkar.generated.resources.settingsDesktopPrayerTray
import com.azkar.generated.resources.settingsPrayerTrayMenu
import com.azkar.generated.resources.settingsStandardPrayerPanelMenu
import com.azkar.ui.components.SelectRow
import com.azkar.ui.notifications.DesktopPlatform
import com.azkar.ui.notifications.GnomePrayerDisplay
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.PrayerMenuSurface
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal fun platformPrayerPanel(): DesktopPrayerPanel? =
    if (DesktopPlatform.current == DesktopPlatform.LINUX && gnomePanelAvailable()) GnomePrayerPanel() else null

@Composable
internal fun PlatformPrayerPanelSetting(
    panel: DesktopPrayerPanel,
    preferences: NotificationPreferencesRepository,
) {
    val display by preferences.gnomePrayerDisplay.collectAsState()
    GnomePrayerDisplaySetting(panel, preferences, display)
    when (display) {
        GnomePrayerDisplay.PANEL -> {
            PrayerMenuLayoutSetting(
                preferences,
                PrayerMenuSurface.PANEL,
                Res.string.settingsStandardPrayerPanelMenu,
            )
        }

        GnomePrayerDisplay.TRAY -> {
            PrayerMenuLayoutSetting(preferences, PrayerMenuSurface.TRAY, Res.string.settingsPrayerTrayMenu)
        }

        GnomePrayerDisplay.EXTENSION -> {}
    }
}

@Composable
private fun GnomePrayerDisplaySetting(
    panel: DesktopPrayerPanel,
    preferences: NotificationPreferencesRepository,
    display: GnomePrayerDisplay,
) {
    val scope = rememberCoroutineScope { CoroutineName("GnomePrayerDisplaySetting") }
    SelectRow(
        label = stringResource(Res.string.settingsDesktopPrayer),
        hint = stringResource(panel.settingHint),
        selected = display,
        options = GnomePrayerDisplay.entries,
        optionLabel = {
            stringResource(
                when (it) {
                    GnomePrayerDisplay.EXTENSION -> Res.string.settingsDesktopPrayerExtension
                    GnomePrayerDisplay.PANEL -> Res.string.settingsDesktopPrayerStandardPanel
                    GnomePrayerDisplay.TRAY -> Res.string.settingsDesktopPrayerTray
                },
            )
        },
        onSelect = { scope.launch { preferences.setGnomePrayerDisplay(it) } },
    )
}
