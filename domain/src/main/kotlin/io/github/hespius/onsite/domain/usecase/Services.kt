package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.model.isWorkday
import io.github.hespius.onsite.domain.policy.BehindSchedulePolicy
import io.github.hespius.onsite.domain.policy.BrazilianHolidays
import io.github.hespius.onsite.domain.port.input.CheckSchedule
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.ManageGoalRules
import io.github.hespius.onsite.domain.port.input.ManageHolidays
import io.github.hespius.onsite.domain.port.input.ManagePreferences
import io.github.hespius.onsite.domain.port.input.ObserveDays
import io.github.hespius.onsite.domain.port.input.ObservePlan
import io.github.hespius.onsite.domain.port.input.ObserveProgress
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.GeofenceRegistrar
import io.github.hespius.onsite.domain.port.output.GoalRuleRepository
import io.github.hespius.onsite.domain.port.output.HolidaySettingsRepository
import io.github.hespius.onsite.domain.port.output.Notifier
import io.github.hespius.onsite.domain.port.output.OfficeRepository
import io.github.hespius.onsite.domain.port.output.PlanSource
import io.github.hespius.onsite.domain.port.output.PreferencesRepository
import io.github.hespius.onsite.domain.service.ProgressService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

class ObservePlanService(
    private val plans: PlanSource,
) : ObservePlan {
    override fun current(): Flow<Plan> = plans.observe()
}

class ObserveProgressService(
    private val progress: ProgressService,
) : ObserveProgress {
    override fun current(): Flow<ProgressSnapshot> = progress.observe()

    override fun history(count: Int): Flow<List<PeriodProgress>> = progress.observeHistory(count)
}

class ObserveDaysService(
    private val days: DayRecordRepository,
) : ObserveDays {
    override fun month(yearMonth: YearMonth): Flow<List<DayRecord>> = days.observeAll().map { all -> all.filter { YearMonth.from(it.date) == yearMonth } }
}

class ManageGoalRulesService(
    private val rules: GoalRuleRepository,
    private val progress: ProgressService,
) : ManageGoalRules {
    override fun observe(): Flow<List<GoalRule>> = rules.observeAll().map { it.sortedBy(GoalRule::effectiveFrom) }

    override suspend fun add(
        effectiveFrom: LocalDate,
        target: Int,
        cadence: Cadence,
    ) {
        // One rule per start date: adding again on the same date replaces it.
        val existing = rules.getAll().firstOrNull { it.effectiveFrom == effectiveFrom }
        rules.save(GoalRule(id = existing?.id ?: 0, effectiveFrom = effectiveFrom, target = target, cadence = cadence))
        progress.publish()
    }

    override suspend fun remove(id: Long) {
        rules.delete(id)
        progress.publish()
    }
}

class ConfigureOfficeService(
    private val office: OfficeRepository,
    private val geofence: GeofenceRegistrar,
) : ConfigureOffice {
    override fun observe(): Flow<OfficeLocation?> = office.observe()

    override suspend fun set(location: OfficeLocation) {
        office.save(location)
        geofence.register(location)
    }

    override suspend fun clear() {
        geofence.unregister()
        office.clear()
    }

    override suspend fun restoreMonitoring() {
        office.get()?.let { geofence.register(it) }
    }
}

class ManagePreferencesService(
    private val preferences: PreferencesRepository,
) : ManagePreferences {
    override fun observe(): Flow<NotificationPreferences> = preferences.observe()

    override suspend fun save(preferences: NotificationPreferences) = this.preferences.save(preferences)
}

class CheckScheduleService(
    private val days: DayRecordRepository,
    private val preferences: PreferencesRepository,
    private val holidaySettings: HolidaySettingsRepository,
    private val notifier: Notifier,
    private val progress: ProgressService,
    private val clock: Clock,
) : CheckSchedule {
    override suspend fun check() {
        if (!preferences.get().notifyBehindSchedule) return
        val today = LocalDate.now(clock)
        if (!today.isWorkday) return

        val todayMark = days.get(today)?.mark
        if (todayMark == DayMark.VACATION || todayMark == DayMark.ABSENCE) return
        if (holidaySettings.isEnabled() && BrazilianHolidays.on(today) != null) return

        val snapshot = progress.snapshot()
        val remaining = snapshot.remainingWorkdays

        if (BehindSchedulePolicy.isBehind(snapshot.current, remaining)) notifier.behindSchedule(snapshot, remaining)
    }
}

class ManageHolidaysService(
    private val settings: HolidaySettingsRepository,
    private val progress: ProgressService,
) : ManageHolidays {
    override fun enabled(): Flow<Boolean> = settings.observe()

    override fun month(month: YearMonth): Flow<List<Holiday>> =
        settings.observe().map { enabled ->
            if (enabled) BrazilianHolidays.inYear(month.year).filter { YearMonth.from(it.date) == month } else emptyList()
        }

    override suspend fun setEnabled(enabled: Boolean) {
        settings.save(enabled)
        progress.publish()
    }
}
