package com.azkar.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.notifications.QueueCadence
import com.azkar.domain.notifications.QueueMode
import com.azkar.domain.notifications.ReminderPauseDuration
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.reminderManagerQueueCadenceContinuousHint
import com.azkar.generated.resources.reminderManagerQueueCadenceHint
import com.azkar.generated.resources.reminderManagerQueueCadenceLabel
import com.azkar.generated.resources.reminderManagerQueueDaysHint
import com.azkar.generated.resources.reminderManagerQueueDaysLabel
import com.azkar.generated.resources.reminderManagerQueueDropChance
import com.azkar.generated.resources.reminderManagerQueueDropChanceHint
import com.azkar.generated.resources.reminderManagerQueueEnable
import com.azkar.generated.resources.reminderManagerQueueEnableHint
import com.azkar.generated.resources.reminderManagerQueueIntervalHint
import com.azkar.generated.resources.reminderManagerQueueIntervalLabel
import com.azkar.generated.resources.reminderManagerQueueModeHint
import com.azkar.generated.resources.reminderManagerQueueModeLabel
import com.azkar.generated.resources.reminderManagerQueueModeWeightedHint
import com.azkar.generated.resources.reminderManagerQueueWindowEnd
import com.azkar.generated.resources.reminderManagerQueueWindowHint
import com.azkar.generated.resources.reminderManagerQueueWindowLabel
import com.azkar.generated.resources.reminderManagerQueueWindowStart
import com.azkar.generated.resources.reminderPauseChooseDuration
import com.azkar.generated.resources.reminderPauseHint
import com.azkar.generated.resources.trayMenuPause
import com.azkar.generated.resources.trayMenuResume
import com.azkar.ui.components.AzkarDayPicker
import com.azkar.ui.components.AzkarOutlinedButton
import com.azkar.ui.components.AzkarTimePicker
import com.azkar.ui.components.AzkarToggleSwitch
import com.azkar.ui.components.HintText
import com.azkar.ui.components.SelectRow
import com.azkar.ui.components.SettingRow
import com.azkar.ui.components.StepperRow
import com.azkar.ui.library.AzkarDropdown
import com.azkar.ui.notifications.ReminderScheduleEditor
import com.azkar.ui.notifications.activeDayLabel
import com.azkar.ui.notifications.cadenceLabel
import com.azkar.ui.notifications.intervalLabel
import com.azkar.ui.notifications.queueModeLabel
import com.azkar.ui.notifications.rememberQueuePauseUntil
import com.azkar.ui.notifications.reminderPauseDurationLabel
import com.azkar.ui.notifications.reminderPausedUntilLabel
import com.azkar.ui.preview.rememberPreviewReminderScheduleEditor
import com.azkar.ui.theme.AzkarSpacing
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import org.jetbrains.compose.resources.stringResource
import java.time.DayOfWeek

/*
 * The queue's schedule, on the settings page's notifications tab.
 *
 * This card was the first half of the reminders screen, above the sources it was scheduling. It moved
 * because of what it *is*: an order, a cadence, an interval, a weekday strip and a pair of hour
 * pickers is a description of how the app behaves, and every one of those five is still true when no
 * queue is switched on, no passage is queued and the reminders screen is never opened. A setting whose
 * only meaning is "what the other page does" is not that — it is half of that page.
 *
 * What stays behind is the half that cannot exist without a catalogue: the collections and passages
 * the queue draws from, and the order it walks them in. Those are the answers to "what will I see",
 * which is what that page's summary is a preview of, so it keeps them beside it.
 *
 * The design is unchanged by the move. Its rows use the shared [SettingRow] and [SelectRow]; it
 * already had no border, shadow or title treatment of its own to reconcile
 * with the settings header it now sits under.
 */

/**
 * The intervals offered for the queue, in minutes.
 *
 * Fixed rather than free-entered because these are the gaps a waking day divides into, and the old
 * screen's free-text interval field could be set to a value the config's own `require` rejects — the
 * field showed the number, the save silently clamped it, and nothing told the user.
 */
private val INTERVAL_CHOICES = listOf(5, 10, 15, 30, 60, 90, 120, 180)

/**
 * On/off, order, cadence, interval, days and window.
 *
 * Everything below the master switch is only rendered while the queue is on, which is the one
 * deliberate behaviour change from the old card — it showed a full set of controls for a queue that
 * was switched off, so a disabled feature occupied more of the screen than the rest of the page put
 * together and the eye could not tell which parts were live. It is also what keeps the notifications
 * tab short: the card-appearance and startup cards below it are all live with the queue off.
 */
