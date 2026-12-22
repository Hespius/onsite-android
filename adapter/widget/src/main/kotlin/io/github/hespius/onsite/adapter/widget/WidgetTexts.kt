package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.PluralsRes
import io.github.hespius.onsite.domain.model.Cadence
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Every string the layouts show, resolved once for a [WidgetState] in the user's locale. */
internal class WidgetTexts(
    private val context: Context,
    private val state: WidgetState,
) {
    private val locale: Locale = context.resources.configuration.locales[0]

    val periodTitle: String =
        when (state.cadence) {
            Cadence.WEEKLY -> context.getString(R.string.widget_this_week)
            Cadence.MONTHLY -> monthName(state.periodStart)
        }

    val attended: String = state.attended.toString()
    val ofTarget: String? = state.target?.let { context.getString(R.string.widget_of_target, it) }

    /** "5 / 8" on one line, or just the count without a goal. */
    val spacedCount: String = state.target?.let { "${state.attended} / $it" } ?: attended

    /** "5/8" for the tiny ring. */
    val compactCount: String = state.target?.let { "${state.attended}/$it" } ?: attended

    val goalMet: String = context.getString(R.string.widget_goal_met)

    /** "visit this month" / "visits this month", without the number: the count is shown apart. */
    val visitsThisMonth: String = context.resources.getQuantityString(R.plurals.widget_no_goal, state.attended)
    val setGoal: String = context.getString(R.string.widget_set_goal)
    val detectionStopped: String = context.getString(R.string.widget_detection_stopped)
    val detectionHint: String = context.getString(R.string.widget_detection_hint)
    val detectionHintShort: String = context.getString(R.string.widget_detection_hint_short)
    val lastWeekTitle: String = context.getString(R.string.widget_last_week)

    val remaining: String? =
        state.remaining?.takeUnless { state.isGoalMet }?.let { plural(R.plurals.widget_remaining, it) }

    /** "3 to go in December"; a weekly goal has no month to name, so it falls back to [remaining]. */
    val remainingInPeriod: String? =
        state.remaining?.takeUnless { state.isGoalMet }?.let { left ->
            if (state.cadence == Cadence.MONTHLY) {
                context.resources.getQuantityString(R.plurals.widget_remaining_in, left, left, monthInSentence(state.periodStart))
            } else {
                plural(R.plurals.widget_remaining, left)
            }
        }

    val workdays: String? =
        state.remainingWorkdays.takeIf { it > 0 }?.let { plural(R.plurals.widget_workdays, it) }

    /** What is left, then the workdays, as the large widget's one summary line. */
    val summary: String? = listOfNotNull(if (state.isGoalMet) goalMet else remaining, workdays).joinToString(SEPARATOR).ifEmpty { null }

    val monthTotal: String = plural(R.plurals.widget_month_visits, state.attendedThisMonth)

    val lastVisit: String? =
        state.lastVisit?.let { context.getString(R.string.widget_last_visit, format(it, "EEEMMMd")) }

    /** "Last: Dec 16", for the 2x2 where the long form does not fit. */
    val lastVisitShort: String? =
        state.lastVisit?.let { context.getString(R.string.widget_last_visit_short, format(it, "MMMd")) }

    val weekDays: List<WeekDay> =
        state.lastWeek.map {
            WeekDay(
                label = it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).trimEnd('.'),
                number = it.date.dayOfMonth.toString(),
                visited = it.visited,
            )
        }

    /** One text per finished period, newest first: "November 9/8 ✓". */
    val previousPeriods: List<String> =
        state.previousPeriods.map { result ->
            val label = if (result.cadence == Cadence.MONTHLY) monthName(result.periodStart) else format(result.periodStart, "MMMd")
            when {
                result.target == null -> "$label ${result.attended}"
                result.isGoalMet -> "$label ${result.attended}/${result.target} ✓"
                else -> "$label ${result.attended}/${result.target}"
            }
        }

    /** One sentence for screen readers, whatever the size: it stands in for the visual layout. */
    val description: String =
        when {
            !state.canDetect -> "$detectionStopped. $detectionHint"
            state.target == null -> context.resources.getQuantityString(R.plurals.widget_cd_no_goal, state.attended, state.attended)
            else -> {
                val status = if (state.isGoalMet) goalMet.lowercase(locale) else remaining.orEmpty()
                if (state.cadence == Cadence.WEEKLY) {
                    context.resources.getQuantityString(R.plurals.widget_cd_goal_week, state.target, state.attended, state.target, status)
                } else {
                    context.resources.getQuantityString(
                        R.plurals.widget_cd_goal_month,
                        state.target,
                        state.attended,
                        state.target,
                        monthInSentence(state.periodStart),
                        status,
                    )
                }
            }
        }

    private fun plural(
        @PluralsRes id: Int,
        count: Int,
    ) = context.resources.getQuantityString(id, count, count)

    private fun monthName(date: LocalDate) = date.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

    private fun monthInSentence(date: LocalDate): String =
        monthName(date).let { if (context.resources.getBoolean(R.bool.widget_month_lowercase_in_sentence)) it.lowercase(locale) else it }

    private fun format(
        date: LocalDate,
        skeleton: String,
    ): String = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(date)

    data class WeekDay(
        val label: String,
        val number: String,
        val visited: Boolean,
    )

    private companion object {
        const val SEPARATOR = " · "
    }
}
