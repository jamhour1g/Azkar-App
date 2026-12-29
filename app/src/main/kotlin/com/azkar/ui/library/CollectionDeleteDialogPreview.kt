package com.azkar.ui.library

import androidx.compose.runtime.Composable
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.previewMorningCollection
import com.azkar.ui.theme.AzkarVariantsPreview
import org.jetbrains.compose.resources.stringResource

@AzkarVariantsPreview
@Composable
internal fun ConfirmCollectionDeleteDialogPreview() {
    ConfirmCollectionDeleteDialog(
        name = stringResource(Res.string.previewMorningCollection),
        onDismiss = {},
        onConfirm = {},
    )
}
