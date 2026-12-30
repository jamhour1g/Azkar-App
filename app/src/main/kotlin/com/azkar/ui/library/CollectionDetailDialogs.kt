package com.azkar.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionDetailAdd
import com.azkar.generated.resources.collectionDetailAddPickerEmpty
import com.azkar.generated.resources.collectionDetailAddPickerHint
import com.azkar.generated.resources.collectionDetailAddPickerTitle
import com.azkar.generated.resources.collectionDetailDeleteRemembrance
import com.azkar.generated.resources.collectionDetailDeleteRemembranceBody
import com.azkar.generated.resources.collectionDetailDeleteRemembranceTitle
import com.azkar.generated.resources.collectionDetailRemove
import com.azkar.generated.resources.collectionDetailRemoveBody
import com.azkar.generated.resources.collectionDetailRemoveTitle
import com.azkar.generated.resources.collectionDetailSearchNoResultsTitle
import com.azkar.generated.resources.collectionDetailSelectAll
import com.azkar.generated.resources.collectionSelectMatches
import com.azkar.generated.resources.collectionsDialogTagsClearAll
import com.azkar.generated.resources.collectionsSearchRemembrances
import com.azkar.generated.resources.collectionsSelectionCount
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarCard
import com.azkar.ui.components.AzkarDialog
import com.azkar.ui.components.AzkarDialogSurface
import com.azkar.ui.components.AzkarFilterChip
import com.azkar.ui.components.ConfirmAction
import com.azkar.ui.components.DialogButtons
import com.azkar.ui.components.DialogHeading
import com.azkar.ui.components.SearchField
import com.azkar.ui.library.model.RemembranceTile
import com.azkar.ui.preview.previewRemembranceTile
import com.azkar.ui.theme.AzkarComponentVariantsPreview
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import com.azkar.ui.theme.CardSize
import com.azkar.ui.theme.passageFont
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * The dialogs this page raises over its grid: the add picker, the cover picker and the removal
 * confirmation.
 *
 * They live apart from the page body because they are the one part of it that has nothing to do with
 * layout — each is a self-contained surface over the whole window — and because keeping them here
 * leaves `CollectionDetailScreen` reading as the page it describes. All of them read their labels
 * from `CollectionDetailState` and decide for themselves whether they are open.
 */

/**
 * Multi-select over everything the collection does not already hold.
 *
 * Ticking a hundred azkar one at a time is how a shelf feature loses to a flat list, so this is a
 * picker with checkboxes rather than a stack of "add" buttons: the operation people actually want
 * is "put these twenty in there", not "add this one" twenty times.
 */
@Composable
internal fun AddRemembrancesDialog(detail: CollectionDetailState) {
    val picker = detail.addPicker
    AzkarDialog(onDismissRequest = picker::close) {
        AddRemembrancesContent(detail)
    }
}

/** The production dialog pane without its native window host, so previews and screenshot tests can compose it. */
@Composable
internal fun AddRemembrancesContent(detail: CollectionDetailState) {
    val picker = detail.addPicker
    AzkarDialogSurface(modifier = Modifier.width(680.dp).heightIn(max = 620.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxHeight < 430.dp * LocalDensity.current.fontScale
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
                PickerHeading(showSubtitle = !compact, onDismiss = picker::close)
                SearchField(
                    value = picker.query,
                    onValueChange = picker::onQueryChanged,
                    placeholder = stringResource(Res.string.collectionsSearchRemembrances),
                    modifier = Modifier.fillMaxWidth(),
                )
                key(picker.query) {
                    PickerResults(picker, Modifier.weight(1f))
                }
                HorizontalDivider(color = AzkarTheme.colors.border)
                DetailDialogActions(
                    confirmLabel = stringResource(Res.string.collectionDetailAdd),
                    confirmEnabled = picker.selected.isNotEmpty(),
                    onDismiss = picker::close,
                    onConfirm = picker::confirm,
                )
            }
        }
    }
}

/** What the picker is for, above its search box. */
@Composable
private fun PickerResults(
    picker: CollectionDetailAddPicker,
    modifier: Modifier,
) {
    val tiles = picker.tiles
    val list = rememberLazyListState()
    Box(modifier.fillMaxWidth()) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { PickerSelectionBar(picker, tiles) }
            if (tiles.isEmpty()) {
                item {
                    val empty =
                        if (picker.query.isBlank()) {
                            Res.string.collectionDetailAddPickerEmpty
                        } else {
                            Res.string.collectionDetailSearchNoResultsTitle
                        }
                    Text(stringResource(empty), color = AzkarTheme.colors.textSecondary, fontSize = 14.sp)
                }
            }
            items(items = tiles, key = { it.id }) { tile ->
                PickerRow(
                    tile = tile,
                    selected = tile.id in picker.selected,
                    onToggle = { picker.toggleSelection(tile.id) },
                )
            }
        }
        Box(Modifier.matchParentSize().offset(x = 12.dp), contentAlignment = Alignment.CenterEnd) {
            VerticalScrollbar(adapter = rememberScrollbarAdapter(list))
        }
    }
}

