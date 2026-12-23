package io.github.hespius.onsite.domain.fake

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.PresenceSession
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.output.AppearancePublisher
import io.github.hespius.onsite.domain.port.output.AppearanceRepository
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.DetectionAlerter
import io.github.hespius.onsite.domain.port.output.DetectionProbe
import io.github.hespius.onsite.domain.port.output.DetectionPublisher
import io.github.hespius.onsite.domain.port.output.DetectionStateRepository
import io.github.hespius.onsite.domain.port.output.GeofenceRegistrar
import io.github.hespius.onsite.domain.port.output.GoalRuleRepository
import io.github.hespius.onsite.domain.port.output.HolidaySettingsRepository
import io.github.hespius.onsite.domain.port.output.Notifier
import io.github.hespius.onsite.domain.port.output.OfficeRepository
import io.github.hespius.onsite.domain.port.output.PlanSource
import io.github.hespius.onsite.domain.port.output.PreferencesRepository
import io.github.hespius.onsite.domain.port.output.PresenceSessionRepository
import io.github.hespius.onsite.domain.port.output.ProgressPublisher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** A clock the test can move forward. */
class MutableClock(
    var instant: Instant,
    private val zone: ZoneId,
) : Clock() {
    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)

    override fun instant(): Instant = instant

    fun set(
        date: LocalDate,
        time: LocalTime,
    ) {
        instant = LocalDateTime.of(date, time).atZone(zone).toInstant()
    }

    companion object {
        fun at(
            date: LocalDate,
            time: LocalTime,
            zone: ZoneId = ZoneOffset.UTC,
        ) = MutableClock(LocalDateTime.of(date, time).atZone(zone).toInstant(), zone)
    }
}

class InMemoryDayRecordRepository : DayRecordRepository {
    private val records = MutableStateFlow<Map<LocalDate, DayRecord>>(emptyMap())

    val all: List<DayRecord> get() = records.value.values.sortedBy { it.date }

    override fun observeAll(): Flow<List<DayRecord>> = records.map { it.values.sortedBy(DayRecord::date) }

    override suspend fun getAll(): List<DayRecord> = all

    override suspend fun get(date: LocalDate): DayRecord? = records.value[date]

    override suspend fun upsert(record: DayRecord) {
        records.value += record.date to record
    }

    override suspend fun delete(date: LocalDate) {
        records.value -= date
    }
}

class InMemoryGoalRuleRepository : GoalRuleRepository {
    private val rules = MutableStateFlow<List<GoalRule>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<GoalRule>> = rules

    override suspend fun getAll(): List<GoalRule> = rules.value

    override suspend fun save(rule: GoalRule) {
        val stored = if (rule.id == 0L) rule.copy(id = nextId++) else rule
        rules.value = rules.value.filterNot { it.id == stored.id } + stored
    }

    override suspend fun delete(id: Long) {
        rules.value = rules.value.filterNot { it.id == id }
    }
}

class InMemoryPresenceSessionRepository : PresenceSessionRepository {
    val sessions = mutableListOf<PresenceSession>()
    private var nextId = 1L

    /** Makes [save] throw for every session this accepts, like a failing database write. */
    var failSaveWhen: ((PresenceSession) -> Boolean)? = null

    /** Like [failSaveWhen], but throws the error it returns for the session, or saves when it returns null. */
    var failSaveWith: ((PresenceSession) -> Throwable?)? = null

    /** The most recent open session by entry time, like the Room DAO (`ORDER BY enteredAtMillis DESC LIMIT 1`). */
    override suspend fun openSession(): PresenceSession? = sessions.filter { it.exitedAt == null }.maxByOrNull { it.enteredAt }

    override suspend fun save(session: PresenceSession) {
        // Like Room's suspending DAO calls, a write in a cancelled coroutine does not happen.
        currentCoroutineContext().ensureActive()
        failSaveWhen?.let { if (it(session)) throw IllegalStateException("session save failed") }
        failSaveWith?.invoke(session)?.let { throw it }
        if (session.id == 0L) {
            sessions += session.copy(id = nextId++)
        } else {
            sessions.replaceAll { if (it.id == session.id) session else it }
        }
    }

    override suspend fun overlapping(
        from: Instant,
        to: Instant,
    ): List<PresenceSession> = sessions.filter { it.enteredAt < to && (it.exitedAt == null || it.exitedAt > from) }
}

class InMemoryOfficeRepository(
    initial: OfficeLocation? = null,
) : OfficeRepository {
    private val office = MutableStateFlow(initial)

    override fun observe(): Flow<OfficeLocation?> = office

    override suspend fun get(): OfficeLocation? = office.value

    override suspend fun save(location: OfficeLocation) {
        office.value = location
    }

    override suspend fun clear() {
        office.value = null
    }
}

