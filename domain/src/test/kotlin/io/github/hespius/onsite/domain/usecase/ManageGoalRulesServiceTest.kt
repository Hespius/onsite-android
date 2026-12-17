package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.Cadence
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ManageGoalRulesServiceTest {
    @Test
    fun `adding a rule refreshes the widget with the new target`() =
        runTest {
            val env = TestEnvironment()
            val service = ManageGoalRulesService(env.rules, env.progress)

            service.add(effectiveFrom = LocalDate.of(2026, 1, 1), target = 8, cadence = Cadence.MONTHLY)

            env.publisher.published.last().current.target shouldBe 8
        }

    @Test
    fun `a rule with the same start date replaces the previous one`() =
        runTest {
            val env = TestEnvironment()
            val service = ManageGoalRulesService(env.rules, env.progress)

            service.add(LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY)
            service.add(LocalDate.of(2026, 1, 1), 10, Cadence.MONTHLY)

            env.rules.getAll() shouldHaveSize 1
            env.rules.getAll().single().target shouldBe 10
        }

    @Test
    fun `the target must fit in the period`() =
        runTest {
            val service = ManageGoalRulesService(TestEnvironment().rules, TestEnvironment().progress)

            shouldThrow<IllegalArgumentException> { service.add(LocalDate.of(2026, 1, 1), 0, Cadence.MONTHLY) }
            shouldThrow<IllegalArgumentException> { service.add(LocalDate.of(2026, 1, 1), 8, Cadence.WEEKLY) }
        }

    @Test
    fun `a rule can be removed`() =
        runTest {
            val env = TestEnvironment()
            val service = ManageGoalRulesService(env.rules, env.progress)
            service.add(LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY)

            service.remove(env.rules.getAll().single().id)

            env.rules.getAll() shouldHaveSize 0
        }
}
