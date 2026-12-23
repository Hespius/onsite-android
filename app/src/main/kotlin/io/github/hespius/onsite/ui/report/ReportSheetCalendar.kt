package io.github.hespius.onsite.ui.report

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.ui.theme.Inter
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private val CellRadius = 4.dp
private val CellMinHeight = 40.dp
private val WeekLabelWidth = 24.dp
private val HolidayDot = 4.dp
private const val CELL_TEXT_ROOM_SP = 20
private val DAY_MIN_SIZE = 8.sp
private val DAY_MAX_SIZE = 14.sp

/**
 * The calendar of the month, a week per row. Each day looks like on the PDF: by fill or pattern, not by colour alone.
 * The grid is hidden from TalkBack: the lists of days say the same thing in words.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ReportCalendar(
    report: MonthlyReport,
    modifier: Modifier = Modifier,
) {
    val texts = rememberReportTexts()
    val sets = remember(report) { DaySets(report) }
    val weekNumbers =
        remember(report) {
            report.periods
                .map { it.period }
                .filterIsInstance<Period.Week>()
                .mapIndexed { i, week -> week.monday to i + 1 }
                .toMap()
        }
    val labelled = report.hasPeriodTable
    val first = report.month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val mondays = generateSequence(first) { it.plusWeeks(1) }.takeWhile { !it.isAfter(report.month.atEndOfMonth()) }.toList()
    val cellHeight = maxOf(CellMinHeight, with(LocalDensity.current) { CELL_TEXT_ROOM_SP.sp.toDp() })
    // clearAndSetSemantics, not a flag on the parent: the flag leaves the digits and initials of the children in the tree.
    Column(
        modifier.clearAndSetSemantics {
            testTag = ReportTags.CALENDAR
            invisibleToUser()
        },
    ) {
        Row(Modifier.fillMaxWidth()) {
            if (labelled) Spacer(Modifier.width(WeekLabelWidth))
            for (initial in texts.weekdayInitials()) {
                Text(initial, modifier = Modifier.weight(1f).padding(bottom = 4.dp), style = PaperType.weekday, textAlign = TextAlign.Center)
            }
        }
        for (monday in mondays) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (labelled) WeekLabel(weekNumbers[monday], cellHeight)
                for (i in 0 until DAYS_IN_WEEK) {
                    val day = monday.plusDays(i.toLong())
                    val kind = sets.kind(day, report.month)
                    if (kind == DayKind.NEIGHBOUR && !labelled) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayCell(day, kind, day in sets.holidays, cellHeight, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private const val DAYS_IN_WEEK = 7

@Composable
private fun WeekLabel(
    number: Int?,
    height: Dp,
) {
    Box(Modifier.width(WeekLabelWidth).height(height), contentAlignment = Alignment.CenterStart) {
        if (number != null) Text(number.toString(), style = PaperType.weekLabel)
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    kind: DayKind,
    holiday: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(CellRadius)
    val fill =
        when (kind) {
            DayKind.DETECTED -> Modifier.background(PaperColors.green, shape)
            DayKind.MANUAL -> Modifier.background(PaperColors.white, shape).border(2.dp, PaperColors.green, shape)
            DayKind.VACATION -> Modifier.vacationHatch(CellRadius)
            DayKind.OFF -> Modifier.background(PaperColors.dayOff, shape).border(1.dp, PaperColors.line, shape)
            else -> Modifier
        }
    val style = dayStyle(kind)
    Box(modifier.height(height).padding(1.dp).then(fill), contentAlignment = Alignment.Center) {
        // Two digits must stay on one line in a narrow cell, also with a very large font: the size gives way only as far as it must.
        Text(
            day.dayOfMonth.toString(),
            style = style,
            textAlign = TextAlign.Center,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = DAY_MIN_SIZE, maxFontSize = DAY_MAX_SIZE),
        )
        if (holiday) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(HolidayDot).background(style.color, CircleShape))
        }
    }
}

private fun dayStyle(kind: DayKind): TextStyle {
    val base = TextStyle(fontFamily = Inter)
    return when (kind) {
        DayKind.DETECTED -> base.copy(fontWeight = FontWeight.Bold, color = PaperColors.white)
        DayKind.MANUAL, DayKind.VACATION -> base.copy(fontWeight = FontWeight.Bold, color = PaperColors.ink)
        DayKind.OFF ->
            base.copy(
                fontWeight = FontWeight.Medium,
                color = PaperColors.inkSoft,
                textDecoration = TextDecoration.LineThrough,
            )
        DayKind.WEEKDAY -> base.copy(fontWeight = FontWeight.Medium, color = PaperColors.ink)
        DayKind.WEEKEND -> base.copy(fontWeight = FontWeight.Medium, color = PaperColors.inkSoft)
        DayKind.NEIGHBOUR -> base.copy(fontWeight = FontWeight.Normal, color = PaperColors.faint)
    }
}
