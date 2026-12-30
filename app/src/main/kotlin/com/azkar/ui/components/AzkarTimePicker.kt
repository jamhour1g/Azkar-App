package com.azkar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.TimePickerLayoutType
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.reminderManagerTimeExample
import com.azkar.generated.resources.reminderManagerTimePickerCancel
import com.azkar.generated.resources.reminderManagerTimePickerClock
import com.azkar.generated.resources.reminderManagerTimePickerConfirm
import com.azkar.generated.resources.reminderManagerTimePickerDial
import com.azkar.generated.resources.reminderManagerTimePickerTitle
import com.azkar.generated.resources.reminderManagerTimePickerToggleDisplay
import com.azkar.ui.notifications.activeDayLabel
import com.azkar.ui.theme.AzkarComponentVariantsPreview
import com.azkar.ui.theme.AzkarSpacing
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import org.jetbrains.compose.resources.stringResource
import java.time.DayOfWeek

/**
 * The days a schedule runs on, as seven toggles.
 *
 * Each day is independent rather than chosen from a list of presets — "daily" is all seven, "weekdays"
 * is Monday to Friday and anything else is a specific set — so a preset row would only be a second
 * spelling of combinations the chips already express, and would need its own state to stay in step
 * with them.
 *
 * Monday first, because [DayOfWeek.entries] is Monday first and the labels come from the caller.
 * A week that starts on Sunday in one control and Monday in the next is not a detail.
 *
 * @param dayLabel renders a day as the reader's language; a parameter rather than a resource lookup
 * so this control carries no knowledge of which screen is asking.
 */
@Composable
fun AzkarDayPicker(
    activeDays: Set<DayOfWeek>,
    onDayChange: (DayOfWeek, Boolean) -> Unit,
    dayLabel: @Composable (DayOfWeek) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            DayOfWeek.entries.forEach { day ->
                val active = day in activeDays
                AzkarFilterChip(
                    text = dayLabel(day),
                    selected = active,
                    onClick = { onDayChange(day, !active) },
                    enabled = enabled,
                )
            }
        },
    ) { measurables, constraints ->
        val gap = AzkarSpacing.xs.roundToPx()
        val days = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val rowWidth = days.sumOf { it.width } + gap * (days.size - 1)
        val cellWidth = days.maxOf { it.width }
        val cellHeight = days.maxOf { it.height }
        // If one row does not fit, use two balanced rows instead of leaving Sunday on its own.
        val columns =
            when {
                rowWidth <= constraints.maxWidth -> days.size
                else -> ((constraints.maxWidth + gap) / (cellWidth + gap)).coerceIn(1, 4)
            }
        val rows = (days.size + columns - 1) / columns
        val height = rows * cellHeight + gap * (rows - 1)
        layout(constraints.constrainWidth(rowWidth), constraints.constrainHeight(height)) {
            var start = 0
            repeat(rows) { row ->
                val count = days.size / rows + if (row < days.size % rows) 1 else 0
                var x = 0
                repeat(count) {
                    val day = days[start++]
                    day.placeRelative(x, row * (cellHeight + gap))
                    x += (if (rows == 1) day.width else cellWidth) + gap
                }
            }
        }
    }
}

/** Keep partial input while focused. Only valid times change the underlying schedule. */
@Composable
fun AzkarTimePicker(
    minuteOfDay: Int,
    onMinuteChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val locale = AzkarTheme.locale
    var draft by remember(locale, enabled) { mutableStateOf<String?>(null) }
    var dialOpen by remember(enabled) { mutableStateOf(false) }
    val formatted = AzkarClock.format(minuteOfDay, locale)
    val invalid = draft?.let { AzkarClock.parse(it) == null } == true
    AzkarOutlinedField(
        value = draft ?: formatted,
        onValueChange = { entered ->
            if (enabled) {
                draft = entered
                AzkarClock.parse(entered)?.let(onMinuteChange)
            }
        },
        placeholder = formatted,
        modifier = modifier.onFocusChanged { if (!it.isFocused) draft = null },
        enabled = enabled,
        isError = invalid,
        supportingText = if (invalid) stringResource(Res.string.reminderManagerTimeExample, formatted) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        trailingContent = {
            TooltipIconActionButton(
                icon = AzkarIcons.Clock,
                tooltip = stringResource(Res.string.reminderManagerTimePickerClock),
                onClick = { dialOpen = true },
                enabled = enabled,
            )
        },
    )

    if (dialOpen && enabled) {
        AzkarTimePickerDialog(
            minuteOfDay = minuteOfDay,
            onConfirm = {
                onMinuteChange(it)
                dialOpen = false
                draft = null
            },
            onDismiss = { dialOpen = false },
        )
    }
}

