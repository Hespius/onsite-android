package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.io.IOException

/**
 * Appearance port whose write waits for [gate] and then fails with [IOException] (a full or broken database).
 * Complete [gate] to let the failing write proceed; leave it incomplete to observe the in-flight state.
 */
class FailingManageAppearance(
    private val initial: Appearance = Appearance.DEFAULT,
    val gate: CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { it.complete(Unit) },
) : ManageAppearance {
    var saveCalls = 0

    override fun observe(): Flow<Appearance> = flowOf(initial)

    override suspend fun save(appearance: Appearance) {
        saveCalls++
        gate.await()
        throw IOException("disk full")
    }
}

/** Appearance port whose write suspends until [gate] completes, then stores normally into [delegate]. */
class GatedManageAppearance(
    val delegate: FakeManageAppearance = FakeManageAppearance(),
    val gate: CompletableDeferred<Unit> = CompletableDeferred(),
) : ManageAppearance {
    override fun observe(): Flow<Appearance> = delegate.observe()

    override suspend fun save(appearance: Appearance) {
        gate.await()
        delegate.save(appearance)
    }
}
