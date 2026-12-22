package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import android.os.Process
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.MonthDay
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBinder
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The month panel as a launcher draws it: composed, translated to RemoteViews, applied, laid out and painted (see paintPart).
// Colors come from the palettes, never typed here. The today outline is drawn in WidgetPalette.onBackground; the holiday dot
// uses the text color of the tile it sits on. A vacation day is told from a visit by its color and by an underlined number.

private val december = YearMonth.of(2026, 12)
private val august = YearMonth.of(2026, 8)
private val february = YearMonth.of(2027, 2)
private val today: LocalDate = LocalDate.of(2026, 12, 22)

private val darkPalette = widgetColors(Appearance.DEFAULT, isSystemDark = true)
private val metPalette = darkPalette.goalMet()

private val lightSeedPalette = widgetColors(Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFF4CAF50.toInt())), isSystemDark = false)
private val yellowSeedPalette = widgetColors(Appearance(ThemeMode.DARK, ColorSource.Seed(0xFFFFEB3B.toInt())), isSystemDark = true)

private val phoneBox = DpSize(123.dp, 144.dp)
private val phoneStep = WidgetStep.Medium

private fun context(): Context = ApplicationProvider.getApplicationContext()

private fun paintMonth(
    days: List<MonthDay>,
    today: LocalDate?,
    palette: WidgetPalette,
    size: DpSize = phoneBox,
    step: WidgetStep = phoneStep,
    fontScale: Float = 1f,
    densityDpi: Int = BASE_DENSITY_DPI,
    width: Dp = size.width,
): PaintedWidget {
    val theme = WidgetTheme(palette, palette, isSystemDark = false)
    return paintPart(context(), size, theme, fontScale, densityDpi) { MonthPanel(days, today, theme, step, width) }
}

private val digits = Regex("\\d{1,2}")

private fun numberViews(painted: PaintedWidget): Map<Int, PlacedView> =
    contentViews(painted.root).filter { it.text?.matches(digits) == true }.associateBy { it.text!!.toInt() }

private fun letterViews(painted: PaintedWidget): List<PlacedView> =
    contentViews(painted.root).filter { it.view is TextView && it.text?.matches(digits) == false }.sortedBy { it.left }

private fun centerX(view: PlacedView) = (view.left + view.right) / 2f

private fun centerY(view: PlacedView) = (view.top + view.bottom) / 2f

/** The sorted centers of groups of values that are at most [tolerance] apart. */
private fun clusters(
    values: List<Float>,
    tolerance: Float,
): List<Float> {
    val groups = mutableListOf<MutableList<Float>>()
    values.sorted().forEach { value ->
        val last = groups.lastOrNull()
        if (last != null && value - last.last() <= tolerance) last += value else groups += mutableListOf(value)
    }
    return groups.map { it.average().toFloat() }
}

private fun indexIn(
    centers: List<Float>,
    value: Float,
) = centers.indices.minBy { abs(centers[it] - value) }

private fun near(
    pixel: Int,
    color: Color,
    tolerance: Int = 6,
): Boolean {
    val expected = color.toArgb()
    return listOf(16, 8, 0).all { shift -> abs(((pixel shr shift) and 0xFF) - ((expected shr shift) and 0xFF)) <= tolerance }
}

/** The color most of the pixels in the box of [view] have: the tile it sits on, or the background when it has none. */
private fun surfaceOf(
    painted: PaintedWidget,
    view: PlacedView,
): Color {
    val counts = HashMap<Int, Int>()
    for (y in view.top.coerceAtLeast(0) until view.bottom.coerceAtMost(painted.bitmap.height)) {
        for (x in view.left.coerceAtLeast(0) until view.right.coerceAtMost(painted.bitmap.width)) {
            counts.merge(painted.bitmap.getPixel(x, y), 1, Int::plus)
        }
    }
    return Color(counts.maxBy { it.value }.key)
}

private fun struck(view: View): Boolean {
    val text = (view as TextView).text
    val span = (text as? Spanned)?.getSpans(0, text.length, StrikethroughSpan::class.java).orEmpty().isNotEmpty()
    return span || (view.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG) != 0
}

private fun underlined(view: View): Boolean {
    val text = (view as TextView).text
    val span = (text as? Spanned)?.getSpans(0, text.length, UnderlineSpan::class.java).orEmpty().isNotEmpty()
    return span || (view.paintFlags and Paint.UNDERLINE_TEXT_FLAG) != 0
}

private fun rgbDistance(
    pixel: Int,
    color: Color,
): Double {
    val expected = color.toArgb()
    return sqrt(listOf(16, 8, 0).sumOf { shift -> (((pixel shr shift) and 0xFF) - ((expected shr shift) and 0xFF)).toDouble().pow(2) })
}

private fun rgbDistance(
    a: Color,
    b: Color,
) = rgbDistance(a.toArgb(), b)

/** The CIE L*a*b* coordinates (D65) of an opaque sRGB color. */
private fun labOf(color: Color): List<Double> {
    fun linear(channel: Float): Double = channel.toDouble().let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
    val (r, g, b) = listOf(linear(color.red), linear(color.green), linear(color.blue))
    val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883

    fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
    return listOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
}

/** The perceptual distance between two colors: the Euclidean distance in CIE L*a*b* (CIE76 delta E). */
private fun deltaE(
    a: Color,
    b: Color,
): Double = labOf(a).zip(labOf(b)).sumOf { (p, q) -> (p - q).pow(2) }.let(::sqrt)

private val palettesOnScreen = listOf("default dark" to darkPalette, "goal met" to metPalette)