@Composable
internal fun PickerHeading(
    showSubtitle: Boolean = true,
    onDismiss: (() -> Unit)? = null,
) {
    DialogHeading(
        title = stringResource(Res.string.collectionDetailAddPickerTitle),
        subtitle = if (showSubtitle) stringResource(Res.string.collectionDetailAddPickerHint) else null,
        icon = ActionIcons.addMembers,
        compact = !showSubtitle,
        onDismiss = onDismiss,
    )
}

@AzkarComponentVariantsPreview
@Composable
internal fun PickerHeadingPreview() {
    PickerHeading()
}

/**
 * How many are ticked, and the two bulk actions.
 *
 * Both chips appear only when they would do something. A disabled chip still invites a click and
 * answers with nothing.
 */
@Composable
internal fun PickerSelectionBar(
    picker: CollectionDetailAddPicker,
    tiles: List<RemembranceTile>,
) {
    val selectedCount = picker.selected.size
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = pluralStringResource(Res.plurals.collectionsSelectionCount, selectedCount, selectedCount),
            color = AzkarTheme.colors.textSecondary,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (tiles.isNotEmpty()) {
            val allSelected = tiles.all { it.id in picker.selected }
            AzkarFilterChip(
                text =
                    stringResource(
                        if (picker.query.isBlank()) {
                            Res.string.collectionDetailSelectAll
                        } else {
                            Res.string.collectionSelectMatches
                        },
                    ),
                selected = allSelected,
                onClick = picker::selectAllCandidates,
                enabled = !allSelected,
            )
        }
        if (selectedCount > 0) {
            AzkarFilterChip(
                text = stringResource(Res.string.collectionsDialogTagsClearAll),
                selected = false,
                onClick = picker::clearSelection,
                leadingIcon = Icons.Filled.Close,
            )
        }
    }
}

/** One candidate row: a checkbox and enough of the remembrance to recognise it. */
@Composable
internal fun PickerRow(
    tile: RemembranceTile,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val colors = AzkarTheme.colors
    AzkarCard(
        modifier =
            Modifier.fillMaxWidth().toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() }),
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else BorderStroke(1.dp, colors.border),
        background = if (selected) colors.highlight else colors.cardBackground,
        size = CardSize.SM,
        shape = OptionShape,
        contentPadding = 10.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = selected, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tile.category,
                    color = colors.primaryStrong,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tile.primaryPreview,
                    fontFamily = passageFont(tile.primaryPreview),
                    lineHeight = 23.sp,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

@AzkarVariantsPreview
@Composable
internal fun PickerRowPreview() {
    Column(
        modifier = Modifier.width(520.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PickerRow(tile = previewRemembranceTile(), selected = false, onToggle = {})
        PickerRow(tile = previewRemembranceTile(id = 102L, isFavorite = true), selected = true, onToggle = {})
    }
}

// ---- confirmations ------------------------------------------------------------------------------------

@Composable
internal fun ConfirmRemovalDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AzkarDialog(onDismissRequest = onDismiss) {
        ConfirmRemovalContent(count, onDismiss, onConfirm)
    }
}

@Composable
internal fun ConfirmRemovalContent(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmAction(
        title = stringResource(Res.string.collectionDetailRemoveTitle),
        message = pluralStringResource(Res.plurals.collectionDetailRemoveBody, count, count),
        confirmLabel = stringResource(Res.string.collectionDetailRemove),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        icon = ActionIcons.removeFromCollection,
    )
}

@Composable
internal fun ConfirmDeleteRemembranceDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AzkarDialog(onDismissRequest = onDismiss) {
        ConfirmDeleteRemembranceContent(onDismiss, onConfirm)
    }
}

@Composable
internal fun ConfirmDeleteRemembranceContent(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmAction(
        title = stringResource(Res.string.collectionDetailDeleteRemembranceTitle),
        message = stringResource(Res.string.collectionDetailDeleteRemembranceBody),
        confirmLabel = stringResource(Res.string.collectionDetailDeleteRemembrance),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        icon = ActionIcons.delete,
    )
}

/** Cancel on the left, the one committing action on the right — the order every other dialog uses. */
@Composable
internal fun DetailDialogActions(
    confirmLabel: String,
    confirmEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DialogButtons(confirmLabel, onDismiss, onConfirm, enabled = confirmEnabled)
}

@AzkarVariantsPreview
@Composable
internal fun DetailDialogActionsPreview() {
    Column(
        modifier = Modifier.width(420.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DetailDialogActions(
            confirmLabel = stringResource(Res.string.collectionDetailAdd),
            confirmEnabled = true,
            onDismiss = {},
            onConfirm = {},
        )
        DetailDialogActions(
            confirmLabel = stringResource(Res.string.collectionDetailAdd),
            confirmEnabled = false,
            onDismiss = {},
            onConfirm = {},
        )
    }
}

// ---- plumbing -----------------------------------------------------------------------------------------

/** The option rows are their own shape so the confirmations read as one family of dialogs. */
internal val OptionShape = RoundedCornerShape(10.dp)
