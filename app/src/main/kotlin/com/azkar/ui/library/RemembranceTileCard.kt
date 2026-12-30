package com.azkar.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionDetailActionDeleteRemembrance
import com.azkar.generated.resources.collectionDetailActionRemoveFromCollection
import com.azkar.generated.resources.collectionDetailPositionFormat
import com.azkar.generated.resources.collectionDragHandle
import com.azkar.generated.resources.collectionsActionAddToReminders
import com.azkar.generated.resources.collectionsActionRemoveFromReminders
import com.azkar.generated.resources.libraryActionCopy
import com.azkar.generated.resources.libraryActionFavorite
import com.azkar.generated.resources.libraryActionMore
import com.azkar.generated.resources.notificationRemoveFavorite
import com.azkar.generated.resources.remembranceEditorAction
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarCard
import com.azkar.ui.components.AzkarMenuItem
import com.azkar.ui.components.AzkarOverflowMenu
import com.azkar.ui.components.ContextMenuHost
import com.azkar.ui.components.TooltipIconButton
import com.azkar.ui.components.contextMenuTarget
import com.azkar.ui.components.pressableClick
import com.azkar.ui.components.rememberContextMenuState
import com.azkar.ui.library.model.RemembranceTile
import com.azkar.ui.preview.previewRemembranceTile
import com.azkar.ui.preview.previewRemembranceTileActions
import com.azkar.ui.theme.AzkarComponentShowcasePreview
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.CardSize
import com.azkar.ui.theme.LocalWindowSizeClass
import com.azkar.ui.theme.passageFont
import com.azkar.ui.theme.readingScript
import org.jetbrains.compose.resources.stringResource

/** Use the same item action targets and reading order in grid and list layouts. */
@Composable
internal fun RemembranceTileCard(
    tile: RemembranceTile,
    actions: RemembranceTileActions,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    memberCount: Int = 0,
    dragGesture: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    TileSurface(actions, selected, modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TileHeading(tile, memberCount)
            // Reserve the same line budget across the grid, scaling with the user's type size.
            val textHeight = with(LocalDensity.current) { 92.sp.toDp() + 6.dp }
            Column(Modifier.fillMaxWidth().heightIn(min = textHeight)) {
                TileExcerpt(tile, compact = false)
            }
            HorizontalDivider(color = colors.border)
            TileActions(tile, actions, Modifier.fillMaxWidth(), dragGesture, stretch = true)
        }
    }
}

@Composable
private fun TileSurface(
    actions: RemembranceTileActions,
    selected: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val menu = rememberContextMenuState()
    val shape = RoundedCornerShape(16.dp)
    val colors = AzkarTheme.colors
    AzkarCard(
        modifier = modifier.contextMenuTarget(menu).pressableClick(scale = 1f, onClick = actions.onRead),
        size = CardSize.SM,
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else BorderStroke(1.dp, colors.border),
        background = if (selected) colors.highlight else colors.cardBackground,
        shape = shape,
        contentPadding = 14.dp,
    ) {
        content()
        ContextMenuHost(items = tileMenuItems(actions), state = menu)
    }
}

