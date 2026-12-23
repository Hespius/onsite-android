package io.github.hespius.onsite.ui.report

import android.content.Context
import androidx.annotation.PluralsRes
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Period
import java.time.LocalDate
import java.time.YearMonth

private const val RANGE_MIN_DAYS = 3
private const val PLURAL_OTHER = 2

/**
 * The words of the monthly report: dates, day lists and outcomes. Dates come from string resources, not from the
 * locale's own abbreviations, so they read the same on the JVM and on every Android version.
 */
internal class ReportTexts(
    private val context: Context,
) {
    private val resources get() = context.resources

    fun string(
        id: Int,
        vararg args: Any,
    ): String = context.getString(id, *args)

    /** [count] picks the form. A count of 0 is written in the plural, which Portuguese plural rules would call singular. */
    fun plural(
        @PluralsRes id: Int,
        count: Int,
        vararg args: Any,
    ): String = resources.getQuantityString(id, if (count == 0) PLURAL_OTHER else count, *args)

    fun monthTitle(month: YearMonth): String =
        string(R.string.report_month_title, resources.getStringArray(R.array.report_month_names)[month.monthValue - 1], month.year)

    /** The month's name as it reads inside a sentence: "setembro" in Portuguese, "September" in English. */
    fun monthNameInSentence(month: YearMonth): String = resources.getStringArray(R.array.report_month_names_in_sentence)[month.monthValue - 1]

    /** For example "22 de dez. de 2026" or "Dec 22, 2026". */
    fun date(date: LocalDate): String =
        string(R.string.report_date_medium, date.dayOfMonth, monthAbbreviation(date), date.year)

    /** For example "ter 3" or "Tue 3". */
    fun dayShort(date: LocalDate): String =
        string(
            R.string.report_day_short,
            resources.getStringArray(R.array.report_weekday_abbreviations)[date.dayOfWeek.ordinal],
            date.dayOfMonth,
        ).replace(' ', NO_BREAK_SPACE)

    fun weekdayInitials(): List<String> = resources.getStringArray(R.array.report_weekday_initials).toList()

    /** For example "3 – 9 ago." or "27 jul. – 2 ago.". */
    fun period(period: Period): String {
        val start = period.start
        val end = period.end
        return if (start.month == end.month) {
            string(R.string.report_period_same_month, start.dayOfMonth, end.dayOfMonth, monthAbbreviation(end))
        } else {
            string(R.string.report_period_two_months, start.dayOfMonth, monthAbbreviation(start), end.dayOfMonth, monthAbbreviation(end))
        }
    }

    /** Days one by one, or ranges of 3 or more consecutive days when [ranges]. Items are separated by a comma, or by a semicolon next to a range. */
    fun dayList(
        days: List<LocalDate>,
        ranges: Boolean = false,
    ): String {
        val runs = if (ranges) consecutiveRuns(days) else days.map { listOf(it) }
        val items =
            runs.flatMap { run ->
                if (run.size >= RANGE_MIN_DAYS) {
                    listOf(string(R.string.report_day_range, dayShort(run.first()), dayShort(run.last())) to true)
                } else {
                    run.map { dayShort(it) to false }
                }
            }
        val separator = if (items.any { it.second }) "; " else ", "
        return items.joinToString(separator) { it.first }
    }

    fun outcome(outcome: ReportOutcome): String =
        when (outcome) {
            ReportOutcome.Reached -> string(R.string.report_outcome_reached)
            ReportOutcome.NoTarget -> string(R.string.report_outcome_no_target)
            ReportOutcome.NotStarted -> string(R.string.report_outcome_not_started)
            is ReportOutcome.InProgress -> plural(R.plurals.report_outcome_in_progress_missing, outcome.missing, outcome.missing)
            is ReportOutcome.Missed -> plural(R.plurals.report_outcome_missed, outcome.missing, outcome.missing)
        }

    private fun monthAbbreviation(date: LocalDate): String = resources.getStringArray(R.array.report_month_abbreviations)[date.monthValue - 1]

    private fun consecutiveRuns(days: List<LocalDate>): List<List<LocalDate>> {
        val runs = mutableListOf<MutableList<LocalDate>>()
        for (day in days.sorted()) {
            val last = runs.lastOrNull()
            if (last != null && last.last().plusDays(1) == day) last += day else runs += mutableListOf(day)
        }
        return runs
    }
}
