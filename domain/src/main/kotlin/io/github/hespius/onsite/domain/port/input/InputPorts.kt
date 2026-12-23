package io.github.hespius.onsite.domain.port.input

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.MonthlyReportResult
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

// Driving (primary) ports: everything the outside world can ask the domain to do.
// The UI, the geofence receiver and the background workers only talk to these interfaces.

/** Fed by the geofence: the user crossed the office boundary. */
interface RecordOfficeTransition {
    suspend fun entered(at: Instant? = null)

    suspend fun exited(at: Instant? = null)

    /** Checks whether today (and a session left open on an earlier day) already counts as a visit. */
    suspend fun evaluate()
}

interface ObservePlan {
    fun current(): Flow<Plan>
}

interface ObserveProgress {
    fun current(): Flow<ProgressSnapshot>

    fun history(count: Int): Flow<List<PeriodProgress>>
}

/** The monthly report, behind [io.github.hespius.onsite.domain.model.ProFeature.MONTHLY_REPORT]. A future month is refused. */
interface ObserveMonthlyReport {
    fun observe(month: YearMonth): Flow<MonthlyReportResult>
}

interface ObserveDays {
    fun month(yearMonth: YearMonth): Flow<List<DayRecord>>
}

interface EditDay {
    enum class Choice { ATTENDED, NOT_ATTENDED, VACATION, ABSENCE, CLEAR }

    suspend fun mark(
        date: LocalDate,
        choice: Choice,
    )

    suspend fun markRange(
        from: LocalDate,
        to: LocalDate,
        choice: Choice,
    )
}

interface ManageGoalRules {
    fun observe(): Flow<List<GoalRule>>

    suspend fun add(
        effectiveFrom: LocalDate,
        target: Int,
        cadence: Cadence,
    )

    suspend fun remove(id: Long)
}

interface ConfigureOffice {
    fun observe(): Flow<OfficeLocation?>

    suspend fun set(location: OfficeLocation)

    suspend fun clear()

    /** Geofences do not survive a reboot or an app update: register again if an office is set. */
    suspend fun restoreMonitoring()
}

interface ManagePreferences {
    fun observe(): Flow<NotificationPreferences>

    suspend fun save(preferences: NotificationPreferences)
}

/** Daily check that warns the user when the goal is at risk. */
interface CheckSchedule {
    suspend fun check()
}

/** Re-publishes progress, e.g. when a new period starts at midnight. */
interface RefreshProgress {
    suspend fun refresh()
}

/** National holidays: the setting and the holidays of a month (empty while the setting is off). */
interface ManageHolidays {
    fun enabled(): Flow<Boolean>

    fun month(month: YearMonth): Flow<List<Holiday>>

    suspend fun setEnabled(enabled: Boolean)
}

interface ManageAppearance {
    fun observe(): Flow<Appearance>

    suspend fun save(appearance: Appearance)
}

/** Keeps what depends on the plan, the published progress and appearance, in step with it. Runs until cancelled. */
interface ApplyPlan {
    suspend fun run()
}

interface CheckDetection {
    suspend fun check()

    fun observe(): Flow<DetectionHealth>
}
