package io.github.hespius.onsite.debug

import android.content.Context
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.port.output.PlanSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Test builds only: the plan is picked by hand in [PlanSwitchActivity] and kept on the device. Missing or unknown means PRO. */
class SwitchablePlanSource(context: Context) : PlanSource {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val plan = MutableStateFlow(read())

    // A StateFlow emits its value at once and drops repeated ones.
    override fun observe(): Flow<Plan> = plan

    fun select(plan: Plan) {
        prefs.edit().putString(KEY_PLAN, plan.name).apply()
        this.plan.value = plan
    }

    private fun read(): Plan = Plan.entries.firstOrNull { it.name == prefs.getString(KEY_PLAN, null) } ?: Plan.PRO

    companion object {
        const val PREFS_NAME = "onsite_debug_plan"
        const val KEY_PLAN = "plan"
    }
}
