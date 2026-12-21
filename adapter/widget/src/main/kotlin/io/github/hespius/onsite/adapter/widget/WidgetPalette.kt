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
)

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
