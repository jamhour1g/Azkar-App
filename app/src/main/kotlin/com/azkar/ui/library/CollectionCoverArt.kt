package com.azkar.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.rememberConstraintsSizeResolver
import coil3.request.ImageRequest
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionsCoverPhoto
import com.azkar.ui.theme.AzkarColors
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarWidePreview
import org.jetbrains.compose.resources.stringResource

/** Render a local photo if it loads, keeping a theme-aware cover during loading or on failure. */
@Composable
fun CollectionCoverArt(
    iconKey: String,
    modifier: Modifier = Modifier,
    iconSize: Dp = 72.dp,
    coverImagePath: String? = null,
    covers: CollectionCoverCache? = null,
) {
    val file = coverImagePath?.let { covers?.file(it) }
    // Measure the box while the fallback is visible. The photo only enters composition after loading.
    val sizeResolver = if (file != null) rememberConstraintsSizeResolver() else null
    Box(modifier = modifier.then(sizeResolver ?: Modifier), contentAlignment = Alignment.Center) {
        if (sizeResolver != null) {
            val context = LocalPlatformContext.current
            val request =
                remember(context, file, sizeResolver) {
                    ImageRequest
                        .Builder(context)
                        .data(file)
                        .size(sizeResolver)
                        .build()
                }
            val photo = rememberAsyncImagePainter(model = request, contentScale = ContentScale.Crop)
            val state by photo.state.collectAsState()
            if (state is AsyncImagePainter.State.Success) {
                Image(
                    painter = photo,
                    contentDescription = stringResource(Res.string.collectionsCoverPhoto),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                return@Box
            }
        }
        GeneratedCover(iconKey, iconSize, Modifier.matchParentSize())
    }
}

@AzkarWidePreview
@Composable
internal fun CollectionCoverArtPreview() {
    Row(
        modifier = Modifier.width(1064.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        listOf("sunrise", "sunset", "mosque", "compass", "khatim").forEach { iconKey ->
            CollectionCoverArt(iconKey = iconKey, modifier = Modifier.size(200.dp))
        }
    }
}

/** A category seal above a pair of ridges. Small thumbnails keep only the symbol. */
@Composable
private fun GeneratedCover(
    iconKey: String,
    iconSize: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    val hue = colors.coverHue(iconKey)
    val ink = lerp(hue, colors.textPrimary, if (colors.isDark) 0.58f else 0.53f)
    val base = colors.cardBackground
    val reverse = iconKey == "sunset" || iconKey == "moon"
    Box(
        modifier =
            modifier.clipToBounds().drawWithCache {
                val width = size.width
                val height = size.height
                val unit = size.minDimension
                val paper = lerp(base, hue, 0.1f)
                val hill = lerp(hue, base, if (colors.isDark) 0.50f else 0.23f)
                val foreground = lerp(hill, if (colors.isDark) colors.background else colors.textPrimary, 0.42f)
                val sky = Brush.verticalGradient(listOf(lerp(hue, base, 0.52f), paper))
                val far =
                    Path().apply {
                        moveTo(0f, height * 0.61f)
                        cubicTo(width * 0.33f, height * 0.27f, width * 0.53f, height * 1.27f, width, height * 0.47f)
                        lineTo(width, height)
                        lineTo(0f, height)
                        close()
                    }
                val near =
                    Path().apply {
                        moveTo(-1f, height * 0.93f)
                        cubicTo(width * 0.35f, height * 1.14f, width * 0.6f, height * 0.48f, width + 1f, height * 0.8f)
                        lineTo(width + 1f, height + 1f)
                        lineTo(-1f, height + 1f)
                        close()
                    }
                onDrawBehind {
                    drawRect(sky)
                    if (unit >= 76.dp.toPx()) {
                        scale(if (reverse) -1f else 1f, 1f) {
                            drawPath(far, hill.copy(alpha = 0.72f))
                            drawPath(near, colors.accent.copy(alpha = 0.7f), style = Stroke(2.dp.toPx()))
                            drawPath(near, foreground)
                        }
                        drawSeal(unit * 0.27f, paper, ink)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            iconForCollection(iconKey),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(iconSize * 0.7f),
        )
    }
}

private fun AzkarColors.coverHue(key: String): Color =
    when (key) {
        "sunrise", "sun", "star" -> accent
        "sunset", "heart" -> lerp(priorityHigh, accent, 0.38f)
        "mosque", "home", "nature" -> lerp(priorityLow, primary, 0.2f)
        "moon", "khatim", "sparkle" -> secondary
        else -> primary
    }

private fun DrawScope.drawSeal(
    radius: Float,
    paper: Color,
    ink: Color,
) {
    val stroke = Stroke(1.dp.toPx())
    val detail = ink.copy(alpha = 0.34f)
    drawCircle(detail, radius * 1.48f, style = stroke)
    repeat(24) { step ->
        rotate(step * 15f) {
            drawLine(
                detail,
                center - Offset(0f, radius * 1.18f),
                center - Offset(0f, radius * if (step % 3 == 0) 1.8f else 1.35f),
                strokeWidth = stroke.width,
            )
            if (step % 3 == 0) drawCircle(ink.copy(alpha = 0.5f), radius * 0.06f, center - Offset(0f, radius * 1.48f))
        }
    }
    drawCircle(paper, radius)
    drawCircle(detail, radius, style = stroke)
}
