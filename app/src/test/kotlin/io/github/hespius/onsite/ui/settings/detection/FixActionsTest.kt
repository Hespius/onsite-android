package io.github.hespius.onsite.ui.settings.detection

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.DetectionItem
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.detection:
 * `fun fixIntent(context: Context, item: DetectionItem): Intent` (top-level, pure: builds the intent, never
 * starts it). Mapping, with pkg = context.packageName:
 *  - LOCATION, BACKGROUND_LOCATION: ACTION_APPLICATION_DETAILS_SETTINGS, data package:pkg
 *  - NOTIFICATIONS: ACTION_APP_NOTIFICATION_SETTINGS, extra EXTRA_APP_PACKAGE = pkg
 *  - UNRESTRICTED_BATTERY: ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, data package:pkg
 *  - NOT_PAUSED: always IntentCompat.createManageUnusedAppRestrictionsIntent(context, pkg), on every API:
 *    sdk 34 gives ACTION_APPLICATION_DETAILS_SETTINGS with data package:pkg (compat fallback);
 *    sdk 30 gives Intent.ACTION_AUTO_REVOKE_PERMISSIONS with data package:pkg
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FixActionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val pkg = context.packageName

    @Test
    fun locationOpensTheAppDetailsSettings() {
        val intent = fixIntent(context, DetectionItem.LOCATION)

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        assertEquals("package:$pkg", intent.dataString)
    }

    @Test
    fun backgroundLocationOpensTheAppDetailsSettings() {
        val intent = fixIntent(context, DetectionItem.BACKGROUND_LOCATION)

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        assertEquals("package:$pkg", intent.dataString)
    }

    @Test
    fun notificationsOpenTheAppNotificationSettings() {
        val intent = fixIntent(context, DetectionItem.NOTIFICATIONS)

        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(pkg, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun batteryAsksToIgnoreBatteryOptimizationsForThisApp() {
        val intent = fixIntent(context, DetectionItem.UNRESTRICTED_BATTERY)

        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, intent.action)
        assertEquals("package:$pkg", intent.dataString)
    }

    @Test
    fun notPausedUsesTheCompatUnusedAppRestrictionsIntentOnSdk34() {
        val intent = fixIntent(context, DetectionItem.NOT_PAUSED)

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        assertEquals("package:$pkg", intent.dataString)
    }

    @Test
    @Config(sdk = [30])
    fun notPausedUsesTheCompatUnusedAppRestrictionsIntentOnSdk30() {
        val intent = fixIntent(context, DetectionItem.NOT_PAUSED)

        assertEquals(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, intent.action)
        assertEquals("package:$pkg", intent.dataString)
    }

    @Test
    fun everyItemHasAnIntent() {
        DetectionItem.entries.forEach { item ->
            assertEquals("no action for $item", false, fixIntent(context, item).action == null)
        }
    }
}
