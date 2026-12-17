package io.github.hespius.onsite.ui.settings

import android.content.Context
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.hespius.onsite.adapter.location.LocationPermissions

/** Everything automatic detection depends on, as the user can fix it from Settings. */
data class Health(
    val location: Boolean,
    val backgroundLocation: Boolean,
    val notifications: Boolean,
    val unrestrictedBattery: Boolean,
) {
    /** Detection works only with these two; the others make it reliable or visible. */
    val canDetect: Boolean get() = location && backgroundLocation
    val isPerfect: Boolean get() = canDetect && notifications && unrestrictedBattery

    companion object {
        fun of(context: Context) =
            Health(
                location = LocationPermissions.hasForeground(context),
                backgroundLocation = LocationPermissions.hasBackground(context),
                notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
                unrestrictedBattery = context.getSystemService<PowerManager>()?.isIgnoringBatteryOptimizations(context.packageName) == true,
            )
    }
}

/** Re-reads the health every time the screen comes back to the foreground (e.g. from system settings). */
@Composable
fun rememberHealth(): Health {
    val context = LocalContext.current
    var health by remember { mutableStateOf(Health.of(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { health = Health.of(context) }
    return health
}
