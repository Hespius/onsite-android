package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.RepeatingPlanSource
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.domain.service.ProgressService
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class ApplyPlanServiceTest {
    private val companyColor = ColorSource.Seed(0xFF1E88E5.toInt())

    /** The services of [TestEnvironment] rewired to a source that repeats equal plans. */
    private class Rig(
        val env: TestEnvironment,
        val source: RepeatingPlanSource,
    ) {
        val progress =
            ProgressService(env.days, env.rules, env.holidaySettings, source, env.publisher, env.clock)
        val appearance = ManageAppearanceService(env.appearances, env.appearancePublisher, source)
        val service = ApplyPlanService(source, progress, appearance)
    }

    private fun rig(initial: Plan) = Rig(TestEnvironment(), RepeatingPlanSource(initial))

    private fun TestScope.start(rig: Rig): Job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { rig.service.run() }

    @Test
    fun `on start it publishes one progress and one effective appearance`() =
        runTest {
            val rig = rig(Plan.STANDARD)
            rig.appearance.save(Appearance(ThemeMode.LIGHT, ColorSource.PRESETS[1]))
            rig.env.publisher.published.clear()
            rig.env.appearancePublisher.published.clear()

            start(rig)

            rig.env.publisher.published.size shouldBe 1
            rig.env.appearancePublisher.published shouldBe listOf(Appearance(ThemeMode.LIGHT, ColorSource.PRESETS[1]))
        }

    @Test
    fun `a plan change publishes progress and the appearance of the new plan`() =
        runTest {
            val rig = rig(Plan.PRO)
            rig.appearance.save(Appearance(ThemeMode.LIGHT, companyColor))
            start(rig)
            rig.env.publisher.published.clear()
            rig.env.appearancePublisher.published.clear()

            rig.source.emit(Plan.STANDARD)

            rig.env.publisher.published.size shouldBe 1
            rig.env.appearancePublisher.published shouldBe listOf(Appearance(ThemeMode.LIGHT, Appearance.DEFAULT.colorSource))

            rig.source.emit(Plan.PRO)

            rig.env.publisher.published.size shouldBe 2
            rig.env.appearancePublisher.published.last() shouldBe Appearance(ThemeMode.LIGHT, companyColor)
        }

    @Test
    fun `a repeated equal plan publishes nothing`() =
        runTest {
            val rig = rig(Plan.PRO)
            start(rig)
            rig.env.publisher.published.size shouldBe 1
            rig.env.appearancePublisher.published.size shouldBe 1

            rig.source.emit(Plan.PRO)
            rig.source.emit(Plan.PRO)

            rig.env.publisher.published.size shouldBe 1
            rig.env.appearancePublisher.published.size shouldBe 1
        }

    @Test
    fun `a failing progress publish does not stop the collection or the appearance publish`() =
        runTest {
            val rig = rig(Plan.PRO)
            start(rig)
            rig.env.publisher.published.clear()
            rig.env.appearancePublisher.published.clear()
            rig.env.publisher.failWith = IllegalStateException("widget gone")

            rig.source.emit(Plan.STANDARD)

            rig.env.appearancePublisher.published.size shouldBe 1

            rig.env.publisher.failWith = null
            rig.source.emit(Plan.PRO)

            rig.env.publisher.published.size shouldBe 1
            rig.env.appearancePublisher.published.size shouldBe 2
        }

    @Test
    fun `a failing appearance publish does not stop the collection`() =
        runTest {
            val rig = rig(Plan.PRO)
            start(rig)
            rig.env.publisher.published.clear()
            rig.env.appearancePublisher.published.clear()
            rig.env.appearancePublisher.failWith = IllegalStateException("widget gone")

            rig.source.emit(Plan.STANDARD)

            rig.env.publisher.published.size shouldBe 1

            rig.env.appearancePublisher.failWith = null
            rig.source.emit(Plan.PRO)

            rig.env.publisher.published.size shouldBe 2
            rig.env.appearancePublisher.published.size shouldBe 1
        }

    @Test
    fun `run keeps suspending while the plan source does`() =
        runTest {
            val env = TestEnvironment()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { env.applyPlan.run() }

            job.isActive shouldBe true
            env.plans.plan = Plan.STANDARD
            job.isActive shouldBe true
        }

    @Test
    fun `publishing does not trigger another publication`() =
        runTest {
            val env = TestEnvironment()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { env.applyPlan.run() }
            env.publisher.published.size shouldBe 1
            env.appearancePublisher.published.size shouldBe 1

            testScheduler.advanceUntilIdle()
            env.manageAppearance.save(Appearance(ThemeMode.LIGHT, ColorSource.PRESETS[3]))
            testScheduler.advanceUntilIdle()

            env.publisher.published.size shouldBe 1
            env.appearancePublisher.published.size shouldBe 2
        }
}
