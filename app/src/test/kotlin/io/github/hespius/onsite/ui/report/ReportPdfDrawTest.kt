package io.github.hespius.onsite.ui.report

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sqrt

/** R7: the calendar grid and the pixels the page paints. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal class ReportPdfDrawTest : ReportPdfTestBase() {
    // ---------------------------------------------------------------------------------------------- the calendar

    /** The numbers inside the calendar area: below its heading and left of the "Dias do mês" column. Portuguese pages only. */
    private fun ReportPage.calendarDays(): List<PlacedText> {
        val calendar = texts.single { it.text == "Calendário do mês" }
        val legend = texts.single { it.text == "Dias do mês" }
        return texts.filter {
            it.text.all(Char::isDigit) &&
                it.bounds.top >= calendar.bounds.bottom - 0.5f &&
                it.bounds.right <= legend.bounds.left + 0.5f
        }
    }

    private fun ReportPage.calendarCell(number: Int) = calendarDays().single { it.text == number.toString() }

    @Test
    fun theCalendarOfAMonthWithoutTheTableShowsOnlyTheDaysOfTheMonth() {
        val page = page(ReportFixtures.monthlyReached, Lang.PT)
        val shown = page.calendarDays().map { it.text.toInt() }.sorted()
        assertEquals((1..30).toList(), shown)
    }

    @Test
    fun withTheTableOfWeeksTheCalendarShowsTheNeighbouringDaysToo() {
        // August 2026 starts on a Saturday and ends on a Monday: the rows go from Mon 27 Jul to Sun 6 Sep.
        // The week numbers of the rows are 1 to 6, so 28, 29 and 30 are only ever days: those of July and of August.
        val page = page(ReportFixtures.weeklyMixedResults, Lang.PT)
        for (n in listOf(28, 29, 30)) {
            assertEquals("day $n of July and of August", 2, page.calendarDays().count { it.text == n.toString() })
        }
    }

    @Test
    fun theCalendarStartsOnMondayWithTheFirstOfTheMonthOnItsWeekday() {
        // 1 Nov 2026 is a Sunday: it is the last column of the first row, and 2 Nov starts the second row.
        val page = page(ReportFixtures.monthlyReached, Lang.PT)
        val first = page.calendarCell(1)
        val second = page.calendarCell(2)
        val eighth = page.calendarCell(8)
        assertEquals("1 Nov and 8 Nov share the last column", eighth.bounds.centerX(), first.bounds.centerX(), 1f)
        assertTrue("2 Nov is below 1 Nov", second.bounds.top > first.bounds.top)
        assertTrue("2 Nov is in the first column", second.bounds.centerX() < first.bounds.centerX())
        assertEquals("2 Nov and 9 Nov share a column", second.bounds.centerX(), page.calendarCell(9).bounds.centerX(), 1f)
        assertTrue("9 Nov is in the row below 2 Nov", page.calendarCell(9).bounds.top > second.bounds.top)
    }

    // ---------------------------------------------------------------------------------------------- draw

    private fun luma(pixel: Int) = (0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)) / 255.0

    @Test
    fun theBackgroundIsWhiteAtTheCornersAndTheEdges() {
        for (lang in Lang.entries) {
            val bitmap = bitmapOf(page(ReportFixtures.monthlyReached, lang))
            val w = bitmap.width
            val h = bitmap.height
            for ((x, y) in listOf(0 to 0, w - 1 to 0, 0 to h - 1, w - 1 to h - 1, 0 to h / 2, w - 1 to h / 2)) {
                assertEquals("[$lang] pixel $x,$y", Color.WHITE, bitmap.getPixel(x, y))
            }
        }
    }

    @Test
    fun drawingInDarkModeGivesTheSamePixels() {
        for (lang in Lang.entries) {
            val light = bitmapOf(page(ReportFixtures.monthlyReached, lang, night = false))
            val dark = bitmapOf(page(ReportFixtures.monthlyReached, lang, night = true))
            assertTrue("[$lang] dark mode changed the page", light.sameAs(dark))
        }
    }

    /** Mean and spread of the grey level of the cell around [text] (8 pt each way), without the number itself. */
    private fun greyOfCell(
        bitmap: Bitmap,
        text: PlacedText,
    ): Pair<Double, Double> {
        val b = text.bounds
        val glyphs = RectF(b).apply { inset(-1f, -1f) }
        val values = mutableListOf<Double>()
        val cx = b.centerX().toInt()
        val cy = b.centerY().toInt()
        for (x in cx - 8..cx + 8) {
            for (y in cy - 8..cy + 8) {
                if (!glyphs.contains(x.toFloat(), y.toFloat())) values += luma(bitmap.getPixel(x, y))
            }
        }
        val mean = values.average()
        val spread = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
        return mean to spread
    }

    @Test
    fun detectedByHandVacationAndDayOffCellsDifferFromEachOtherInGreyscale() {
        val page = page(ReportFixtures.monthlyReached, Lang.PT)
        val bitmap = bitmapOf(page)
        // 3 Nov detected, 18 Nov by hand, 24 Nov vacation (in the middle of its range), 6 Nov day off.
        val cells =
            mapOf(
                "detected" to greyOfCell(bitmap, page.calendarCell(3)),
                "by hand" to greyOfCell(bitmap, page.calendarCell(18)),
                "vacation" to greyOfCell(bitmap, page.calendarCell(24)),
                "day off" to greyOfCell(bitmap, page.calendarCell(6)),
            )
        val names = cells.keys.toList()
        for (i in names.indices) {
            for (j in i + 1 until names.size) {
                val (m1, s1) = cells.getValue(names[i])
                val (m2, s2) = cells.getValue(names[j])
                val distance = sqrt((m1 - m2) * (m1 - m2) + (s1 - s2) * (s1 - s2))
                assertTrue("${names[i]} and ${names[j]} look the same in greyscale: $cells", distance > 0.04)
            }
        }
    }

    @Test
    fun aDetectedCellIsDarkerThanADayWithNoMark() {
        val page = page(ReportFixtures.monthlyReached, Lang.PT)
        val bitmap = bitmapOf(page)
        val detected = greyOfCell(bitmap, page.calendarCell(3)).first
        val plain = greyOfCell(bitmap, page.calendarCell(12)).first
        assertTrue("detected $detected, plain $plain", detected < plain - 0.3)
    }
}
