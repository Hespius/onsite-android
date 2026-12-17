package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.PresenceSession
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * A day counts as a visit when the sessions inside the office add up to at least [minimum].
 *
 * Sessions are summed, so leaving for lunch does not reset the count. A session that never
 * received its EXIT event is considered closed at 23:59 of the day it started.
 */
class DailyPresencePolicy(
    val minimum: Duration = Duration.ofMinutes(DEFAULT_MINIMUM_MINUTES),
) {
    fun timeInOffice(
        date: LocalDate,
        sessions: List<PresenceSession>,
        zone: ZoneId,
        now: Instant,
    ): Duration {
        val dayStart = date.atStartOfDay(zone).toInstant()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
        return sessions.fold(Duration.ZERO) { total, session ->
            val end = session.exitedAt ?: minOf(now, autoCloseInstant(session, zone))
            val from = maxOf(session.enteredAt, dayStart)
            val to = minOf(end, dayEnd)
            if (to.isAfter(from)) total + Duration.between(from, to) else total
        }
    }

    fun qualifies(
        date: LocalDate,
        sessions: List<PresenceSession>,
        zone: ZoneId,
        now: Instant,
    ): Boolean = timeInOffice(date, sessions, zone, now) >= minimum

    companion object {
        const val DEFAULT_MINIMUM_MINUTES = 60L
        val AUTO_CLOSE_TIME: LocalTime = LocalTime.of(23, 59)

        /** When a session without an EXIT event is considered over. */
        fun autoCloseInstant(
            session: PresenceSession,
            zone: ZoneId,
        ): Instant =
            session.enteredAt
                .atZone(zone)
                .toLocalDate()
                .atTime(AUTO_CLOSE_TIME)
                .atZone(zone)
                .toInstant()
    }
}
