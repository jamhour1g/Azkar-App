package com.azkar.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.model.Remembrance
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.remembranceEditorArabicLabel
import com.azkar.generated.resources.remembranceEditorArabicPlaceholder
import com.azkar.generated.resources.remembranceEditorArabicRequired
import com.azkar.generated.resources.remembranceEditorEnglishLabel
import com.azkar.generated.resources.remembranceEditorEnglishPlaceholder
import com.azkar.generated.resources.remembranceEditorSave
import com.azkar.generated.resources.remembranceEditorTitle
import com.azkar.generated.resources.remembranceEditorTranslationHelp
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarDialog
import com.azkar.ui.components.AzkarOutlinedField
import com.azkar.ui.components.DialogButtons
import com.azkar.ui.components.DialogFrame
import com.azkar.ui.components.dialogInitialFocus
import com.azkar.ui.library.data.CollectionPresenter
import com.azkar.ui.library.data.textIn
import com.azkar.ui.theme.AzkarTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Lets the user correct what a remembrance says.
 *
 * Two boxes and no more: the Arabic, and the English beside it. That is deliberately the whole scope
 * — attribution, the narrator's chain and the grading are not things this dialog should let anyone
 * rewrite, because correcting a typo in a passage and rewriting where it came from are different
 * acts with different consequences for the reader, and a user fixing a transcription error has no
 * business being offered the second one.
 *
 * The English box is optional, and blank means *leave it alone* rather than *empty it*. A user who
 * fixes the Arabic has not said the English was wrong, and an editor that silently deleted a
 * translation they never touched would be worse than one that refused to open.
 *
 * Seeded from the live remembrance rather than from a draft object the caller maintains, because the
 * dialog has exactly one thing to edit and a second copy of it would only be a second thing to fall
 * out of date.
 */
@Composable
internal fun RemembranceEditorDialog(
    remembrance: Remembrance,
    onDismiss: () -> Unit,
    onConfirm: (arabic: String, english: String?) -> Unit,
) {
    AzkarDialog(onDismissRequest = onDismiss) {
        RemembranceEditorContent(remembrance, onDismiss, onConfirm)
    }
}

