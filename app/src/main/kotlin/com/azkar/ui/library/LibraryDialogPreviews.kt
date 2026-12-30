package com.azkar.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.domain.notifications.ReminderQueueProgress
import com.azkar.ui.notifications.QueueReading
import com.azkar.ui.preview.previewLibraryRemembrances
import com.azkar.ui.preview.previewRemembrance
import com.azkar.ui.preview.previewReminders
import com.azkar.ui.preview.rememberPreviewCatalogue
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview

@AzkarVariantsPreview
@Composable
internal fun AddRemembrancesDialogPreview() {
    val catalogue = rememberPreviewCatalogue(includeEmptyCollection = true)
    val detail = rememberCollectionDetailState(catalogue, 13L, remember { previewReminders() })
    LaunchedEffect(detail) {
        catalogue.loadLabels()
        catalogue.loadData()
        detail.addPicker.open()
        detail.addPicker.toggleSelection(101L)
    }
    AddRemembrancesDialog(detail)
}

@AzkarVariantsPreview
@Composable
internal fun RemembranceEditorDialogPreview() {
    RemembranceEditorDialog(
        remembrance = previewRemembrance(101L),
        onDismiss = {},
        onConfirm = { _, _ -> },
    )
}

@AzkarVariantsPreview
@Composable
internal fun ConfirmProgressResetDialogPreview() {
    ConfirmProgressResetDialog(onDismiss = {}, onConfirm = {})
}

@AzkarVariantsPreview
@Composable
internal fun ConfirmRemovalDialogPreview() {
    ConfirmRemovalDialog(count = 3, onDismiss = {}, onConfirm = {})
}

@AzkarVariantsPreview
@Composable
internal fun ConfirmDeleteRemembranceDialogPreview() {
    ConfirmDeleteRemembranceDialog(onDismiss = {}, onConfirm = {})
}

@AzkarVariantsPreview
@Composable
internal fun LibraryQueueDialogPreview() {
    val passages = previewLibraryRemembrances()
    LibraryQueuePreviewDialog(
        config = ReminderQueueConfig(),
        progress = ReminderQueueProgress(),
        reading = QueueReading(passages.mapNotNull { it.id }, passages),
        uiLocale = AzkarTheme.locale,
        onDismiss = {},
    )
}
