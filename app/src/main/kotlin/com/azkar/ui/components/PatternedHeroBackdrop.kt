package com.azkar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import com.azkar.ui.theme.AzkarColors
import com.azkar.ui.theme.AzkarTheme

/** Place the rosette opposite the controls and fade it out under the copy. */
@Composable
internal fun BoxScope.PatternedHeroBackdrop(actionsAtBottom: Boolean = false) {
    val colors = AzkarTheme.colors
    Canvas(Modifier.matchParentSize().graphicsLayer {}) {
        if (size.isEmpty()) return@Canvas
        val direction = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
        scale(direction, 1f) {
            drawRect(colors.background)
            drawRect(
                Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.08f), colors.secondary.copy(alpha = 0.32f))),
            )
            val unit = minOf(size.height / 205f, size.width / 640f)
            translate(size.width * 0.84f, size.height * if (actionsAtBottom) 0.27f else 0.75f) {
                scale(unit, unit, Offset.Zero) { rosette(colors) }
            }
            drawRect(
                Brush.horizontalGradient(
                    0f to colors.heroScrimStart,
                    0.5f to colors.heroScrimStart.copy(alpha = 0.6f),
                    0.83f to colors.heroScrimEnd,
                ),
            )
            val fade = Brush.verticalGradient(0f to colors.heroScrimStart, 0.46f to colors.heroScrimEnd)
            scale(1f, if (actionsAtBottom) -1f else 1f) { drawRect(fade) }
        }
    }
}

private fun DrawScope.rosette(colors: AzkarColors) {
    val line = colors.primary.copy(alpha = 0.34f)
    val highlight = colors.artPatternTint.copy(alpha = if (colors.isDark) 0.33f else 0.68f)
    val petal =
        Path().apply {
            moveTo(0f, -21f)
            lineTo(17f, -62f)
            lineTo(0f, -101f)
            lineTo(-17f, -62f)
            close()
        }
    val facet =
        Path().apply {
            moveTo(0f, -21f)
            lineTo(17f, -62f)
            lineTo(0f, -101f)
            close()
        }
    val crown =
        Path().apply {
            moveTo(0f, -65f)
            lineTo(26f, -98f)
            lineTo(0f, -151f)
            lineTo(-26f, -98f)
            close()
        }
    repeat(12) { index ->
        rotate(index * 30f, Offset.Zero) {
            rotate(15f, Offset.Zero) {
                drawPath(crown, colors.secondary.copy(alpha = 0.13f))
                drawPath(crown, line, style = Stroke(1f))
                drawCircle(colors.accent.copy(alpha = 0.68f), 2.4f, Offset(0f, -111f))
                drawCircle(line, 2f, Offset(0f, -151f))
            }
            drawPath(petal, colors.primary.copy(alpha = 0.17f))
            drawPath(facet, colors.secondary.copy(alpha = 0.25f))
            drawPath(petal, highlight, style = Stroke(1.2f))
            drawLine(line, Offset(0f, -101f), Offset(0f, -130f))
            drawCircle(line, 2f, Offset(0f, -130f))
        }
    }
    drawCircle(line, 21f, Offset.Zero, style = Stroke(1f))
    drawCircle(colors.accent.copy(alpha = 0.68f), 5f, Offset.Zero)
}
