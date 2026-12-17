package io.github.hespius.onsite.adapter.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant

private const val TAG = "Onsite"

/** Runs [block] off the main thread while keeping the broadcast alive. */
private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

/** Driving adapter: turns geofence transitions into calls to the RecordOfficeTransition port. */
class GeofenceTransitionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            Log.w(TAG, "Geofence error: ${GeofenceStatusCodes.getStatusCodeString(event.errorCode)}")
            return
        }
        val at = event.triggeringLocation?.time?.let(Instant::ofEpochMilli)
        val port = context.locationEntryPoint().recordOfficeTransition()
        when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> {
                runAsync { port.entered(at) }
                // Without an EXIT the day would only be counted at midnight: check again once the minimum time has passed.
                EvaluatePresenceWorker.scheduleAfterEntering(context)
            }
            Geofence.GEOFENCE_TRANSITION_EXIT -> {
                runAsync { port.exited(at) }
                EvaluatePresenceWorker.cancel(context)
            }
        }
    }
}

/** Geofences are dropped on reboot and on app update: register the office again. */
class RestoreMonitoringReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runAsync {
            runCatching { context.locationEntryPoint().configureOffice().restoreMonitoring() }
                .onFailure { Log.w(TAG, "Could not restore the office geofence", it) }
        }
    }
}
