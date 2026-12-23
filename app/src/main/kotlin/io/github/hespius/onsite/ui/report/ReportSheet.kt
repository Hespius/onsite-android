package io.github.hespius.onsite.ui.report

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.ui.calendar.nameRes
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

private val StatusIcon = 18.dp
private val BadgeIcon = 14.dp
private val SwatchGap = OnsiteSpacing.sm
private val SwatchWidth = 14.dp

/**
 * The monthly report as a sheet of paper: the page of the PDF, recomposed for the phone. It is light in every theme and
 * shows the same words as the PDF, which come from [ReportTexts], [summary] and [outcome].
 */
@Composable
internal fun ReportSheet(
    report: MonthlyReport,
    modifier: Modifier = Modifier,
) {
    val texts = rememberReportTexts()
    val summary = remember(report, texts) { report.summary(texts) }
    val shape = RoundedCornerShape(OnsiteRadius.card)
    Column(
        modifier
            .testTag(ReportTags.SHEET)
            .fillMaxWidth()
            .clip(shape)
            .background(PaperColors.white)
            .border(1.dp, PaperColors.dayOff, shape)
            .padding(OnsiteSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xl),
    ) {
        SheetTop(report, texts)
        SheetSummary(summary)
        if (report.hasRecords) {
            ReportCalendar(report)
            if (report.hasPeriodTable) PeriodsSection(report, texts)
            DaysSection(report, texts)
        } else {
            EmptyNotice(report, texts)
            if (report.holidays.isNotEmpty()) HolidaysGroup(report, texts)
        }
        SheetFooter(texts)
    }
}

@Composable
private fun SheetTop(
    report: MonthlyReport,
    texts: ReportTexts,
) {
    Column(verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(texts.string(R.string.report_wordmark), style = PaperType.wordmark)
            Text(
                texts.string(R.string.report_generated_on, texts.date(report.generatedOn)),
                modifier = Modifier.weight(1f),
                style = PaperType.small,
                textAlign = TextAlign.End,
            )
        }
        Spacer(Modifier.size(OnsiteSpacing.sm))
        Text(texts.string(R.string.report_title_label), style = PaperType.eyebrow)
        Text(texts.monthTitle(report.month), modifier = Modifier.semantics { heading() }, style = PaperType.title)
        if (report.inProgress) {
            Spacer(Modifier.size(OnsiteSpacing.xs))
            InProgressBadge(texts.string(R.string.report_in_progress_badge, texts.date(report.generatedOn)))
        }
    }
}

@Composable
private fun InProgressBadge(text: String) {
    Row(
        Modifier
            .border(1.dp, PaperColors.green, RoundedCornerShape(OnsiteSpacing.sm))
            .padding(horizontal = OnsiteSpacing.sm, vertical = OnsiteSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Tone.PROGRESS.vector(), contentDescription = null, modifier = Modifier.size(BadgeIcon), tint = PaperColors.green)
        Spacer(Modifier.width(OnsiteSpacing.sm))
        Text(text, style = PaperType.badge)
    }
}

@Composable
private fun SheetSummary(summary: Summary) {
    Column {
        HorizontalDivider(thickness = 1.5.dp, color = PaperColors.ink)
        Column(Modifier.padding(vertical = OnsiteSpacing.md), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
            Text(summary.label, style = PaperType.label)
            Row(Modifier.fillMaxWidth()) {
                Text(summary.big, modifier = Modifier.testTag(ReportTags.SUMMARY_NUMBER).alignByBaseline(), style = PaperType.big)
                summary.small?.let {
                    Text(it, modifier = Modifier.padding(start = OnsiteSpacing.sm).alignByBaseline(), style = PaperType.unit)
                }
            }
            summary.status?.let { SummaryStatusLine(it) }
            summary.bar?.let { SummaryBarRow(it) }
            Text(summary.note, style = PaperType.note)
        }
        HorizontalDivider(thickness = 1.dp, color = PaperColors.line)
    }
}

@Composable
private fun SummaryStatusLine(status: SummaryStatus) {
    val color = status.tone.color()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(status.tone.vector(), contentDescription = null, modifier = Modifier.size(StatusIcon), tint = color)
        Text(status.text, modifier = Modifier.padding(start = OnsiteSpacing.sm), style = PaperType.status(color))
    }
}

