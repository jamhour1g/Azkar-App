package com.azkar.ui.components

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionsActionCancel
import com.azkar.generated.resources.collectionsActionStepBack
import com.azkar.generated.resources.collectionsDialogClose
import com.azkar.ui.theme.AzkarShapes
import com.azkar.ui.theme.AzkarTheme
import org.jetbrains.compose.resources.stringResource

/** Request focus only when this field enters the composition, never on each edit. */
@Composable
internal fun Modifier.dialogInitialFocus(): Modifier {
    val requester = remember { FocusRequester() }
    LaunchedEffect(requester) { requester.requestFocus() }
    return focusRequester(requester)
}

/** Limit each panel to its own preferred width, retaining a gutter on small desktop windows. */
@Composable
internal fun AzkarDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.padding(12.dp).onPreviewKeyEvent { event ->
                if (event.key != Key.Escape) return@onPreviewKeyEvent false
                // Consume both halves so the focused text field cannot swallow Escape or dismiss twice.
                if (event.type == KeyEventType.KeyUp) onDismissRequest()
                true
            },
        ) { content() }
    }
}

/** Reserve space for the heading and actions before measuring the scrollable form. */
@Composable
internal fun DialogFrame(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    width: Dp = 520.dp,
    subtitle: String? = null,
    onDismiss: (() -> Unit)? = null,
    step: DialogStep? = null,
    destructive: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
    scrollBody: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    AzkarDialogSurface(modifier.width(width).heightIn(max = 700.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = LocalDensity.current.fontScale
            val compact = maxHeight < 460.dp * scale || maxWidth < 300.dp * scale
            val showIcon = maxWidth >= 235.dp * scale
            val gap = if (compact) 10.dp else 16.dp
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                DialogHeading(
                    title = title,
                    icon = icon,
                    subtitle = subtitle.takeUnless { compact },
                    onDismiss = onDismiss,
                    destructive = destructive,
                    showIcon = showIcon,
                    compact = compact,
                )
                if (step != null) StepProgress(step)
                key(step) {
                    DialogBody(Modifier.weight(1f, fill = false), scrollBody) {
                        if (compact && !subtitle.isNullOrBlank()) {
                            DialogSubtitle(subtitle, Modifier.padding(bottom = gap))
                        }
                        content()
                    }
                }
                if (actions != null) {
                    HorizontalDivider(color = AzkarTheme.colors.border)
                    actions()
                }
            }
        }
    }
}

@Composable
private fun DialogBody(
    modifier: Modifier,
    scrollable: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!scrollable) {
        Column(modifier.fillMaxWidth(), content = content)
        return
    }
    val scroll = rememberScrollState()
    Box(modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(scroll), content = content)
        Box(Modifier.matchParentSize().offset(x = 12.dp), contentAlignment = Alignment.CenterEnd) {
            VerticalScrollbar(adapter = rememberScrollbarAdapter(scroll))
        }
    }
}

@Composable
private fun DialogSubtitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, color = AzkarTheme.colors.textSecondary, fontSize = 13.sp, lineHeight = 20.sp)
}

@Composable
internal fun DialogHeading(
    title: String,
    icon: ImageVector,
    subtitle: String? = null,
    onDismiss: (() -> Unit)? = null,
    destructive: Boolean = false,
    showIcon: Boolean = true,
    compact: Boolean = false,
) {
    val colors = AzkarTheme.colors
    val tint = if (destructive) colors.dialogValidation else colors.primaryStrong
    val header =
        if (compact) {
            Modifier
        } else {
            Modifier.background(tint.copy(alpha = 0.065f), AzkarShapes.medium).padding(12.dp)
        }
    Row(
        modifier = Modifier.fillMaxWidth().then(header),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showIcon) {
            Box(
                Modifier.size(if (compact) 36.dp else 44.dp).background(tint.copy(alpha = 0.13f), AzkarShapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                modifier = Modifier.semantics { heading() },
                color = colors.textPrimary,
                fontSize = if (compact) 18.sp else 20.sp,
                lineHeight = if (compact) 25.sp else 28.sp,
                fontWeight = FontWeight.Bold,
            )
            if (!subtitle.isNullOrBlank()) {
                DialogSubtitle(subtitle)
            }
        }
        if (onDismiss != null) {
            TooltipIconActionButton(
                icon = ActionIcons.dismiss,
                tooltip = stringResource(Res.string.collectionsDialogClose),
                onClick = onDismiss,
                tint = colors.textSecondary,
            )
        }
    }
}

/** Keep the primary action at the reading end even when long labels need a second row. */
@Composable
internal fun DialogButtons(
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    enabled: Boolean = true,
    onBack: (() -> Unit)? = null,
    confirmIcon: ImageVector? = null,
    focusConfirm: Boolean = false,
    destructive: Boolean = false,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SecondaryButton(
            text = stringResource(Res.string.collectionsActionCancel),
            onClick = onDismiss,
            modifier = if (destructive) Modifier.dialogInitialFocus() else Modifier,
        )
        if (onBack != null) {
            SecondaryButton(
                text = stringResource(Res.string.collectionsActionStepBack),
                leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack,
            )
        }
        PrimaryButton(
            text = confirmLabel,
            modifier = if (focusConfirm && !destructive) Modifier.dialogInitialFocus() else Modifier,
            onClick = onConfirm,
            enabled = enabled,
            leadingIcon = confirmIcon,
            destructive = destructive,
        )
    }
}

@Composable
internal fun ConfirmAction(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    icon: ImageVector = ActionIcons.delete,
    note: String? = null,
) {
    DialogFrame(
        title = title,
        icon = icon,
        width = 460.dp,
        destructive = true,
        actions = { DialogButtons(confirmLabel, onDismiss, onConfirm, destructive = true) },
    ) {
        Text(message, color = AzkarTheme.colors.textPrimary, fontSize = 15.sp, lineHeight = 24.sp)
        if (note != null) {
            Text(
                note,
                color = AzkarTheme.colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
