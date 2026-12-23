package io.github.hespius.onsite.adapter.widget

import android.content.Context
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.output.AppearancePublisher
import io.github.hespius.onsite.domain.port.output.DetectionPublisher
import io.github.hespius.onsite.domain.port.output.ProgressPublisher
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Driven adapter: the home-screen widget is where progress, appearance and detection health get published. */
class GlanceProgressPublisher internal constructor(
    private val context: Context,
    private val redraw: suspend (Context) -> Unit,
) : ProgressPublisher,
    AppearancePublisher,
    DetectionPublisher {
    @Inject
    constructor(context: Context) : this(context, { OnsiteWidget().updateEverywhere(it) })

    override suspend fun publish(snapshot: ProgressSnapshot) {
        WidgetStateStore(context).save(WidgetState.from(snapshot))
        redrawWithinLimit()
    }

    override suspend fun publish(appearance: Appearance) {
        if (WidgetStateStore(context).saveAppearance(appearance)) redrawWithinLimit()
    }

    override suspend fun publish(health: DetectionHealth) {
        if (WidgetStateStore(context).saveDetection(health)) redrawWithinLimit()
    }

    /**
     * The domain publishes while holding a lock, so a hung Glance update would block every later
     * publication. The state is already saved, so giving up on the redraw loses nothing: the widget
     * picks it up on its next redraw. Only this limit's own timeout is swallowed.
     */
    private suspend fun redrawWithinLimit() {
        withTimeoutOrNull(REDRAW_TIME_LIMIT_MS) { redraw(context) }
    }

    private companion object {
        const val REDRAW_TIME_LIMIT_MS = 5_000L
    }
}
