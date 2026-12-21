package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import io.github.hespius.onsite.domain.port.output.AppearancePublisher
import io.github.hespius.onsite.domain.port.output.AppearanceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ManageAppearanceService(
    private val repository: AppearanceRepository,
    private val publisher: AppearancePublisher,
) : ManageAppearance {
    override fun observe(): Flow<Appearance> = repository.observe().map { it ?: Appearance.DEFAULT }

    override suspend fun save(appearance: Appearance) {
        repository.save(appearance)
        publisher.publish(appearance)
    }
}
