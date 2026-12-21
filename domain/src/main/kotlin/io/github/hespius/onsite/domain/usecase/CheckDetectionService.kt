package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.output.DetectionAlerter
import io.github.hespius.onsite.domain.port.output.DetectionProbe
import io.github.hespius.onsite.domain.port.output.DetectionPublisher
import io.github.hespius.onsite.domain.port.output.DetectionStateRepository
import io.github.hespius.onsite.domain.port.output.GeofenceRegistrar
import io.github.hespius.onsite.domain.port.output.OfficeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CheckDetectionService(
    private val probe: DetectionProbe,
    private val state: DetectionStateRepository,
    private val publisher: DetectionPublisher,
    private val alerter: DetectionAlerter,
    private val office: OfficeRepository,
    private val geofence: GeofenceRegistrar,
) : CheckDetection {
    private val lock = Mutex()
    private val health = MutableSharedFlow<DetectionHealth>(replay = 1)

    override suspend fun check() =
        lock.withLock {
            val current = probe.read()
            val wasDetecting = state.wasDetecting()
            attempt { publisher.publish(current) }
            if (wasDetecting && !current.canDetect) attempt { alerter.detectionStopped(current) }
            var saveAs = current.canDetect
            if (current.canDetect && !wasDetecting) {
                val registered = attempt { office.get()?.let { geofence.register(it) } }
                // Keep "not detecting" so the next check retries the registration.
                if (!registered) saveAs = false
            }
            state.save(saveAs)
            health.emit(current)
        }

    // Side effects must not break the check; cancellation still propagates.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private inline fun attempt(block: () -> Unit): Boolean =
        try {
            block()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }

    override fun observe(): Flow<DetectionHealth> = health
}
