package io.github.hespius.onsite.ui.settings.detection

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import io.github.hespius.onsite.domain.model.DetectionItem

/**
 * The Android settings screen where the user can fix [item]. Pure: it builds the intent and never starts it.
 * [DetectionItem.NOT_PAUSED] may throw [UnsupportedOperationException] on devices without the feature
 * (API below 30); [startFix] copes with that.
 */
@SuppressLint("BatteryLife") // sideloaded personal app: asking for the exemption directly is the point
fun fixIntent(
    context: Context,
    item: DetectionItem,
): Intent {
    val pkg = context.packageName
    return when (item) {
        DetectionItem.LOCATION, DetectionItem.BACKGROUND_LOCATION -> appDetailsIntent(context)
        DetectionItem.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
        DetectionItem.UNRESTRICTED_BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$pkg".toUri())
        DetectionItem.NOT_PAUSED -> IntentCompat.createManageUnusedAppRestrictionsIntent(context, pkg)
    }
}

/** The details page of this app in Android settings, always available. */
fun appDetailsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

/** Opens the screen that fixes [item]; when the device has no such screen it opens the app details. */
fun Context.startFix(item: DetectionItem) {
    try {
        startActivity(fixIntent(this, item))
    } catch (_: ActivityNotFoundException) {
        startActivity(appDetailsIntent(this))
    } catch (_: UnsupportedOperationException) {
        startActivity(appDetailsIntent(this))
    }
}
