package io.github.hespius.onsite.adapter.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/** One-off position fix, used when the user says "I am at the office now". */
class DeviceLocation
    @Inject
    constructor(
        private val context: Context,
    ) {
        data class Fix(
            val latitude: Double,
            val longitude: Double,
            val accuracyMeters: Float,
        )

        @SuppressLint("MissingPermission")
        suspend fun current(): Fix? {
            if (!LocationPermissions.hasForeground(context)) return null
            val client = LocationServices.getFusedLocationProviderClient(context)
            val location = client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token).await() ?: return null
            return Fix(location.latitude, location.longitude, location.accuracy)
        }
    }

object LocationPermissions {
    fun hasForeground(context: Context) = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    /** "Allow all the time": needed for geofence events while the app is closed. */
    fun hasBackground(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    private fun granted(
        context: Context,
        permission: String,
    ) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
