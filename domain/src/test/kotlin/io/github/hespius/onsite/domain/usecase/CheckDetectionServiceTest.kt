package io.github.hespius.onsite.domain.usecase

import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.FakeDetectionProbe
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class CheckDetectionServiceTest {
    private val ok = FakeDetectionProbe.ALL_OK
    private val stopped = ok.copy(backgroundLocation = false)
    private val office = OfficeLocation(-23.5, -46.6, 150)

    private fun working() =
        TestEnvironment().also {
            it.detectionState.let { state -> kotlinx.coroutines.runBlocking { state.save(true) } }
            it.probe.health = ok
        }

    @Test
    fun `check reads the probe, publishes the health and saves whether it can detect`() =
        runTest {
            val env = TestEnvironment()
            env.probe.health = ok.copy(notPaused = false)

            env.checkDetection.check()

            env.detectionPublisher.published shouldBe listOf(env.probe.health)
            env.detectionState.wasDetecting() shouldBe true
        }

    @Test
    fun `observe emits the health on each check`() =
        runTest {
            val env = TestEnvironment()

            env.checkDetection.observe().test {
                env.checkDetection.check()
                awaitItem() shouldBe ok
                env.probe.health = stopped
                env.checkDetection.check()
                awaitItem() shouldBe stopped
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `alerts once when detection goes from working to stopped`() =
        runTest {
            val env = working()
            env.probe.health = stopped

            env.checkDetection.check()

            env.detectionAlerter.alerts shouldBe listOf(stopped)
        }

    @Test
    fun `does not alert twice in a row while detection stays stopped`() =
        runTest {
            val env = working()
            env.probe.health = stopped

            env.checkDetection.check()
            env.checkDetection.check()

            env.detectionAlerter.alerts.size shouldBe 1
        }

    @Test
    fun `alerts again after detection recovered and stopped again`() =
        runTest {
            val env = working()
            env.probe.health = stopped
            env.checkDetection.check()
            env.probe.health = ok
            env.checkDetection.check()
            env.probe.health = stopped
            env.checkDetection.check()

            env.detectionAlerter.alerts.size shouldBe 2
        }

    @Test
    fun `does not alert on first run when detection never worked`() =
        runTest {
            val env = TestEnvironment()
            env.probe.health = ok.copy(location = false, backgroundLocation = false)

            env.checkDetection.check()

            env.detectionAlerter.alerts shouldBe emptyList()
            env.detectionState.wasDetecting() shouldBe false
        }

    @Test
    fun `a non critical item failing does not alert`() =
        runTest {
            val env = working()
            env.probe.health = ok.copy(notPaused = false, notifications = false, unrestrictedBattery = false)

            env.checkDetection.check()

            env.detectionAlerter.alerts shouldBe emptyList()
        }

    @Test
    fun `registers the geofence again when detection becomes possible and an office is set`() =
        runTest {
            val env = TestEnvironment()
            env.office.save(office)
            env.probe.health = ok

            env.checkDetection.check()

            env.geofence.registered shouldBe office
            env.geofence.registrations shouldBe 1
        }

    @Test
    fun `does not register a geofence when detection becomes possible without an office`() =
        runTest {
            val env = TestEnvironment()
            env.probe.health = ok

            env.checkDetection.check()

            env.geofence.registrations shouldBe 0
        }

    @Test
    fun `does not register the geofence while detection stays impossible`() =
        runTest {
            val env = TestEnvironment()
            env.office.save(office)
            env.probe.health = stopped

            env.checkDetection.check()

            env.geofence.registrations shouldBe 0
        }

    @Test
    fun `a failing geofence registration does not break check and is retried on the next check`() =
        runTest {
            val env = TestEnvironment()
            env.office.save(office)
            env.geofence.failWith = IllegalStateException("play services down")

            env.checkDetection.observe().test {
                env.checkDetection.check()
                awaitItem() shouldBe ok
                cancelAndIgnoreRemainingEvents()
            }
            env.detectionPublisher.published shouldBe listOf(ok)
            env.detectionState.wasDetecting() shouldBe false

            env.geofence.failWith = null
            env.checkDetection.check()

            env.geofence.registered shouldBe office
            env.detectionState.wasDetecting() shouldBe true
        }

    @Test
    fun `a failing alerter does not break check and does not alert again on the next check`() =
        runTest {
            val env = working()
            env.detectionAlerter.failWith = IllegalStateException("notifications unavailable")
            env.probe.health = stopped

            env.checkDetection.observe().test {
                env.checkDetection.check()
                awaitItem() shouldBe stopped
                cancelAndIgnoreRemainingEvents()
            }
            env.detectionState.wasDetecting() shouldBe false

            env.detectionAlerter.failWith = null
            env.checkDetection.check()

            env.detectionAlerter.alerts shouldBe emptyList()
        }

    @Test
    fun `does not register the geofence again while detection keeps working`() =
        runTest {
            val env = working()
            env.office.save(office)

            env.checkDetection.check()

            env.geofence.registrations shouldBe 0
        }

    @Test
    fun `a cancellation from the geofence registrar propagates`() =
        runTest {
            val env = TestEnvironment()
            env.office.save(office)
            env.geofence.failWith = CancellationException("cancelled")

            shouldThrow<CancellationException> { env.checkDetection.check() }
        }

    @Test
    fun `a failing publisher does not stop the alert, the observe emission or the saved state`() =
        runTest {
            val env = working()
            env.detectionPublisher.failWith = IllegalStateException("widget unavailable")
            env.probe.health = stopped

            env.checkDetection.observe().test {
                env.checkDetection.check()
                awaitItem() shouldBe stopped
                cancelAndIgnoreRemainingEvents()
            }

            env.detectionAlerter.alerts shouldBe listOf(stopped)
            env.detectionState.wasDetecting() shouldBe false
        }
}
