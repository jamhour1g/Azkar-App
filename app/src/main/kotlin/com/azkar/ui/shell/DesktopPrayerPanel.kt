package com.azkar.ui.shell

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.settingsPrayerPanelMenuCompact
import com.azkar.generated.resources.settingsPrayerPanelMenuExtended
import com.azkar.generated.resources.settingsPrayerPanelMenuHint
import com.azkar.generated.resources.settingsPrayerTrayMenu
import com.azkar.generated.resources.settingsStandardPrayerPanelMenuHint
import com.azkar.ui.components.SelectRow
import com.azkar.ui.notifications.DesktopPlatform
import com.azkar.ui.notifications.GnomePrayerDisplay
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.PrayerMenuLayout
import com.azkar.ui.notifications.PrayerMenuSurface
import com.azkar.ui.theme.AzkarSpacing
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

internal abstract class DesktopPrayerPanel(
    val settingHint: StringResource,
    val usesGnomeDisplay: Boolean = false,
) {
    /** True when this platform handles the desktop entry and its tray fallback. */
    @Composable
    fun Mount(
        status: State<DesktopPrayerStatus?>,
        appState: AzkarAppState,
        tray: ReminderTrayContent,
        hidden: Boolean,
    ): Boolean {
        val preferences = koinInject<NotificationPreferencesRepository>()
        val enabled =
            if (usesGnomeDisplay) {
                preferences.gnomePrayerDisplay.collectAsState().value != GnomePrayerDisplay.TRAY
            } else {
                preferences.desktopPrayerEnabled.collectAsState().value
            }
        val mode =
            when {
                !enabled -> DesktopPrayerPanelMode.DISABLED
                hidden -> DesktopPrayerPanelMode.HIDDEN
                else -> DesktopPrayerPanelMode.VISIBLE
            }
        return Show(status, appState, tray, mode)
    }

    @Composable
    protected abstract fun Show(
        status: State<DesktopPrayerStatus?>,
        appState: AzkarAppState,
        tray: ReminderTrayContent,
        mode: DesktopPrayerPanelMode,
    ): Boolean

    companion object {
        val current: DesktopPrayerPanel? by lazy {
            platformPrayerPanel()
        }
    }
}

internal enum class DesktopPrayerPanelMode {
    VISIBLE,
    HIDDEN,
    DISABLED,
}

internal val prayerTrayLayoutAvailable: Boolean
    get() = DesktopPlatform.current == DesktopPlatform.WINDOWS || DesktopPlatform.current == DesktopPlatform.LINUX

@Composable
internal fun DesktopPrayerPanelSetting() {
    val panel = DesktopPrayerPanel.current
    val preferences = koinInject<NotificationPreferencesRepository>()
    if (panel != null) {
        PlatformPrayerPanelSetting(panel, preferences)
    } else if (prayerTrayLayoutAvailable) {
        PrayerMenuLayoutSetting(preferences, PrayerMenuSurface.TRAY, Res.string.settingsPrayerTrayMenu)
    }
}

@Composable
internal fun PrayerMenuLayoutSetting(
    preferences: NotificationPreferencesRepository,
    surface: PrayerMenuSurface,
    label: StringResource,
) {
    val panel = surface == PrayerMenuSurface.PANEL
    val hint = if (panel) Res.string.settingsStandardPrayerPanelMenuHint else Res.string.settingsPrayerPanelMenuHint
    val layout by (if (panel) preferences.prayerPanelMenuLayout else preferences.prayerTrayMenuLayout).collectAsState()
    val scope = rememberCoroutineScope { CoroutineName("PrayerMenuLayoutSetting") }
    SelectRow(
        label = stringResource(label),
        hint = stringResource(hint),
        selected = layout,
        options = PrayerMenuLayout.entries,
        optionLabel = {
            stringResource(
                when (it) {
                    PrayerMenuLayout.COMPACT -> Res.string.settingsPrayerPanelMenuCompact
                    PrayerMenuLayout.EXTENDED -> Res.string.settingsPrayerPanelMenuExtended
                },
            )
        },
        onSelect = { scope.launch { preferences.setPrayerMenuLayout(surface, it) } },
        modifier = Modifier.padding(top = AzkarSpacing.md),
    )
}
