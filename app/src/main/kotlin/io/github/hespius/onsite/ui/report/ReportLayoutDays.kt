@file:Suppress("MagicNumber") // geometry of a sheet of paper, in points

package io.github.hespius.onsite.ui.report

import android.graphics.Paint
import android.graphics.RectF
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.ui.calendar.nameRes
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

private const val CELL_WIDTH = 34f
private const val CELL_HEIGHT = 26f
private const val CELL_GAP = 2f
private const val CELL_RADIUS = 4f
private const val WEEK_LABEL_WIDTH = 16f
private const val COLUMN_GAP = 26f
private const val SWATCH = 12f
private const val SWATCH_GAP = 8f

/** How one day of the calendar is drawn. Each kind differs by fill or pattern, not only by colour. */
internal enum class DayKind { DETECTED, MANUAL, VACATION, OFF, WEEKDAY, WEEKEND, NEIGHBOUR }

internal class DaySets(
    report: MonthlyReport,
) {
    val detected = report.detectedDays.toSet()
    val manual = report.manualDays.toSet()
    val vacation = report.vacationDays.toSet()
    val off = report.daysOff.toSet()
    val holidays = report.holidays.map { it.date }.toSet()

    fun kind(
        day: LocalDate,
        month: YearMonth,
    ): DayKind =
        when {
            YearMonth.from(day) != month -> DayKind.NEIGHBOUR
            day in manual -> DayKind.MANUAL
            day in detected -> DayKind.DETECTED
            day in vacation -> DayKind.VACATION
            day in off -> DayKind.OFF
            day.dayOfWeek >= DayOfWeek.SATURDAY -> DayKind.WEEKEND
            else -> DayKind.WEEKDAY
        }
}

/** The calendar on the left and the list of days on the right. Returns the bottom of the taller one. */
internal fun LayoutKit.daysSection(top: Float): Float {
    val weekNumbers =
        report.periods
            .map { it.period }
            .filterIsInstance<Period.Week>()
            .mapIndexed { i, week -> week.monday to i + 1 }
            .toMap()
    val labelWidth = if (report.hasPeriodTable) WEEK_LABEL_WIDTH else 0f
    val gridWidth = labelWidth + 7 * CELL_WIDTH + 6 * CELL_GAP
    val calendarBottom = calendar(top, labelWidth, weekNumbers)
    val legendX = CONTENT_LEFT + gridWidth + COLUMN_GAP
    val legendBottom = legend(top, legendX, CONTENT_RIGHT - legendX)
    return maxOf(calendarBottom, legendBottom)
}

private fun LayoutKit.calendar(
    top: Float,
    labelWidth: Float,
    weekNumbers: Map<LocalDate, Int>,
): Float {
    var y = heading(texts.string(R.string.report_calendar_title), CONTENT_LEFT, top) + 6f
    val gridLeft = CONTENT_LEFT + labelWidth
    val initials = paint(Face.INTER, 8.5f, 600, Paper.inkSoft)
    texts.weekdayInitials().forEachIndexed { i, letter ->
        val cx = gridLeft + i * (CELL_WIDTH + CELL_GAP) + CELL_WIDTH / 2f
        b.text(letter, cx, b.baseline(initials, y, 11f), initials, Align.CENTER)
    }
    y += 11f + 3f

    val sets = DaySets(report)
    val first = report.month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val last = report.month.atEndOfMonth()
    val showNeighbours = report.hasPeriodTable
    val weekLabel = paint(Face.INTER, 8.5f, 700, Paper.inkSoft)
    var monday = first
    while (!monday.isAfter(last)) {
        weekNumbers[monday]?.let {
            b.text(it.toString(), CONTENT_LEFT, y + CELL_HEIGHT / 2f + b.digitHeight(weekLabel) / 2f, weekLabel)
        }
        for (i in 0 until 7) {
            val day = monday.plusDays(i.toLong())
            val kind = sets.kind(day, report.month)
            if (kind == DayKind.NEIGHBOUR && !showNeighbours) continue
            val box = RectF(gridLeft + i * (CELL_WIDTH + CELL_GAP), y, gridLeft + i * (CELL_WIDTH + CELL_GAP) + CELL_WIDTH, y + CELL_HEIGHT)
            dayCell(box, day, kind, day in sets.holidays)
        }
        y += CELL_HEIGHT + CELL_GAP
        monday = monday.plusWeeks(1)
    }
    return y - CELL_GAP
}

