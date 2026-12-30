package com.azkar.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.azkar.ui.theme.AzkarTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val CENTER = 16f

@Composable
internal fun rememberBrandMark(): ImageVector {
    val colors = AzkarTheme.colors
    return remember(colors.brandTileStart, colors.brandTileEnd) {
        val sky =
            Brush.linearGradient(
                colors = listOf(colors.brandTileStart, colors.brandTileEnd),
                start = Offset(3f, 3f),
                end = Offset(29f, 29f),
            )
        ImageVector
            .Builder("Azkar", 32.dp, 32.dp, 32f, 32f)
            .apply {
                // A three-unit gutter keeps the points clear at the native tray's 24 px size.
                path(fill = sky) { star(points = 8, outside = 13f, inside = 10f) }
                path(fill = SolidColor(Color.White)) {
                    // Walls and central spire share a baseline.
                    moveTo(9f, 24.5f)
                    lineTo(9f, 18f)
                    lineTo(11.5f, 15.6f)
                    lineTo(11.5f, 21f)
                    lineTo(13.75f, 21f)
                    lineTo(13.75f, 13f)
                    lineTo(16f, 10.5f)
                    lineTo(18.25f, 13f)
                    lineTo(18.25f, 21f)
                    lineTo(20.5f, 21f)
                    lineTo(20.5f, 15.6f)
                    lineTo(23f, 18f)
                    lineTo(23f, 24.5f)
                    close()
                    moveTo(13.5f, 10.5f)
                    curveTo(13.5f, 7.25f, 18.5f, 7.25f, 18.5f, 10.5f)
                    close()
                    moveTo(15.25f, 6f)
                    horizontalLineTo(16.75f)
                    verticalLineTo(8.5f)
                    horizontalLineTo(15.25f)
                    close()
                }
            }.build()
    }
}

/** The caller tints the same fine outline for each card and collection icon. */
internal val khatimWatermark: ImageVector by lazy {
    ImageVector
        .Builder("Khatim", 80.dp, 80.dp, 32f, 32f)
        .apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 0.48f, strokeLineJoin = StrokeJoin.Round) {
                star(points = 8, outside = 15f, inside = 10.3f)
                star(points = 4, outside = 9.2f, inside = 5.1f)
                moveTo(14f, CENTER)
                arcTo(2f, 2f, 0f, false, true, 18f, CENTER)
                arcTo(2f, 2f, 0f, false, true, 14f, CENTER)
                close()
            }
        }.build()
}

private fun PathBuilder.star(
    points: Int,
    outside: Float,
    inside: Float,
) {
    repeat(points * 2) { index ->
        val angle = PI * index / points
        val radius = if (index % 2 == 0) outside else inside
        val x = CENTER + sin(angle).toFloat() * radius
        val y = CENTER - cos(angle).toFloat() * radius
        if (index == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
