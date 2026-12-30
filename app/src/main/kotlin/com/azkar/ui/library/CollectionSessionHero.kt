package com.azkar.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.model.RemembranceCollection
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionDetailActionRemindMe
import com.azkar.generated.resources.collectionSessionActionRestart
import com.azkar.generated.resources.collectionsActionBack
import com.azkar.generated.resources.collectionsActionFavorite
import com.azkar.generated.resources.collectionsActionInReminders
import com.azkar.generated.resources.collectionsActionUnfavorite
import com.azkar.generated.resources.libraryActionMore
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarIcons
import com.azkar.ui.components.AzkarMenuItem
import com.azkar.ui.components.AzkarOverflowMenu
import com.azkar.ui.components.AzkarTooltip
import com.azkar.ui.components.PatternedHeroBackdrop
import com.azkar.ui.preview.previewCollection
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import com.azkar.ui.theme.AzkarWindowSize
import org.jetbrains.compose.resources.stringResource

/** A short session header keeps the current passage in view even on smaller windows. */
@Composable
internal fun CollectionSessionHero(
    collection: RemembranceCollection,
    inReminders: Boolean,
    actions: SessionHeroActions,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))) {
        PatternedHeroBackdrop()
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroPill(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    label = stringResource(Res.string.collectionsActionBack),
                    onClick = actions.onBack,
                )
                SessionControls(collection.isFavorite, inReminders, actions)
            }
            Text(
                text = collection.displayName(AzkarTheme.locale),
                color = AzkarTheme.colors.textPrimary,
                fontSize = 23.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal data class SessionHeroActions(
    val onBack: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onToggleReminder: () -> Unit,
    val menuItems: List<AzkarMenuItem>,
)

@Composable
private fun SessionControls(
    isFavorite: Boolean,
    inReminders: Boolean,
    actions: SessionHeroActions,
) {
    val favorite =
        stringResource(if (isFavorite) Res.string.collectionsActionUnfavorite else Res.string.collectionsActionFavorite)
    val remind =
        stringResource(
            if (inReminders) Res.string.collectionsActionInReminders else Res.string.collectionDetailActionRemindMe,
        )
    val more = stringResource(Res.string.libraryActionMore)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HERO_PILL_GAP),
    ) {
        if (AzkarWindowSize.isCompactWidth || LocalDensity.current.fontScale > 1.15f) {
            CompactHeroAction(ActionIcons.favorite(isFavorite), favorite, actions.onToggleFavorite, isFavorite)
            CompactHeroAction(AzkarIcons.Bell, remind, actions.onToggleReminder, inReminders)
        } else {
            HeroPill(ActionIcons.favorite(isFavorite), favorite, actions.onToggleFavorite, selected = isFavorite)
            HeroPill(AzkarIcons.Bell, remind, actions.onToggleReminder, selected = inReminders)
        }
        AzkarTooltip(tooltip = more) {
            AzkarOverflowMenu(
                icon = Icons.Filled.MoreVert,
                contentDescription = more,
                items = actions.menuItems,
                buttonSize = HERO_PILL_HEIGHT,
                iconSize = 18.dp,
                background = AzkarTheme.colors.artPillSurface,
            )
        }
    }
}

@AzkarVariantsPreview
@Composable
internal fun CollectionSessionHeroPreview() {
    Column(
        modifier = Modifier.width(1200.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CollectionSessionHero(
            collection = previewCollection(),
            inReminders = true,
            actions =
                SessionHeroActions(
                    onBack = {},
                    onToggleFavorite = {},
                    onToggleReminder = {},
                    menuItems =
                        listOf(
                            AzkarMenuItem(label = stringResource(Res.string.collectionSessionActionRestart), onClick = {
                            }, icon = ActionIcons.restart),
                        ),
                ),
        )
        CollectionSessionHero(
            collection = previewCollection(isFavorite = true),
            inReminders = false,
            actions =
                SessionHeroActions(
                    onBack = {},
                    onToggleFavorite = {},
                    onToggleReminder = {},
                    menuItems = emptyList(),
                ),
        )
    }
}
