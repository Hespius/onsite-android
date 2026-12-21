package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.port.input.CheckDetection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Mirrors the real service: [observe] has no initial value and emits only once [check] finished
 * (a replay-1 shared flow), so [observe] stays silent until then.
 */
class SilentCheckDetection(
    private val result: DetectionHealth =
        DetectionHealth(
            location = true,
            backgroundLocation = true,
            notifications = true,
            unrestrictedBattery = true,
            notPaused = true,
        ),
) : CheckDetection {
    private val health = MutableSharedFlow<DetectionHealth>(replay = 1)
    var checkCalls = 0

    override suspend fun check() {
        checkCalls++
        health.emit(result)
    }

    override fun observe(): Flow<DetectionHealth> = health
}
