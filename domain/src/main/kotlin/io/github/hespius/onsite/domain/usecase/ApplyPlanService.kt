package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.port.input.ApplyPlan
import io.github.hespius.onsite.domain.port.output.PlanSource
import io.github.hespius.onsite.domain.service.ProgressService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * On each distinct plan, publishes the progress and then the appearance. A failure of one never stops
 * the other nor the collection.
 */
class ApplyPlanService(
    private val plans: PlanSource,
    private val progress: ProgressService,
    private val appearance: ManageAppearanceService,
) : ApplyPlan {
    override suspend fun run() {
        plans.observe().distinctUntilChanged().collect {
            attempt { progress.publish() }
            attempt { appearance.publish() }
        }
    }

    // A failure is dropped: the next plan change tries again, and the other publication and the collection go on.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun attempt(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // dropped on purpose
        }
    }
}
