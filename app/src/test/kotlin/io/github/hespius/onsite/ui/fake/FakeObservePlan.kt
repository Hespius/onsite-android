package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.port.input.ObservePlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/**
 * In-memory fake of the plan input port. Like the real one it replays the latest plan to a new collector.
 * Pass `initial = null` for a plan that is not known yet (nothing is emitted until [emit]); set [failure]
 * to make [current] throw when collected.
 */
class FakeObservePlan(
    initial: Plan? = Plan.PRO,
    var failure: Throwable? = null,
) : ObservePlan {
    private val plan = MutableSharedFlow<Plan>(replay = 1)

    init {
        if (initial != null) plan.tryEmit(initial)
    }

    /** The plan changes to [value]. */
    fun emit(value: Plan) {
        plan.tryEmit(value)
    }

    override fun current(): Flow<Plan> =
        flow {
            failure?.let { throw it }
            plan.collect { emit(it) }
        }
}
