package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.isWorkday
import java.time.LocalDate

/** Pure calculation of progress from goal rules and day records. */
class ProgressCalculator(
    private val vacationAdjustment: VacationAdjustment = ProportionalVacationAdjustment,
) {
    /** Progress of the period that contains [date], under the rule in force for it. */
    fun progressFor(
        date: LocalDate,
        rules: List<GoalRule>,
        records: List<DayRecord>,
    ): PeriodProgress {
        val rule = GoalSchedule(rules).ruleFor(date)
        val period = Period.of(rule?.cadence ?: Cadence.MONTHLY, date)
        val inPeriod = records.filter { period.contains(it.date) }
        val vacation = inPeriod.filter { it.mark == DayMark.VACATION }.map { it.date }.toSet()
        return PeriodProgress(
            period = period,
            attendedDays = inPeriod.count { it.mark.isAttended },
            baseTarget = rule?.target,
            target = rule?.let { vacationAdjustment.adjust(it.target, period, vacation) },
            vacationWorkdays = vacation.count { it.isWorkday },
        )
    }

    /**
     * Up to [count] periods before the one containing [date], most recent first.
     * Stops at the period of the first goal or record: earlier periods carry no information.
     */
    fun history(
        date: LocalDate,
        rules: List<GoalRule>,
        records: List<DayRecord>,
        count: Int,
    ): List<PeriodProgress> {
        val firstKnown =
            (rules.map { it.effectiveFrom } + records.map { it.date }).minOrNull() ?: return emptyList()
        return generateSequence(progressFor(date, rules, records)) { progressFor(it.period.start.minusDays(1), rules, records) }
            .drop(1)
            .takeWhile { !it.period.end.isBefore(firstKnown) }
            .take(count)
            .toList()
    }

    fun attendedIn(
        period: Period,
        records: List<DayRecord>,
    ): Int = records.count { period.contains(it.date) && it.mark.isAttended }
}