class InMemoryPreferencesRepository(
    initial: NotificationPreferences = NotificationPreferences(),
) : PreferencesRepository {
    private val preferences = MutableStateFlow(initial)

    override fun observe(): Flow<NotificationPreferences> = preferences

    override suspend fun get(): NotificationPreferences = preferences.value

    override suspend fun save(preferences: NotificationPreferences) {
        this.preferences.value = preferences
    }
}

class RecordingNotifier : Notifier {
    val registered = mutableListOf<LocalDate>()
    val behind = mutableListOf<Pair<ProgressSnapshot, Int>>()

    override suspend fun presenceRegistered(
        date: LocalDate,
        snapshot: ProgressSnapshot,
    ) {
        registered += date
    }

    override suspend fun behindSchedule(
        snapshot: ProgressSnapshot,
        remainingWorkdays: Int,
    ) {
        behind += snapshot to remainingWorkdays
    }
}

class RecordingProgressPublisher : ProgressPublisher {
    val published = mutableListOf<ProgressSnapshot>()
    var failWith: Throwable? = null

    override suspend fun publish(snapshot: ProgressSnapshot) {
        failWith?.let { throw it }
        published += snapshot
    }
}

class RecordingGeofenceRegistrar : GeofenceRegistrar {
    var registered: OfficeLocation? = null
    var registrations = 0
    var failWith: Throwable? = null

    override suspend fun register(location: OfficeLocation) {
        failWith?.let { throw it }
        registered = location
        registrations++
    }

    override suspend fun unregister() {
        registered = null
    }
}

/** Holds null until an appearance is saved, like a fresh install. */
class InMemoryAppearanceRepository(
    initial: Appearance? = null,
) : AppearanceRepository {
    private val state = MutableStateFlow(initial)

    override fun observe(): Flow<Appearance?> = state

    override suspend fun save(appearance: Appearance) {
        state.value = appearance
    }
}

class RecordingAppearancePublisher : AppearancePublisher {
    val published = mutableListOf<Appearance>()
    var failWith: Throwable? = null

    override suspend fun publish(appearance: Appearance) {
        failWith?.let { throw it }
        published += appearance
    }
}

/** Reports whatever health the test sets, like the device would. */
class FakeDetectionProbe(
    var health: DetectionHealth = ALL_OK,
) : DetectionProbe {
    override suspend fun read(): DetectionHealth = health

    companion object {
        val ALL_OK = DetectionHealth(true, true, true, true, true)
    }
}

/** Starts as "never worked", like a fresh install before any permission is granted. */
class InMemoryDetectionStateRepository(
    initial: Boolean = false,
) : DetectionStateRepository {
    private var detecting = initial
    var saves = 0

    override suspend fun wasDetecting(): Boolean = detecting

    override suspend fun save(canDetect: Boolean) {
        detecting = canDetect
        saves++
    }
}

class RecordingDetectionPublisher : DetectionPublisher {
    val published = mutableListOf<DetectionHealth>()
    var failWith: Throwable? = null

    override suspend fun publish(health: DetectionHealth) {
        failWith?.let { throw it }
        published += health
    }
}

class RecordingDetectionAlerter : DetectionAlerter {
    val alerts = mutableListOf<DetectionHealth>()
    var failWith: Throwable? = null

    override suspend fun detectionStopped(health: DetectionHealth) {
        failWith?.let { throw it }
        alerts += health
    }
}

/** On by default, like a fresh install. [failWith] makes [save] throw. */
class InMemoryHolidaySettingsRepository(
    initial: Boolean = true,
) : HolidaySettingsRepository {
    private val enabled = MutableStateFlow(initial)
    var failWith: Throwable? = null
    var saves = 0

    override fun observe(): Flow<Boolean> = enabled

    override suspend fun isEnabled(): Boolean = enabled.value

    override suspend fun save(enabled: Boolean) {
        failWith?.let { throw it }
        this.enabled.value = enabled
        saves++
    }
}

/**
 * Holds a local plan that is there from the first collection, like the real source: it never waits for the network.
 * PRO by default, so tests written before plans existed keep their meaning. [failWith] makes [observe] throw when collected.
 */
class InMemoryPlanSource(
    initial: Plan = Plan.PRO,
) : PlanSource {
    private val state = MutableStateFlow(initial)
    var failWith: Throwable? = null

    var plan: Plan
        get() = state.value
        set(value) {
            state.value = value
        }

    override fun observe(): Flow<Plan> =
        flow {
            failWith?.let { throw it }
            emitAll(state)
        }
}

/**
 * A plan source that, unlike [InMemoryPlanSource], delivers every value it is given, equal to the last or not.
 * It replays the last value to a new collector, so it also works with `first()`. Starts on [initial].
 */
class RepeatingPlanSource(
    initial: Plan = Plan.PRO,
) : PlanSource {
    private val state = MutableSharedFlow<Plan>(replay = 1, extraBufferCapacity = 64)

    init {
        state.tryEmit(initial)
    }

    fun emit(plan: Plan) {
        check(state.tryEmit(plan))
    }

    override fun observe(): Flow<Plan> = state
}
