package com.azkar.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.notificationPlacementBottomEnd
import com.azkar.generated.resources.notificationPlacementBottomStart
import com.azkar.generated.resources.notificationPlacementTopEnd
import com.azkar.generated.resources.notificationPlacementTopStart
import com.azkar.generated.resources.settingsStepperDecrease
import com.azkar.generated.resources.settingsStepperIncrease
import com.azkar.ui.library.AzkarDropdown
import com.azkar.ui.notifications.presentation.OverlayPlacement
import com.azkar.ui.theme.AzkarSpacing
import com.azkar.ui.theme.AzkarTheme
import org.jetbrains.compose.resources.stringResource
import java.text.NumberFormat

/**
 * Measure the control first. Keep a readable label column, or give both items their own line.
 * Measuring once preserves focus and edited values when a resize changes the arrangement.
 */
@Composable
internal fun SettingsRowLayout(
    modifier: Modifier = Modifier,
    control: (@Composable () -> Unit)?,
    label: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Box { label() }
            if (control != null) Box { control() }
        },
    ) { children, constraints ->
        val available = constraints.copy(minWidth = 0, minHeight = 0)
        val action = children.getOrNull(1)?.measure(available)
        val gap = AzkarSpacing.md.roundToPx()
        val inline = action != null && constraints.maxWidth - action.width - gap >= 184.sp.roundToPx()
        val labelWidth = if (inline) constraints.maxWidth - action.width - gap else constraints.maxWidth
        val copy = children.first().measure(available.copy(maxWidth = labelWidth))
        val height =
            when {
                action == null -> copy.height
                inline -> maxOf(copy.height, action.height)
                else -> copy.height + gap + action.height
            }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else copy.width + (action?.width ?: 0) + gap
        layout(width, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            copy.placeRelative(0, if (inline) (height - copy.height) / 2 else 0)
            action?.placeRelative(
                if (inline) width - action.width else 0,
                if (inline) (height - action.height) / 2 else copy.height + gap,
            )
        }
    }
}

/**
 * One labelled control, with room for a switch, a dropdown or a stepper on the trailing edge.
 *
 * The hint sits under the label rather than beside the control, so the row's leading edge stays a
 * single column of text however long the sentences get — which is what makes a list of these
 * scannable. The reminders screen put its explanation in a trailing `Text` instead, which grew the
 * row to three lines on exactly the rows where the explanation mattered.
 */
@Composable
fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit,
) {
    val colors = AzkarTheme.colors
    SettingsRowLayout(modifier = modifier.padding(vertical = 4.dp), control = trailing) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                color = if (enabled) colors.textPrimary else colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (hint != null) {
                Text(text = hint, color = colors.textSecondary, fontSize = 12.sp)
            }
        }
    }
}

/** A [SettingRow] whose trailing control is a dropdown, built on the app's [AzkarDropdown]. */
@Composable
fun <T> SelectRow(
    label: String,
    selected: T,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    fieldWidth: Dp = 210.dp,
    enabled: Boolean = true,
) {
    SettingRow(label = label, modifier = modifier, hint = hint, enabled = enabled) {
        AzkarDropdown(
            selected = selected,
            options = options,
            label = optionLabel,
            onSelect = onSelect,
            fieldWidth = fieldWidth,
            enabled = enabled,
        )
    }
}

/**
 * A bounded integer, as minus and plus rather than as a text field.
 *
 * Every one of these values has a hard range the settings already validate — a skip chance cannot
 * leave 0..100, the stack cannot leave 1..5 — so a field accepting free text can only ever show
 * something the settings will reject. Two buttons and a number cannot hold an invalid value at all,
 * and the reminders screen used to put one of these fields on every row of a list up to 150 long.
 */
@Composable
fun StepperRow(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    modifier: Modifier = Modifier,
    hint: String? = null,
    enabled: Boolean = true,
) {
    SettingRow(label = label, modifier = modifier, hint = hint, enabled = enabled) {
        StepperControl(value = value, onValueChange = onValueChange, range = range, enabled = enabled)
    }
}

/** Reserve room for three scaled digits while allowing longer localized values to grow. */
@Composable
fun StepperControl(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    enabled: Boolean = true,
) {
    val colors = AzkarTheme.colors
    val locale = AzkarTheme.locale
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AzkarSpacing.xs),
    ) {
        CircleIconButton(
            icon = Icons.Filled.Remove,
            contentDescription = stringResource(Res.string.settingsStepperDecrease),
            onClick = { onValueChange((value - 1).coerceIn(range)) },
            enabled = enabled && value > range.first,
        )
        Text(
            text = number.format(value),
            textAlign = TextAlign.Center,
            color = if (enabled) colors.textPrimary else colors.textSecondary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = with(LocalDensity.current) { 34.sp.toDp() }),
            maxLines = 1,
        )
        CircleIconButton(
            icon = Icons.Filled.Add,
            contentDescription = stringResource(Res.string.settingsStepperIncrease),
            onClick = { onValueChange((value + 1).coerceIn(range)) },
            enabled = enabled && value < range.last,
        )
    }
}

/** One line of quiet explanation under a control. */
@Composable
fun HintText(text: String) {
    Text(text = text, color = AzkarTheme.colors.textSecondary, fontSize = 12.sp)
}

/**
 * A header's way out, outlined rather than filled.
 *
 * Leaving a screen is the default outcome, not the thing the user came to do, so it does not get the
 * primary button's fill — the same reasoning as the library's "Back to dashboard" sitting in its empty
 * state rather than in the toolbar.
 */
@Composable
fun AzkarOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Box(
        modifier =
            modifier
                // The default shrink rather than the tint-only a large surface gets: this is a
                // button-sized outline, and its border is the whole reason it reads as one.
                .pressableClick(onClick = onClick)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * The overlay corner's name.
 *
 * Here rather than at the call site because the four names exist only to label a dropdown and every
 * other label on this page is a resource, and the day one screen inlines "Top end" in a `when` is the
 * day the Arabic translation is half a screen out of date.
 */
@Composable
fun placementLabel(placement: OverlayPlacement): String =
    stringResource(
        when (placement) {
            OverlayPlacement.TOP_START -> Res.string.notificationPlacementTopStart
            OverlayPlacement.TOP_END -> Res.string.notificationPlacementTopEnd
            OverlayPlacement.BOTTOM_START -> Res.string.notificationPlacementBottomStart
            OverlayPlacement.BOTTOM_END -> Res.string.notificationPlacementBottomEnd
        },
    )