/** The production editor pane without its native window host, for previews and screenshot tests. */
@Composable
internal fun RemembranceEditorContent(
    remembrance: Remembrance,
    onDismiss: () -> Unit,
    onConfirm: (arabic: String, english: String?) -> Unit,
) {
    val colors = AzkarTheme.colors
    val draft =
        remember(remembrance.id) {
            Draft(
                arabic = remembrance.textIn(CollectionPresenter.ARABIC_LOCALE),
                english = remembrance.textIn(CollectionPresenter.ENGLISH_LOCALE),
            )
        }
    DialogFrame(
        title = stringResource(Res.string.remembranceEditorTitle),
        icon = ActionIcons.edit,
        onDismiss = onDismiss,
        width = 600.dp,
        modifier = Modifier.testTag("remembrance-editor-dialog"),
        actions = {
            DialogButtons(
                confirmLabel = stringResource(Res.string.remembranceEditorSave),
                onDismiss = onDismiss,
                onConfirm = {
                    if (draft.submit()) onConfirm(draft.arabic.trim(), draft.submittedEnglish)
                },
            )
        },
    ) {
        EditorField(
            value = draft.arabic,
            onValueChange = draft::typeArabic,
            spec = arabicBoxSpec(),
            initialFocus = true,
        )
        if (draft.arabicRejected) {
            ValidationNote(stringResource(Res.string.remembranceEditorArabicRequired))
        }
        Spacer(Modifier.height(12.dp))
        EditorField(
            value = draft.english,
            onValueChange = draft::typeEnglish,
            spec = englishBoxSpec(),
        )
        Text(
            text = stringResource(Res.string.remembranceEditorTranslationHelp),
            color = colors.textSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Immutable
private data class EditorBoxSpec(
    val label: String,
    val placeholder: String,
    val minHeight: Dp,
    val direction: LayoutDirection,
)

/**
 * The Arabic box's fixed furniture, read once per composition.
 *
 * [EditorBoxSpec.direction] is stated here rather than inferred from the text because these two boxes
 * are the one pair in the app whose language is known before anything is typed. Inferring would get an
 * empty box wrong, and a box nobody has typed into is exactly when the caret has to be in the right
 * place — which is the whole point of the setting.
 */
@Composable
private fun arabicBoxSpec(): EditorBoxSpec =
    EditorBoxSpec(
        label = stringResource(Res.string.remembranceEditorArabicLabel),
        placeholder = stringResource(Res.string.remembranceEditorArabicPlaceholder),
        minHeight = EDITOR_ARABIC_HEIGHT,
        direction = LayoutDirection.Rtl,
    )

/** The English box's [arabicBoxSpec] counterpart. */
@Composable
private fun englishBoxSpec(): EditorBoxSpec =
    EditorBoxSpec(
        label = stringResource(Res.string.remembranceEditorEnglishLabel),
        placeholder = stringResource(Res.string.remembranceEditorEnglishPlaceholder),
        minHeight = EDITOR_ENGLISH_HEIGHT,
        direction = LayoutDirection.Ltr,
    )

/**
 * One labelled box, and the label above it.
 *
 * A pair because the two boxes differ only in their draft slot and their [EditorBoxSpec]: splitting them
 * into 2 near-identical composables would mean the placeholder, the multiline setting and the width had
 * to be kept in step by hand, and there is nothing in either that the other should not have.
 */
@Composable
private fun EditorField(
    value: String,
    onValueChange: (String) -> Unit,
    spec: EditorBoxSpec,
    initialFocus: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        FieldLabel(spec.label)
        AzkarOutlinedField(
            value = value,
            onValueChange = onValueChange,
            placeholder = spec.placeholder,
            modifier = if (initialFocus) Modifier.fillMaxWidth().dialogInitialFocus() else Modifier.fillMaxWidth(),
            singleLine = false,
            minHeight = spec.minHeight,
            textDirection = spec.direction,
        )
    }
}

/**
 * The two boxes, held for the life of one dialog.
 *
 * A class rather than two remembered strings so that [submit] and the validation rule cannot drift
 * apart: there is one place that decides whether the dialog may close, and it is the same place that
 * decides what it closes with.
 *
 * The properties are snapshot state rather than plain fields, and that is load-bearing rather than
 * stylistic: [arabicRejected] is read while the dialog composes, so a plain `var` holding it would
 * never invalidate the composition and the note underneath the box would silently never appear. The
 * same would be true of the boxes themselves — a keystroke would rewrite the draft without the field
 * being told, and the two would drift apart.
 */
private class Draft(
    arabic: String,
    english: String,
) {
    var arabic: String by mutableStateOf(arabic)
        private set

    var english: String by mutableStateOf(english)
        private set

    private var submitted by mutableStateOf(false)

    fun typeArabic(text: String) {
        arabic = text
    }

    fun typeEnglish(text: String) {
        english = text
    }

    /**
     * Whether to scold the user about an empty Arabic box.
     *
     * Only after they have tried to save. Before that the box is simply empty, and a red line under a
     * field nobody has finished typing in is the dialog telling the user off for a first keystroke.
     */
    val arabicRejected: Boolean
        get() = submitted && arabic.isBlank()

    /**
     * The English to write, or `null` to write nothing at all.
     *
     * `null` is the instruction *keep what is there*, which is why [com.azkar.ui.library.data.withTexts] treats it
     * as different from an empty string: a blank box is silence about the translation, not a request
     * to delete one the user may have spent time on.
     */
    val submittedEnglish: String?
        get() = english.ifBlank { null }

    /** The Arabic may not be blank: an empty passage is not a shorter one. */
    fun submit(): Boolean {
        submitted = true
        return arabic.isNotBlank()
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        color = AzkarTheme.colors.textSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 5.dp),
    )
}

@Composable
private fun ValidationNote(text: String) {
    Text(
        text = text,
        color = AzkarTheme.colors.dialogValidation,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 5.dp),
    )
}

// ---- metrics --------------------------------------------------------------------------------------

/** Tall enough to judge a paragraph of Arabic against, without pushing the dialog off a short window. */
private val EDITOR_ARABIC_HEIGHT = 96.dp

/** The translation is a sentence rather than a passage, and gets a box to match. */
private val EDITOR_ENGLISH_HEIGHT = 72.dp
