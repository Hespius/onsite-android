package io.github.hespius.onsite.adapter.location

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.RecordOfficeTransition

/** How the Android entry points of this adapter (receivers, workers) reach the domain's input ports. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface LocationEntryPoint {
    fun recordOfficeTransition(): RecordOfficeTransition

    fun configureOffice(): ConfigureOffice
}

internal fun Context.locationEntryPoint(): LocationEntryPoint = EntryPointAccessors.fromApplication(applicationContext, LocationEntryPoint::class.java)