/** The clock and keyboard share one draft. Only the confirmation button commits it. */
@Composable
private fun AzkarTimePickerDialog(
    minuteOfDay: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
    initialMode: TimePickerDisplayMode = TimePickerDisplayMode.Picker,
) {
    val state =
        rememberTimePickerState(
            initialHour = (minuteOfDay / MINUTES_IN_HOUR).coerceIn(0, HOURS_IN_DAY - 1),
            (minuteOfDay % MINUTES_IN_HOUR).coerceIn(0, MINUTES_IN_HOUR - 1),
            false,
        )
    var displayMode by remember(initialMode) { mutableStateOf(initialMode) }

    AzkarDialog(onDismissRequest = onDismiss) {
        val typing = displayMode == TimePickerDisplayMode.Input
        DialogFrame(
            title = stringResource(Res.string.reminderManagerTimePickerTitle),
            icon = AzkarIcons.Clock,
            width = 460.dp,
            scrollBody = false,
            actions = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    ClockModeToggle(typing) {
                        displayMode = if (typing) TimePickerDisplayMode.Picker else TimePickerDisplayMode.Input
                    }
                    SecondaryButton(
                        text = stringResource(Res.string.reminderManagerTimePickerCancel),
                        onClick = onDismiss,
                    )
                    PrimaryButton(
                        text = stringResource(Res.string.reminderManagerTimePickerConfirm),
                        onClick = { onConfirm(state.hour * MINUTES_IN_HOUR + state.minute) },
                    )
                }
            },
        ) {
            ClockFace(state, typing)
        }
    }
}

@Composable
private fun ClockModeToggle(
    typing: Boolean,
    onClick: () -> Unit,
) {
    val label =
        stringResource(
            if (typing) Res.string.reminderManagerTimePickerDial else Res.string.reminderManagerTimePickerToggleDisplay,
        )
    if (LocalDensity.current.fontScale > 1.2f) {
        TooltipIconActionButton(
            icon = if (typing) AzkarIcons.Clock else Icons.Filled.Keyboard,
            tooltip = label,
            onClick = onClick,
            tint = AzkarTheme.colors.primaryStrong,
        )
    } else {
        TextButton(onClick = onClick) { Text(label, color = AzkarTheme.colors.primaryStrong) }
    }
}

@Composable
private fun ClockFace(
    state: TimePickerState,
    typing: Boolean,
) {
    // Material's hour and minute cells have fixed dimensions. Enlarge them together with their
    // digits, within the width available for the dial and period selector.
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val available = if (typing) maxWidth / 300.dp else minOf(maxWidth / 300.dp, maxHeight / 396.dp)
        val zoom = minOf(density.fontScale.coerceIn(1f, 1.2f), available.coerceAtLeast(0.8f))
        val clockDensity = Density(density.density * zoom, density.fontScale.coerceAtMost(1f))
        Box(Modifier.verticalScroll(rememberScrollState())) {
            CompositionLocalProvider(LocalDensity provides clockDensity) {
                if (typing) {
                    TimeInput(state = state)
                } else {
                    TimePicker(state = state, layoutType = TimePickerLayoutType.Vertical)
                }
            }
        }
    }
}

private const val MINUTES_IN_HOUR = 60
private const val HOURS_IN_DAY = 24

@AzkarComponentVariantsPreview
@Composable
internal fun AzkarTimePickerPreview(
    @PreviewParameter(TimePickerPreviewStateProvider::class) state: TimePickerPreviewState,
) {
    AzkarTimePicker(minuteOfDay = state.minuteOfDay, onMinuteChange = {}, enabled = state.enabled)
}

internal data class TimePickerPreviewState(
    val minuteOfDay: Int,
    val enabled: Boolean = true,
)

internal class TimePickerPreviewStateProvider : PreviewParameterProvider<TimePickerPreviewState> {
    override val values =
        sequenceOf(
            TimePickerPreviewState(minuteOfDay = 8 * 60 + 30),
            TimePickerPreviewState(minuteOfDay = 23 * 60 + 45),
            TimePickerPreviewState(minuteOfDay = 8 * 60 + 30, enabled = false),
        )
}

@AzkarVariantsPreview
@Composable
internal fun AzkarTimePickerDialogPreview() {
    AzkarTimePickerDialog(
        minuteOfDay = 8 * 60 + 30,
        onConfirm = {},
        onDismiss = {},
    )
}

@AzkarVariantsPreview
@Composable
internal fun AzkarTimeInputDialogPreview() {
    AzkarTimePickerDialog(
        minuteOfDay = 23 * 60 + 45,
        onConfirm = {},
        onDismiss = {},
        initialMode = TimePickerDisplayMode.Input,
    )
}

@AzkarVariantsPreview
@Composable
internal fun AzkarDayPickerPreview() {
    Column(
        modifier = Modifier.width(420.dp),
        verticalArrangement = Arrangement.spacedBy(AzkarSpacing.md),
    ) {
        AzkarDayPicker(
            activeDays = emptySet(),
            onDayChange = { _, _ -> },
            dayLabel = ::activeDayLabel,
        )
        AzkarDayPicker(
            activeDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            onDayChange = { _, _ -> },
            dayLabel = ::activeDayLabel,
        )
        AzkarDayPicker(
            activeDays = DayOfWeek.entries.toSet(),
            onDayChange = { _, _ -> },
            dayLabel = ::activeDayLabel,
        )
        AzkarDayPicker(
            activeDays = DayOfWeek.entries.toSet(),
            onDayChange = { _, _ -> },
            dayLabel = ::activeDayLabel,
            enabled = false,
        )
    }
}
