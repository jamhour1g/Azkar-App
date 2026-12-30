package com.azkar.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.bell
import com.azkar.generated.resources.bell_off
import com.azkar.generated.resources.book_open
import com.azkar.generated.resources.calendar
import com.azkar.generated.resources.chevron_left
import com.azkar.generated.resources.chevron_right
import com.azkar.generated.resources.clock
import com.azkar.generated.resources.compass
import com.azkar.generated.resources.house
import com.azkar.generated.resources.library
import com.azkar.generated.resources.moon
import com.azkar.generated.resources.mosque
import com.azkar.generated.resources.settings
import com.azkar.generated.resources.star
import com.azkar.generated.resources.sun
import com.azkar.generated.resources.sunrise
import com.azkar.generated.resources.sunset
import com.azkar.generated.resources.user
import org.jetbrains.compose.resources.vectorResource

/**
 * The app mark and watermark share an eight-pointed outline. The other symbols use the tint
 * supplied by each control. Their original artwork and Lucide license live in app/assets/icons.
 */
object AzkarIcons {
    /** Keep the gradient when drawing the mark in the header, window and native tray. */
    val Brand: ImageVector
        @Composable get() = rememberBrandMark()

    val Khatim: ImageVector
        get() = khatimWatermark

    /** Fajr's horizon, or a plain mosque wherever the context is "the app", not "a prayer". */
    val Mosque: ImageVector
        @Composable get() = vectorResource(Res.drawable.mosque)

    /** Dhuhr and Asr: the sun at its height. */
    val Sun: ImageVector
        @Composable get() = vectorResource(Res.drawable.sun)

    /** Fajr: a sun resting on its horizon, rays above it. */
    val Sunrise: ImageVector
        @Composable get() = vectorResource(Res.drawable.sunrise)

    /** Maghrib: the same sun, dropped below its line. */
    val Sunset: ImageVector
        @Composable get() = vectorResource(Res.drawable.sunset)

    /** Isha, and the header's dark-mode toggle. */
    val Moon: ImageVector
        @Composable get() = vectorResource(Res.drawable.moon)

    val Bell: ImageVector
        @Composable get() = vectorResource(Res.drawable.bell)

    /**
     * [Bell] with a slash, so "alerts are off" never reads as "alerts".
     *
     * Two glyphs, not one tinted differently: state the reader has to act on deserves a visible
     * change of shape, not the same bell whose only difference is colour — and the slash is exactly
     * how the rest of the app says "off".
     */
    val BellOff: ImageVector
        @Composable get() = vectorResource(Res.drawable.bell_off)

    val Clock: ImageVector
        @Composable get() = vectorResource(Res.drawable.clock)

    val Calendar: ImageVector
        @Composable get() = vectorResource(Res.drawable.calendar)

    /** An enclosed house with a door — Lucide's `house`, for everything that says "home". */
    val Home: ImageVector
        @Composable get() = vectorResource(Res.drawable.house)

    /** Standing book spines — Lucide's `library`, used where the context is the library's contents. */
    val Library: ImageVector
        @Composable get() = vectorResource(Res.drawable.library)

    /**
     * The open book the brand uses everywhere a piece of dhikr is offered.
     *
     * Lucide's `book-open`. The asset pack's own open form had rounded page covers; the upstream
     * outline splits into two crisp leaves, which at the 34dp glyph on the azkar tile keeps the
     * spine and the page ends distinct.
     */
    val BookOpen: ImageVector
        @Composable get() = vectorResource(Res.drawable.book_open)

    val Star: ImageVector
        @Composable get() = vectorResource(Res.drawable.star)

    /**
     * The gear, at the app's 1.6 stroke.
     *
     * Lucide's `settings`. The asset pack's own gear mixed arc radii that collapsed into a lopsided
     * blob at 20dp button size; the upstream contour keeps a uniform curve on every lobe, so it
     * stays a cog at button size — it did when this was a code-built fork of it, and it still does.
     */
    val Settings: ImageVector
        @Composable get() = vectorResource(Res.drawable.settings)

    /** Lucide's `user`: the head and shoulders standing for a profile. */
    val Profile: ImageVector
        @Composable get() = vectorResource(Res.drawable.user)

    val Compass: ImageVector
        @Composable get() = vectorResource(Res.drawable.compass)

    /**
     * Flips with the layout direction, so a "next" affordance points the way the reader is already
     * travelling instead of always to the right.
     */
    val ChevronRight: ImageVector
        @Composable get() = vectorResource(Res.drawable.chevron_right)

    /**
     * The other half of [ChevronRight], for a control that walks back the way the reader came.
     *
     * A mirrored copy of that one rather than a rotated one, because a rotation cannot flip: both
     * ends of a row have to point the way the reader is already travelling — one way in a left-to-
     * right layout and the other in a right-to-left one — and only a pair that each carry their own
     * mirroring manages that in both.
     */
    val ChevronStart: ImageVector
        @Composable get() = vectorResource(Res.drawable.chevron_left)
}
