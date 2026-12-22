package io.github.hespius.onsite.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.hespius.onsite.debug.SwitchablePlanSource
import io.github.hespius.onsite.domain.port.output.PlanSource
import javax.inject.Singleton

/** Test builds: the plan is switchable by hand. */
@Module
@InstallIn(SingletonComponent::class)
object PlanSourceModule {
    @Provides
    @Singleton
    fun switchablePlanSource(
        @ApplicationContext context: Context,
    ): SwitchablePlanSource = SwitchablePlanSource(context)

    @Provides
    fun planSource(source: SwitchablePlanSource): PlanSource = source
}
