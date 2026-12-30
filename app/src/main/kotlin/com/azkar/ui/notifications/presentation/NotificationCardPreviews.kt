package com.azkar.ui.notifications.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.maghrib
import com.azkar.generated.resources.notificationCardSizeSample
import com.azkar.generated.resources.previewPrayerLocation
import com.azkar.ui.components.AzkarClock
import com.azkar.ui.notifications.NotificationAction
import com.azkar.ui.notifications.NotificationContent
import com.azkar.ui.theme.AzkarComponentShowcasePreview
import com.azkar.ui.theme.AzkarTheme
import org.jetbrains.compose.resources.stringResource

@AzkarComponentShowcasePreview
@Composable
internal fun NotificationCardsPreview() {
    val sample = stringResource(Res.string.notificationCardSizeSample)
    val prayer = stringResource(Res.string.maghrib)
    val city = stringResource(Res.string.previewPrayerLocation)
    val time = AzkarClock.format(17, 12, AzkarTheme.locale)
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        val preset = OverlayCardSize.COMFORTABLE
        NotificationCard(
            item =
                PresentedNotice(
                    id = 1L,
                    title = "",
                    message = sample,
                    action = NotificationAction.Remembrance(1L),
                    content = NotificationContent.Remembrance(sample, position = 3, total = 5),
                ),
            modifier = Modifier.size(preset.widthDp.dp, preset.heightDp.dp),
            onOpen = {},
            onDismiss = {},
            onPauseChanged = {},
            onToggleFavorite = { _, _ -> true },
            remaining = { 0.7f },
        )
        NotificationCard(
            item =
                PresentedNotice(
                    id = 2L,
                    title = prayer,
                    message = time,
                    action = NotificationAction.PrayerTimes,
                    content = NotificationContent.Prayer(prayer, time, city),
                ),
            modifier = Modifier.size(300.dp, 120.dp),
            onOpen = {},
            onDismiss = {},
            onPauseChanged = {},
            remaining = { 0.4f },
        )
    }
}
