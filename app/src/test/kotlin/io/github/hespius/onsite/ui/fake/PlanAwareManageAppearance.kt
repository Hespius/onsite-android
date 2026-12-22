package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ProFeature
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 * Appearance port that follows the plan like the real service: [observe] shows a company color as the default color
 * without [ProFeature.COMPANY_COLOR], [save] refuses a company color with [IllegalStateException] and keeps a stored
 * company color when the screen hands back the default color. Change [plan] to switch plans; [saved] records accepted saves.
 */
class PlanAwareManageAppearance(
    stored: Appearance? = null,
    plan: Plan = Plan.PRO,
) : ManageAppearance {
    val storedFlow = MutableStateFlow(stored)
    val plan = MutableStateFlow(plan)
    val saved = mutableListOf<Appearance>()

    override fun observe(): Flow<Appearance> = combine(storedFlow, this.plan) { stored, plan -> effective(stored, plan) }

    override suspend fun save(appearance: Appearance) {
        val allowed = plan.value.includes(ProFeature.COMPANY_COLOR)
        check(allowed || !appearance.isCompanyColor()) { "A company color needs a plan with ${ProFeature.COMPANY_COLOR}" }
        val stored = storedFlow.value
        val toStore =
            if (!allowed && stored?.isCompanyColor() == true && appearance.colorSource == Appearance.DEFAULT.colorSource) {
                stored.copy(themeMode = appearance.themeMode)
            } else {
                appearance
            }
        saved += appearance
        storedFlow.value = toStore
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
