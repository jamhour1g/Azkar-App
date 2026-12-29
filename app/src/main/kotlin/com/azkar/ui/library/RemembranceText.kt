package com.azkar.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionSessionTranslationLabel
import com.azkar.generated.resources.libraryMissingText
import com.azkar.generated.resources.librarySourceLabel
import com.azkar.ui.components.AzkarIcons
import com.azkar.ui.library.data.ReadingPassage
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.passageFont
import com.azkar.ui.theme.readingScript
import org.jetbrains.compose.resources.stringResource

/** Reading and recitation use the same complete text, with direction determined by each paragraph. */
@Composable
internal fun RemembranceText(
    passage: ReadingPassage,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    val originalIsArabic = passage.original.readingScript() == Character.UnicodeScript.ARABIC
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = passage.original.ifBlank { stringResource(Res.string.libraryMissingText) },
            fontFamily = passageFont(passage.original),
            color = colors.textPrimary,
            fontSize = if (originalIsArabic) 30.sp else 21.sp,
            lineHeight = if (originalIsArabic) 50.sp else 33.sp,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
        if (passage.explanation.isNotBlank()) {
            Text(
                text = passage.explanation,
                fontFamily = passageFont(passage.explanation),
                color = colors.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 720.dp),
            )
        }
        if (passage.translation.isNotBlank()) {
            TranslationPanel(
                translation = passage.translation,
                modifier = Modifier.fillMaxWidth().padding(top = PANEL_GAP),
            )
        }
        if (passage.source.isBlank()) return@Column
        HorizontalDivider(
            color = colors.border,
            modifier = Modifier.padding(top = FOOTER_GAP),
        )
        PassageFooter(
            source = passage.source,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = FOOTER_TEXT_GAP),
        )
    }
}

@Composable
private fun TranslationPanel(
    translation: String,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(PANEL_SHAPE))
                .background(colors.highlight)
                .padding(horizontal = PANEL_PAD_X, vertical = PANEL_PAD_Y),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = AzkarIcons.BookOpen,
                contentDescription = null,
                tint = colors.primaryStrong,
                modifier = Modifier.size(PANEL_LABEL_GLYPH),
            )
            Spacer(Modifier.width(PANEL_LABEL_GAP))
            Text(
                text = stringResource(Res.string.collectionSessionTranslationLabel),
                color = colors.primaryStrong,
                fontSize = PANEL_LABEL_SP,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = translation,
            fontFamily = passageFont(translation),
            color = colors.textPrimary,
            fontSize = TRANSLATION_SP,
            lineHeight = TRANSLATION_LINE_SP,
            modifier = Modifier.padding(top = PANEL_TEXT_GAP),
        )
    }
}

@Composable
private fun PassageFooter(
    source: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = AzkarIcons.BookOpen,
            contentDescription = null,
            tint = AzkarTheme.colors.textSecondary,
            modifier = Modifier.size(FOOTER_GLYPH),
        )
        Spacer(Modifier.width(FOOTER_TEXT_GAP))
        Column {
            Text(
                text = stringResource(Res.string.librarySourceLabel),
                color = AzkarTheme.colors.textSecondary,
                fontSize = FOOTER_LABEL_SP,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = source,
                fontFamily = passageFont(source),
                color = AzkarTheme.colors.textPrimary,
                fontSize = FOOTER_VALUE_SP,
                lineHeight = 21.sp,
            )
        }
    }
}

/** The air between the citation and the meaning panel — a bigger gap than the one above it. */
private val PANEL_GAP = 20.dp

private val PANEL_SHAPE = 12.dp

private val PANEL_PAD_X = 14.dp

private val PANEL_PAD_Y = 12.dp

private val PANEL_LABEL_SP = 13.sp

private val PANEL_LABEL_GLYPH = 12.dp

private val PANEL_LABEL_GAP = 6.dp

private val PANEL_TEXT_GAP = 8.dp

private val TRANSLATION_SP = 16.sp

private val TRANSLATION_LINE_SP = 26.sp

/** The air above the divider that separates the passage from who it is from. */
private val FOOTER_GAP = 16.dp

private val FOOTER_TEXT_GAP = 14.dp

private val FOOTER_GLYPH = 14.dp

private val FOOTER_LABEL_SP = 12.sp

private val FOOTER_VALUE_SP = 13.sp
