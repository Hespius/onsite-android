package io.github.hespius.onsite.domain.usecase

import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.InMemoryPlanSource
import io.github.hespius.onsite.domain.model.Plan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class ObservePlanServiceTest {
    @Test
    fun `emits the current plan of the source at once`() =
        runTest {
            ObservePlanService(InMemoryPlanSource(Plan.STANDARD)).current().test {
                awaitItem() shouldBe Plan.STANDARD
            }
        }

    @Test
    fun `emits the plan changes of the source`() =
        runTest {
            val source = InMemoryPlanSource(Plan.STANDARD)

            ObservePlanService(source).current().test {
                awaitItem() shouldBe Plan.STANDARD
                source.plan = Plan.PRO
                awaitItem() shouldBe Plan.PRO
                source.plan = Plan.STANDARD
                awaitItem() shouldBe Plan.STANDARD
            }
        }

    @Test
    fun `a failing source fails the observation`() =
        runTest {
            val source = InMemoryPlanSource().apply { failWith = IllegalStateException("no plan") }

            ObservePlanService(source).current().test {
                awaitError().message shouldBe "no plan"
            }
        }
}
