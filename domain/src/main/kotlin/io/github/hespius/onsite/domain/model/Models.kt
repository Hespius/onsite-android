package io.github.hespius.onsite.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Where the office is and how far around it still counts as "in the office". */
data class OfficeLocation(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
) {
    init {
        require(latitude in -MAX_LATITUDE..MAX_LATITUDE) { "Invalid latitude $latitude" }
        require(longitude in -MAX_LONGITUDE..MAX_LONGITUDE) { "Invalid longitude $longitude" }
        require(radiusMeters in RADIUS_RANGE) { "Radius must be within $RADIUS_RANGE m, got $radiusMeters" }
    }

    companion object {
        val RADIUS_RANGE = 50..1000
        const val DEFAULT_RADIUS = 150
        private const val MAX_LATITUDE = 90.0
        private const val MAX_LONGITUDE = 180.0
    }
}

/** A stretch of time inside the office geofence, from an ENTER to an EXIT transition. */
data class PresenceSession(
    val id: Long = 0,
    val enteredAt: Instant,
    val exitedAt: Instant? = null,
) {
    val isOpen: Boolean get() = exitedAt == null
}

/** What is known about one calendar day. A day without a record is simply "nothing happened". */
enum class DayMark {
    /** Detected by the geofence: at least the minimum time inside the office. */
    ATTENDED_AUTOMATIC,

    /** Added by hand, e.g. the phone was off. */
    ATTENDED_MANUAL,

    /** The user removed a visit; automatic detection must not bring it back. */
    NOT_ATTENDED_MANUAL,

    /** Vacation lowers the goal of its period. */
    VACATION,

    /** Any other day off (sick leave, day off, holiday): goal unchanged, but the day leaves the remaining workdays. */
    ABSENCE,
    ;

    val isAttended: Boolean get() = this == ATTENDED_AUTOMATIC || this == ATTENDED_MANUAL
    val isManual: Boolean get() = this != ATTENDED_AUTOMATIC
}

data class DayRecord(
    val date: LocalDate,
    val mark: DayMark,
)

/** "[target] visits per [cadence], starting on [effectiveFrom]". */
data class GoalRule(
    val id: Long = 0,
    val effectiveFrom: LocalDate,
    val target: Int,
    val cadence: Cadence,
) {
    init {
        val max = if (cadence == Cadence.MONTHLY) MAX_PER_MONTH else MAX_PER_WEEK
        require(target in 1..max) { "A $cadence target must be within 1..$max, got $target" }
    }

    companion object {
        const val MAX_PER_MONTH = 31
        const val MAX_PER_WEEK = 7
    }
}

/** Progress of one period against its goal. */
data class PeriodProgress(
    val period: Period,
    val attendedDays: Int,
    /** Target of the rule in force, before vacation. Null when no rule applies. */
    val baseTarget: Int?,
    /** Target after the vacation adjustment. */
    val target: Int?,
    val vacationWorkdays: Int,
) {
    val cadence: Cadence get() = if (period is Period.Week) Cadence.WEEKLY else Cadence.MONTHLY
    val remaining: Int? get() = target?.let { (it - attendedDays).coerceAtLeast(0) }
    val isGoalMet: Boolean get() = target != null && attendedDays >= target
}

/** Everything a glanceable surface (widget, notification) needs to show. */
data class ProgressSnapshot(
    val today: LocalDate,
    val current: PeriodProgress,
    /** Visits in the calendar month of [today]; the secondary number when the goal is weekly. */
    val attendedThisMonth: Int,
    /** Most recent visit up to [today], from any month; null when there is none. */
    val lastVisit: LocalDate? = null,
    /** Workdays still available in the period, from today only if today has no visit, minus vacation. */
    val remainingWorkdays: Int = 0,
    /** Monday to Friday of the most recent completed work week: the previous week on a workday, the current week on Saturday or Sunday. */
    val lastWeek: List<DayVisit> = emptyList(),
    /** Up to two periods before the current one, most recent first. */
    val previousPeriods: List<PeriodProgress> = emptyList(),
    /** Every day of the calendar month of [today], in order, for a widget calendar. */
    val month: List<MonthDay> = emptyList(),
)

/**
 * A day of the calendar month with its own mark (null without a record) and whether it is a national holiday
 * while the setting is on (false on a real holiday when the setting is off).
 */
data class MonthDay(
    val date: LocalDate,
    val mark: DayMark?,
    val isHoliday: Boolean,
)

data class DayVisit(
    val date: LocalDate,
    val visited: Boolean,
)

data class NotificationPreferences(
    val notifyPresence: Boolean = true,
    val notifyBehindSchedule: Boolean = true,
    val behindScheduleTime: LocalTime = DEFAULT_CHECK_TIME,
) {
    companion object {
        val DEFAULT_CHECK_TIME: LocalTime = LocalTime.of(9, 0)
    }
}
