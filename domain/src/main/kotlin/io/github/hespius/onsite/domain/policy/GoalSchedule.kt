package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Period
import java.time.LocalDate

/**
 * Decides which goal rule is in force on a given day.
 *
 * A rule governs the whole period (month or week) in which it starts: a rule starting on
 * Wednesday 2028-03-01 already applies to the week that began on Monday 2028-02-28.
 */
class GoalSchedule(
    rules: List<GoalRule>,
) {
    private val newestFirst = rules.sortedByDescending { it.effectiveFrom }

    fun ruleFor(date: LocalDate): GoalRule? = newestFirst.firstOrNull { !it.effectiveFrom.isAfter(Period.of(it.cadence, date).end) }
}
