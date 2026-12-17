package io.github.hespius.onsite.adapter.location

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.port.output.GeofenceRegistrar
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Driven adapter: watches the office area with the Play Services Geofencing API. */
class PlayServicesGeofenceRegistrar
    @Inject
    constructor(
        private val context: Context,
    ) : GeofenceRegistrar {
        private val client by lazy { LocationServices.getGeofencingClient(context) }

        // Callers check the location permissions first (see LocationPermissions); a missing
        // permission surfaces as a SecurityException to them.
        @SuppressLint("MissingPermission")
        override suspend fun register(location: OfficeLocation) {
            val geofence =
                Geofence
                    .Builder()
                    .setRequestId(OFFICE_GEOFENCE_ID)
                    .setCircularRegion(location.latitude, location.longitude, location.radiusMeters.toFloat())
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                    // Batching transitions for a few minutes saves a lot of battery; minutes do not matter here.
                    .setNotificationResponsiveness(RESPONSIVENESS_MS)
                    .build()
            val request =
                GeofencingRequest
                    .Builder()
                    .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                    .addGeofence(geofence)
                    .build()
            client.removeGeofences(listOf(OFFICE_GEOFENCE_ID)).await()
            client.addGeofences(request, pendingIntent()).await()
        }

        override suspend fun unregister() {
            client.removeGeofences(listOf(OFFICE_GEOFENCE_ID)).await()
        }

        private fun pendingIntent(): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, GeofenceTransitionReceiver::class.java),
                // Geofencing fills the intent with the event, so it must be mutable.
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )

        private companion object {
            const val OFFICE_GEOFENCE_ID = "office"
            val RESPONSIVENESS_MS = TimeUnit.MINUTES.toMillis(3).toInt()
        }
    }
