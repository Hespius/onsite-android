package io.github.hespius.onsite.debug

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Plan
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates), package io.github.hespius.onsite.debug, in app/src/debug:
 *  - `class SwitchablePlanSource(context: Context) : PlanSource` with `observe(): Flow<Plan>` and `fun select(plan: Plan)`.
 *    Persisted in SharedPreferences [SwitchablePlanSource.PREFS_NAME], key [SwitchablePlanSource.KEY_PLAN], value `Plan.name`.
 *  - `companion object { const val PREFS_NAME = "onsite_debug_plan"; const val KEY_PLAN = "plan" }`.
 *  - observe() emits the current plan at once, then only changes (never the same plan twice in a row).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SwitchablePlanSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun prefs() = context.getSharedPreferences(SwitchablePlanSource.PREFS_NAME, Context.MODE_PRIVATE)

    private fun fresh(): SwitchablePlanSource {
        prefs().edit().clear().commit()
        return SwitchablePlanSource(context)
    }

    @Test
    fun theDefaultPlanIsProAndIsEmittedAtOnce() =
        runTest {
            fresh().observe().test {
                assertEquals(Plan.PRO, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun aSelectedPlanReachesAnActiveCollectorWithoutReopening() =
        runTest {
            val source = fresh()
            source.observe().test {
                assertEquals(Plan.PRO, awaitItem())
                source.select(Plan.STANDARD)
                assertEquals(Plan.STANDARD, awaitItem())
                source.select(Plan.PRO)
                assertEquals(Plan.PRO, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun selectingTheSamePlanEmitsNothingNew() =
        runTest {
            val source = fresh()
            source.observe().test {
                assertEquals(Plan.PRO, awaitItem())
                source.select(Plan.PRO)
                expectNoEvents()
                source.select(Plan.STANDARD)
                assertEquals(Plan.STANDARD, awaitItem())
                source.select(Plan.STANDARD)
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun theChoiceSurvivesANewInstance() =
        runTest {
            fresh().select(Plan.STANDARD)
            SwitchablePlanSource(context).observe().test {
                assertEquals(Plan.STANDARD, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun anUnknownStoredValueGivesPro() =
        runTest {
            fresh()
            prefs().edit().putString(SwitchablePlanSource.KEY_PLAN, "PLATINUM").commit()
            SwitchablePlanSource(context).observe().test {
                assertEquals(Plan.PRO, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }
}
