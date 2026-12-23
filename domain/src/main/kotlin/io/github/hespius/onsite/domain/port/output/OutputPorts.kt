package io.github.hespius.onsite.domain.port.output

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.PresenceSession
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

// Driven (secondary) ports: what the domain needs from the outside world.
// Implemented by the adapters; the domain only ever sees these interfaces.

/**
 * Where the plan comes from. Emits at once from a local value and never waits for the network;
 * any refresh from the store happens in the background and shows up as a later emission.
 * The flow never fails or completes because of a store or network error; it falls back to the last known plan.
 */
interface PlanSource {
    fun observe(): Flow<Plan>
}

interface DayRecordRepository {
    fun observeAll(): Flow<List<DayRecord>>

    suspend fun getAll(): List<DayRecord>

    suspend fun get(date: LocalDate): DayRecord?

    suspend fun upsert(record: DayRecord)

    suspend fun delete(date: LocalDate)
}

interface GoalRuleRepository {
    fun observeAll(): Flow<List<GoalRule>>

    suspend fun getAll(): List<GoalRule>

    /** Inserts when [GoalRule.id] is 0, updates otherwise. */
    suspend fun save(rule: GoalRule)

    suspend fun delete(id: Long)
}

interface PresenceSessionRepository {
    suspend fun openSession(): PresenceSession?

    /** Inserts when [PresenceSession.id] is 0, updates otherwise. */
    suspend fun save(session: PresenceSession)

    /** Sessions that overlap `[from, to)`, open ones included. */
    suspend fun overlapping(
        from: Instant,
        to: Instant,
    ): List<PresenceSession>
}

interface OfficeRepository {
    fun observe(): Flow<OfficeLocation?>

    suspend fun get(): OfficeLocation?

    suspend fun save(location: OfficeLocation)

    suspend fun clear()
}

interface PreferencesRepository {
    fun observe(): Flow<NotificationPreferences>

    suspend fun get(): NotificationPreferences

    suspend fun save(preferences: NotificationPreferences)
}

/** Starts and stops watching the office area; transitions come back through `RecordOfficeTransition`. */
interface GeofenceRegistrar {
    suspend fun register(location: OfficeLocation)

    suspend fun unregister()
}

interface Notifier {
    suspend fun presenceRegistered(
        date: LocalDate,
        snapshot: ProgressSnapshot,
    )

    suspend fun behindSchedule(
        snapshot: ProgressSnapshot,
        remainingWorkdays: Int,
    )
}

/** Pushes the latest progress to glanceable surfaces such as the home-screen widget. */
interface ProgressPublisher {
    suspend fun publish(snapshot: ProgressSnapshot)
}

interface AppearanceRepository {
    /** Emits null or DEFAULT until the user saves an appearance. */
    fun observe(): Flow<Appearance?>

    suspend fun save(appearance: Appearance)
}

interface AppearancePublisher {
    suspend fun publish(appearance: Appearance)
}

interface DetectionProbe {
    suspend fun read(): DetectionHealth
}

interface DetectionStateRepository {
    /** False when nothing was stored yet. */
    suspend fun wasDetecting(): Boolean

    suspend fun save(canDetect: Boolean)
}

interface DetectionPublisher {
    suspend fun publish(health: DetectionHealth)
}

interface DetectionAlerter {
    suspend fun detectionStopped(health: DetectionHealth)
}

/** Whether Brazilian national holidays leave the remaining workdays. On by default. */
interface HolidaySettingsRepository {
    fun observe(): Flow<Boolean>

    suspend fun isEnabled(): Boolean

    suspend fun save(enabled: Boolean)
}
