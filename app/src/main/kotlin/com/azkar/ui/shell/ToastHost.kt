package com.azkar.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.generated.resources.*
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.updateAvailableMessage
import com.azkar.generated.resources.updateAvailableTitle
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.TooltipIconButton
import com.azkar.ui.preview.previewAzkarAppState
import com.azkar.ui.theme.AzkarColors
import com.azkar.ui.theme.AzkarMotion
import com.azkar.ui.theme.AzkarPreview
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.fadeThroughEnter
import com.azkar.ui.theme.fadeThroughExit
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

/** Signature every screen uses to raise a `.library-toast`, owned by the shell. */
typealias ShowToast = (title: String, message: String, priority: NotificationPriority) -> Unit

/**
 * `.library-toast` — Compose replacement for the JavaFX popup stack built by
 * `LibraryOverlaySupport.showNotificationPopup`. The original positioned itself at the
 * bottom-leading corner (x + 40) in RTL and the bottom-trailing corner (x + width - 360)
 * in LTR, and auto-hid after six seconds via `popupDismissExecutor`; the dismissal timer now
 * lives in [rememberToastController].
 */
@Composable
fun ToastHost(
    state: AzkarAppState,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        if (state.toasts.isEmpty()) return@Box
        Column(
            modifier =
                Modifier
                    .padding(20.dp)
                    .widthIn(max = 360.dp)
                    .verticalScroll(rememberScrollState(), reverseScrolling = true),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.toasts.forEach { toast ->
                key(toast.id) { ToastCard(toast = toast, state = state) }
            }
        }
    }
}

@Composable
private fun ToastCard(
    toast: ToastMessage,
    state: AzkarAppState,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    val gradient = toast.priority.toastGradient(colors)
    val borderColor =
        when (toast.priority) {
            NotificationPriority.HIGH -> colors.toastHighStart
            NotificationPriority.MEDIUM -> colors.toastMediumStart
            NotificationPriority.LOW -> colors.toastLowStart
        }
    // Owned by the shell rather than remembered here: [AzkarAppState.dismissToast] has to reach it
    // from the controller's timer, six seconds away and with no access to this composition.
    val visibility =
        state.toastVisibility.getOrPut(toast.id) {
            MutableTransitionState(false).apply { targetState = true }
        }
    // Outside [AnimatedVisibility] on purpose: the content is torn down as soon as the exit ends,
    // which would dispose this and leave the toast in the shell's list forever. Waiting out the exit
    // on the clock rather than on a transition callback is exact here because the exit below is the
    // one and only animation this card has, and its duration is a constant.
    LaunchedEffect(toast.id, visibility.targetState) {
        if (visibility.targetState) return@LaunchedEffect
        delay(AzkarMotion.OVERLAY.toLong().milliseconds)
        state.retireToast(toast.id)
    }

    AnimatedVisibility(
        visibleState = visibility,
        // The exit was missing entirely while `visible = true` was hard-coded, so a toast blinked out
        // of existence the moment its six seconds ran out instead of leaving. Both halves now come
        // from the shared pair, which also shortens the entry from half the card's own height to a
        // quarter: a toast is pinned under the header, and sliding it its full half-height reads as
        // being thrown at the screen rather than set down on it.
        enter = fadeThroughEnter(),
        exit = fadeThroughExit(),
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(16.dp)
        Row(
            modifier =
                Modifier
                    .width(360.dp)
                    .clip(shape)
                    .background(gradient)
                    .border(1.dp, borderColor, shape)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .then(
                        toast.onClick?.let { action ->
                            Modifier.clickable {
                                action()
                                state.dismissToast(toast.id)
                            }
                        } ?: Modifier,
                    ).padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToastCopy(toast, modifier = Modifier.weight(1f))
            TooltipIconButton(
                icon = ActionIcons.dismiss,
                tooltip = stringResource(Res.string.notificationDismiss),
                onClick = { state.dismissToast(toast.id) },
                buttonSize = 32.dp,
                iconSize = 16.dp,
            )
        }
    }
}

@Composable
private fun ToastCopy(
    toast: ToastMessage,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = toast.title,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = toast.message.ifBlank { stringResource(Res.string.toastMessageFallback) },
            color = colors.textSecondary,
            fontSize = 13.sp,
            lineHeight = 20.sp,
        )
    }
}

@AzkarPreview
@Composable
internal fun UpdateAvailableToastPreview() {
    ToastCard(
        toast =
            ToastMessage(
                id = 1L,
                title = stringResource(Res.string.updateAvailableTitle),
                message = stringResource(Res.string.updateAvailableMessage, "0.1.2-beta.24"),
                priority = NotificationPriority.HIGH,
                onClick = {},
            ),
        state = remember { previewAzkarAppState() },
        modifier = Modifier.width(320.dp).padding(16.dp),
    )
}

private fun NotificationPriority.toastGradient(colors: AzkarColors): Brush =
    Brush.linearGradient(
        colors =
            when (this) {
                NotificationPriority.HIGH -> listOf(colors.toastHighStart, colors.toastHighEnd)
                NotificationPriority.MEDIUM -> listOf(colors.toastMediumStart, colors.toastMediumEnd)
                NotificationPriority.LOW -> listOf(colors.toastLowStart, colors.toastLowEnd)
            },
    )
