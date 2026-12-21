package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.ui.settings.office.Coordinates
import io.github.hespius.onsite.ui.settings.office.CurrentLocation
import kotlinx.coroutines.CompletableDeferred

/** Test double of [CurrentLocation]: the fix stays pending until the test calls [complete]. */
class FakeCurrentLocation : CurrentLocation {
    private var pending = CompletableDeferred<Coordinates?>()
    var calls = 0

    override suspend fun current(): Coordinates? {
        calls++
        return pending.await().also { pending = CompletableDeferred() }
    }

    /** Releases the pending (or next) request with [fix]; null means no fix could be obtained. */
    fun complete(fix: Coordinates?) {
        pending.complete(fix)
    }
}
