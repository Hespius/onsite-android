package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.glance.color.ColorProvider
import com.materialkolor.dynamicColorScheme
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/** The colors one widget draws with. */
internal data class WidgetPalette(
    val background: Color,
    val onBackground: Color,
    val accent: Color,
    val onAccent: Color,
    val muted: Color,
    val track: Color,
    val tile: Color,
    /** The last-week tiles carry their own colors so they keep their contrast on the accent background. */
    val dayVisitedFill: Color = accent,
    val dayVisitedText: Color = onAccent,
    val dayIdleFill: Color = tile,
    val dayIdleText: Color = muted,
    /** Vacation in the month panel: its own color, far from the visit and idle fills in every palette. */
    val dayVacationFill: Color = vacationFill(background, dayVisitedFill, dayIdleFill),
    val dayVacationText: Color = vacationText(dayVacationFill),
)

// The ambers are those of MarkColors in the app's Theme.kt (the calendar's vacation color): bright on dark backgrounds, darker on
// light ones. When an amber is taken for the visit color (a seed close to amber), the vacation color moves to a blue instead.
private const val VACATION_AMBER_LIGHT = 0xFFF2B33D
private const val VACATION_AMBER_DARK = 0xFFB7791F
private const val VACATION_BLUE_LIGHT = 0xFF7FB0F5
private const val VACATION_BLUE_DARK = 0xFF2A62B8
private const val LIGHT_BACKGROUND = 0.5f
private const val DARK_TEXT_LUMINANCE = 0.179f
private const val MIN_FILL_CONTRAST = 3.2f
private const val MIN_SEPARATION = 32.0
private const val SHIFT_STEPS = 20
private const val FLARE = 0.05f

private fun contrastOf(
    a: Color,
    b: Color,
): Float = (maxOf(a.luminance(), b.luminance()) + FLARE) / (minOf(a.luminance(), b.luminance()) + FLARE)

/**
 * [base] moved toward black or white, whichever gives the background more contrast, until it keeps [MIN_FILL_CONTRAST] against
 * [background]. At 0.179 black and white give the same contrast (4.6), so the search always ends before the last step.
 */
private fun shiftedFor(
    base: Color,
    background: Color,
): Color {
    val away = if (background.luminance() > DARK_TEXT_LUMINANCE) Color.Black else Color.White
    return (0..SHIFT_STEPS).asSequence()
        .map { lerp(base, away, it.toFloat() / SHIFT_STEPS) }
        .first { contrastOf(it, background) >= MIN_FILL_CONTRAST || it == away }
}

private fun vacationFill(
    background: Color,
    visit: Color,
    idle: Color,
): Color {
    val light = background.luminance() > LIGHT_BACKGROUND
    val candidates =
        listOf(if (light) VACATION_AMBER_DARK else VACATION_AMBER_LIGHT, if (light) VACATION_BLUE_DARK else VACATION_BLUE_LIGHT)
            .map { shiftedFor(Color(it), background) }

    fun separation(color: Color) = minOf(deltaE(color, visit), deltaE(color, idle))
    return candidates.firstOrNull { separation(it) >= MIN_SEPARATION } ?: candidates.maxBy(::separation)
}

/** Black or white, whichever reads better on [fill]. */
private fun vacationText(fill: Color): Color = if (fill.luminance() > DARK_TEXT_LUMINANCE) Color.Black else Color.White

/** CIE76 distance of two opaque colors, in L*a*b*. */
private fun deltaE(
    a: Color,
    b: Color,
): Double {
    val (l1, a1, b1) = lab(a)
    val (l2, a2, b2) = lab(b)
    return sqrt((l1 - l2).pow(2) + (a1 - a2).pow(2) + (b1 - b2).pow(2))
}

