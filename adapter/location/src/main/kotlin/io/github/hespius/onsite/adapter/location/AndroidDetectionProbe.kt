package io.github.hespius.onsite.adapter.location

import android.content.Context
import android.os.PowerManager
import androidx.concurrent.futures.await
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants
import androidx.core.content.getSystemService
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.port.output.DetectionProbe
import kotlin.coroutines.cancellation.CancellationException

/** Reads what the device currently allows the app to do, to tell whether visits can be detected. */
class AndroidDetectionProbe(
    private val context: Context,
    private val restrictionStatus: suspend () -> Int = {
        PackageManagerCompat.getUnusedAppRestrictionsStatus(context).await()
    },
) : DetectionProbe {
    override suspend fun read(): DetectionHealth =
        DetectionHealth(
            location = LocationPermissions.hasForeground(context),
            backgroundLocation = LocationPermissions.hasBackground(context),
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            unrestrictedBattery =
                context.getSystemService<PowerManager>()
                    ?.isIgnoringBatteryOptimizations(context.packageName) == true,
            notPaused = notPaused(),
        )

    // Paused only when the system says so (API_30_BACKPORT, API_30, API_31). Any other status
    // (DISABLED, FEATURE_NOT_AVAILABLE, ERROR, unknown) or a failure reading it counts as not
    // paused: better to miss a warning than to raise a permanent false alarm.
    private suspend fun notPaused(): Boolean {
        val result = runCatching { restrictionStatus() }
        val cancellation = result.exceptionOrNull() as? CancellationException
        if (cancellation != null) throw cancellation
        val status = result.getOrNull() ?: return true
        return status !in PAUSING_STATUSES
    }

    private companion object {
        val PAUSING_STATUSES =
            setOf(
                UnusedAppRestrictionsConstants.API_30_BACKPORT,
                UnusedAppRestrictionsConstants.API_30,
                UnusedAppRestrictionsConstants.API_31,
            )
    }
}
