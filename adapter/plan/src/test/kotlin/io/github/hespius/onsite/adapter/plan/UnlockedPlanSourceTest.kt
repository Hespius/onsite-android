package io.github.hespius.onsite.adapter.plan

import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Plan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

/** The GitHub edition is complete and free: the plan is always PRO, with no store to ask. */
class UnlockedPlanSourceTest {
    private val source = UnlockedPlanSource()

    @Test
    fun `emits the Pro plan at once`() =
        runTest {
            source.observe().first() shouldBe Plan.PRO
        }

    @Test
    fun `stays open after the Pro plan, with no completion, error or other value`() =
        runTest {
            source.observe().test {
                awaitItem() shouldBe Plan.PRO
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `every new collector sees the Pro plan`() =
        runTest {
            source.observe().first() shouldBe Plan.PRO
            source.observe().test {
                awaitItem() shouldBe Plan.PRO
                cancelAndIgnoreRemainingEvents()
            }
        }
}