private val marks =
    mapOf(
        2 to DayMark.ATTENDED_AUTOMATIC,
        3 to DayMark.ATTENDED_MANUAL,
        4 to DayMark.NOT_ATTENDED_MANUAL,
        5 to DayMark.ATTENDED_AUTOMATIC,
        7 to DayMark.VACATION,
        8 to DayMark.ABSENCE,
    )

/** What is wrong with the grid of [month]: rows, the column of every day and the weekday letters above them. */
private fun gridProblems(
    month: YearMonth,
    expectedRows: Int,
    density: Int,
): List<String> {
    val painted = paintMonth(monthDays(month), null, darkPalette, densityDpi = density)
    val numbers = numberViews(painted)
    val tolerance = 3f * painted.density
    val rows = clusters(numbers.values.map(::centerY), tolerance)
    val columns = clusters(numbers.values.map(::centerX), tolerance)
    val firstColumn = month.atDay(1).dayOfWeek.value - 1
    val problems = mutableListOf<String>()
    if (numbers.size != month.lengthOfMonth()) problems += "${numbers.size} numbers, expected ${month.lengthOfMonth()}"
    if (rows.size != expectedRows) problems += "$month at $density dpi: ${rows.size} rows, expected $expectedRows"
    if (columns.size != 7) problems += "$month at $density dpi: ${columns.size} columns, expected 7"
    numbers.forEach { (day, view) ->
        val column = indexIn(columns, centerX(view))
        val row = indexIn(rows, centerY(view))
        if (column != (day + firstColumn - 1) % 7) problems += "$month day $day is in column $column"
        if (row != (day + firstColumn - 1) / 7) problems += "$month day $day is in row $row"
    }
    val letters = letterViews(painted)
    letters.forEachIndexed { index, letter ->
        if (columns.size == 7 && abs(centerX(letter) - columns[index]) > 4f * painted.density) {
            problems += "$month letter ${letter.text} is not over its column"
        }
        if (letter.bottom > numbers.values.minOf { it.top }) problems += "$month letter ${letter.text} is not above the numbers"
    }
    return problems
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetMonthTest {
    @Test
    fun december_2026_has_five_week_rows_with_the_1st_in_the_tuesday_column() {
        testDensities.flatMap { gridProblems(december, expectedRows = 5, density = it) }.shouldBeEmpty()
    }

    @Test
    fun august_2026_has_six_week_rows_with_the_1st_on_saturday() {
        testDensities.flatMap { gridProblems(august, expectedRows = 6, density = it) }.shouldBeEmpty()
    }

    @Test
    fun february_2027_has_four_week_rows_with_the_1st_on_monday() {
        testDensities.flatMap { gridProblems(february, expectedRows = 4, density = it) }.shouldBeEmpty()
    }

    @Test
    fun weekday_letters_in_english_start_on_monday() {
        letterViews(paintMonth(monthDays(december), null, darkPalette)).map { it.text } shouldBe
            listOf("M", "T", "W", "T", "F", "S", "S")
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun weekday_letters_in_portuguese_start_on_monday() {
        letterViews(paintMonth(monthDays(december), null, darkPalette)).map { it.text } shouldBe
            listOf("S", "T", "Q", "Q", "S", "S", "D")
    }

    @Test
    fun detected_and_manual_visits_are_filled_with_the_accent() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesOnScreen) {
            for (density in testDensities) {
                val painted = paintMonth(monthDays(december, marks), null, palette, densityDpi = density)
                val numbers = numberViews(painted)
                listOf(2, 3).filterNot { near(surfaceOf(painted, numbers.getValue(it)).toArgb(), palette.dayVisitedFill) }
                    .forEach { problems += "$name at $density dpi: day $it is not filled with the visit color" }
            }
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun a_workday_without_a_mark_and_a_removed_visit_have_the_idle_tile() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesOnScreen) {
            for (density in testDensities) {
                val painted = paintMonth(monthDays(december, marks), null, palette, densityDpi = density)
                val numbers = numberViews(painted)
                listOf(4, 9, 10).filterNot { near(surfaceOf(painted, numbers.getValue(it)).toArgb(), palette.dayIdleFill) }
                    .forEach { problems += "$name at $density dpi: day $it has no idle tile" }
            }
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun a_day_off_has_its_number_struck_through_and_no_other_day_does() {
        val painted = paintMonth(monthDays(december, marks), null, darkPalette)
        val numbers = numberViews(painted)
        struck(numbers.getValue(8).view) shouldBe true
        numbers.filterKeys { it != 8 }.filterValues { struck(it.view) }.keys.shouldBeEmpty()
    }

    @Test
    fun the_vacation_number_is_underlined_and_no_other_number_is() {
        for ((name, palette) in palettesOnScreen) {
            val numbers = numberViews(paintMonth(monthDays(december, marks), null, palette))
            underlined(numbers.getValue(7).view) shouldBe true
            "$name ${numbers.filterKeys { it != 7 }.filterValues { underlined(it.view) }.keys}" shouldBe "$name []"
        }
    }

    @Test
    fun vacation_has_its_own_color_different_from_a_visit_in_both_palettes() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesOnScreen) {
            (palette.dayVacationFill == palette.dayVisitedFill) shouldBe false
            val painted = paintMonth(monthDays(december, marks), null, palette)
            val surface = surfaceOf(painted, numberViews(painted).getValue(7))
            if (!near(surface.toArgb(), palette.dayVacationFill)) problems += "$name: vacation is not filled with the vacation color"
            if (near(surface.toArgb(), palette.dayVisitedFill, tolerance = 24)) problems += "$name: vacation looks like a visit"
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun a_weekend_without_a_mark_has_no_tile_and_with_a_visit_it_is_filled() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesOnScreen) {
            val painted = paintMonth(monthDays(december, marks), null, palette)
            val numbers = numberViews(painted)
            listOf(6, 12).filterNot { near(surfaceOf(painted, numbers.getValue(it)).toArgb(), palette.background) }
                .forEach { problems += "$name: weekend day $it has a tile" }
            if (!near(surfaceOf(painted, numbers.getValue(5)).toArgb(), palette.dayVisitedFill)) problems += "$name: the visit on Saturday 5 is not filled"
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun every_number_is_readable_on_what_it_is_drawn_on() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesOnScreen) {
            val painted = paintMonth(monthDays(december, marks, holidays = setOf(25)), today, palette)
            numberViews(painted).forEach { (day, view) ->
                val ratio = contrast(Color((view.view as TextView).currentTextColor), surfaceOf(painted, view))
                if (ratio < 4.5f) problems += "$name: day $day has a contrast of $ratio"
            }
        }
        problems.shouldBeEmpty()
    }
}

