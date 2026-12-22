package io.github.hespius.onsite.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.hespius.onsite.adapter.plan.UnlockedPlanSource
import io.github.hespius.onsite.domain.port.output.PlanSource
import javax.inject.Singleton

/** Release builds: the plan is always PRO. */
@Module
@InstallIn(SingletonComponent::class)
object PlanSourceModule {
    @Provides
    @Singleton
    fun planSource(): PlanSource = UnlockedPlanSource()
}
