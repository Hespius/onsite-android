package io.github.hespius.onsite.domain.service

import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProFeature
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.policy.BehindSchedulePolicy
import io.github.hespius.onsite.domain.policy.ProgressCalculator
import io.github.hespius.onsite.domain.port.input.RefreshProgress
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.GoalRuleRepository
import io.github.hespius.onsite.domain.port.output.HolidaySettingsRepository
import io.github.hespius.onsite.domain.port.output.PlanSource
import io.github.hespius.onsite.domain.port.output.ProgressPublisher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate

/** Shared by the use cases: computes progress from the repositories and publishes it. */
class ProgressService(
    private val days: DayRecordRepository,
    private val rules: GoalRuleRepository,
    private val holidaySettings: HolidaySettingsRepository,
    private val plans: PlanSource,
    private val publisher: ProgressPublisher,
    private val clock: Clock,
    private val calculator: ProgressCalculator = ProgressCalculator(),
) : RefreshProgress {
    // Serializes publications: a later one reads its data after an earlier one finished, so it carries the latest.
    private val publishLock = Mutex()

    fun today(): LocalDate = LocalDate.now(clock)

    fun observe(): Flow<ProgressSnapshot> =
        combine(days.observeAll(), rules.observeAll(), holidaySettings.observe()) { d, r, h -> snapshot(today(), r, d, h) }

    fun observeHistory(count: Int): Flow<List<PeriodProgress>> =
        combine(days.observeAll(), rules.observeAll()) { d, r ->
            calculator.history(today(), r, d, count)
        }

    suspend fun snapshot(): ProgressSnapshot = snapshot(today(), rules.getAll(), days.getAll(), holidaySettings.isEnabled())

    /**
     * Computes the current snapshot, pushes it to the widget and returns it. The published snapshot has an
     * empty month unless the plan includes [ProFeature.MONTH_WIDGET]; a failing plan source publishes nothing.
     */
    suspend fun publish(): ProgressSnapshot =
        publishLock.withLock {
            val plan = plans.observe().first()
            val full = snapshot()
            val published = if (plan.includes(ProFeature.MONTH_WIDGET)) full else full.copy(month = emptyList())
            published.also { publisher.publish(it) }
        }

    override suspend fun refresh() {
        publish()
    }

    private fun snapshot(
        today: LocalDate,
        rules: List<GoalRule>,
        records: List<DayRecord>,
        holidaysEnabled: Boolean,
    ): ProgressSnapshot {
        val current = calculator.progressFor(today, rules, records)
        return ProgressSnapshot(
            today = today,
            current = current,
            attendedThisMonth = calculator.attendedIn(Period.Month(java.time.YearMonth.from(today)), records),
            lastVisit = calculator.lastVisit(today, records),
            remainingWorkdays = BehindSchedulePolicy.remainingWorkdays(today, current.period, records, holidaysEnabled),
            lastWeek = calculator.lastWeek(today, records),
            previousPeriods = calculator.history(today, rules, records, 2),
            month = calculator.month(today, records, holidaysEnabled),
        )
    }
}
