package io.github.hespius.onsite.adapter.persistence

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.PresenceSession
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.GoalRuleRepository
import io.github.hespius.onsite.domain.port.output.OfficeRepository
import io.github.hespius.onsite.domain.port.output.PreferencesRepository
import io.github.hespius.onsite.domain.port.output.PresenceSessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

private const val MINUTES_PER_HOUR = 60

internal class RoomDayRecordRepository(
    private val dao: DayRecordDao,
) : DayRecordRepository {
    override fun observeAll(): Flow<List<DayRecord>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getAll(): List<DayRecord> = dao.getAll().map { it.toDomain() }

    override suspend fun get(date: LocalDate): DayRecord? = dao.get(date.toString())?.toDomain()

    override suspend fun upsert(record: DayRecord) = dao.upsert(DayRecordEntity(record.date.toString(), record.mark.name))

    override suspend fun delete(date: LocalDate) = dao.delete(date.toString())

    private fun DayRecordEntity.toDomain() = DayRecord(LocalDate.parse(date), DayMark.valueOf(mark))
}

internal class RoomGoalRuleRepository(
    private val dao: GoalRuleDao,
) : GoalRuleRepository {
    override fun observeAll(): Flow<List<GoalRule>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getAll(): List<GoalRule> = dao.getAll().map { it.toDomain() }

    override suspend fun save(rule: GoalRule) = dao.upsert(GoalRuleEntity(rule.id, rule.effectiveFrom.toString(), rule.target, rule.cadence.name))

    override suspend fun delete(id: Long) = dao.delete(id)

    private fun GoalRuleEntity.toDomain() = GoalRule(id, LocalDate.parse(effectiveFrom), target, Cadence.valueOf(cadence))
}

internal class RoomPresenceSessionRepository(
    private val dao: PresenceSessionDao,
) : PresenceSessionRepository {
    override suspend fun openSession(): PresenceSession? = dao.open()?.toDomain()

    override suspend fun save(session: PresenceSession) =
        dao.upsert(PresenceSessionEntity(session.id, session.enteredAt.toEpochMilli(), session.exitedAt?.toEpochMilli()))

    override suspend fun overlapping(
        from: Instant,
        to: Instant,
    ): List<PresenceSession> = dao.overlapping(from.toEpochMilli(), to.toEpochMilli()).map { it.toDomain() }

    private fun PresenceSessionEntity.toDomain() =
        PresenceSession(id, Instant.ofEpochMilli(enteredAtMillis), exitedAtMillis?.let(Instant::ofEpochMilli))
}

internal class RoomOfficeRepository(
    private val dao: SettingsDao,
) : OfficeRepository {
    override fun observe(): Flow<OfficeLocation?> = dao.observe().map { it?.office() }

    override suspend fun get(): OfficeLocation? = dao.get()?.office()

    override suspend fun save(location: OfficeLocation) {
        val current = dao.get() ?: SettingsEntity()
        dao.upsert(current.copy(officeLatitude = location.latitude, officeLongitude = location.longitude, officeRadiusMeters = location.radiusMeters))
    }

    override suspend fun clear() {
        val current = dao.get() ?: return
        dao.upsert(current.copy(officeLatitude = null, officeLongitude = null, officeRadiusMeters = null))
    }

    private fun SettingsEntity.office(): OfficeLocation? {
        val lat = officeLatitude ?: return null
        val lon = officeLongitude ?: return null
        return OfficeLocation(lat, lon, officeRadiusMeters ?: OfficeLocation.DEFAULT_RADIUS)
    }
}

internal class RoomPreferencesRepository(
    private val dao: SettingsDao,
) : PreferencesRepository {
    override fun observe(): Flow<NotificationPreferences> = dao.observe().map { (it ?: SettingsEntity()).preferences() }

    override suspend fun get(): NotificationPreferences = (dao.get() ?: SettingsEntity()).preferences()

    override suspend fun save(preferences: NotificationPreferences) {
        val current = dao.get() ?: SettingsEntity()
        val time = preferences.behindScheduleTime
        dao.upsert(
            current.copy(
                notifyPresence = preferences.notifyPresence,
                notifyBehindSchedule = preferences.notifyBehindSchedule,
                behindScheduleMinuteOfDay = time.hour * MINUTES_PER_HOUR + time.minute,
            ),
        )
    }

    private fun SettingsEntity.preferences() =
        NotificationPreferences(
            notifyPresence = notifyPresence,
            notifyBehindSchedule = notifyBehindSchedule,
            behindScheduleTime = LocalTime.of(behindScheduleMinuteOfDay / MINUTES_PER_HOUR, behindScheduleMinuteOfDay % MINUTES_PER_HOUR),
        )
}