@Composable
internal fun ReminderScheduleCard(
    config: ReminderQueueConfig,
    schedule: ReminderScheduleEditor,
    modifier: Modifier = Modifier,
) {
    SettingsGroupCard(modifier = modifier, contentPadding = AzkarSpacing.xl) {
        SettingRow(
            label = stringResource(Res.string.reminderManagerQueueEnable),
            hint = stringResource(Res.string.reminderManagerQueueEnableHint),
        ) {
            AzkarToggleSwitch(
                checked = config.enabled,
                onCheckedChange = schedule::setEnabled,
            )
        }

        if (config.enabled) ReminderPauseRow(config, schedule)
        HorizontalDivider(color = AzkarTheme.colors.border, modifier = Modifier.padding(vertical = 6.dp))

        SelectRow(
            label = stringResource(Res.string.reminderManagerQueueModeLabel),
            selected = config.mode,
            options = QueueMode.entries,
            optionLabel = ::queueModeLabel,
            onSelect = schedule::setMode,
            hint = stringResource(Res.string.reminderManagerQueueModeHint),
            enabled = config.enabled,
        )
        if (config.mode == QueueMode.WEIGHTED) {
            HintText(stringResource(Res.string.reminderManagerQueueModeWeightedHint))
            StepperRow(
                label = stringResource(Res.string.reminderManagerQueueDropChance),
                value = config.defaultDropChance,
                onValueChange = schedule::setDefaultDropChance,
                range = 0..100,
                hint = stringResource(Res.string.reminderManagerQueueDropChanceHint),
                enabled = config.enabled,
            )
        }
        CadenceRows(config = config, schedule = schedule, enabled = config.enabled)
        HorizontalDivider(color = AzkarTheme.colors.border, modifier = Modifier.padding(vertical = 6.dp))
        DaysRow(config = config, schedule = schedule, enabled = config.enabled)
        if (config.cadence == QueueCadence.INTERVAL) {
            WindowRow(config = config, schedule = schedule, enabled = config.enabled)
        }
    }
}

@Composable
private fun ReminderPauseRow(
    config: ReminderQueueConfig,
    schedule: ReminderScheduleEditor,
) {
    val until = rememberQueuePauseUntil(config)
    if (until == null) {
        SettingRow(
            label = stringResource(Res.string.trayMenuPause),
            hint = stringResource(Res.string.reminderPauseHint),
        ) {
            AzkarDropdown(
                selected = null,
                options = ReminderPauseDuration.entries,
                label = ::reminderPauseDurationLabel,
                onSelect = schedule::pauseFor,
                placeholder = stringResource(Res.string.reminderPauseChooseDuration),
                fieldWidth = 170.dp,
            )
        }
    } else {
        SettingRow(label = reminderPausedUntilLabel(until)) {
            AzkarOutlinedButton(text = stringResource(Res.string.trayMenuResume), onClick = schedule::resume)
        }
    }
}

/**
 * How often the queue speaks: on a chosen interval, or without stopping.
 *
 * A third mode — "keep running" — sits beside "on an interval" rather than replacing it, because the
 * two are answers to different questions. The interval asks *when the queue speaks*; continuous says
 * the window does not get a say, that the queue keeps working through its cycle until the day is
 * switched off. That is not a large value of the same dial: "between eight and ten, every hour" and
 * "every hour" are different promises, and only one of them has an evening attached to it.
 *
 * The interval menu is shown in **both** modes. It was hidden while continuous was selected, on the
 * reasoning that a queue with no interval has nothing for the control to set — which quietly took the
 * user's own gap away with it and left them on the five-minute default, one hundred and sixty-eight
 * times a day. A queue that never stops still needs to say how often "never stops" means.
 *
 * What continuous mode drops is the window, and only the window; see [WindowRow].
 */
@Composable
private fun CadenceRows(
    config: ReminderQueueConfig,
    schedule: ReminderScheduleEditor,
    enabled: Boolean,
) {
    SelectRow(
        label = stringResource(Res.string.reminderManagerQueueCadenceLabel),
        selected = config.cadence,
        options = QueueCadence.entries,
        optionLabel = ::cadenceLabel,
        onSelect = schedule::setCadence,
        hint = stringResource(Res.string.reminderManagerQueueCadenceHint),
        enabled = enabled,
    )
    SelectRow(
        label = stringResource(Res.string.reminderManagerQueueIntervalLabel),
        selected = config.intervalMinutes,
        options = INTERVAL_CHOICES,
        optionLabel = ::intervalLabel,
        onSelect = schedule::setIntervalMinutes,
        fieldWidth = 170.dp,
        hint = stringResource(Res.string.reminderManagerQueueIntervalHint),
        enabled = enabled,
    )
    if (config.cadence == QueueCadence.CONTINUOUS) {
        HintText(stringResource(Res.string.reminderManagerQueueCadenceContinuousHint))
    }
}

/**
 * The days the queue is allowed to run on.
 *
 * Shown before the window rather than after it, because the window says what a day looks like and
 * this says which days exist. A Monday-only queue with a 9-to-5 window reads left to right as
 * "Mondays, between nine and five", and the two rows are the whole schedule.
 */
