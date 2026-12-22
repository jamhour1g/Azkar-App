package com.azkar.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared chrome for non-interactive panes. */
object ComponentStyles {
    val borderedStateBox: Modifier
        @Composable get() = pane(AzkarShapes.medium, CardSize.SM.padding)

    val dialogSurface: Modifier
        @Composable get() = pane(AzkarShapes.extraLarge, AzkarSpacing.xl)

    @Composable
    private fun pane(
        shape: Shape,
        inset: Dp,
    ): Modifier =
        Modifier
            .background(AzkarTheme.colors.cardBackground, shape)
            .border(1.dp, AzkarTheme.colors.border, shape)
            .padding(inset)
}
