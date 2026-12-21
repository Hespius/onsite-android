package io.github.hespius.onsite.adapter.widget

import android.content.Context
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.output.AppearancePublisher
import io.github.hespius.onsite.domain.port.output.DetectionPublisher
import io.github.hespius.onsite.domain.port.output.ProgressPublisher
import javax.inject.Inject

/** Driven adapter: the home-screen widget is where progress, appearance and detection health get published. */
class GlanceProgressPublisher
    @Inject
    constructor(
        private val context: Context,
    ) : ProgressPublisher,
        AppearancePublisher,
        DetectionPublisher {
        override suspend fun publish(snapshot: ProgressSnapshot) {
            WidgetStateStore(context).save(WidgetState.from(snapshot))
            OnsiteWidget().updateEverywhere(context)
        }

        override suspend fun publish(appearance: Appearance) {
            if (WidgetStateStore(context).saveAppearance(appearance)) OnsiteWidget().updateEverywhere(context)
        }

        override suspend fun publish(health: DetectionHealth) {
            if (WidgetStateStore(context).saveDetection(health)) OnsiteWidget().updateEverywhere(context)
        }
    }
