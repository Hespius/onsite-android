package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.domain.model.MonthlyReportResult
import io.github.hespius.onsite.domain.port.input.ObserveMonthlyReport
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.YearMonth

/**
 * In-memory fake of the monthly report input port. Like the real one it refuses a future month with
 * [IllegalArgumentException] when [observe] is called (not when the flow is collected), judged by [clock] at that moment.
 *
 * - [emit] sets what a month shows; a collector gets the latest result at once (replay 1) and every later one.
 *   A month nothing was emitted for stays silent (the screen is loading).
 * - [script] queues a flow for the next [observe] call of a month, ahead of the shared one: use it to give a second
 *   reader (the share) another answer than the first (the screen), or a flow that throws.
 * - [callFailure] makes [observe] itself throw; [collectFailure] makes every shared flow throw when collected.
 * - [attempted] holds every month [observe] was called with, also the refused ones; [observeCount] counts the valid calls.
 */
class FakeObserveMonthlyReport(
    private val clock: Clock,
) : ObserveMonthlyReport {
    var callFailure: Throwable? = null
    var collectFailure: Throwable? = null
    val attempted = mutableListOf<YearMonth>()
    private val accepted = mutableListOf<YearMonth>()
    private val latest = mutableMapOf<YearMonth, MutableSharedFlow<MonthlyReportResult>>()
    private val scripted = mutableMapOf<YearMonth, ArrayDeque<Flow<MonthlyReportResult>>>()

    private fun sharedOf(month: YearMonth) =
        latest.getOrPut(month) { MutableSharedFlow(replay = 1, extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST) }

    fun emit(
        month: YearMonth,
        result: MonthlyReportResult,
    ) {
        sharedOf(month).tryEmit(result)
    }

    fun script(
        month: YearMonth,
        flow: Flow<MonthlyReportResult>,
    ) {
        scripted.getOrPut(month) { ArrayDeque() }.addLast(flow)
    }

    fun observeCount(month: YearMonth): Int = accepted.count { it == month }

    override fun observe(month: YearMonth): Flow<MonthlyReportResult> {
        attempted += month
        require(!month.isAfter(YearMonth.now(clock))) { "The report of a future month is not available: $month" }
        callFailure?.let { throw it }
        accepted += month
        scripted[month]?.removeFirstOrNull()?.let { return it }
        val shared = sharedOf(month)
        return flow {
            collectFailure?.let { throw it }
            shared.collect { emit(it) }
        }
    }
}
