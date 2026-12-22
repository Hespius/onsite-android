package io.github.hespius.onsite.adapter.plan

import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.port.output.PlanSource
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** The GitHub edition is complete and free: the plan is always PRO. */
class UnlockedPlanSource : PlanSource {
    override fun observe(): Flow<Plan> =
        flow {
            emit(Plan.PRO)
            awaitCancellation()
        }
}