private fun changedPixels(
    a: Bitmap,
    b: Bitmap,
): List<Pair<Int, Int>> =
    (0 until a.height).flatMap { y -> (0 until a.width).filter { x -> a.getPixel(x, y) != b.getPixel(x, y) }.map { x -> x to y } }

private fun withinCell(
    pixels: List<Pair<Int, Int>>,
    cell: PlacedView,
    margin: Int,
) = pixels.all { (x, y) -> x in (cell.left - margin)..(cell.right + margin) && y in (cell.top - margin)..(cell.bottom + margin) }

/** The box of the cell of a day in px: the grid's column and row it sits in, from the centers of the numbers. */
private class Cell(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

private fun cellOf(
    painted: PaintedWidget,
    day: Int,
): Cell {
    val numbers = numberViews(painted)
    val tolerance = 3f * painted.density
    val columns = clusters(numbers.values.map(::centerX), tolerance)
    val rows = clusters(numbers.values.map(::centerY), tolerance)
    val width = columns.zipWithNext { a, b -> b - a }.average().toFloat()
    val height = rows.zipWithNext { a, b -> b - a }.average().toFloat()
    val view = numbers.getValue(day)
    return Cell(
        (centerX(view) - width / 2).roundToInt(),
        (centerY(view) - height / 2).roundToInt(),
        (centerX(view) + width / 2).roundToInt(),
        (centerY(view) + height / 2).roundToInt(),
    )
}

private enum class Side { Left, Top, Right, Bottom }

/** One pixel outside the edge of [cell] and then [depth] px inward, on the middle line of that side. */
private fun scanFrom(
    painted: PaintedWidget,
    cell: Cell,
    side: Side,
    depth: Int,
): List<Int> {
    val bitmap = painted.bitmap
    val middleX = (cell.left + cell.right) / 2
    val middleY = (cell.top + cell.bottom) / 2
    return (-1 until depth).map { step ->
        val x =
            when (side) {
                Side.Left -> cell.left + step
                Side.Right -> cell.right - 1 - step
                else -> middleX
            }
        val y =
            when (side) {
                Side.Top -> cell.top + step
                Side.Bottom -> cell.bottom - 1 - step
                else -> middleY
            }
        bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
    }
}

/** A stretch of pixels along a scan that are all background, or all not. */
private class Stretch(
    val solid: Boolean,
    val length: Int,
    val closestTo: (Color) -> Double,
)

private fun stretches(
    pixels: List<Int>,
    background: Color,
    threshold: Double,
): List<Stretch> {
    val result = mutableListOf<Stretch>()
    var from = 0
    while (from < pixels.size) {
        val solid = rgbDistance(pixels[from], background) > threshold
        var to = from
        while (to < pixels.size && (rgbDistance(pixels[to], background) > threshold) == solid) to++
        val run = pixels.subList(from, to)
        result += Stretch(solid, run.size) { color -> run.minOf { rgbDistance(it, color) } }
        from = to
    }
    return result
}

/** The outline is 1.25 dp and the gap to the fill 1.25 dp, so the window of the scan covers both and 1 dp of fill. */
private const val SCAN_DP = 3.6

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetMonthMarksTest {
    /**
     * Why the outline of day 22 is wrong, per side of its cell: the scan from the edge inward must meet pixels of the outline
     * color. At 420 dpi, on a visited day, that must be followed by background (the gap, at least 1 dp) and then by the fill; at
     * 160 dpi a dp is a pixel and the gap cannot be told from the rounding of the stroke.
     */
    private fun outlineProblems(
        palette: WidgetPalette,
        name: String,
        withVisit: Boolean,
        density: Int,
    ): List<String> {
        val days = monthDays(december, if (withVisit) mapOf(22 to DayMark.ATTENDED_AUTOMATIC) else emptyMap())
        val painted = paintMonth(days, today, palette, densityDpi = density)
        val cell = cellOf(painted, 22)
        val fill = if (withVisit) palette.dayVisitedFill else palette.dayIdleFill
        val threshold = 0.25 * minOf(rgbDistance(palette.background, palette.onBackground), rgbDistance(palette.background, fill))
        val depth = ceil(SCAN_DP * painted.density).toInt() + 2
        return Side.entries.mapNotNull { side ->
            val label = "$name at $density dpi${if (withVisit) " with a visit" else ""}, $side side"
            sideProblem(
                label,
                stretches(scanFrom(painted, cell, side, depth), palette.background, threshold),
                palette,
                fill,
                withVisit && density == PHONE_DENSITY_DPI,
                floor(painted.density).toInt(),
            )
        }
    }

    private fun sideProblem(
        label: String,
        stretches: List<Stretch>,
        palette: WidgetPalette,
        fill: Color,
        gapRequired: Boolean,
        minGap: Int,
    ): String? {
        val ring = rgbDistance(palette.background, palette.onBackground)
        val outline = stretches.indexOfFirst { it.solid && it.closestTo(palette.onBackground) <= 0.4 * ring }
        val gap = stretches.getOrNull(outline + 1)
        val inner = stretches.getOrNull(outline + 2)
        return when {
            outline < 0 -> "$label: no outline color at the edge of the cell"
            !gapRequired -> null
            gap == null || gap.solid || inner == null || !inner.solid -> "$label: no background between the outline and the fill"
            gap.length < minGap -> "$label: the gap between the outline and the fill is ${gap.length} px, under $minGap"
            inner.closestTo(fill) > 0.35 * rgbDistance(palette.background, fill) -> "$label: the fill does not follow the gap"
            else -> null
        }
    }

    private val palettesWithWarning = palettesOnScreen + ("warning" to WarningPalette)

    @Test
    fun today_has_an_outline_on_all_four_sides_in_the_normal_met_and_warning_palettes() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesWithWarning) {
            for (density in testDensities) problems += outlineProblems(palette, name, withVisit = false, density = density)
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun the_outline_of_a_visited_today_is_on_all_four_sides_with_a_gap_before_the_fill() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesWithWarning) {
            for (density in testDensities) problems += outlineProblems(palette, name, withVisit = true, density = density)
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun without_today_nothing_is_outlined_and_a_today_outside_the_month_is_the_same() {
        for ((_, palette) in palettesOnScreen) {
            val days = monthDays(december, marks)
            val none = paintMonth(days, null, palette)
            val other = paintMonth(days, LocalDate.of(2027, 1, 5), palette)
            none.bitmap.sameAs(other.bitmap) shouldBe true
            changedPixels(none.bitmap, paintMonth(days, today, palette).bitmap).isEmpty() shouldBe false
        }
    }

    private fun dotProblems(
        palette: WidgetPalette,
        name: String,
        density: Int,
        marksOf: Map<Int, DayMark>,
    ): List<String> {
        val plain = paintMonth(monthDays(december, marksOf), null, palette, densityDpi = density)
        val holiday = paintMonth(monthDays(december, marksOf, holidays = setOf(25)), null, palette, densityDpi = density)
        val changed = changedPixels(plain.bitmap, holiday.bitmap)
        val cell = numberViews(holiday).getValue(25)
        val label = "$name at $density dpi with ${marksOf[25]}"
        return listOfNotNull(
            "$label: ${changed.size} pixels mark the holiday".takeIf { changed.size < 2 * plain.density * plain.density },
            "$label: the dot reaches outside the cell of the 25th".takeUnless { withinCell(changed, cell, (10 * plain.density).toInt()) },
        )
    }

    @Test
    fun the_25th_has_the_dot_only_when_it_is_a_holiday() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesOnScreen) {
            for (density in testDensities) problems += dotProblems(palette, name, density, emptyMap())
        }
        problems.shouldBeEmpty()
        val plain = paintMonth(monthDays(december), null, darkPalette)
        val flagOff = paintMonth(monthDays(december, holidays = emptySet()), null, darkPalette)
        plain.bitmap.sameAs(flagOff.bitmap) shouldBe true
    }

    @Test
    fun the_dot_of_a_holiday_shows_also_over_a_visit() {
        val problems = mutableListOf<String>()
        for ((name, palette) in palettesOnScreen) {
            for (density in testDensities) problems += dotProblems(palette, name, density, mapOf(25 to DayMark.ATTENDED_AUTOMATIC))
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun an_empty_month_draws_nothing_and_does_not_crash() {
        for ((_, palette) in palettesOnScreen) {
            val painted = paintMonth(emptyList(), today, palette)
            contentViews(painted.root).shouldBeEmpty()
            val background = palette.background
            val stray =
                (0 until painted.bitmap.height).count { y ->
                    (0 until painted.bitmap.width).any { x -> !near(painted.bitmap.getPixel(x, y), background) }
                }
            stray shouldBe 0
        }
    }
}

private data class PanelBox(
    val size: DpSize,
    val step: WidgetStep,
    val name: String,
    val width: Dp,
)

private fun cutOrOutside(
    painted: PaintedWidget,
    size: DpSize,
    label: String,
): List<String> {
    val width = (size.width.value * painted.density).toInt()
    val height = (size.height.value * painted.density).toInt()
    val views = contentViews(painted.root)
    val outside = views.filter { it.left < 0 || it.top < 0 || it.right > width || it.bottom > height }.map { "$label: '${it.text}' is outside the panel" }
    val cut = views.mapNotNull { cutProblem(it) }.map { "$label: $it" }
    val numbers = numberViews(painted).values.toList()
    val overlapping =
        numbers.flatMapIndexed { index, a -> numbers.drop(index + 1).filter { overlap(a, it) }.map { "$label: '${a.text}' overlaps '${it.text}'" } }
    return outside + cut + overlapping
}

/** A month with today on a visited holiday: the cell with the most in it (outline, fill, number and dot). */
private fun busyMonth(month: YearMonth): Pair<List<MonthDay>, LocalDate> {
    val day = if (month == august) 28 else 22
    return monthDays(month, mapOf(day to DayMark.ATTENDED_AUTOMATIC), holidays = setOf(day)) to month.atDay(day)
}

private val busyMonths = listOf(august, december)

/** The smallest drawn number, in sp before the font scale is applied (the inverse of what a TextView does with its size). */
private fun smallestNumberSp(
    painted: PaintedWidget,
    densityDpi: Int,
    fontScale: Float,
): Double {
    val configuration =
        Configuration(context().resources.configuration).apply {
            this.fontScale = fontScale
            this.densityDpi = densityDpi
        }
    val metrics = context().createConfigurationContext(configuration).resources.displayMetrics
    val px = numberViews(painted).values.minOf { (it.view as TextView).textSize }
    var low = 1.0
    var high = 60.0
    repeat(40) {
        val middle = (low + high) / 2
        if (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, middle.toFloat(), metrics) <= px) low = middle else high = middle
    }
    return low
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetMonthNumberSizeTest {
    private val compactHeight = WidgetSizes.LargeCompact.height.value - 2 * metricsFor(WidgetStep.Compact).verticalPadding.value

    /** [width] is what the layout guarantees at that declared size; the box is that wide. */
    private fun painted(
        month: YearMonth,
        width: Float,
        height: Float,
        step: WidgetStep,
        density: Int,
        scale: Float,
        withDot: Boolean = true,
    ): PaintedWidget {
        val (days, today) = busyMonth(month)
        val shown = if (withDot) days else days.map { it.copy(isHoliday = false) }
        val size = DpSize(width.dp, height.dp)
        return paintMonth(shown, today, darkPalette, size, step, scale, density, width.dp)
    }

    private fun sizeAndWholeness(
        label: String,
        painted: PaintedWidget,
        width: Float,
        height: Float,
        density: Int,
        scale: Float,
    ): Pair<Double, List<String>> {
        val problems = cutOrOutside(painted, DpSize(width.dp, height.dp), label).toMutableList()
        if (numberViews(painted).size < 28) problems += "$label: numbers missing"
        return smallestNumberSp(painted, density, scale) to problems
    }

    /** Every month, density and font scale the number size is checked at. */
    private val combos = busyMonths.flatMap { month -> testDensities.flatMap { density -> fontScales.map { scale -> Triple(month, density, scale) } } }

    @Test
    fun the_numbers_are_at_least_9_sp_at_123_dp_wide_and_10_sp_at_167_dp_wide_at_medium_and_less_at_font_scale_1_3() {
        val problems = mutableListOf<String>()
        // width, minimum at scale 1.0, minimum at scale 1.3
        for ((width, minimums) in listOf(123f to (9.0 to 7.0), 167f to (10.0 to 8.0))) {
            for ((month, density, scale) in combos) {
                val minimum = if (scale == 1f) minimums.first else minimums.second
                val label = "$month ${width.toInt()} dp wide at $density dpi, font $scale"
                val (sp, wholeness) = sizeAndWholeness(label, painted(month, width, 144f, WidgetStep.Medium, density, scale), width, 144f, density, scale)
                problems += wholeness
                if (sp < minimum - 0.05) problems += "$label: numbers are $sp sp, under $minimum"
            }
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun at_167_dp_wide_regular_and_tall_never_have_smaller_numbers_than_medium() {
        val problems = mutableListOf<String>()
        for ((month, density, scale) in combos) {
            val medium = smallestNumberSp(painted(month, 167f, 144f, WidgetStep.Medium, density, scale), density, scale)
            for ((step, height) in listOf(WidgetStep.Regular to 188f, WidgetStep.Tall to 268f)) {
                val label = "$month 167 dp wide, $step, at $density dpi, font $scale"
                val (sp, wholeness) = sizeAndWholeness(label, painted(month, 167f, height, step, density, scale), 167f, height, density, scale)
                problems += wholeness
                if (sp < medium - 0.05) problems += "$label: numbers are $sp sp, Medium has $medium"
            }
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun medium_never_has_smaller_numbers_than_compact_at_the_same_width_and_scale() {
        val problems = mutableListOf<String>()
        for (width in listOf(123f, 167f)) {
            for ((month, density, scale) in combos) {
                val label = "$month ${width.toInt()} dp wide at $density dpi, font $scale"
                val medium = smallestNumberSp(painted(month, width, 144f, WidgetStep.Medium, density, scale), density, scale)
                val compact = painted(month, width, compactHeight, WidgetStep.Compact, density, scale)
                val (compactSp, wholeness) = sizeAndWholeness(label, compact, width, compactHeight, density, scale)
                problems += wholeness
                if (medium < compactSp - 0.05) problems += "$label: Medium has $medium sp, Compact $compactSp"
            }
        }
        problems.shouldBeEmpty()
    }

    /** The smallest distance, in pixels, from a pixel of the dot to a pixel of the digits (Chebyshev: 2 means one pixel of tile between). */
    private fun dotToDigits(
        month: YearMonth,
        width: Float,
        height: Float,
        step: WidgetStep,
        scale: Float,
    ): Int {
        val with = painted(month, width, height, step, PHONE_DENSITY_DPI, scale)
        val without = painted(month, width, height, step, PHONE_DENSITY_DPI, scale, withDot = false)
        val dot = changedPixels(without.bitmap, with.bitmap)
        val number = numberViews(without).getValue(busyMonth(month).second.dayOfMonth)
        val fill = darkPalette.dayVisitedFill
        val digits =
            (number.top until number.bottom).flatMap { y ->
                (number.left until number.right).filter { x -> rgbDistance(without.bitmap.getPixel(x, y), fill) > 12.0 }.map { x -> x to y }
            }
        if (dot.isEmpty() || digits.isEmpty()) return -1
        return dot.minOf { (dx, dy) -> digits.minOf { (gx, gy) -> maxOf(abs(dx - gx), abs(dy - gy)) } }
    }

    @Test
    fun the_holiday_dot_leaves_at_least_one_pixel_of_tile_between_it_and_the_digits_at_420_dpi() {
        val problems = mutableListOf<String>()
        val boxes =
            listOf(
                Triple(123f, 144f, WidgetStep.Medium),
                Triple(167f, 144f, WidgetStep.Medium),
                Triple(167f, 188f, WidgetStep.Regular),
                Triple(167f, 268f, WidgetStep.Tall),
            )
        for ((width, height, step) in boxes) {
            for (month in busyMonths) {
                for (scale in fontScales) {
                    val distance = dotToDigits(month, width, height, step, scale)
                    if (distance <
                        2
                    ) {
                        problems += "$month ${width.toInt()}x${height.toInt()} font $scale: dot to digits distance $distance px (-1: no dot or no digits)"
                    }
                }
            }
        }
        problems.shouldBeEmpty()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetMonthFitTest {
    /** The panel boxes in dp, with their step and the width the layout guarantees (the 167 dp ones are the 320 dp declared size). */
    private val boxes =
        listOf(
            PanelBox(DpSize(123.dp, 144.dp), WidgetStep.Medium, "123x144", 123.dp),
            // The user's phone with the narrow declared size: the box is wider than what the layout guarantees.
            PanelBox(DpSize(204.dp, 169.dp), WidgetStep.Medium, "204x169", 123.dp),
            PanelBox(DpSize(123.dp, 268.dp), WidgetStep.Tall, "123x268", 123.dp),
            PanelBox(DpSize(167.dp, 144.dp), WidgetStep.Medium, "167x144", 167.dp),
            PanelBox(DpSize(167.dp, 268.dp), WidgetStep.Tall, "167x268", 167.dp),
        )

    @Test
    fun all_31_numbers_of_august_are_whole_at_every_panel_size_density_and_font_scale() {
        val problems = mutableListOf<String>()
        for ((size, step, name, width) in boxes) {
            for (density in testDensities) {
                for (scale in fontScales) {
                    val label = "$name at $density dpi, font $scale"
                    val painted =
                        paintMonth(monthDays(august, marks = mapOf(3 to DayMark.ATTENDED_AUTOMATIC)), null, darkPalette, size, step, scale, density, width)
                    val found = numberViews(painted).keys
                    if (found != (1..31).toSet()) problems += "$label: numbers found $found"
                    problems += cutOrOutside(painted, size, label)
                }
            }
        }
        problems.shouldBeEmpty()
    }

    /** The lowest row of pixels with the idle tile color: the bottom of the last tile (every workday is unmarked, so it is idle). */
    private fun bottomGap(
        month: YearMonth,
        size: DpSize,
        step: WidgetStep,
        density: Int,
        width: Dp,
    ): Float {
        val painted = paintMonth(monthDays(month), null, darkPalette, size, step, densityDpi = density, width = width)
        val bitmap = painted.bitmap
        val lowest = (bitmap.height - 1 downTo 0).first { y -> (0 until bitmap.width).any { x -> near(bitmap.getPixel(x, y), darkPalette.dayIdleFill, 4) } }
        return (bitmap.height - 1 - lowest) / painted.density
    }

    @Test
    fun the_last_tile_ends_at_most_3_dp_above_the_bottom_for_4_5_and_6_rows() {
        val problems = mutableListOf<String>()
        for ((month, rows) in listOf(february to 4, december to 5, august to 6)) {
            for ((size, step, name, width) in boxes) {
                for (density in testDensities) {
                    val gap = bottomGap(month, size, step, density, width)
                    if (gap >
                        3f + BASE_DENSITY_DPI.toFloat() / density
                    ) {
                        problems +=
                            "$rows rows in $name at $density dpi: the last tile ends $gap dp above the bottom"
                    }
                }
            }
        }
        problems.shouldBeEmpty()
    }

    private fun palettes() =
        listOf(
            "default dark" to darkPalette,
            "light seed" to lightSeedPalette,
            "yellow seed" to yellowSeedPalette,
        ).flatMap { (name, palette) -> listOf(name to palette, "$name met" to palette.goalMet()) } + ("warning" to WarningPalette)

    @Test
    fun vacation_and_visit_fills_are_at_least_30_delta_e_apart_in_every_palette() {
        // CIE76 delta E in L*a*b*: 18 for the amber pair #FFB86B and #F2B33D, which are taken for one color; 30 is clearly two.
        val problems =
            palettes().mapNotNull { (name, p) ->
                val distance = deltaE(p.dayVacationFill, p.dayVisitedFill)
                "$name: vacation and visit are only $distance apart".takeIf { distance < 30.0 }
            }
        problems.shouldBeEmpty()
    }

    @Test
    fun numbers_stay_whole_when_today_is_a_two_digit_day_at_font_scale_1_3() {
        val problems = mutableListOf<String>()
        val days = monthDays(august, mapOf(28 to DayMark.ATTENDED_AUTOMATIC), holidays = setOf(28))
        for (density in testDensities) {
            val painted = paintMonth(days, LocalDate.of(2026, 8, 28), darkPalette, phoneBox, WidgetStep.Medium, 1.3f, density)
            val label = "August with today the 28th at $density dpi"
            if (numberViews(painted).keys != (1..31).toSet()) problems += "$label: numbers missing"
            problems += cutOrOutside(painted, phoneBox, label)
        }
        problems.shouldBeEmpty()
    }

    /** The space between two tiles on the line through their numbers, in px, from how much of every pixel is not tile (sub-pixel). */
    private fun spaceBetween(
        painted: PaintedWidget,
        from: PlacedView,
        to: PlacedView,
        horizontal: Boolean,
    ): Double {
        val background = darkPalette.background.toArgb()
        val tile = darkPalette.dayIdleFill.toArgb()

        fun channel(
            pixel: Int,
            shift: Int,
        ) = ((pixel shr shift) and 0xFF).toDouble()
        val shifts = listOf(16, 8, 0)
        val axis = shifts.map { channel(tile, it) - channel(background, it) }
        val norm = axis.sumOf { it * it }
        val start = if (horizontal) centerX(from).roundToInt() else centerY(from).roundToInt()
        val end = if (horizontal) centerX(to).roundToInt() else centerY(to).roundToInt()
        return (start until end).sumOf { along ->
            val pixel =
                if (horizontal) {
                    painted.bitmap.getPixel(
                        along,
                        centerY(from).roundToInt(),
                    )
                } else {
                    painted.bitmap.getPixel(centerX(from).roundToInt(), along)
                }
            val covered = shifts.indices.sumOf { (channel(pixel, shifts[it]) - channel(background, shifts[it])) * axis[it] } / norm
            1.0 - covered.coerceIn(0.0, 1.0)
        }
    }

    @Test
    fun neighboring_tiles_are_2_dp_apart_at_204x169_and_1_5_dp_apart_at_123x144() {
        val problems = mutableListOf<String>()
        for ((size, required) in listOf(DpSize(204.dp, 169.dp) to 2.0, DpSize(123.dp, 144.dp) to 1.5)) {
            // Both are the narrow declared size, so the panel is told 123 dp.
            for (density in testDensities) {
                val painted = paintMonth(monthDays(december), null, darkPalette, size, WidgetStep.Medium, densityDpi = density, width = 123.dp)
                val numbers = numberViews(painted)
                val across = spaceBetween(painted, numbers.getValue(8), numbers.getValue(9), horizontal = true) / painted.density
                val down = spaceBetween(painted, numbers.getValue(9), numbers.getValue(16), horizontal = false) / painted.density
                val label = "${size.width.value.toInt()}x${size.height.value.toInt()} at $density dpi"
                // A tenth of a pixel for rounding of the layout.
                val slack = 0.1 / painted.density
                if (across < required - slack) problems += "$label: $across dp between neighbors in a row, under $required"
                if (down < required - slack) problems += "$label: $down dp between neighbors in a column, under $required"
            }
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun the_number_on_its_tile_has_a_contrast_of_at_least_4_5() {
        val problems = mutableListOf<String>()
        for ((name, p) in palettes()) {
            listOf(
                "visit" to (p.dayVisitedText to p.dayVisitedFill),
                "idle" to (p.dayIdleText to p.dayIdleFill),
                "vacation" to (p.dayVacationText to p.dayVacationFill),
            ).forEach { (tile, pair) ->
                val ratio = contrast(pair.first, pair.second)
                if (ratio < 4.5f) problems += "$name, $tile tile: number contrast $ratio"
            }
        }
        problems.shouldBeEmpty()
    }

    @Test
    fun visit_vacation_and_outline_have_a_contrast_of_at_least_3_against_the_background() {
        val problems = mutableListOf<String>()
        for ((name, p) in palettes()) {
            listOf("visit" to p.dayVisitedFill, "vacation" to p.dayVacationFill, "outline" to p.onBackground).forEach { (what, color) ->
                val ratio = contrast(color, p.background)
                if (ratio < 3f) problems += "$name, $what: contrast $ratio"
            }
            (p.dayVacationFill == p.dayVisitedFill) shouldBe false
        }
        problems.shouldBeEmpty()
    }

    private fun groups(view: View): List<ViewGroup> =
        (view as? ViewGroup)?.let {
            listOf(it) + (0 until it.childCount).flatMap { i -> groups(it.getChildAt(i)) }
        }.orEmpty()

    private fun ancestors(view: View): List<ViewGroup> = generateSequence(view.parent as? ViewGroup) { it.parent as? ViewGroup }.toList().reversed()

    @Test
    fun no_group_has_more_than_10_children_and_the_panel_nests_at_most_7_levels() {
        val problems = mutableListOf<String>()
        for ((month, name) in listOf(august to "August", december to "December", february to "February")) {
            val painted = paintMonth(monthDays(month, holidays = setOf(25)), today, darkPalette)
            groups(painted.root).filter { it.childCount > 10 }.forEach { problems += "$name: a group has ${it.childCount} children" }
            val content = contentViews(painted.root).map { ancestors(it.view) }
            val common = content.reduce { acc, list -> acc.zip(list).takeWhile { (a, b) -> a === b }.map { it.first } }
            numberViews(painted).values.forEach {
                val levels = ancestors(it.view).size - common.size + 1
                if (levels > 7) problems += "$name: day ${it.text} is $levels levels below the panel root"
            }
        }
        problems.shouldBeEmpty()
    }
}

/** Any composable in a Responsive widget with the sizes of the real one. */
private class ResponsivePartWidget(
    private val content: @Composable () -> Unit,
) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetSizes.all)

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) = provideContent { content() }
}

/**
 * The 4x2 widget with the month panel on its right half: the wrappers of WidgetContent (clickable root, border box, background
 * box) and of LargeLayout (padded Row, a half box on each side of the divider), around MonthPanel. The left half is a stand-in.
 */
@Composable
private fun LargeWithMonth(
    days: List<MonthDay>,
    today: LocalDate,
    palette: WidgetPalette,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val theme = WidgetTheme(palette, palette, isSystemDark = false)
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(GOALS_URI)).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val step = stepFor(size)
    Box(modifier = GlanceModifier.fillMaxSize().cornerRadius(28.dp).clickable(actionStartActivity(intent)).background(theme.accent).padding(0.dp)) {
        Box(modifier = GlanceModifier.fillMaxSize().cornerRadius(28.dp).background(theme.background), contentAlignment = Alignment.Center) {
            if (layoutFor(size) != WidgetLayout.Large) {
                WText("small", theme.onBackground, 12.sp)
            } else {
                Row(modifier = GlanceModifier.fillMaxSize().padding(horizontal = largePadding(step), vertical = metricsFor(step).verticalPadding)) {
                    Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                        Column(modifier = GlanceModifier.fillMaxSize()) {
                            WText("December", theme.muted, 12.sp)
                            Spacer(GlanceModifier.defaultWeight())
                            Row(verticalAlignment = Alignment.Bottom) {
                                WText("8", theme.accent, 40.sp, bold = true)
                                Spacer(GlanceModifier.width(4.dp))
                                WText("of 8", theme.onBackground, 12.sp)
                            }
                            Spacer(GlanceModifier.height(4.dp))
                        }
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Box(modifier = GlanceModifier.width(1.dp).fillMaxHeight().background(theme.dayIdleFill)) {}
                    Spacer(GlanceModifier.width(8.dp))
                    Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) { MonthPanel(days, today, theme, step, 123.dp) }
                }
            }
        }
    }
}

/**
 * RemoteViews as the launcher process receives them: written to a Parcel and read back by a caller that is not the system, which
 * is where "Too many nested views" is thrown (more than 10 levels of RemoteViews inside RemoteViews) and where a large
 * transaction fails. Glance adds every child of the widget to one RemoteViews, so the depth of the view tree is not the nesting of
 * the Parcel: what counts is the RemoteViews added to other RemoteViews. The control test proves that the caller setup makes the
 * read-back enforce the limit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetMonthParcelTest {
    private val largeSizes =
        listOf(
            WidgetSizes.LargeCompact to "LargeCompact",
            WidgetSizes.LargeMedium to "LargeMedium",
            WidgetSizes.Large to "Large",
            WidgetSizes.LargeTall to "LargeTall",
        )

    // A binder transaction holds about 1 MB for the whole process, shared by every pending call: a widget update may use half of it.
    private val limit = 512 * 1024

    private val august28 = monthDays(august, mapOf(28 to DayMark.ATTENDED_AUTOMATIC, 5 to DayMark.VACATION), holidays = setOf(28))
    private val todayInAugust = LocalDate.of(2026, 8, 28)

    /** The size of [views] in a Parcel, or why reading it back failed; the caller's uid is an app's, as in the launcher. */
    private fun roundTrip(views: RemoteViews): String {
        ShadowBinder.setCallingUid(Process.FIRST_APPLICATION_UID)
        val parcel = Parcel.obtain()
        return try {
            views.writeToParcel(parcel, 0)
            val size = parcel.dataSize()
            parcel.setDataPosition(0)
            RemoteViews.CREATOR.createFromParcel(parcel)
            "ok $size"
        } catch (expected: IllegalArgumentException) {
            "FAILED ${expected.message}"
        } finally {
            parcel.recycle()
            ShadowBinder.reset()
        }
    }

    private fun exact(
        content: @Composable () -> Unit,
        size: DpSize,
    ): RemoteViews = runBlocking { TestPartWidget(content).compose(context(), AppWidgetId(1), Bundle.EMPTY, size) }

    private fun responsive(content: @Composable () -> Unit): RemoteViews =
        runBlocking {
            ResponsivePartWidget(content).compose(context(), AppWidgetId(1), Bundle.EMPTY)
        }

    private fun problemsOf(
        what: String,
        results: List<Pair<String, String>>,
    ): List<String> =
        results.mapNotNull { (label, result) ->
            val size = Regex("^ok (\\d+)").find(result)?.groupValues?.get(1)?.toInt()
            "$what $label: $result".takeIf { !result.startsWith("ok ") || size == null || size >= limit }
        }

    private fun exactResults(content: @Composable () -> Unit): List<Pair<String, String>> =
        largeSizes.map { (size, name) ->
            name to roundTrip(exact(content, size))
        }

    @Test
    fun the_widget_with_the_month_panel_survives_a_parcel_round_trip_at_every_large_size() {
        problemsOf("month exact", exactResults { LargeWithMonth(august28, todayInAugust, darkPalette) }).shouldBeEmpty()
    }

    @Test
    fun the_responsive_widget_with_the_month_panel_survives_a_parcel_round_trip() {
        val result = roundTrip(responsive { LargeWithMonth(august28, todayInAugust, darkPalette) })
        problemsOf("month responsive", listOf("11 sizes" to result)).shouldBeEmpty()
    }

    @Test
    fun the_shipped_large_layout_with_the_week_panel_survives_a_parcel_round_trip_at_every_large_size() {
        problemsOf("week exact", exactResults { WidgetContent(monthState(attended = 5, target = 8)) }).shouldBeEmpty()
    }

    @Test
    fun the_shipped_responsive_widget_with_the_week_panel_survives_a_parcel_round_trip() {
        val result = roundTrip(responsive { WidgetContent(monthState(attended = 5, target = 8)) })
        problemsOf("week responsive", listOf("11 sizes" to result)).shouldBeEmpty()
    }

    @Test
    fun a_hand_built_remote_views_nested_more_than_10_levels_deep_is_refused_on_read_back() {
        val layout = android.R.layout.simple_list_item_1
        var views = RemoteViews(context().packageName, layout)
        repeat(12) {
            val parent = RemoteViews(context().packageName, layout)
            parent.addView(1, views)
            views = parent
        }
        val result = roundTrip(views)
        result.startsWith("FAILED") shouldBe true
        result.contains("nested", ignoreCase = true) shouldBe true
    }
}