private fun lab(color: Color): Triple<Double, Double, Double> {
    fun linear(channel: Float) = channel.toDouble().let { if (it <= SRGB_KNEE) it / SRGB_LOW else ((it + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA) }
    val r = linear(color.red)
    val g = linear(color.green)
    val bl = linear(color.blue)
    val x = (0.4124 * r + 0.3576 * g + 0.1805 * bl) / WHITE_X
    val y = 0.2126 * r + 0.7152 * g + 0.0722 * bl
    val z = (0.0193 * r + 0.1192 * g + 0.9505 * bl) / WHITE_Z

    fun f(t: Double) = if (t > LAB_KNEE) cbrt(t) else LAB_SLOPE * t + LAB_SHIFT
    return Triple(LAB_L * f(y) - LAB_L_OFFSET, LAB_A * (f(x) - f(y)), LAB_B * (f(y) - f(z)))
}

private const val SRGB_KNEE = 0.04045
private const val SRGB_LOW = 12.92
private const val SRGB_OFFSET = 0.055
private const val SRGB_SCALE = 1.055
private const val SRGB_GAMMA = 2.4
private const val WHITE_X = 0.95047
private const val WHITE_Z = 1.08883
private const val LAB_L = 116.0
private const val LAB_L_OFFSET = 16.0
private const val LAB_A = 500.0
private const val LAB_B = 200.0
private const val LAB_KNEE = 0.008856
private const val LAB_SLOPE = 7.787
private const val LAB_SHIFT = 16.0 / 116

private val DefaultDark =
    WidgetPalette(
        background = Color(0xFF0E1211),
        onBackground = Color(0xFFEEF2EF),
        accent = Color(0xFFB8F28B),
        onAccent = Color(0xFF0E1211),
        muted = Color(0xFFA9B4AE),
        track = Color(0xFF2A3330),
        tile = Color(0xFF232B28),
    )

/** Detection stopped: the widget turns orange whatever the theme. */
internal val WarningPalette =
    WidgetPalette(
        background = Color(0xFF2A1F12),
        onBackground = Color(0xFFE8D6C2),
        accent = Color(0xFFFFB86B),
        onAccent = Color(0xFF2A1F12),
        muted = Color(0xFFE8D6C2),
        track = Color(0xFF3F2E1A),
        tile = Color(0xFF3F2E1A),
        // Vacation is a pale blue here: the orange palette has no amber left that is not the visit color.
        dayVacationFill = Color(0xFF9CC3F0),
        dayVacationText = Color(0xFF1B1408),
    )

/**
 * Colors for [appearance]. The default appearance uses the hand-made design tokens (ADR 0008, D2); any other
 * seed, and the light theme, use the generated scheme. [context] lets the wallpaper source use the system's
 * dynamic colors on Android 12+; without it, or before 12, the wallpaper falls back to the default seed.
 */
internal fun widgetColors(
    appearance: Appearance,
    isSystemDark: Boolean,
    context: Context? = null,
): WidgetPalette {
    val dark =
        when (appearance.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> isSystemDark
        }
    val source = appearance.colorSource
    if (dark && source == Appearance.DEFAULT.colorSource) return DefaultDark
    val scheme =
        when {
            source is ColorSource.Seed -> dynamicColorScheme(seedColor = Color(source.argb), isDark = dark, isAmoled = false)
            context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            else -> dynamicColorScheme(seedColor = Color(DEFAULT_SEED), isDark = dark, isAmoled = false)
        }
    return scheme.toPalette()
}

private const val DEFAULT_SEED = 0xFFB8F28B

private fun ColorScheme.toPalette() =
    WidgetPalette(
        background = background,
        onBackground = onBackground,
        accent = primary,
        onAccent = onPrimary,
        muted = onSurfaceVariant,
        track = surfaceVariant,
        tile = surfaceContainerHigh,
    )

/** The goal-met palette: the accent becomes the background, and the week tiles are re-derived for it. */
internal fun WidgetPalette.goalMet(): WidgetPalette {
    val away = if (onAccent.luminance() < HALF) Color.White else Color.Black
    val idle = lerp(accent, away, IDLE_TILE_BLEND)
    val metVacation = vacationFill(accent, onAccent, idle)
    return copy(
        background = accent,
        onBackground = onAccent,
        accent = onAccent,
        muted = onAccent,
        tile = idle,
        dayVisitedFill = onAccent,
        dayVisitedText = accent,
        dayIdleFill = idle,
        dayIdleText = onAccent,
        dayVacationFill = metVacation,
        dayVacationText = vacationText(metVacation),
    )
}

private const val HALF = 0.5f
private const val IDLE_TILE_BLEND = 0.2f

/**
 * Colors as Glance providers. With the SYSTEM theme day and night differ, so a system dark switch recolors the
 * widget without a republish (on API 31+ only; on API 26-30 the colors stay until the next update); forced
 * themes give the same color for both. [current] is the palette for the mode
 * at render time, for the ring bitmap, which cannot follow a later switch until the next redraw.
 */
internal class WidgetTheme(
    private val day: WidgetPalette,
    private val night: WidgetPalette,
    isSystemDark: Boolean,
) {
    val current: WidgetPalette = if (isSystemDark) night else day
    val background = provider { it.background }
    val onBackground = provider { it.onBackground }
    val accent = provider { it.accent }
    val onAccent = provider { it.onAccent }
    val muted = provider { it.muted }
    val track = provider { it.track }
    val dayVisitedFill = provider { it.dayVisitedFill }
    val dayVisitedText = provider { it.dayVisitedText }
    val dayIdleFill = provider { it.dayIdleFill }
    val dayIdleText = provider { it.dayIdleText }
    val dayVacationFill = provider { it.dayVacationFill }
    val dayVacationText = provider { it.dayVacationText }

    private fun provider(select: (WidgetPalette) -> Color) = ColorProvider(day = select(day), night = select(night))
}

internal fun widgetTheme(
    appearance: Appearance,
    isSystemDark: Boolean,
    context: Context,
    warning: Boolean,
    met: Boolean,
): WidgetTheme {
    fun palette(dark: Boolean) =
        when {
            warning -> WarningPalette
            met -> widgetColors(appearance, dark, context).goalMet()
            else -> widgetColors(appearance, dark, context)
        }
    return WidgetTheme(palette(false), palette(true), isSystemDark)
}
