package com.azkar.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionsToastTitle
import com.azkar.generated.resources.libraryActionCopyCopied
import com.azkar.generated.resources.libraryMissingText
import com.azkar.ui.shell.NotificationPriority
import com.azkar.ui.shell.ShowToast
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.awt.datatransfer.StringSelection

/** Writes plain text through Compose's suspendable clipboard API on the desktop host. */
@OptIn(ExperimentalComposeUiApi::class)
internal suspend fun Clipboard.setPlainText(text: String) {
    setClipEntry(ClipEntry(StringSelection(text)))
}

/** Share feedback across search, collection tiles, reading and recitation. */
@Composable
internal fun passageCopyAction(showToast: ShowToast): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope { CoroutineName("CopyPassage") }
    val title = stringResource(Res.string.collectionsToastTitle)
    val copied = stringResource(Res.string.libraryActionCopyCopied)
    val missing = stringResource(Res.string.libraryMissingText)
    return { text ->
        if (text.isBlank()) {
            showToast(title, missing, NotificationPriority.LOW)
        } else {
            scope.launch {
                clipboard.setPlainText(text)
                showToast(title, copied, NotificationPriority.LOW)
            }
        }
    }
}