@Composable
private fun TileHeading(
    tile: RemembranceTile,
    memberCount: Int,
) {
    val colors = AzkarTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(colors.highlight),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = iconForCollection(tile.iconKey),
                contentDescription = null,
                tint = colors.primaryStrong,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (tile.categories.isEmpty()) tile.source.ifBlank { tile.category } else tile.category,
                color = colors.primaryStrong,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tile.categories.isNotEmpty() && tile.source.isNotBlank() && tile.source != tile.category) {
                Text(
                    text = tile.source,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (tile.hasPosition && memberCount > 0) {
            Text(
                text = stringResource(Res.string.collectionDetailPositionFormat, tile.position, memberCount),
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TileExcerpt(
    tile: RemembranceTile,
    compact: Boolean,
) {
    val colors = AzkarTheme.colors
    val arabic = tile.primaryPreview.readingScript() == Character.UnicodeScript.ARABIC
    Text(
        text = tile.primaryPreview,
        fontFamily = passageFont(tile.primaryPreview),
        color = colors.textPrimary,
        fontSize =
            when {
                arabic -> 20.sp
                compact -> 15.sp
                else -> 16.sp
            },
        lineHeight = if (arabic) 30.sp else 24.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = if (compact || arabic) 2 else 3,
        overflow = TextOverflow.Ellipsis,
    )
    if (tile.secondaryPreview.isNotBlank() && tile.secondaryPreview != tile.primaryPreview) {
        Text(
            text = tile.secondaryPreview,
            fontFamily = passageFont(tile.secondaryPreview),
            color = colors.textSecondary,
            fontSize = if (arabic) 15.sp else 13.sp,
            lineHeight = if (arabic) 24.sp else 20.sp,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (compact) 3.dp else 6.dp),
        )
    }
}

@AzkarComponentShowcasePreview
@Composable
internal fun RemembranceTileCardPreview() {
    val cards: @Composable () -> Unit = {
        previewRemembranceTile().let { tile ->
            RemembranceTileCard(
                tile = tile,
                actions = previewRemembranceTileActions(),
                memberCount = 54,
                modifier = Modifier.width(320.dp),
            )
            RemembranceTileCard(
                tile = tile,
                actions = previewRemembranceTileActions(removable = true),
                selected = true,
                modifier = Modifier.width(320.dp),
            )
        }
    }
    BoxWithConstraints {
        if (maxWidth >= 700.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) { cards() }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { cards() }
        }
    }
}

@Composable
internal fun favoriteActionLabel(isFavorite: Boolean): String =
    stringResource(if (isFavorite) Res.string.notificationRemoveFavorite else Res.string.libraryActionFavorite)

@Composable
private fun TileActions(
    tile: RemembranceTile,
    actions: RemembranceTileActions,
    modifier: Modifier = Modifier,
    dragGesture: Modifier = Modifier,
    stretch: Boolean = false,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(TILE_ACTION_GAP, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The handle, and the only place a drag can start. It is a child of the tile rather than the
        // tile itself because the tile is one big press target that opens the passage: a drag detector
        // on the card would be downstream of that clickable, which either swallows the press or fights
        // it, and a control that is both "open this" and "move this" is a control that does neither
        // well. A handle also says out loud that the order can be changed — without it the whole
        // feature is a secret gesture, and a secret gesture is indistinguishable from no feature.
        if (dragGesture != Modifier) {
            TooltipIconButton(
                icon = Icons.Filled.DragHandle,
                tooltip = stringResource(Res.string.collectionDragHandle),
                onClick = {},
                modifier = dragGesture,
                buttonSize = TILE_ACTION_SIZE,
                iconSize = TILE_ACTION_GLYPH,
            )
            if (stretch) Spacer(Modifier.weight(1f))
        }
        TooltipIconButton(
            icon = ActionIcons.favorite(tile.isFavorite),
            tooltip = favoriteActionLabel(tile.isFavorite),
            onClick = actions.onToggleFavorite,
            buttonSize = TILE_ACTION_SIZE,
            iconSize = TILE_ACTION_GLYPH,
            favorite = tile.isFavorite,
        )
        TooltipIconButton(
            icon = Icons.Filled.ContentCopy,
            tooltip = stringResource(Res.string.libraryActionCopy),
            onClick = actions.onCopy,
            buttonSize = TILE_ACTION_SIZE,
            iconSize = TILE_ACTION_GLYPH,
        )
        if (actions.onEdit != null) {
            // A pencil rather than a fourth entry in the overflow: editing is the one thing a user
            // opens this card to do, and burying it behind two taps of ⋯ next to a destructive
            // "remove from collection" is how a correction nobody makes turns into a wrong passage.
            TooltipIconButton(
                icon = Icons.Filled.Edit,
                tooltip = stringResource(Res.string.remembranceEditorAction),
                onClick = actions.onEdit,
                buttonSize = TILE_ACTION_SIZE,
                iconSize = TILE_ACTION_GLYPH,
            )
        }
        TileOverflowMenu(actions = actions)
    }
}

/**
 * The ⋯ that carries the two commands a tile cannot show as a glyph.
 *
 * Its own function, and returning early when there is nothing to put in it, so that [TileActions] stays
 * the short row of glyphs a reader learns the positions of rather than a nesting of `buildList` blocks.
 */
@Composable
private fun TileOverflowMenu(
    actions: RemembranceTileActions,
    modifier: Modifier = Modifier,
) {
    val items = tileMenuItems(actions)
    if (items.isEmpty()) return
    AzkarOverflowMenu(
        icon = Icons.Filled.MoreVert,
        contentDescription = stringResource(Res.string.libraryActionMore),
        items = items,
        modifier = modifier,
        buttonSize = TILE_ACTION_SIZE,
        iconSize = TILE_ACTION_GLYPH,
    )
}

/**
 * The commands a tile carries, in the order of severity.
 *
 * Its own function because there are two ways to reach them — the "⋯" button and a right-click — and
 * the two must offer the same commands. A copy of the list would be free to drift from the original
 * the first time one of the two gained a command the other did not.
 *
 * Taking this passage out of *this* collection comes first because it is recoverable; deleting it
 * outright comes last because it is not.
 */
@Composable
internal fun tileMenuItems(actions: RemembranceTileActions): List<AzkarMenuItem> =
    buildList {
        actions.onRemoveFromCollection?.let { onRemove ->
            add(
                AzkarMenuItem(
                    label = stringResource(Res.string.collectionDetailActionRemoveFromCollection),
                    onClick = onRemove,
                    icon = ActionIcons.removeFromCollection,
                ),
            )
        }
        actions.onToggleReminder?.let { onToggle ->
            add(
                AzkarMenuItem(
                    label =
                        stringResource(
                            if (actions.inReminders) {
                                Res.string.collectionsActionRemoveFromReminders
                            } else {
                                Res.string.collectionsActionAddToReminders
                            },
                        ),
                    onClick = onToggle,
                    icon =
                        if (actions.inReminders) {
                            ActionIcons.removeReminder
                        } else {
                            ActionIcons.addReminder
                        },
                ),
            )
        }
        actions.onDelete?.let { onDelete ->
            add(
                AzkarMenuItem(
                    label = stringResource(Res.string.collectionDetailActionDeleteRemembrance),
                    onClick = onDelete,
                    icon = ActionIcons.delete,
                ),
            )
        }
    }

@Composable
internal fun RemembranceTileRow(
    tile: RemembranceTile,
    actions: RemembranceTileActions,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    memberCount: Int = 0,
    dragGesture: Modifier = Modifier,
) {
    TileSurface(actions, selected, modifier) {
        if (LocalWindowSizeClass.current.width < 680.dp || LocalDensity.current.fontScale > 1.2f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TileHeading(tile, memberCount)
                TileExcerpt(tile, compact = true)
                TileActions(tile, actions, Modifier.fillMaxWidth(), dragGesture, stretch = true)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Box(modifier = Modifier.width(220.dp)) { TileHeading(tile, memberCount) }
                Column(modifier = Modifier.weight(1f)) { TileExcerpt(tile, compact = true) }
                TileActions(tile, actions, dragGesture = dragGesture)
            }
        }
    }
}

@AzkarComponentShowcasePreview
@Composable
internal fun RemembranceTileRowPreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        previewRemembranceTile().let { tile ->
            RemembranceTileRow(
                tile = tile,
                actions = previewRemembranceTileActions(),
                memberCount = 54,
            )
            RemembranceTileRow(
                tile = tile.copy(id = 102L, isFavorite = true, position = 0),
                actions = previewRemembranceTileActions(removable = true),
                selected = true,
            )
        }
    }
}

private val TILE_ACTION_SIZE = 38.dp
private val TILE_ACTION_GLYPH = 19.dp
private val TILE_ACTION_GAP = 4.dp
