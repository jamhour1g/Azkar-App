package com.azkar.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.model.Remembrance
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionSessionActionAgain
import com.azkar.generated.resources.collectionSessionActionSkip
import com.azkar.generated.resources.libraryActionCopy
import com.azkar.generated.resources.sessionPosition
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarCard
import com.azkar.ui.components.TooltipIconButton
import com.azkar.ui.library.data.CollectionPresenter
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.isRtlLayout
import org.jetbrains.compose.resources.stringResource

/** Position and passage actions stay separate from the text being read. */
@Composable
internal fun SessionPassageCard(
    remembrance: Remembrance,
    presenter: CollectionPresenter,
    position: Int,
    memberCount: Int,
    actions: PassageActions,
    modifier: Modifier = Modifier,
) {
    val passage = presenter.readingPassage(remembrance)
    AzkarCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        contentPadding = 20.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(Res.string.sessionPosition, position, memberCount),
                    color = AzkarTheme.colors.primaryStrong,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                CardAction(
                    icon = ActionIcons.copy,
                    description = stringResource(Res.string.libraryActionCopy),
                    onClick = if (passage.original.isBlank()) null else ({ actions.onCopy(passage.copyText) }),
                )
                CardAction(
                    icon = Icons.Filled.Replay,
                    description = stringResource(Res.string.collectionSessionActionAgain),
                    onClick = actions.onReciteAgain,
                )
                CardAction(
                    icon = if (isRtlLayout()) Icons.Filled.SkipPrevious else Icons.Filled.SkipNext,
                    description = stringResource(Res.string.collectionSessionActionSkip),
                    onClick = actions.onSkip,
                )
            }
            RemembranceText(passage)
        }
    }
}

internal data class PassageActions(
    val onCopy: (String) -> Unit,
    val onReciteAgain: () -> Unit,
    val onSkip: (() -> Unit)?,
)

@Composable
private fun CardAction(
    icon: ImageVector,
    description: String,
    onClick: (() -> Unit)?,
) {
    TooltipIconButton(
        icon = icon,
        tooltip = description,
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        buttonSize = 36.dp,
        iconSize = 18.dp,
    )
}
