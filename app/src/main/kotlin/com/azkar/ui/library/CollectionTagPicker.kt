package com.azkar.ui.library

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.model.impl.TagImpl
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionsActionAddTag
import com.azkar.generated.resources.collectionsDialogTagsClearAll
import com.azkar.generated.resources.collectionsDialogTagsLabel
import com.azkar.generated.resources.collectionsDialogTagsNewPlaceholder
import com.azkar.generated.resources.collectionsDialogTagsNoMatch
import com.azkar.generated.resources.collectionsDialogTagsNone
import com.azkar.generated.resources.collectionsDialogTagsSearchPlaceholder
import com.azkar.generated.resources.collectionsSelectionCount
import com.azkar.i18n.ARABIC
import com.azkar.i18n.ENGLISH
import com.azkar.i18n.textDirectionOf
import com.azkar.ui.components.AzkarFilterChip
import com.azkar.ui.components.AzkarOutlinedField
import com.azkar.ui.components.SearchField
import com.azkar.ui.components.SecondaryButton
import com.azkar.ui.library.model.TagOption
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import com.azkar.ui.theme.LocalUiLocale
import com.azkar.ui.theme.isRtlLayout
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The selection, search, and new-tag field are available throughout the tags step. */
@Composable
internal fun TagPickerPanel(
    draft: TagDraftView,
    availableTags: List<TagOption>,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FieldLabel(text = stringResource(Res.string.collectionsDialogTagsLabel))
            Text(
                text = pluralStringResource(Res.plurals.collectionsSelectionCount, draft.tags.size, draft.tags.size),
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            if (draft.tags.isNotEmpty()) {
                TextButton(onClick = draft::clearTags) {
                    Text(stringResource(Res.string.collectionsDialogTagsClearAll), color = colors.primaryStrong)
                }
            }
        }
        if (availableTags.isNotEmpty() || draft.tags.isNotEmpty()) {
            SearchField(
                value = draft.tagQuery,
                onValueChange = draft::updateTagQuery,
                placeholder = stringResource(Res.string.collectionsDialogTagsSearchPlaceholder),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        TagChips(draft, draft.tagOptions(availableTags))
        HorizontalDivider(color = colors.border)
        NewTagRow(draft)
    }
}

@Composable
private fun TagChips(
    draft: TagDraftView,
    options: List<TagOption>,
) {
    if (options.isEmpty()) {
        Text(
            text =
                stringResource(
                    if (draft.tagQuery.isBlank()) {
                        Res.string.collectionsDialogTagsNone
                    } else {
                        Res.string.collectionsDialogTagsNoMatch
                    },
                ),
            color = AzkarTheme.colors.textSecondary,
            fontSize = 13.sp,
        )
        return
    }
    val scroll = rememberScrollState()
    Box {
        FlowRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 196.dp)
                    .verticalScroll(scroll)
                    .padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                val selected = draft.isTagSelected(option.value)
                AzkarFilterChip(
                    text = option.label,
                    selected = selected,
                    onClick = { draft.toggleTag(option.value) },
                    leadingIcon = Icons.Filled.Check.takeIf { selected },
                )
            }
        }
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            VerticalScrollbar(adapter = rememberScrollbarAdapter(scroll))
        }
    }
}

@Composable
private fun NewTagRow(draft: TagDraftView) {
    val ambient = if (isRtlLayout()) LayoutDirection.Rtl else LayoutDirection.Ltr
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AzkarOutlinedField(
            value = draft.newTagName,
            onValueChange = draft::updateNewTagName,
            placeholder = stringResource(Res.string.collectionsDialogTagsNewPlaceholder),
            modifier = Modifier.weight(1f),
            textDirection = textDirectionOf(draft.newTagName, ambient),
        )
        SecondaryButton(
            text = stringResource(Res.string.collectionsActionAddTag),
            onClick = { draft.addTag(draft.newTagName) },
            enabled = draft.newTagAcceptable,
            leadingIcon = Icons.Filled.Add,
        )
    }
}

@AzkarVariantsPreview
@Composable
internal fun TagPickerPanelPreview() {
    val draft = CollectionEditorDraft.create()
    draft.toggleTag("morning")
    draft.toggleTag("evening")
    TagPickerPanel(
        draft = draft,
        availableTags = previewTagOptions(),
        modifier = Modifier.width(520.dp),
    )
}

@AzkarVariantsPreview
@Composable
internal fun TagPickerPanelUnselectedPreview() {
    TagPickerPanel(
        draft = CollectionEditorDraft.create(),
        availableTags = previewTagOptions(),
        modifier = Modifier.width(520.dp),
    )
}

@AzkarVariantsPreview
@Composable
internal fun TagPickerPanelEmptyPreview() {
    TagPickerPanel(
        draft = CollectionEditorDraft.create(),
        availableTags = emptyList(),
        modifier = Modifier.width(520.dp),
    )
}

@Composable
internal fun previewTagOptions(): List<TagOption> {
    val locale = LocalUiLocale.current
    return previewTags.map { TagOption.of(it, locale) }
}

private val previewTags =
    listOf(
        TagImpl(
            name = "morning",
            translations = mapOf(ENGLISH to "Morning Azkar", ARABIC to "أذكار الصباح"),
        ),
        TagImpl(
            name = "evening",
            translations = mapOf(ENGLISH to "Evening Azkar", ARABIC to "أذكار المساء"),
        ),
        TagImpl(
            name = "prayer",
            translations = mapOf(ENGLISH to "Prayer", ARABIC to "الصلاة"),
        ),
        TagImpl(
            name = "travel",
            translations = mapOf(ENGLISH to "Travel Azkar", ARABIC to "أذكار السفر"),
        ),
        TagImpl(
            name = "sleep",
            translations = mapOf(ENGLISH to "Sleep", ARABIC to "النوم"),
        ),
        TagImpl(
            name = "food & drink",
            translations = mapOf(ENGLISH to "Food & Drink", ARABIC to "الطعام والشراب"),
        ),
    )
