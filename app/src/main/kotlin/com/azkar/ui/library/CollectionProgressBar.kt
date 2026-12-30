package com.azkar.ui.library

import androidx.compose.runtime.Composable
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionDetailActionResetProgress
import com.azkar.generated.resources.collectionDetailResetConfirmBody
import com.azkar.generated.resources.collectionDetailResetConfirmTitle
import com.azkar.generated.resources.readingTimeHours
import com.azkar.generated.resources.readingTimeHoursMinutes
import com.azkar.generated.resources.readingTimeMinutes
import com.azkar.generated.resources.readingTimeUnderMinute
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarDialog
import com.azkar.ui.components.ConfirmAction
import org.jetbrains.compose.resources.stringResource
import java.time.Duration

/*
 * The progress strip on a collection page, and the confirmation that clears it.
 *
 * The strip itself is [MemberProgress] on [CollectionMemberToolbar] now. It used to live here as a
 * bordered card between the toolbar and the members, which put a box, two gaps and a second
 * Start/Resume button between the reader and the first passage — and the band above had to give up
 * the corner it printed the same count in, because a page that says "0 of 61" twice is a page that
 * has lost track of which one is the answer.
 *
 * What stayed is what the strip could not carry: the dialog. Reset is the one action on this page
 * that cannot be undone from anywhere else, and it is one tap from a row of controls, so it asks
 * first even though the data it touches is cheap to rebuild.
 */

/**
 * Renders [duration] the way a person would say it: hours and minutes when there are hours, whole
 * minutes otherwise, and a qualified "under a minute" rather than a misleading "0m".
 *
 * `internal` rather than private because the detail page prints the same figure in three places — the
 * hero's facts row, its toolbar's progress line, and the session header's own strip — and two
 * spellings of "5m" on one screen is exactly the sort of drift this file's comments keep complaining
 * about elsewhere.
 *
 * This file is named for the strip it used to contain. That strip is now [MemberProgress], on the
 * toolbar row, because a progress summary that owns a bordered card beneath the band is one more box
 * between the reader and the first passage; what stayed behind is the confirmation that clears those
 * counts and the one way the remaining time is spelled.
 */
@Composable
internal fun formatDuration(duration: Duration): String {
    val total = duration.toMinutes()
    val hours = total / 60
    val minutes = total % 60
    return when {
        total < 1 -> stringResource(Res.string.readingTimeUnderMinute)
        hours == 0L -> stringResource(Res.string.readingTimeMinutes, minutes)
        minutes == 0L -> stringResource(Res.string.readingTimeHours, hours)
        else -> stringResource(Res.string.readingTimeHoursMinutes, hours, minutes)
    }
}

/**
 * Asks before throwing the counts away.
 *
 * Reset is the one action on this page that cannot be undone from anywhere else, and it is reachable
 * in one tap from a progress bar that is itself one tap away — so it is confirmed even though the
 * data it touches is cheap to rebuild. The body says what survives, because "reset" could reasonably
 * be read as emptying the collection.
 */
@Composable
internal fun ConfirmProgressResetDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AzkarDialog(onDismissRequest = onDismiss) {
        ConfirmAction(
            title = stringResource(Res.string.collectionDetailResetConfirmTitle),
            message = stringResource(Res.string.collectionDetailResetConfirmBody),
            confirmLabel = stringResource(Res.string.collectionDetailActionResetProgress),
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            icon = ActionIcons.restart,
        )
    }
}
