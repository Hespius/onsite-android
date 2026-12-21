package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.input.CheckSchedule
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.EditDay
import io.github.hespius.onsite.domain.port.input.ManageGoalRules
import io.github.hespius.onsite.domain.port.input.ManagePreferences
import io.github.hespius.onsite.domain.port.input.ObserveDays
import io.github.hespius.onsite.domain.port.input.ObserveProgress
import io.github.hespius.onsite.domain.port.input.RecordOfficeTransition
import io.github.hespius.onsite.domain.port.input.RefreshProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

// In-memory fakes of the input ports the UI talks to. State lives in MutableStateFlows and
// every mutating call is recorded, so UI tests can assert on both without mocks.

class FakeRecordOfficeTransition : RecordOfficeTransition {
    val entered = mutableListOf<Instant?>()
    val exited = mutableListOf<Instant?>()
    var evaluateCalls = 0

    override suspend fun entered(at: Instant?) {
        entered += at
    }

    override suspend fun exited(at: Instant?) {
        exited += at
    }

    override suspend fun evaluate() {
        evaluateCalls++
    }
}

class FakeObserveProgress : ObserveProgress {
    /** Null until a test publishes a snapshot; [current] emits nothing meanwhile. */
    val snapshot = MutableStateFlow<ProgressSnapshot?>(null)
    val historyState = MutableStateFlow<List<PeriodProgress>>(emptyList())
    val historyRequests = mutableListOf<Int>()

    override fun current(): Flow<ProgressSnapshot> = snapshot.filterNotNull()

    override fun history(count: Int): Flow<List<PeriodProgress>> {
        historyRequests += count
        return historyState
    }
}

class FakeObserveDays : ObserveDays {
    val days = MutableStateFlow<Map<YearMonth, List<DayRecord>>>(emptyMap())

    override fun month(yearMonth: YearMonth): Flow<List<DayRecord>> = days.map { it[yearMonth].orEmpty() }
}

class FakeEditDay : EditDay {
    val marks = mutableListOf<Pair<LocalDate, EditDay.Choice>>()
    val rangeMarks = mutableListOf<Triple<LocalDate, LocalDate, EditDay.Choice>>()

    override suspend fun mark(
        date: LocalDate,
        choice: EditDay.Choice,
    ) {
        marks += date to choice
    }

    override suspend fun markRange(
        from: LocalDate,
        to: LocalDate,
        choice: EditDay.Choice,
    ) {
        rangeMarks += Triple(from, to, choice)
    }
}

class FakeManageGoalRules : ManageGoalRules {
    data class Added(
        val effectiveFrom: LocalDate,
        val target: Int,
        val cadence: Cadence,
    )

    val rules = MutableStateFlow<List<GoalRule>>(emptyList())
    val added = mutableListOf<Added>()
    val removed = mutableListOf<Long>()

    override fun observe(): Flow<List<GoalRule>> = rules

    override suspend fun add(
        effectiveFrom: LocalDate,
        target: Int,
        cadence: Cadence,
    ) {
        added += Added(effectiveFrom, target, cadence)
        val id = (rules.value.maxOfOrNull { it.id } ?: 0L) + 1
        rules.value = rules.value + GoalRule(id, effectiveFrom, target, cadence)
    }

    override suspend fun remove(id: Long) {
        removed += id
        rules.value = rules.value.filterNot { it.id == id }
    }
}

class FakeConfigureOffice(
    initial: OfficeLocation? = null,
) : ConfigureOffice {
    val office = MutableStateFlow(initial)
    var restoreCalls = 0

    override fun observe(): Flow<OfficeLocation?> = office

    override suspend fun set(location: OfficeLocation) {
        office.value = location
    }

    override suspend fun clear() {
        office.value = null
    }

    override suspend fun restoreMonitoring() {
        restoreCalls++
    }
}

class FakeManagePreferences(
    initial: NotificationPreferences = NotificationPreferences(),
) : ManagePreferences {
    val preferences = MutableStateFlow(initial)
    val saved = mutableListOf<NotificationPreferences>()

    override fun observe(): Flow<NotificationPreferences> = preferences

    override suspend fun save(preferences: NotificationPreferences) {
        saved += preferences
        this.preferences.value = preferences
    }
}

class FakeCheckSchedule : CheckSchedule {
    var checkCalls = 0

    override suspend fun check() {
        checkCalls++
    }
}

class FakeRefreshProgress : RefreshProgress {
    var refreshCalls = 0

    override suspend fun refresh() {
        refreshCalls++
    }
}
