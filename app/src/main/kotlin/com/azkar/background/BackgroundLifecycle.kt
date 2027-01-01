package com.azkar.background

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.azkar.ui.notifications.DesktopAudioPlayer
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.NotificationRuntime
import com.azkar.ui.notifications.presentation.OverlayNotificationPresenter
import com.azkar.updates.UpdateManager
import com.azkar.updates.UpdateStatus
import com.azkar.util.runCatchingCancellable
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

private val logger = KotlinLogging.logger {}

/** Keep the normal desktop alive until the scheduler has polled and all visible work has finished. */
@Composable
internal fun BackgroundLifecycle(
    visible: State<Boolean>,
    preferences: NotificationPreferencesRepository,
    runtime: NotificationRuntime,
    overlay: OverlayNotificationPresenter,
    shutdown: () -> Unit,
) {
    val enabled by preferences.background.enabled.collectAsState(initial = false)
    if (!enabled || visible.value) return
    // A missing service should cost one failed attempt per close, not a process every scheduler tick.
    var unavailable by remember { mutableStateOf(false) }
    val player = koinInject<DesktopAudioPlayer>()
    val updates = koinInject<UpdateManager>()
    val update by updates.status.collectAsState()
    val cards by overlay.notices.collectAsState()
    val after by runtime.lastPoll.collectAsState()
    val lastPoll = after
    val busy = cards.isNotEmpty() || update.preventsHandoff()
    if (unavailable || lastPoll == null || busy) return
    LaunchedEffect(lastPoll) {
        delay(2_000L)
        while (player.isPlaying) delay(500L)
        val started =
            runCatchingCancellable {
                BackgroundHelper.transfer(backgroundPlan(lastPoll, preferences)) {
                    enabled && !visible.value && runtime.lastPoll.value == lastPoll &&
                        desktopIdle(overlay, player, updates)
                }
            }.onFailure {
                logger.warn(it) { "Keeping the desktop scheduler active" }
            }.getOrDefault(false)
        if (started) {
            shutdown()
        } else if (runtime.lastPoll.value == lastPoll) {
            unavailable = true
        }
    }
}

private fun UpdateStatus.preventsHandoff(): Boolean =
    this is UpdateStatus.Downloading || this == UpdateStatus.Installing || this is UpdateStatus.ReadyToInstall

/** Recheck the live values after the helper starts, before committing to exit. */
private fun desktopIdle(
    overlay: OverlayNotificationPresenter,
    player: DesktopAudioPlayer,
    updates: UpdateManager,
): Boolean = overlay.notices.value.isEmpty() && !player.isPlaying && !updates.status.value.preventsHandoff()
