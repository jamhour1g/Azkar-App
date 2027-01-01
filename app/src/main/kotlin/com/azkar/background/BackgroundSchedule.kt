package com.azkar.background

import com.azkar.domain.notifications.DeliveryPolicy
import com.azkar.domain.notifications.PrayerLocationSettings
import com.azkar.domain.notifications.PrayerOccurrence
import com.azkar.domain.notifications.PrayerTimeCalculator
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.trayMenuOpen
import com.azkar.generated.resources.trayMenuQuit
import com.azkar.ui.components.AzkarClock
import com.azkar.ui.home.name
import com.azkar.ui.notifications.NotificationPreferencesRepository
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.getString
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

internal data class BackgroundSchedule(
    val wake: Instant,
    val prayer: PrayerOccurrence,
)

/** Poll at each prayer boundary (even when muted, to update the tray), queue slot or local midnight. */
internal fun nextBackgroundWake(
    after: Instant,
    zone: ZoneId,
    queue: ReminderQueueConfig,
    location: PrayerLocationSettings,
): BackgroundSchedule {
    val prayerZone = ZoneId.of(location.zoneId)
    val local = after.atZone(prayerZone)
    val prayer = PrayerTimeCalculator.nextPrayer(local.plusNanos(1), location)
    val midnight =
        local
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(prayerZone)
            .toInstant()
    val nextQueue =
        DeliveryPolicy.nextQueueSlot(after, zone, queue)?.let {
            val first = it.atZone(zone)
            if (first.toInstant() > after) first else first.withLaterOffsetAtOverlap()
        }
    val wake = listOfNotNull(prayer.at.toInstant(), midnight, nextQueue?.toInstant()).min()
    return BackgroundSchedule(wake, prayer)
}

@Serializable
internal data class BackgroundPlan(
    val since: Long,
    val wake: Long,
    val prayer: String,
    val open: String,
    val quit: String,
    val notices: List<BackgroundNotice>,
)

internal suspend fun backgroundPlan(
    after: Instant,
    preferences: NotificationPreferencesRepository,
    notices: List<BackgroundNotice> = emptyList(),
): BackgroundPlan {
    val (wake, prayer) =
        nextBackgroundWake(after, ZoneId.systemDefault(), preferences.queue.value, preferences.prayerLocation.value)
    val name = prayer.key.name(prayer.at.toLocalDate())
    val time = AzkarClock.format(prayer.at.toLocalTime(), Locale.getDefault())
    return BackgroundPlan(
        since = after.toEpochMilli(),
        wake = wake.toEpochMilli(),
        prayer = "$name · $time",
        open = getString(Res.string.trayMenuOpen),
        quit = getString(Res.string.trayMenuQuit),
        notices = notices,
    )
}
