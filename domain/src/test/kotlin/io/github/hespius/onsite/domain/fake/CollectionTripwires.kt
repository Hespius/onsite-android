package io.github.hespius.onsite.domain.fake

import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.GoalRuleRepository
import io.github.hespius.onsite.domain.port.output.HolidaySettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Counts every collection of an observe function and, as it starts, throws [failWith] when set. */
class CollectionCounter {
    var collections = 0
    var failWith: Throwable? = null

    fun <T> watch(source: Flow<T>): Flow<T> =
        flow {
            collections++
            failWith?.let { throw it }
            source.collect { emit(it) }
        }
}

class WatchedDayRecordRepository(
    private val inner: DayRecordRepository,
    val counter: CollectionCounter = CollectionCounter(),
) : DayRecordRepository by inner {
    override fun observeAll(): Flow<List<DayRecord>> = counter.watch(inner.observeAll())
}

class WatchedGoalRuleRepository(
    private val inner: GoalRuleRepository,
    val counter: CollectionCounter = CollectionCounter(),
) : GoalRuleRepository by inner {
    override fun observeAll(): Flow<List<GoalRule>> = counter.watch(inner.observeAll())
}

class WatchedHolidaySettingsRepository(
    private val inner: HolidaySettingsRepository,
    val counter: CollectionCounter = CollectionCounter(),
) : HolidaySettingsRepository by inner {
    override fun observe(): Flow<Boolean> = counter.watch(inner.observe())
}
