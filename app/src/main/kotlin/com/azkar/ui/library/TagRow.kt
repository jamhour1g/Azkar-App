package com.azkar.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.model.TagSummary
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.tagsActionDelete
import com.azkar.generated.resources.tagsActionRename
import com.azkar.generated.resources.tagsActionRestore
import com.azkar.generated.resources.tagsActionViewUsage
import com.azkar.generated.resources.tagsRowAdded
import com.azkar.generated.resources.tagsUnusedLabel
import com.azkar.generated.resources.tagsUsageCollections
import com.azkar.generated.resources.tagsUsageRemembrances
import com.azkar.ui.components.AzkarIcons
import com.azkar.ui.components.SecondaryButton
import com.azkar.ui.components.TooltipIconActionButton
import com.azkar.ui.library.data.CollectionPresenter
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarWindowSize
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Keep the tag name and usage readable before adding a separate date column. */
@Composable
internal fun TagRow(
    tag: TagSummary,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onUsage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    val compact = AzkarWindowSize.isCompactWidth || LocalDensity.current.fontScale > 1.15f
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = ROW_PADDING, vertical = ROW_PADDING_VERTICAL),
        horizontalArrangement = Arrangement.spacedBy(SMALL_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TagAvatar(tag)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(ROW_DETAIL_GAP),
        ) {
            Text(
                text = tag.displayName(AzkarTheme.locale),
                color = colors.textPrimary,
                fontSize = ROW_NAME_SP,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            UsageLine(tag)
            if (compact) AddedColumn(tag)
        }
        if (!compact) AddedColumn(tag)
        TagActions(compact, onUsage, onRename, onDelete)
    }
}

@Composable
private fun TagActions(
    compact: Boolean,
    onUsage: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val view = stringResource(Res.string.tagsActionViewUsage)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (compact) {
            TooltipIconActionButton(
                icon = Icons.Outlined.Visibility,
                tooltip = view,
                onClick = onUsage,
                tint = AzkarTheme.colors.primaryStrong,
            )
        } else {
            SecondaryButton(text = view, onClick = onUsage, leadingIcon = Icons.Outlined.Visibility)
            Spacer(Modifier.width(6.dp))
        }
        TooltipIconActionButton(
            icon = Icons.Outlined.Edit,
            tooltip = stringResource(Res.string.tagsActionRename),
            onClick = onRename,
            tint = AzkarTheme.colors.textSecondary,
        )
        TooltipIconActionButton(
            icon = Icons.Outlined.Delete,
            tooltip = stringResource(Res.string.tagsActionDelete),
            onClick = onDelete,
            tint = AzkarTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun TagAvatar(
    tag: TagSummary,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Box(
        modifier =
            modifier
                .size(AVATAR_SIZE)
                .clip(RoundedCornerShape(AVATAR_SHAPE))
                .background(tagAvatarBrush(tag.name)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = iconForCollection(CollectionPresenter.iconKeyFor(tag.name)),
            contentDescription = null,
            tint = colors.primaryStrong,
            modifier = Modifier.size(AVATAR_GLYPH),
        )
    }
}

/** Blend the accent into the surface so its icon keeps its contrast in either color scheme. */
@Composable
internal fun tagAvatarBrush(name: String): Brush {
    val colors = AzkarTheme.colors
    val accent =
        when (tagAvatarSlot(name, AVATAR_SLOTS)) {
            0 -> colors.accent
            1 -> colors.priorityHigh
            2 -> colors.primary
            else -> colors.secondary
        }
    return Brush.linearGradient(
        listOf(lerp(colors.cardBackground, accent, 0.22f), lerp(colors.cardBackground, accent, 0.09f)),
    )
}

private const val AVATAR_SLOTS = 4

@Composable
private fun UsageLine(
    tag: TagSummary,
    modifier: Modifier = Modifier,
) {
    val usage =
        if (tag.usageCount == 0) {
            stringResource(Res.string.tagsUnusedLabel)
        } else {
            val collections =
                pluralStringResource(Res.plurals.tagsUsageCollections, tag.collectionCount, tag.collectionCount)
            val remembrances =
                pluralStringResource(Res.plurals.tagsUsageRemembrances, tag.remembranceCount, tag.remembranceCount)
            listOf(collections, remembrances).joinToString(MIDDOT)
        }
    Text(
        text = usage,
        color = AzkarTheme.colors.textSecondary,
        fontSize = ROW_DETAIL_SP,
        lineHeight = 18.sp,
        modifier = modifier,
    )
}

@Composable
private fun AddedColumn(
    tag: TagSummary,
    modifier: Modifier = Modifier,
) {
    val added = tag.createdAt ?: return
    val colors = AzkarTheme.colors
    Row(
        modifier = modifier.widthIn(max = 210.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = AzkarIcons.Calendar,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(ADDED_GLYPH),
        )
        Spacer(Modifier.width(SMALL_GAP))
        Text(
            text =
                stringResource(
                    Res.string.tagsRowAdded,
                    addedFormat().format(added.atZone(ZoneId.systemDefault())),
                ),
            color = colors.textSecondary,
            fontSize = ROW_DETAIL_SP,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DeletedTagRow(
    tag: TagSummary,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    val locale = AzkarTheme.locale
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = ROW_PADDING, vertical = ROW_PADDING_VERTICAL),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TagAvatar(tag)
        Spacer(Modifier.width(SMALL_GAP))
        Text(
            text = tag.displayName(locale),
            color = colors.textSecondary,
            fontSize = ROW_NAME_SP,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(
            text = stringResource(Res.string.tagsActionRestore),
            leadingIcon = Icons.Filled.RestoreFromTrash,
            onClick = onRestore,
        )
    }
}

@Composable
private fun addedFormat(): DateTimeFormatter {
    val locale = AzkarTheme.locale
    return remember(locale) { DateTimeFormatter.ofPattern(ADDED_PATTERN, locale) }
}

private const val ADDED_PATTERN = "dd MMM yyyy"
private val SMALL_GAP = 8.dp
private val ROW_PADDING = 16.dp
private val ROW_PADDING_VERTICAL = 12.dp
private val ROW_DETAIL_GAP = 3.dp
private val ROW_NAME_SP = 15.sp
private val ROW_DETAIL_SP = 13.sp
private val AVATAR_SIZE = 38.dp
private val AVATAR_SHAPE = 12.dp
private val AVATAR_GLYPH = 19.dp
private val ADDED_GLYPH = 13.dp
private const val MIDDOT = " · "
