package io.github.hespius.onsite.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.dynamicColorScheme
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode

/** Fixed colors for day marks, readable on both light and dark dynamic schemes. */
object MarkColors {
    /** Amber of the dark schemes. Light schemes use [vacation] with a scheme, which is darker. */
    val vacation = Color(0xFFF2B33D)
    val goalMet = Color(0xFF2E7D32)

    private val vacationOnLight = Color(0xFFB7791F)
    private const val LIGHT_BACKGROUND_LUMINANCE = 0.5f
    private const val DARK_TEXT_LUMINANCE = 0.179f

    /** Vacation colour for [scheme]: a darker amber on light schemes keeps 3:1 against the background (WCAG 1.4.11). */
    fun vacation(scheme: ColorScheme): Color =
        if (scheme.background.luminance() > LIGHT_BACKGROUND_LUMINANCE) vacationOnLight else vacation

    /** Black or white, whichever reads better (4.5:1) on [vacation] for [scheme]. */
    fun onVacation(scheme: ColorScheme): Color =
        if (vacation(scheme).luminance() > DARK_TEXT_LUMINANCE) Color.Black else Color.White
}

private val DefaultSeed = (Appearance.DEFAULT.colorSource as ColorSource.Seed).argb

/** Hand-made dark scheme of the design spec: the default look of the app (decision D2). */
private val DefaultDarkScheme =
    darkColorScheme(
        primary = Color(0xFFB8F28B),
        onPrimary = Color(0xFF0E1211),
        primaryContainer = Color(0xFF2F4A22),
        onPrimaryContainer = Color(0xFFD6F8BC),
        inversePrimary = Color(0xFF3B6A1E),
        secondary = Color(0xFFB5CCA8),
        onSecondary = Color(0xFF0E1211),
        secondaryContainer = Color(0xFF2B3A2A),
        onSecondaryContainer = Color(0xFFD6E8CC),
        tertiary = Color(0xFFF2B33D),
        onTertiary = Color(0xFF0E1211),
        tertiaryContainer = Color(0xFF4A3A10),
        onTertiaryContainer = Color(0xFFFFE2A0),
        background = Color(0xFF0E1211),
        onBackground = Color(0xFFEEF2EF),
        surface = Color(0xFF1A201E),
        onSurface = Color(0xFFEEF2EF),
        surfaceVariant = Color(0xFF232B28),
        onSurfaceVariant = Color(0xFFA9B4AE),
        surfaceTint = Color(0xFFB8F28B),
        inverseSurface = Color(0xFFEEF2EF),
        inverseOnSurface = Color(0xFF0E1211),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF3A4541),
        outlineVariant = Color(0xFF2B3430),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF2B3430),
        surfaceDim = Color(0xFF0E1211),
        surfaceContainerLowest = Color(0xFF0E1211),
        surfaceContainerLow = Color(0xFF151A18),
        surfaceContainer = Color(0xFF1A201E),
        surfaceContainerHigh = Color(0xFF232B28),
        surfaceContainerHighest = Color(0xFF2B3430),
    )

/**
 * The colour scheme for an [appearance]. Pure, so it is unit-testable and shared with previews.
 *
 * The default appearance (dark + default seed) is the hand-made scheme of the spec; any other seed and the
 * light theme are generated from the seed (Material Color Utilities through material-kolor), which keeps the
 * contrast readable. [wallpaper] is the platform dynamic scheme, used only for [ColorSource.Wallpaper].
 */
fun onsiteColorScheme(
    appearance: Appearance,
    isSystemDark: Boolean,
    wallpaper: ColorScheme? = null,
): ColorScheme {
    val dark = isDarkTheme(appearance, isSystemDark)
    val source = appearance.colorSource
    if (source is ColorSource.Wallpaper && wallpaper != null) return wallpaper
    val seed = (source as? ColorSource.Seed)?.argb ?: DefaultSeed
    return if (dark && seed == DefaultSeed) {
        DefaultDarkScheme
    } else {
        dynamicColorScheme(seedColor = Color(seed), isDark = dark, isAmoled = false)
    }
}

/** True when [appearance] resolves to a dark theme given the system setting. */
fun isDarkTheme(
    appearance: Appearance,
    isSystemDark: Boolean,
): Boolean =
    when (appearance.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemDark
    }

/** Material 3 theme of the app: the user's [appearance], Space Grotesk and Inter, and the wallpaper palette on Android 12+. */
@Composable
fun OnsiteTheme(
    appearance: Appearance = Appearance.DEFAULT,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = isDarkTheme(appearance, systemDark)
    val wallpaper =
        if (appearance.colorSource is ColorSource.Wallpaper && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            null
        }
    val colorScheme = remember(appearance, systemDark, wallpaper) { onsiteColorScheme(appearance, systemDark, wallpaper) }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = OnsiteTypography,
        content = content,
    )
}