@Composable
private fun DaysRow(
    config: ReminderQueueConfig,
    schedule: ReminderScheduleEditor,
    enabled: Boolean,
) {
    val colors = AzkarTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(AzkarSpacing.xs)) {
        Text(
            text = stringResource(Res.string.reminderManagerQueueDaysLabel),
            color = if (enabled) colors.textPrimary else colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        HintText(stringResource(Res.string.reminderManagerQueueDaysHint))
        AzkarDayPicker(
            activeDays = config.activeDays,
            onDayChange = schedule::setDayActive,
            dayLabel = ::activeDayLabel,
            enabled = enabled,
        )
    }
}

/**
 * The active window, as a start and an end picker on one line.
 *
 * Shown only for [QueueCadence.INTERVAL], and that conditional is the whole of what distinguishes a
 * timetable from a metronome. The stored minutes are left alone while continuous is selected, so
 * switching back to an interval restores the hours the user had rather than quietly replacing them
 * with defaults.
 */
@Composable
private fun WindowRow(
    config: ReminderQueueConfig,
    schedule: ReminderScheduleEditor,
    enabled: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AzkarSpacing.sm)) {
        Text(
            text = stringResource(Res.string.reminderManagerQueueWindowLabel),
            color = if (enabled) AzkarTheme.colors.textPrimary else AzkarTheme.colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = maxWidth < 340.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = if (stack) 1 else 2,
                horizontalArrangement = Arrangement.spacedBy(AzkarSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AzkarSpacing.sm),
            ) {
                LabelledTimePicker(
                    label = stringResource(Res.string.reminderManagerQueueWindowStart),
                    minuteOfDay = config.windowStartMinute,
                    onMinuteChange = schedule::setWindowStart,
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                )
                LabelledTimePicker(
                    label = stringResource(Res.string.reminderManagerQueueWindowEnd),
                    minuteOfDay = config.windowEndMinute,
                    onMinuteChange = schedule::setWindowEnd,
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                )
            }
        }
        HintText(stringResource(Res.string.reminderManagerQueueWindowHint))
    }
}

/**
 * A window boundary, labelled above its picker.
 *
 * The label sits outside [AzkarTimePicker] rather than inside it because that control owns an hour
 * and a minute under one value, and a single label over the pair would name the hour and quietly
 * ignore the minute.
 */
@Composable
private fun LabelledTimePicker(
    label: String,
    minuteOfDay: Int,
    onMinuteChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AzkarSpacing.xs)) {
        Text(
            text = label,
            color = AzkarTheme.colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        AzkarTimePicker(
            minuteOfDay = minuteOfDay,
            onMinuteChange = onMinuteChange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@AzkarVariantsPreview
@Composable
internal fun ReminderScheduleCardPreview(
    @PreviewParameter(ReminderScheduleConfigProvider::class) config: ReminderQueueConfig,
) {
    ReminderScheduleCard(
        config = config,
        schedule = rememberPreviewReminderScheduleEditor(),
    )
}

internal class ReminderScheduleConfigProvider : PreviewParameterProvider<ReminderQueueConfig> {
    override val values =
        sequenceOf(
            ReminderQueueConfig(enabled = true, cadence = QueueCadence.CONTINUOUS),
            ReminderQueueConfig(enabled = false, cadence = QueueCadence.INTERVAL),
            ReminderQueueConfig(
                mode = QueueMode.RANDOM,
                cadence = QueueCadence.INTERVAL,
                activeDays =
                    setOf(
                        DayOfWeek.MONDAY,
                        DayOfWeek.TUESDAY,
                        DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY,
                        DayOfWeek.FRIDAY,
                    ),
                windowStartMinute = 9 * 60,
                windowEndMinute = 17 * 60,
                intervalMinutes = 30,
            ),
            ReminderQueueConfig(
                mode = QueueMode.WEIGHTED,
                cadence = QueueCadence.CONTINUOUS,
                activeDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
                intervalMinutes = 45,
                defaultDropChance = 25,
            ),
        )
}

@AzkarVariantsPreview
@Composable
internal fun ReminderScheduleCardCompactPreview() {
    Column(modifier = Modifier.width(430.dp)) {
        ReminderScheduleCard(
            config =
                ReminderQueueConfig(
                    cadence = QueueCadence.INTERVAL,
                    activeDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                    windowStartMinute = 9 * 60,
                    windowEndMinute = 17 * 60,
                ),
            schedule = rememberPreviewReminderScheduleEditor(),
        )
    }
}

@AzkarVariantsPreview
@Composable
internal fun ReminderScheduleCardArabicPreview() {
    Column(modifier = Modifier.width(520.dp)) {
        ReminderScheduleCard(
            config = ReminderQueueConfig(cadence = QueueCadence.INTERVAL, windowStartMinute = 5 * 60),
            schedule = rememberPreviewReminderScheduleEditor(),
        )
    }
}
