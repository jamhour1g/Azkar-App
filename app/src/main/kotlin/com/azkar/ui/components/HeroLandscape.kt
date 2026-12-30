package com.azkar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.LayoutDirection
import com.azkar.ui.theme.AzkarColors
import com.azkar.ui.theme.AzkarTheme
import kotlin.random.Random

/** A layered valley at the trailing edge of the greeting. The horizon stays level as the card resizes. */
@Composable
internal fun HeroLandscape(modifier: Modifier = Modifier) {
    val colors = AzkarTheme.colors
    Canvas(modifier.graphicsLayer {}) {
        if (size.isEmpty()) return@Canvas
        val direction = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
        scale(direction, 1f) {
            val compact = (4f - size.width / size.height).coerceIn(0f, 1f)
            val unit = minOf(size.height / 200f, size.width / (670f + compact * 220f))
            val origin = Offset(size.width - 560f * unit, size.height - 200f * unit)
            drawSky(colors, origin, unit)
            translate(origin.x, origin.y) {
                scale(unit, unit, Offset.Zero) {
                    drawValley(colors)
                }
            }
            drawRect(
                Brush.horizontalGradient(
                    0f to colors.background,
                    0.2f to colors.background.copy(alpha = 0.91f),
                    0.5f to colors.background.copy(alpha = 0.5f),
                    0.8f to colors.background.copy(alpha = 0.09f),
                    1f to colors.heroScrimEnd,
                    startX = maxOf(origin.x - 160f * unit, size.width * (0.22f + compact * 0.24f)),
                    endX = maxOf(origin.x + 210f * unit, size.width * (0.68f + compact * 0.15f)),
                ),
            )
        }
    }
}

private fun DrawScope.drawSky(
    colors: AzkarColors,
    origin: Offset,
    unit: Float,
) {
    val dark = colors.isDark
    val zenith = lerp(colors.background, colors.secondary, if (dark) 0.17f else 0.49f)
    val horizon = lerp(colors.background, colors.accent, if (dark) 0.38f else 0.36f)
    val haze = lerp(colors.background, colors.primary, if (dark) 0.52f else 0.18f)
    drawRect(Brush.verticalGradient(listOf(zenith, haze, horizon), endY = size.height * 0.79f))
    val light = if (dark) colors.textPrimary else colors.cardBackground
    val center = Offset(origin.x + 301f * unit, size.height * 0.39f)
    val glow = if (dark) colors.secondary else colors.accent
    drawRect(Brush.radialGradient(listOf(glow.copy(alpha = 0.57f), glow.copy(alpha = 0f)), center, 135f * unit))
    translate(center.x, center.y) {
        scale(unit, unit, Offset.Zero) {
            for (radius in listOf(49f, 58f, 91f)) {
                drawCircle(light.copy(alpha = 0.39f), radius, Offset.Zero, style = Stroke(0.8f))
            }
            if (dark) {
                drawNight(light)
            } else {
                drawCircle(light, 38f, Offset.Zero)
                drawBirds(colors.primaryStrong.copy(alpha = 0.62f))
            }
        }
    }
}

private fun DrawScope.drawNight(light: Color) {
    val stars = Random(42)
    repeat(90) {
        val point = Offset(stars.nextFloat() * 540f - 280f, stars.nextFloat() * 175f - 110f)
        if (point.getDistance() > 44f) drawCircle(light.copy(alpha = stars.nextFloat()), 1f, point)
    }
    val moon =
        Path().apply {
            moveTo(15f, -32f)
            cubicTo(-33f, -47f, -54f, 27f, -3f, 35f)
            cubicTo(13f, 38f, 26f, 29f, 32f, 16f)
            cubicTo(-6f, 34f, -23f, -19f, 15f, -32f)
        }
    drawPath(moon, light)
    val star =
        Path().apply {
            moveTo(14f, -15f)
            quadraticTo(15f, -7f, 21f, -6f)
            quadraticTo(15f, -5f, 14f, 3f)
            quadraticTo(13f, -5f, 7f, -6f)
            quadraticTo(13f, -7f, 14f, -15f)
        }
    drawPath(star, light)
}

