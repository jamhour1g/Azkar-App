package com.azkar.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import com.azkar.domain.notifications.PrayerKey
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.trayMenuHidePanel
import com.azkar.generated.resources.trayMenuOpen
import com.azkar.generated.resources.trayMenuPause
import com.azkar.generated.resources.trayMenuQuit
import com.azkar.generated.resources.trayNextPrayerCountdown
import com.azkar.generated.resources.trayTimeHoursMinutes
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarClock
import com.azkar.ui.components.AzkarIcons
import com.azkar.ui.home.PrayerRowState
import com.azkar.ui.home.nameResource
import com.azkar.ui.notifications.DesktopPlatform
import com.azkar.ui.theme.AzkarTheme
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun previewPrayerStatus(): DesktopPrayerStatus {
    val times = listOf(291, 690, 859, 999, 1079).map { AzkarClock.format(it, AzkarTheme.locale) }
    val prayers =
        PrayerKey.entries.zip(times).map { (key, time) ->
            PrayerRowState(key, stringResource(key.nameResource), time, time, key == PrayerKey.DHUHR, true)
        }
    val next = prayers.first { it.isNext }
    val remaining = stringResource(Res.string.trayTimeHoursMinutes, 2, 33)
    val countdown = stringResource(Res.string.trayNextPrayerCountdown, next.name, remaining)
    return DesktopPrayerStatus(next.name, next.timeLabel, remaining, countdown, prayers, false)
}

@Composable
internal fun previewPrayerMenu(platform: DesktopPlatform): PrayerTrayMenuContent =
    PrayerTrayMenuContent(
        countdown = TrayMenuEntry("", AzkarIcons.Clock, {}, isEnabled = false),
        openApp = TrayMenuEntry(stringResource(Res.string.trayMenuOpen), AzkarIcons.Home, {}),
        reminders = TrayMenuEntry(stringResource(Res.string.trayMenuPause), AzkarIcons.BellOff, {}),
        quit = TrayMenuEntry(stringResource(Res.string.trayMenuQuit), ActionIcons.dismiss, {}),
        panelVisibility =
            TrayMenuEntry(
                stringResource(Res.string.trayMenuHidePanel),
                Icons.Filled.VisibilityOff,
                {},
            ),
        iconRenderProperties = trayIconRenderProperties(platform),
        schedule = prayerTraySchedule(previewPrayerStatus()) {},
    )
