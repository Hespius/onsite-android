package io.github.hespius.onsite.adapter.widget

import android.content.Context
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.output.ProgressPublisher
import javax.inject.Inject

/** Driven adapter: the home-screen widget is where progress gets published. */
class GlanceProgressPublisher
    @Inject
    constructor(
        private val context: Context,
    ) : ProgressPublisher {
        override suspend fun publish(snapshot: ProgressSnapshot) {
            WidgetStateStore(context).save(WidgetState.from(snapshot))
            OnsiteWidget().updateEverywhere(context)
        }
    }
