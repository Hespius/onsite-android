package io.github.hespius.onsite.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Target API (ui/theme): `fun onsiteColorScheme(appearance: Appearance, isSystemDark: Boolean,
 * wallpaper: ColorScheme? = null): ColorScheme`.
 *
 * Token mapping for the default appearance (design spec, "Visual tokens"):
 * background -> bg, surface -> surface, surfaceContainerHigh -> surface-high, outline -> outline,
 * onSurface -> text, primary -> accent, onPrimary -> on-accent.
 */
class ThemeContrastTest {
    private val presets =
        listOf(
            0xFFB8F28B,
            0xFF7CC7FF,
            0xFFFFB86B,
            0xFFF5A3D0,
            0xFFC4B5FD,
            0xFF5EEAD4,
            0xFFFDE047,
            0xFFFCA5A5,
            0xFFE30613,
            0xFF0B2A5B,
        ).map { it.toInt() }

    private fun appearance(
        mode: ThemeMode,
        seed: Int,
    ) = Appearance(mode, ColorSource.Seed(seed))

    @Test
    fun defaultAppearanceYieldsTheSpecTokens() {
        val scheme = onsiteColorScheme(Appearance.DEFAULT, isSystemDark = false)

        assertEquals(0xFF0E1211.toInt(), scheme.background.toArgb())
        assertEquals(0xFF1A201E.toInt(), scheme.surface.toArgb())
        assertEquals(0xFF232B28.toInt(), scheme.surfaceContainerHigh.toArgb())
        assertEquals(0xFF3A4541.toInt(), scheme.outline.toArgb())
        assertEquals(0xFFEEF2EF.toInt(), scheme.onSurface.toArgb())
        assertEquals(0xFFB8F28B.toInt(), scheme.primary.toArgb())
        assertEquals(0xFF0E1211.toInt(), scheme.onPrimary.toArgb())
    }

    @Test
    fun everyPresetKeepsReadableContrastInDarkAndLight() {
        for (seed in presets) {
            for (mode in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
                val scheme = onsiteColorScheme(appearance(mode, seed), isSystemDark = false)
                val label = "seed=#${Integer.toHexString(seed)} mode=$mode"

                assertTrue(
                    "onSurface/surface $label",
                    contrast(scheme.onSurface, scheme.surface) >= MIN_CONTRAST,
                )
                assertTrue(
                    "onPrimary/primary $label",
                    contrast(scheme.onPrimary, scheme.primary) >= MIN_CONTRAST,
                )
            }
        }
    }

    @Test
    fun systemModeFollowsTheSystemDarkSetting() {
        val seed = 0xFF7CC7FF.toInt()
        val system = appearance(ThemeMode.SYSTEM, seed)

        assertSameColors(
            onsiteColorScheme(appearance(ThemeMode.DARK, seed), isSystemDark = false),
            onsiteColorScheme(system, isSystemDark = true),
        )
        assertSameColors(
            onsiteColorScheme(appearance(ThemeMode.LIGHT, seed), isSystemDark = true),
            onsiteColorScheme(system, isSystemDark = false),
        )
    }

    @Test
    fun forcedModeIgnoresTheSystemDarkSetting() {
        val dark = appearance(ThemeMode.DARK, 0xFF7CC7FF.toInt())

        assertSameColors(
            onsiteColorScheme(dark, isSystemDark = false),
            onsiteColorScheme(dark, isSystemDark = true),
        )
    }

    private fun roles(s: ColorScheme): Map<String, Color> =
        mapOf(
            "primary" to s.primary,
            "onPrimary" to s.onPrimary,
            "primaryContainer" to s.primaryContainer,
            "onPrimaryContainer" to s.onPrimaryContainer,
            "inversePrimary" to s.inversePrimary,
            "secondary" to s.secondary,
            "onSecondary" to s.onSecondary,
            "secondaryContainer" to s.secondaryContainer,
            "onSecondaryContainer" to s.onSecondaryContainer,
            "tertiary" to s.tertiary,
            "onTertiary" to s.onTertiary,
            "tertiaryContainer" to s.tertiaryContainer,
            "onTertiaryContainer" to s.onTertiaryContainer,
            "background" to s.background,
            "onBackground" to s.onBackground,
            "surface" to s.surface,
            "onSurface" to s.onSurface,
            "surfaceVariant" to s.surfaceVariant,
            "onSurfaceVariant" to s.onSurfaceVariant,
            "surfaceTint" to s.surfaceTint,
            "inverseSurface" to s.inverseSurface,
            "inverseOnSurface" to s.inverseOnSurface,
            "error" to s.error,
            "onError" to s.onError,
            "errorContainer" to s.errorContainer,
            "onErrorContainer" to s.onErrorContainer,
            "outline" to s.outline,
            "outlineVariant" to s.outlineVariant,
            "scrim" to s.scrim,
            "surfaceBright" to s.surfaceBright,
            "surfaceDim" to s.surfaceDim,
            "surfaceContainer" to s.surfaceContainer,
            "surfaceContainerHigh" to s.surfaceContainerHigh,
            "surfaceContainerHighest" to s.surfaceContainerHighest,
            "surfaceContainerLow" to s.surfaceContainerLow,
            "surfaceContainerLowest" to s.surfaceContainerLowest,
        )

    /** ColorScheme has no value equality, so compare every color role. */
    private fun assertSameColors(
        expected: ColorScheme,
        actual: ColorScheme,
    ) {
        val actualRoles = roles(actual)
        for ((role, color) in roles(expected)) {
            assertEquals("role $role", color.toArgb(), actualRoles.getValue(role).toArgb())
        }
    }

    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val l1 = luminance(a)
        val l2 = luminance(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun luminance(c: Color): Double {
        fun lin(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    }

    private companion object {
        const val MIN_CONTRAST = 4.5
    }
}
