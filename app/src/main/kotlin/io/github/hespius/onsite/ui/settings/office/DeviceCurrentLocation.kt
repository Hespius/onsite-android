package io.github.hespius.onsite.ui.settings.office

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.hespius.onsite.adapter.location.DeviceLocation
import javax.inject.Inject

/** [CurrentLocation] backed by the device's fused location provider. */
class DeviceCurrentLocation
    @Inject
    constructor(
        private val deviceLocation: DeviceLocation,
    ) : CurrentLocation {
        override suspend fun current(): Coordinates? = deviceLocation.current()?.let { Coordinates(it.latitude, it.longitude) }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class CurrentLocationModule {
    @Binds
    abstract fun bindCurrentLocation(impl: DeviceCurrentLocation): CurrentLocation
}
