package io.github.hespius.onsite.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Target API (ui/theme): `fun MarkColors.vacation(scheme: ColorScheme): Color` (member of object MarkColors, or an
 * extension), the vacation day-mark colour for a scheme. The fixed #F2B33D is only ~1.8:1 on light backgrounds, so
 * light schemes must derive a darker colour (non-text graphics need >= 3:1, WCAG 1.4.11).
 */
class VacationColorContrastTest {
    private val seeds =
        listOf(
            0xFFB8F28B,
            0xFF7CC7FF,
            0xFFFFB86B,
            0xFFF5A3D0,
            0xFFC4B5FD,
            0xFF5EEAD4,
            0xFFFDE047,
            0xFFFCA5A5,
        ).map { it.toInt() }

    @Test
    fun vacationMarkHasAtLeast3To1AgainstTheLightBackgroundForDefaultAndPresets() {
        for (seed in seeds) {
            val scheme = onsiteColorScheme(Appearance(ThemeMode.LIGHT, ColorSource.Seed(seed)), isSystemDark = false)
            assertContrast(scheme, "seed=#${Integer.toHexString(seed)}")
        }
        assertContrast(onsiteColorScheme(Appearance.DEFAULT.copy(themeMode = ThemeMode.LIGHT), false), "default light")
    }

    @Test
    fun vacationMarkHasAtLeast3To1AgainstTheSurfaceInLightSchemes() {
        for (seed in seeds) {
            val scheme = onsiteColorScheme(Appearance(ThemeMode.LIGHT, ColorSource.Seed(seed)), isSystemDark = false)
            val c = contrast(MarkColors.vacation(scheme), scheme.surface)
            assertTrue("surface seed=#${Integer.toHexString(seed)} was $c", c >= MIN_CONTRAST)
        }
    }

    @Test
    fun vacationMarkStaysVisibleInTheDefaultDarkScheme() {
        val scheme = onsiteColorScheme(Appearance.DEFAULT, isSystemDark = false)

        assertTrue(contrast(MarkColors.vacation(scheme), scheme.background) >= MIN_CONTRAST)
    }

    private fun assertContrast(
        scheme: ColorScheme,
        label: String,
    ) {
        val c = contrast(MarkColors.vacation(scheme), scheme.background)
        assertTrue("vacation/background $label was $c", c >= MIN_CONTRAST)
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
        const val MIN_CONTRAST = 3.0
    }
}
