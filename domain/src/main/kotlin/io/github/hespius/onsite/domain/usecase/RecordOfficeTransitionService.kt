package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.PresenceSession
import io.github.hespius.onsite.domain.policy.DailyPresencePolicy
import io.github.hespius.onsite.domain.port.input.RecordOfficeTransition
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.Notifier
import io.github.hespius.onsite.domain.port.output.PreferencesRepository
import io.github.hespius.onsite.domain.port.output.PresenceSessionRepository
import io.github.hespius.onsite.domain.service.ProgressService
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class RecordOfficeTransitionService(
    private val sessions: PresenceSessionRepository,
    private val days: DayRecordRepository,
    private val preferences: PreferencesRepository,
    private val notifier: Notifier,
    private val progress: ProgressService,
    private val policy: DailyPresencePolicy,
    private val clock: Clock,
) : RecordOfficeTransition {
    override suspend fun entered(at: Instant?) {
        val now = at ?: clock.instant()
        val open = sessions.openSession()
        if (open != null) {
            if (open.day() == now.day()) return // duplicate ENTER: already inside
            // The entry must be saved even if closing the stale session fails; the error still reaches the caller.
            // A stale session left open is closed by a later evaluate(), once the new one has ended.
            val closeFailure = runCatching { closeStale(open) }.exceptionOrNull()
            if (closeFailure != null) {
                runCatching { withContext(NonCancellable) { sessions.save(PresenceSession(enteredAt = now)) } }
                    .exceptionOrNull()
                    ?.let { closeFailure.addSuppressed(it) }
                throw closeFailure
            }
        }
        sessions.save(PresenceSession(enteredAt = now))
    }

    override suspend fun exited(at: Instant?) {
        val now = at ?: clock.instant()
        val open = sessions.openSession() ?: return
        val end = if (open.day() == now.day()) now else DailyPresencePolicy.autoCloseInstant(open, clock.zone)
        sessions.save(open.copy(exitedAt = end))
        evaluate(open.day())
    }

    override suspend fun evaluate() {
        sessions.openSession()?.takeIf { it.day() != LocalDate.now(clock) }?.let { closeStale(it) }
        evaluate(LocalDate.now(clock))
    }

    private suspend fun closeStale(session: PresenceSession) {
        sessions.save(session.copy(exitedAt = DailyPresencePolicy.autoCloseInstant(session, clock.zone)))
        evaluate(session.day())
    }

    private suspend fun evaluate(date: LocalDate) {
        // Any existing record wins: a manual mark, vacation, or a visit already counted.
        if (days.get(date) != null) return

        val zone = clock.zone
        val daySessions = sessions.overlapping(date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant())
        if (!policy.qualifies(date, daySessions, zone, clock.instant())) return

        days.upsert(DayRecord(date, DayMark.ATTENDED_AUTOMATIC))
        val snapshot = progress.publish()
        if (preferences.get().notifyPresence) notifier.presenceRegistered(date, snapshot)
    }

    private fun PresenceSession.day(): LocalDate = enteredAt.day()

    private fun Instant.day(): LocalDate = atZone(clock.zone).toLocalDate()
}
