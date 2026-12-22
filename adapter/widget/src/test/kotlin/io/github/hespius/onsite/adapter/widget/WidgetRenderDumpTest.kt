package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.ThemeMode
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Saves PNGs of the real widget (composed, translated to RemoteViews, applied, laid out and painted, as a launcher does) to
 * `adapter/widget/build/widget-renders/`, so that a review can look at it without writing a throwaway test. It does nothing, and
 * is reported as skipped, unless it is asked for:
 *
 *     ONSITE_WIDGET_RENDERS=1 ./gradlew :adapter:widget:testDebugUnitTest --tests "*WidgetRenderDumpTest" --rerun
 *
 * (`--rerun` because Gradle would otherwise take the skipped result from its cache or up-to-date check.) The file names are
 * `<width>x<height>-<state>.png`, in dp: sizes 357x185, 276x160, 334x173, 357x285 and 155x173, and the states met, in-progress,
 * weekly, no-goal, detection-stopped, august-2026 (six week rows) and marks (a visit, a two-day vacation, a day off, a removed
 * visit, a visited holiday and today visited). Options, each an environment variable or, with the same name in lower case and
 * dots, a system property (`onsite.widget.seed`) when the test JVM is given one:
 *
 *  - `ONSITE_WIDGET_RENDERS`: `1` or `true` to save the PNGs.
 *  - `ONSITE_WIDGET_SEED`: the seed color of the theme, as hex (`7CC7FF`, `#7CC7FF` or `FF7CC7FF`); without it the default design.
 *  - `ONSITE_WIDGET_FONT_SCALE`: the font scale, 1.0 by default (1.3 for the largest the tests check).
 *  - `ONSITE_WIDGET_DPI`: the screen density, 420 by default (2.625 px per dp).
 *
 *  - `ONSITE_WIDGET_LANGUAGE`: the language, for example `pt-BR` or `pt`; English by default. The PNGs are as many px as the box is dp times the density.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetRenderDumpTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun setting(name: String): String? = System.getenv(name) ?: System.getProperty(name.lowercase().replace('_', '.'))

    private fun seedAppearance(): Appearance {
        val seed = setting("ONSITE_WIDGET_SEED")?.trim()?.removePrefix("#")?.takeIf { it.isNotEmpty() } ?: return Appearance.DEFAULT
        val argb = seed.toLong(HEX_RADIX).toInt().let { if (seed.length <= RGB_DIGITS) it or OPAQUE else it }
        return Appearance(ThemeMode.DARK, ColorSource.Seed(argb))
    }

    /** A visit, a two-day vacation, a day off, a removed visit, a visited holiday and today visited, in December 2026. */
    private fun marksState(): WidgetState {
        val marks =
            mapOf(
                2 to DayMark.ATTENDED_AUTOMATIC,
                7 to DayMark.VACATION,
                8 to DayMark.VACATION,
                9 to DayMark.ABSENCE,
                10 to DayMark.NOT_ATTENDED_MANUAL,
                25 to DayMark.ATTENDED_MANUAL,
                28 to DayMark.ATTENDED_AUTOMATIC,
            )
        return monthState(5, 8).copy(today = LocalDate.of(2026, 12, 28), month = monthDays(december2026, marks, holidays = setOf(25)))
    }

    @Test
    fun savesPngsOfTheRealWidgetWhenAskedFor() {
        assumeTrue("set ONSITE_WIDGET_RENDERS=1 to save the PNGs", setting("ONSITE_WIDGET_RENDERS") in listOf("1", "true"))
        setting("ONSITE_WIDGET_LANGUAGE")?.let { RuntimeEnvironment.setQualifiers("+" + it.trim().replace("-", "-r").replace("--r", "-")) }
        val appearance = seedAppearance()
        val scale = setting("ONSITE_WIDGET_FONT_SCALE")?.toFloat() ?: 1f
        val dpi = setting("ONSITE_WIDGET_DPI")?.toInt() ?: PHONE_DENSITY_DPI
        val directory = File("build/widget-renders").absoluteFile.also { it.mkdirs() }
        directory.listFiles { file -> file.extension == "png" }?.forEach { it.delete() }

        val weekly = monthState(2, 3).copy(cadence = Cadence.WEEKLY, periodStart = LocalDate.of(2026, 12, 14), attendedThisMonth = 12)
        val states =
            listOf(
                "met" to monthState(8, 8).withMonth(),
                "in-progress" to monthState(5, 8).withMonth(),
                "weekly" to weekly.withMonth(),
                "no-goal" to monthState(5, 8).copy(target = null).withMonth(),
                "detection-stopped" to monthState(5, 8).copy(canDetect = false).withMonth(),
                "august-2026" to monthState(5, 8).withMonth(august2026, LocalDate.of(2026, 8, 12)),
                "marks" to marksState(),
            )
        val sizes = listOf(DpSize(357.dp, 185.dp), DpSize(276.dp, 160.dp), DpSize(334.dp, 173.dp), DpSize(357.dp, 285.dp), DpSize(155.dp, 173.dp))
        for (size in sizes) {
            for ((name, state) in states) {
                val painted = paint(context, state.copy(appearance = appearance), size, scale, dpi)
                val file = File(directory, "${size.width.value.toInt()}x${size.height.value.toInt()}-$name.png")
                file.outputStream().use { painted.bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
            }
        }
        println("widget renders saved to $directory")
    }

    private companion object {
        const val HEX_RADIX = 16
        const val RGB_DIGITS = 6
        const val OPAQUE = 0xFF000000.toInt()
        const val PNG_QUALITY = 100
    }
}