/** One segment per visit or per week; a single bar when there are too many to tell apart. */
@Composable
private fun SummaryBarRow(bar: SummaryBar) {
    val shape = RoundedCornerShape(3.dp)
    val barModifier = Modifier.testTag(ReportTags.SUMMARY_BAR).fillMaxWidth()
    if (bar.segments > CONTINUOUS_BAR_FROM) {
        Box(barModifier.height(BarHeight).border(1.5.dp, PaperColors.green, shape).padding(1.5.dp)) {
            if (bar.filled > 0) Box(Modifier.fillMaxWidth(bar.filled.toFloat() / bar.segments).fillMaxHeight().background(PaperColors.green, shape))
        }
        return
    }
    val dense = bar.segments > THIN_BAR_FROM
    Row(barModifier, horizontalArrangement = Arrangement.spacedBy(if (dense) 2.dp else OnsiteSpacing.xs)) {
        repeat(bar.segments) { i ->
            val segment = Modifier.weight(1f).height(BarHeight)
            if (i < bar.filled) {
                Box(segment.background(PaperColors.green, shape))
            } else {
                Box(segment.border(if (dense) 1.dp else 1.5.dp, PaperColors.green, shape))
            }
        }
    }
}

private val BarHeight = 10.dp
private const val THIN_BAR_FROM = 20
private const val CONTINUOUS_BAR_FROM = 45

@Composable
private fun EmptyNotice(
    report: MonthlyReport,
    texts: ReportTexts,
) {
    val body = texts.string(R.string.report_empty_body, texts.monthNameInSentence(report.month), report.month.year)
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                drawRoundRect(PaperColors.line, cornerRadius = CornerRadius(OnsiteSpacing.md.toPx()), style = stroke)
            }.padding(OnsiteSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs),
    ) {
        Text(texts.string(R.string.report_empty_title), style = PaperType.bodyBold)
        Text(body, style = PaperType.body)
    }
}

@Composable
internal fun SectionHeading(text: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(text, modifier = Modifier.semantics { heading() }, style = PaperType.heading)
        Spacer(Modifier.size(OnsiteSpacing.xs))
        HorizontalDivider(thickness = 1.dp, color = PaperColors.line)
    }
}

@Composable
private fun SheetFooter(texts: ReportTexts) {
    Column(verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
        HorizontalDivider(thickness = 1.dp, color = PaperColors.line)
        Text(texts.string(R.string.report_footer), style = PaperType.footnote)
    }
}

@Composable
private fun DaysSection(
    report: MonthlyReport,
    texts: ReportTexts,
) {
    Column {
        SectionHeading(texts.string(R.string.report_days_title))
        DayGroup(
            ReportTags.GROUP_DETECTED,
            DayKind.DETECTED,
            texts.string(R.string.report_group_detected, report.detectedDays.size),
            listOf(texts.dayList(report.detectedDays)),
            texts,
        )
        DayGroup(
            ReportTags.GROUP_MANUAL,
            DayKind.MANUAL,
            texts.string(R.string.report_group_manual, report.manualDays.size),
            listOf(texts.dayList(report.manualDays)),
            texts,
        )
        DayGroup(
            ReportTags.GROUP_VACATION,
            DayKind.VACATION,
            texts.plural(R.plurals.report_group_vacation, report.vacationDays.size, report.vacationDays.size),
            listOf(texts.dayList(report.vacationDays, ranges = true)),
            texts,
        )
        DayGroup(
            ReportTags.GROUP_OFF,
            DayKind.OFF,
            texts.plural(R.plurals.report_group_off, report.daysOff.size, report.daysOff.size),
            listOf(texts.dayList(report.daysOff, ranges = true)),
            texts,
        )
        HolidaysGroup(report, texts)
    }
}

@Composable
private fun HolidaysGroup(
    report: MonthlyReport,
    texts: ReportTexts,
) {
    val lines =
        report.holidays.sortedBy { it.date }.map {
            texts.string(R.string.report_holiday_line, texts.dayShort(it.date), texts.string(it.name.nameRes()))
        }
    DayGroup(ReportTags.GROUP_HOLIDAYS, DayKind.WEEKDAY, texts.string(R.string.report_group_holidays, report.holidays.size), lines, texts, last = true)
}

/** A kind of day: its swatch and title, and the days under it. [lines] with no text say there are none. TalkBack reads it as one item. */
@Composable
private fun DayGroup(
    tag: String,
    kind: DayKind,
    title: String,
    lines: List<String>,
    texts: ReportTexts,
    last: Boolean = false,
) {
    val shown = lines.filter { it.isNotEmpty() }.ifEmpty { listOf(texts.string(R.string.report_group_none)) }
    Column(
        Modifier
            .testTag(tag)
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(top = OnsiteSpacing.md),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DaySwatch(kind)
            Text(title, modifier = Modifier.padding(start = SwatchGap), style = PaperType.bodyBold)
        }
        for (line in shown) Text(line, modifier = Modifier.padding(start = SwatchWidth + SwatchGap), style = PaperType.note)
        if (!last) HorizontalDivider(Modifier.padding(top = OnsiteSpacing.sm), thickness = 1.dp, color = PaperColors.dayOff)
    }
}