private fun LayoutKit.dayPaint(kind: DayKind): Paint =
    when (kind) {
        DayKind.DETECTED -> paint(Face.INTER, 10f, 700, Paper.white)
        DayKind.MANUAL, DayKind.VACATION -> paint(Face.INTER, 10f, 700, Paper.ink)
        DayKind.OFF -> paint(Face.INTER, 10f, 500, Paper.inkSoft).apply { isStrikeThruText = true }
        DayKind.WEEKDAY -> paint(Face.INTER, 10f, 500, Paper.ink)
        DayKind.WEEKEND -> paint(Face.INTER, 10f, 500, Paper.inkSoft)
        DayKind.NEIGHBOUR -> paint(Face.INTER, 10f, 400, Paper.faint)
    }

private fun LayoutKit.swatch(
    box: RectF,
    kind: DayKind,
) {
    when (kind) {
        DayKind.DETECTED -> b.roundRect(box, 3f, Paper.green, null, 0f)
        DayKind.MANUAL -> b.roundRect(box, 3f, Paper.white, Paper.green, 2f)
        DayKind.VACATION -> b.hatchedBox(box, 3f)
        DayKind.OFF -> b.roundRect(box, 3f, Paper.dayOff, Paper.line, 1f)
        else -> Unit
    }
}

private fun LayoutKit.dayCell(
    box: RectF,
    day: LocalDate,
    kind: DayKind,
    holiday: Boolean,
) {
    when (kind) {
        DayKind.DETECTED, DayKind.MANUAL, DayKind.VACATION, DayKind.OFF -> swatch(box, kind)
        else -> Unit
    }
    // The two pixels the holiday dot needs: the number sits a little above the centre.
    val paint = dayPaint(kind)
    val baseline = box.centerY() - 1.5f + b.digitHeight(paint) / 2f
    b.text(day.dayOfMonth.toString(), box.centerX(), baseline, paint, Align.CENTER)
    if (holiday) b.dot(box.centerX(), box.bottom - 5f, 2f, paint.color)
}

private fun LayoutKit.legend(
    top: Float,
    x: Float,
    width: Float,
): Float {
    var y = heading(texts.string(R.string.report_days_title), x, top) + 6f
    val none = texts.string(R.string.report_group_none)
    val textX = x + SWATCH + SWATCH_GAP
    val textWidth = width - SWATCH - SWATCH_GAP
    val groups =
        listOf(
            Triple(DayKind.DETECTED, texts.string(R.string.report_group_detected, report.detectedDays.size), listOf(texts.dayList(report.detectedDays))),
            Triple(DayKind.MANUAL, texts.string(R.string.report_group_manual, report.manualDays.size), listOf(texts.dayList(report.manualDays))),
            Triple(
                DayKind.VACATION,
                texts.plural(R.plurals.report_group_vacation, report.vacationDays.size, report.vacationDays.size),
                listOf(texts.dayList(report.vacationDays, ranges = true)),
            ),
            Triple(
                DayKind.OFF,
                texts.plural(R.plurals.report_group_off, report.daysOff.size, report.daysOff.size),
                listOf(texts.dayList(report.daysOff, ranges = true)),
            ),
            Triple(DayKind.WEEKDAY, texts.string(R.string.report_group_holidays, report.holidays.size), holidayLines()),
        )
    for ((kind, title, lines) in groups) {
        val swatchBox = RectF(x, y + 0.5f, x + SWATCH, y + 0.5f + SWATCH)
        if (kind == DayKind.WEEKDAY) b.dot(x + SWATCH / 2f, swatchBox.centerY(), 2.5f, Paper.ink) else swatch(swatchBox, kind)
        b.text(title, textX, b.baseline(bodyBold, y, 13f), bodyBold)
        y += 13f
        for (line in lines.filter { it.isNotEmpty() }.ifEmpty { listOf(none) }) {
            y = b.paragraph(line, textX, y, textWidth, note, 12f)
        }
        y += 6f
    }
    return y - 6f
}

private fun LayoutKit.holidayLines(): List<String> =
    report.holidays.sortedBy { it.date }.map {
        texts.string(R.string.report_holiday_line, texts.dayShort(it.date), texts.string(it.name.nameRes()))
    }
