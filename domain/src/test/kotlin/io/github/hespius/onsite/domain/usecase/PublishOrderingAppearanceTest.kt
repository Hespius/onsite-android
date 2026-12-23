package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.GatedAppearancePublisher
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PublishOrderingAppearanceTest {
    private val companyColor = ColorSource.Seed(0xFF1E88E5.toInt())
    private val stored = Appearance(ThemeMode.DARK, companyColor)

    private suspend fun env(publisher: GatedAppearancePublisher): Pair<TestEnvironment, ManageAppearanceService> {
        val env = TestEnvironment().apply { plans.plan = Plan.PRO }
        env.appearances.save(stored)
        return env to ManageAppearanceService(env.appearances, publisher, env.plans)
    }

    @Test
    fun `a publish that read pro cannot overwrite a save made on standard`() =
        runTest {
            val publisher = GatedAppearancePublisher()
            val (env, service) = env(publisher)
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            launch(dispatcher) { service.publish() }
            publisher.entered.isCompleted shouldBe true
            env.plans.plan = Plan.STANDARD
            val chosen = Appearance(ThemeMode.LIGHT, Appearance.DEFAULT.colorSource)
            launch(dispatcher) { service.save(chosen) }

            publisher.gate.complete(Unit)
            advanceUntilIdle()

            publisher.landed.last() shouldBe chosen
            env.appearances.observe().first() shouldBe Appearance(ThemeMode.LIGHT, companyColor)
        }

    @Test
    fun `a save that read pro cannot overwrite a publish made on standard`() =
        runTest {
            val publisher = GatedAppearancePublisher()
            val (env, service) = env(publisher)
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val light = Appearance(ThemeMode.LIGHT, companyColor)
            launch(dispatcher) { service.save(light) }
            publisher.entered.isCompleted shouldBe true
            env.plans.plan = Plan.STANDARD
            launch(dispatcher) { service.publish() }

            publisher.gate.complete(Unit)
            advanceUntilIdle()

            publisher.landed.last() shouldBe Appearance(ThemeMode.LIGHT, Appearance.DEFAULT.colorSource)
            env.appearances.observe().first() shouldBe light
        }

    @Test
    fun `a save that is refused releases the lock for the next call`() =
        runTest {
            val env = TestEnvironment().apply { plans.plan = Plan.STANDARD }
            shouldThrow<IllegalStateException> { env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor)) }

            withTimeout(1_000) { env.manageAppearance.publish() }

            env.appearancePublisher.published.size shouldBe 1
        }

    @Test
    fun `a publish that fails releases the lock for the next call`() =
        runTest {
            val env = TestEnvironment()
            env.appearancePublisher.failWith = IllegalStateException("widget gone")
            shouldThrow<IllegalStateException> { env.manageAppearance.publish() }
            env.appearancePublisher.failWith = null

            withTimeout(1_000) { env.manageAppearance.save(Appearance(ThemeMode.LIGHT, ColorSource.PRESETS[1])) }

            env.appearancePublisher.published.size shouldBe 1
        }

    @Test
    fun `a cancelled publish releases the lock for the next call`() =
        runTest {
            val publisher = GatedAppearancePublisher()
            val (_, service) = env(publisher)
            val first = launch(UnconfinedTestDispatcher(testScheduler)) { service.publish() }
            publisher.entered.isCompleted shouldBe true

            first.cancel()
            first.join()

            withTimeout(1_000) { service.save(stored) }
            publisher.landed.size shouldBe 1
        }

    @Test
    fun `save, publish and the plan application in sequence finish without a deadlock`() =
        runTest {
            val env = TestEnvironment()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { env.applyPlan.run() }

            withTimeout(1_000) {
                env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor))
                env.plans.plan = Plan.STANDARD
                env.manageAppearance.publish()
            }

            env.appearancePublisher.published.last() shouldBe Appearance(ThemeMode.LIGHT, Appearance.DEFAULT.colorSource)
        }
}
