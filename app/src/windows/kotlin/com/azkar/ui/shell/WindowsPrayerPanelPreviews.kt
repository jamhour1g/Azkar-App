package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.azkar.ui.notifications.DesktopPlatform
import com.azkar.ui.theme.AppTypography
import com.azkar.ui.theme.AzkarThemePreview
import java.util.Locale

@Preview(widthDp = 264, heightDp = 248)
@Composable
internal fun WindowsPrayerSchedulePreview() {
    AzkarThemePreview(darkTheme = true, width = 264.dp, height = 248.dp) {
        WindowsPrayerSchedule(
            previewPrayerStatus(),
            onDismiss = {},
            onOpen = {},
        )
    }
}

@Preview(widthDp = 264, heightDp = 228)
@Composable
internal fun WindowsPrayerActionsPreview() {
    AzkarThemePreview(darkTheme = true, width = 264.dp, height = 228.dp) {
        WindowsTaskbarPositionMenu(
            manual = false,
            content =
                previewPrayerMenu(DesktopPlatform.WINDOWS),
            onDismiss = {},
            onMove = {},
            onAutomatic = {},
        )
    }
}

@Preview(widthDp = 174, heightDp = 40)
@Composable
internal fun WindowsTaskbarWidgetPreview() {
    AzkarThemePreview(darkTheme = true, width = 174.dp, height = 40.dp) {
        val prayer = previewPrayerStatus()
        WindowsTaskbarSummary(
            WindowsTaskbarContent(
                prayer.prayerName,
                prayer.timeLabel,
                prayer.remainingLabel,
                Locale.ENGLISH,
                AppTypography(),
            ),
            dark = true,
            highlighted = false,
            vertical = false,
        )
    }
}
