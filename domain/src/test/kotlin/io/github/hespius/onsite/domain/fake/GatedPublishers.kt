package io.github.hespius.onsite.domain.fake

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.output.AppearancePublisher
import io.github.hespius.onsite.domain.port.output.ProgressPublisher
import kotlinx.coroutines.CompletableDeferred

/**
 * Holds the first call on [gate], after it has read its state, so a test can run another publication
 * to the end before the first one lands. Later calls pass. [landed] lists the snapshots in the order they arrived.
 */
class GatedProgressPublisher(
    val gate: CompletableDeferred<Unit> = CompletableDeferred(),
) : ProgressPublisher {
    val entered = CompletableDeferred<Unit>()
    val landed = mutableListOf<ProgressSnapshot>()
    private var calls = 0

    override suspend fun publish(snapshot: ProgressSnapshot) {
        if (calls++ == 0) {
            entered.complete(Unit)
            gate.await()
        }
        landed += snapshot
    }
}

/** Same as [GatedProgressPublisher], for the appearance. */
class GatedAppearancePublisher(
    val gate: CompletableDeferred<Unit> = CompletableDeferred(),
) : AppearancePublisher {
    val entered = CompletableDeferred<Unit>()
    val landed = mutableListOf<Appearance>()
    private var calls = 0

    override suspend fun publish(appearance: Appearance) {
        if (calls++ == 0) {
            entered.complete(Unit)
            gate.await()
        }
        landed += appearance
    }
}
