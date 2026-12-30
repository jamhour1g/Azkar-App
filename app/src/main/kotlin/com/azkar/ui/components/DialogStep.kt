package com.azkar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionsDialogStepProgress
import com.azkar.ui.theme.AzkarShapes
import com.azkar.ui.theme.AzkarTheme
import org.jetbrains.compose.resources.stringResource

@Immutable
internal data class DialogStep(
    val index: Int,
    val count: Int,
)

@Composable
internal fun StepProgress(step: DialogStep) {
    val colors = AzkarTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().progressSemantics((step.index + 1).toFloat(), 0f..step.count.toFloat()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(Res.string.collectionsDialogStepProgress, step.index + 1, step.count),
            modifier = Modifier.padding(end = 6.dp),
            color = colors.primaryStrong,
            fontSize = 12.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
        )
        repeat(step.count) { index ->
            Box(
                Modifier.weight(1f).height(4.dp).background(
                    if (index <= step.index) colors.primary else colors.border,
                    AzkarShapes.small,
                ),
            )
        }
    }
}
