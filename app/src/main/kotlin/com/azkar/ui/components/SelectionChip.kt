package com.azkar.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.ui.theme.AzkarExpressive
import com.azkar.ui.theme.AzkarTheme

/**
 * `.library-filter-chip` / `.library-dialog-toggle` — pill used for view modes and toggles.
 *
 * Material 3's [FilterChip] is the right control for this, but only its *selected* colour is worth
 * taking. Unselected, this pill is a label sitting on the page, and Material's default gives an
 * unselected chip a `ColorScheme.surfaceVariant` fill — a grey lozenge on a white toolbar, which
 * turns a row of quiet toggles into a row of buttons. So the unselected fill is set back to
 * transparent and only `AzkarColors.highlight` is allowed to say "this one is on".
 */
@Composable
fun PillToggle(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    AzkarFilterChip(text, selected, onClick, modifier, leadingIcon, solid = false)
}

/**
 * `.library-tab-chip` — a solid "selected" pill used by the library filter row.
 *
 * [PillToggle] only tints its background, which reads as a hover affordance. The tab pills above
 * a data table need the chosen one to be unmistakable, so the selected state fills with the theme
 * primary colour and flips to its on-primary colour, while the rest stay quiet.
 *
 * [PillToggle] sets [solid] to false for the quieter selection treatment.
 */
@Composable
fun AzkarFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    solid: Boolean = true,
) {
    val colors = AzkarTheme.colors
    val selectedText = if (solid) colors.onPrimary else colors.primary
    val solidFill = if (colors.isDark) colors.primary else colors.primaryStrong
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shapes = AzkarExpressive.chipShapes,
        label = {
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon =
            leadingIcon?.let {
                {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                    )
                }
            },
        colors =
            FilterChipDefaults.filterChipColors(
                containerColor = Color.Transparent,
                labelColor = colors.textSecondary,
                iconColor = colors.textSecondary,
                selectedContainerColor = if (solid) solidFill else colors.highlight,
                selectedLabelColor = selectedText,
                selectedLeadingIconColor = selectedText,
            ),
    )
}
