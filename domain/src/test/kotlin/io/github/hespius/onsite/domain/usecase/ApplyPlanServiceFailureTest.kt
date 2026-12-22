package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ApplyPlanServiceFailureTest {
    private class Fatal : Error("fatal")

    @Test
    fun `a publisher that throws a cancellation ends the run`() =
        runTest {
            val env = TestEnvironment()
            env.publisher.failWith = CancellationException("cancelled")

            shouldThrow<CancellationException> { env.applyPlan.run() }
        }

    @Test
    fun `an appearance publisher that throws a cancellation ends the run`() =
        runTest {
            val env = TestEnvironment()
            env.appearancePublisher.failWith = CancellationException("cancelled")

            shouldThrow<CancellationException> { env.applyPlan.run() }
        }

    @Test
    fun `an error from the progress publisher propagates and ends the run`() =
        runTest {
            val env = TestEnvironment()
            val fatal = Fatal()
            env.publisher.failWith = fatal
            val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

            val run = scope.async { env.applyPlan.run() }

            run.isCompleted shouldBe true
            shouldThrow<Fatal> { run.await() } shouldBeSameInstanceAs fatal
            scope.cancel()
        }

    @Test
    fun `an error from the appearance publisher propagates and ends the run`() =
        runTest {
            val env = TestEnvironment()
            val fatal = Fatal()
            env.appearancePublisher.failWith = fatal
            val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

            val run = scope.async { env.applyPlan.run() }

            run.isCompleted shouldBe true
            shouldThrow<Fatal> { run.await() } shouldBeSameInstanceAs fatal
            scope.cancel()
        }
}
