package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import com.azkar.domain.notifications.PrayerKey
import com.azkar.domain.notifications.PrayerLocationSettings
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.desktopPrayerTomorrowTime
import com.azkar.generated.resources.trayNextPrayerCountdown
import com.azkar.generated.resources.trayTimeHours
import com.azkar.generated.resources.trayTimeHoursMinutes
import com.azkar.generated.resources.trayTimeMinutes
import com.azkar.generated.resources.trayTimeUnderMinute
import com.azkar.ui.components.AzkarClock
import com.azkar.ui.components.AzkarIcons
import com.azkar.ui.home.PrayerRowState
import com.azkar.ui.home.PrayerTimesModel
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.util.runCatchingCancellable
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

private val logger = KotlinLogging.logger {}

/** Display-ready prayer status shared by the tray and other desktop surfaces. */
@Immutable
internal data class DesktopPrayerStatus(
    val prayerName: String,
    val timeLabel: String,
    val remainingLabel: String,
    val countdownLabel: String,
    val today: List<PrayerRowState>,
    val nextIsTomorrow: Boolean,
) {
    val panelLabel: String
        get() = "$prayerName · $timeLabel · $remainingLabel"
}

@Composable
internal fun PrayerKey.desktopPrayerIcon(): ImageVector =
    when (this) {
        PrayerKey.FAJR -> AzkarIcons.Sunrise
        PrayerKey.DHUHR, PrayerKey.ASR -> AzkarIcons.Sun
        PrayerKey.MAGHRIB -> AzkarIcons.Sunset
        PrayerKey.ISHA -> AzkarIcons.Moon
    }

internal class DesktopPrayerStatusState(
    private val locale: Locale,
    private val location: PrayerLocationSettings,
) {
    private val model = PrayerTimesModel(locale, location)
    private val currentStatus = mutableStateOf<DesktopPrayerStatus?>(null)
    private var labels: DesktopPrayerLabels? = null
    private var lastKey: PrayerKey? = null
    private var displayWindow: ClosedRange<ZonedDateTime>? = null

    val status: State<DesktopPrayerStatus?> = currentStatus

    suspend fun start() {
        if (labels != null) return
        model.load()
        labels = DesktopPrayerLabels.load(locale)
        tick()
    }

    // Keep polling for clock changes. Midnight invalidates the rows even when the next
    // prayer and its remaining minute are unchanged.
    private fun displayIsCurrent(now: ZonedDateTime): Boolean {
        val window = displayWindow ?: return false
        val start = window.start
        return now.zone == start.zone && now.toLocalDate() == start.toLocalDate() && now in window
    }

    /** Read the wall clock on each tick so the display catches up after sleep or a clock change. */
    fun tick(now: ZonedDateTime = ZonedDateTime.now(ZoneId.of(location.zoneId))) {
        val display = labels
        if (display == null || displayIsCurrent(now)) return
        val schedule = model.snapshot(now)
        val next = schedule.nextPrayer ?: return
        if (next.key != lastKey) {
            lastKey = next.key
            logger.info { "Next prayer is ${next.name} at ${next.at.toLocalDateTime()}" }
        }
        val remaining = display.formatRemaining(next.remaining)
        val prayerTime = AzkarClock.format(next.at.toLocalTime(), locale)
        val nextIsTomorrow = next.at.toLocalDate() != now.toLocalDate()
        val updatedStatus =
            DesktopPrayerStatus(
                prayerName = next.name,
                timeLabel = if (nextIsTomorrow) display.tomorrowTime(prayerTime) else prayerTime,
                remainingLabel = remaining,
                countdownLabel = display.countdown(next.name, remaining),
                today = schedule.rows,
                nextIsTomorrow = nextIsTomorrow,
            )
        // At exactly one minute remaining the label is still "1m". At the prayer
        // instant it is still the current prayer. Both endpoints are inclusive.
        displayWindow = now..next.at.minusMinutes(next.remaining.toMinutes())
        if (updatedStatus != currentStatus.value) {
            currentStatus.value = updatedStatus
            logger.debug { "Desktop prayer countdown changed: ${updatedStatus.countdownLabel}" }
        }
    }
}

/** The desktop root owns the ticker so it can keep running while the main window is hidden. */
@Composable
internal fun rememberDesktopPrayerStatus(locale: Locale): State<DesktopPrayerStatus?> {
    val preferences = koinInject<NotificationPreferencesRepository>()
    val location by preferences.prayerLocation.collectAsState()
    val source = remember(locale, location) { DesktopPrayerStatusState(locale, location) }
    LaunchedEffect(source) {
        val startFailure = runCatchingCancellable { source.start() }.exceptionOrNull()
        if (startFailure != null) {
            logger.error(startFailure) { "Unable to start desktop prayer countdown" }
            return@LaunchedEffect
        }
        logger.info { "Desktop prayer countdown is running" }
        var previousTickFailed = false
        while (true) {
            delay(1.seconds)
            val tickFailure = runCatchingCancellable { source.tick() }.exceptionOrNull()
            if (tickFailure != null && !previousTickFailed) {
                logger.error(tickFailure) { "Desktop prayer countdown update failed. Retrying" }
            } else if (tickFailure == null && previousTickFailed) {
                logger.info { "Desktop prayer countdown recovered" }
            }
            previousTickFailed = tickFailure != null
        }
    }
    DisposableEffect(source) {
        onDispose { logger.debug { "Desktop prayer countdown stopped" } }
    }
    return source.status
}

/** Resolve the active language once so each tick can format synchronously for the native panels. */
internal class DesktopPrayerLabels private constructor(
    private val locale: Locale,
    private val tomorrow: String,
    private val next: String,
    private val durations: DurationFormats,
) {
    private data class DurationFormats(
        val underMinute: String,
        val minutesOnly: String,
        val hoursOnly: String,
        val hoursMinutes: String,
    )

    fun tomorrowTime(time: String): String = String.format(locale, tomorrow, time)

    fun countdown(
        name: String,
        remaining: String,
    ): String = String.format(locale, next, name, remaining)

    fun formatRemaining(duration: Duration): String {
        val totalMinutes = duration.toMinutes()
        if (totalMinutes < 1) return durations.underMinute
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours == 0L -> String.format(locale, durations.minutesOnly, minutes)
            minutes == 0L -> String.format(locale, durations.hoursOnly, hours)
            else -> String.format(locale, durations.hoursMinutes, hours, minutes)
        }
    }

    companion object {
        suspend fun load(locale: Locale): DesktopPrayerLabels =
            DesktopPrayerLabels(
                locale = locale,
                tomorrow = getString(Res.string.desktopPrayerTomorrowTime),
                next = getString(Res.string.trayNextPrayerCountdown),
                durations =
                    DurationFormats(
                        underMinute = getString(Res.string.trayTimeUnderMinute),
                        minutesOnly = getString(Res.string.trayTimeMinutes),
                        hoursOnly = getString(Res.string.trayTimeHours),
                        hoursMinutes = getString(Res.string.trayTimeHoursMinutes),
                    ),
            )
    }
}
