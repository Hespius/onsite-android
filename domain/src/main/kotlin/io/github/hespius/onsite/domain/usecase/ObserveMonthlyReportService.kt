package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.model.MonthlyReportResult
import io.github.hespius.onsite.domain.model.ProFeature
import io.github.hespius.onsite.domain.policy.MonthlyReportCalculator
import io.github.hespius.onsite.domain.port.input.ObserveMonthlyReport
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.GoalRuleRepository
import io.github.hespius.onsite.domain.port.output.HolidaySettingsRepository
import io.github.hespius.onsite.domain.port.output.PlanSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

/**
 * Gates the monthly report behind [ProFeature.MONTHLY_REPORT]. While the plan does not include it, the days, rules
 * and holiday setting are not even read. Today comes from [clock] at every calculation.
 */
class ObserveMonthlyReportService(
    private val days: DayRecordRepository,
    private val rules: GoalRuleRepository,
    private val holidaySettings: HolidaySettingsRepository,
    private val plans: PlanSource,
    private val clock: Clock,
    private val calculator: MonthlyReportCalculator = MonthlyReportCalculator(),
) : ObserveMonthlyReport {
    /** Refuses a [month] after the current one with [IllegalArgumentException], whatever the plan. */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(month: YearMonth): Flow<MonthlyReportResult> {
        require(!month.isAfter(YearMonth.now(clock))) { "The report of a future month is not available: $month" }
        return plans
            .observe()
            .map { it.includes(ProFeature.MONTHLY_REPORT) }
            .distinctUntilChanged()
            .flatMapLatest { included -> if (included) report(month) else flowOf(MonthlyReportResult.Locked) }
            .distinctUntilChanged()
    }

    private fun report(month: YearMonth): Flow<MonthlyReportResult> =
        combine(rules.observeAll(), days.observeAll(), holidaySettings.observe()) { goalRules, records, holidaysEnabled ->
            MonthlyReportResult.Available(calculator.report(month, LocalDate.now(clock), goalRules, records, holidaysEnabled))
        }
}
