package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class ConfigureOfficeServiceTest {
    private val office = OfficeLocation(latitude = -23.5614, longitude = -46.6559, radiusMeters = 150)

    @Test
    fun `saving the office starts monitoring it`() =
        runTest {
            val env = TestEnvironment()
            val service = ConfigureOfficeService(env.office, env.geofence)

            service.set(office)

            env.office.get() shouldBe office
            env.geofence.registered shouldBe office
        }

    @Test
    fun `clearing the office stops monitoring`() =
        runTest {
            val env = TestEnvironment()
            val service = ConfigureOfficeService(env.office, env.geofence)
            service.set(office)

            service.clear()

            env.office.get().shouldBeNull()
            env.geofence.registered.shouldBeNull()
        }

    @Test
    fun `monitoring is restored after a reboot only if an office is set`() =
        runTest {
            val env = TestEnvironment()
            val service = ConfigureOfficeService(env.office, env.geofence)

            service.restoreMonitoring()
            env.geofence.registrations shouldBe 0

            env.office.save(office)
            service.restoreMonitoring()
            env.geofence.registered shouldBe office
        }

    @Test
    fun `the radius must be reasonable`() {
        shouldThrow<IllegalArgumentException> { office.copy(radiusMeters = 20) }
        shouldThrow<IllegalArgumentException> { office.copy(radiusMeters = 5000) }
    }
}
