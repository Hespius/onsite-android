package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

// In-memory fakes of the appearance and detection input ports; calls are recorded for assertions.

class FakeManageAppearance(
    initial: Appearance = Appearance.DEFAULT,
) : ManageAppearance {
    val current = MutableStateFlow(initial)
    val saved = mutableListOf<Appearance>()

    override fun observe(): Flow<Appearance> = current

    override suspend fun save(appearance: Appearance) {
        saved += appearance
        current.value = appearance
    }
}

class FakeCheckDetection(
    initial: DetectionHealth =
        DetectionHealth(
            location = true,
            backgroundLocation = true,
            notifications = true,
            unrestrictedBattery = true,
            notPaused = true,
        ),
) : CheckDetection {
    val health = MutableStateFlow(initial)
    var checkCalls = 0

    override suspend fun check() {
        checkCalls++
    }

    override fun observe(): Flow<DetectionHealth> = health
}
