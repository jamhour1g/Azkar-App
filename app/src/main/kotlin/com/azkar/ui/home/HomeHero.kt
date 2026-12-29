package com.azkar.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.azkar
import com.azkar.generated.resources.greetingDate
import com.azkar.generated.resources.greetingTitle
import com.azkar.ui.components.AzkarIcons
import com.azkar.ui.components.AzkarSurfaceCard
import com.azkar.ui.components.HeroLandscape
import com.azkar.ui.shell.userDisplayName
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import com.azkar.ui.theme.AzkarWindowSize
import com.azkar.ui.theme.isRtlLayout
import org.jetbrains.compose.resources.stringResource

/** Minimum space for the skyline. Larger text can grow the banner. */
private val HERO_HEIGHT = 190.dp

/** The greeting stays on the quiet side of the skyline in both layout directions. */
@Composable
fun HomeHero(
    dateText: String,
    name: String = userDisplayName(),
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors

    AzkarSurfaceCard(
        modifier = modifier.fillMaxWidth().heightIn(min = HERO_HEIGHT),
        shape = RoundedCornerShape(20.dp),
        background = SolidColor(colors.background),
        elevation = 0.dp,
        border = null,
        contentPadding = 0.dp,
    ) {
        HeroLandscape(Modifier.matchParentSize())
        HeroCopy(
            name = name,
            dateText = dateText,
            modifier =
                Modifier
                    .align(
                        Alignment.CenterStart,
                    ).fillMaxWidth(if (AzkarWindowSize.isCompactWidth) 0.68f else 0.54f),
        )
    }
}

@AzkarVariantsPreview
@Composable
internal fun HomeHeroPreview() {
    HomeHero(dateText = stringResource(Res.string.greetingDate), name = stringResource(Res.string.azkar))
}

/**
 * The three texts, in the order the reference design stacks them: a small letter-spaced salutation,
 * the name, then the date on its own line with a calendar glyph.
 *
 * The name comes from the OS account rather than a profile record — this is a single-user desktop
 * app with no sign-in — so it is omitted entirely when the platform gives nothing usable instead of
 * being padded out with a placeholder.
 */
@Composable
private fun HeroCopy(
    name: String,
    dateText: String,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors

    Column(
        modifier =
            modifier.padding(
                start = if (AzkarWindowSize.isCompactWidth) 18.dp else 32.dp,
                top = 18.dp,
                bottom = 18.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(Res.string.greetingTitle).uppercase(),
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = if (isRtlLayout()) 0.sp else 1.6.sp,
        )
        if (name.isNotEmpty()) {
            Text(
                text = name,
                color = colors.textPrimary,
                fontSize = if (AzkarWindowSize.isCompactWidth) 36.sp else 44.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 52.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        GreetingDates(dateText)
    }
}

@Composable
private fun GreetingDates(dateText: String) {
    val colors = AzkarTheme.colors
    val parts = dateText.split(" | ")
    FlowRow(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        parts.forEachIndexed { index, date ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (index == 0 && parts.size > 1) AzkarIcons.Moon else AzkarIcons.Calendar,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = date,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
        }
    }
}
