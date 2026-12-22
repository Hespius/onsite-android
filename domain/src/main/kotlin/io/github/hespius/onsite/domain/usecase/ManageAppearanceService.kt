package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ProFeature
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import io.github.hespius.onsite.domain.port.output.AppearancePublisher
import io.github.hespius.onsite.domain.port.output.AppearanceRepository
import io.github.hespius.onsite.domain.port.output.PlanSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ManageAppearanceService(
    private val repository: AppearanceRepository,
    private val publisher: AppearancePublisher,
    private val plans: PlanSource,
) : ManageAppearance {
    // Serializes save and publish: a publication never carries a stale appearance over a newer one.
    private val lock = Mutex()

    /** The appearance in force: a company color without the plan's [ProFeature.COMPANY_COLOR] shows as the default color. */
    override fun observe(): Flow<Appearance> = combine(repository.observe(), plans.observe()) { stored, plan -> effective(stored, plan) }

    /**
     * Saves [appearance]. Without [ProFeature.COMPANY_COLOR], a company color is refused. A stored company
     * color is kept when the screen, which only knew the effective appearance, hands back the default color.
     */
    override suspend fun save(appearance: Appearance) =
        lock.withLock {
            val plan = plans.observe().first()
            val allowed = plan.includes(ProFeature.COMPANY_COLOR)
            check(allowed || !appearance.isCompanyColor()) { "A company color needs a plan with ${ProFeature.COMPANY_COLOR}" }
            val stored = repository.observe().first()
            val toStore =
                if (!allowed && stored?.isCompanyColor() == true && appearance.colorSource == Appearance.DEFAULT.colorSource) {
                    stored.copy(themeMode = appearance.themeMode)
                } else {
                    appearance
                }
            repository.save(toStore)
            publisher.publish(effective(toStore, plan))
        }

    /** Publishes the current effective appearance. */
    suspend fun publish() =
        lock.withLock {
            val plan = plans.observe().first()
            publisher.publish(effective(repository.observe().first(), plan))
        }

    private fun effective(
        stored: Appearance?,
        plan: Plan,
    ): Appearance {
        val appearance = stored ?: Appearance.DEFAULT
        return if (appearance.isCompanyColor() && !plan.includes(ProFeature.COMPANY_COLOR)) {
            appearance.copy(colorSource = Appearance.DEFAULT.colorSource)
        } else {
            appearance
        }
    }

    private fun Appearance.isCompanyColor(): Boolean = colorSource is ColorSource.Seed && colorSource !in ColorSource.PRESETS
}