private fun DrawScope.drawBirds(color: Color) {
    val wing =
        Path().apply {
            moveTo(-11f, -5f)
            quadraticTo(-3f, -5f, 0f, -1f)
            quadraticTo(4f, -9f, 13f, -9f)
            quadraticTo(3f, -6f, 0f, 2f)
            quadraticTo(-5f, -4f, -11f, -5f)
        }
    for (bird in listOf(Offset(-96f, -16f), Offset(-72f, -34f), Offset(-125f, -30f))) {
        translate(bird.x, bird.y) { drawPath(wing, color) }
    }
}

private fun DrawScope.drawValley(colors: AzkarColors) {
    val ink = if (colors.isDark) colors.background else colors.textPrimary
    val blue = lerp(colors.primary, colors.secondary, 0.43f)
    val gold = lerp(colors.accent, if (colors.isDark) colors.textPrimary else colors.cardBackground, 0.56f)
    val distant = lerp(blue, colors.background, if (colors.isDark) 0.46f else 0.56f)
    ridge(distant) {
        moveTo(-180f, 93f)
        cubicTo(128f, 18f, 192f, 159f, 311f, 114f)
        cubicTo(394f, 80f, 450f, 143f, 560f, 53f)
    }
    ridge(lerp(distant, blue, 0.42f)) {
        moveTo(-180f, 145f)
        cubicTo(227f, 52f, 258f, 192f, 560f, 108f)
    }
    val hill = lerp(ink, blue, if (colors.isDark) 0.24f else 0.7f)
    drawHilltop(hill, gold)
    ridge(hill, gold) {
        moveTo(-180f, 167f)
        cubicTo(254f, 263f, 337f, 80f, 560f, 133f)
    }
    ridge(lerp(ink, blue, if (colors.isDark) 0.14f else 0.34f), gold) {
        moveTo(-180f, 144f)
        cubicTo(187f, 110f, 216f, 229f, 560f, 163f)
    }
    ridge(ink) {
        moveTo(-180f, 200f)
        cubicTo(427f, 223f, 436f, 166f, 560f, 142f)
    }
}

private fun DrawScope.ridge(
    color: Color,
    edge: Color? = null,
    contour: Path.() -> Unit,
) {
    val path = Path().apply(contour)
    edge?.let { drawPath(path, it, style = Stroke(2f)) }
    path.lineTo(560f, 202f)
    path.lineTo(-180f, 202f)
    path.close()
    drawPath(path, color)
}

private fun DrawScope.drawHilltop(
    ink: Color,
    light: Color,
) {
    translate(444f, 130f) {
        drawRect(ink, Offset(-36f, -28f), Size(72f, 36f))
        drawCircle(ink, 22f, Offset(0f, -28f))
        drawLine(light, Offset(0f, -59f), Offset(0f, -48f), 1.6f)
        drawCircle(light, 2f, Offset(0f, -56f))
        drawLine(light, Offset(-36f, -28f), Offset(36f, -28f))
        for (x in -2..2) {
            val top = Offset(x * 12f, -19f)
            drawCircle(light, 2.5f, top)
            drawRect(light, top - Offset(2.5f, 0f), Size(5f, 9f))
        }
        drawRect(ink, Offset(25f, -70f), Size(7f, 54f))
        drawRect(ink, Offset(22f, -56f), Size(13f, 4f))
        drawLine(light, Offset(28.5f, -66f), Offset(28.5f, -60f), 2f)
        val cap =
            Path().apply {
                moveTo(24f, -70f)
                lineTo(28.5f, -88f)
                lineTo(33f, -70f)
            }
        drawPath(cap, ink)
    }
    for ((x, height) in listOf(382f to 34f, 395f to 49f, 499f to 56f, 515f to 43f, 537f to 72f)) {
        drawOval(ink, Offset(x - 5f, 137f - height), Size(10f, height))
    }
}
