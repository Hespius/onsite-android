package io.github.hespius.onsite.adapter.location

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import androidx.core.content.UnusedAppRestrictionsConstants
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.DetectionHealth
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidDetectionProbeTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun probe(status: Int = UnusedAppRestrictionsConstants.DISABLED) = AndroidDetectionProbe(app) { status }

    private fun setBatteryUnrestricted(value: Boolean) {
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(pm).setIgnoringBatteryOptimizations(app.packageName, value)
    }

    private fun setNotificationsEnabled(value: Boolean) {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(nm).setNotificationsEnabled(value)
    }

    @Test
    fun `everything is false when nothing is granted and the app is paused`() =
        runTest {
            setNotificationsEnabled(false)
            setBatteryUnrestricted(false)

            val health = probe(UnusedAppRestrictionsConstants.API_30).read()

            assertEquals(DetectionHealth(false, false, false, false, false), health)
        }

    @Test
    fun `location reflects the fine location grant`() =
        runTest {
            shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

            val health = probe().read()

            assertEquals(true, health.location)
            assertEquals(false, health.backgroundLocation)
        }

    @Test
    fun `background location reflects the background grant`() =
        runTest {
            shadowOf(app).grantPermissions(Manifest.permission.ACCESS_BACKGROUND_LOCATION)

            val health = probe().read()

            assertEquals(true, health.backgroundLocation)
            assertEquals(false, health.location)
        }

    @Test
    fun `notifications reflect the enabled flag`() =
        runTest {
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            setNotificationsEnabled(true)
            assertEquals(true, probe().read().notifications)

            setNotificationsEnabled(false)
            assertEquals(false, probe().read().notifications)
        }

    @Test
    fun `unrestricted battery reflects ignoring battery optimizations`() =
        runTest {
            setBatteryUnrestricted(true)
            assertEquals(true, probe().read().unrestrictedBattery)

            setBatteryUnrestricted(false)
            assertEquals(false, probe().read().unrestrictedBattery)
        }

    @Test
    fun `not paused when unused app restrictions are disabled`() =
        runTest {
            assertEquals(true, probe(UnusedAppRestrictionsConstants.DISABLED).read().notPaused)
        }

    @Test
    fun `not paused when the restriction feature is not available`() =
        runTest {
            assertEquals(true, probe(UnusedAppRestrictionsConstants.FEATURE_NOT_AVAILABLE).read().notPaused)
        }

    @Test
    fun `paused when the status is API_30_BACKPORT`() =
        runTest {
            assertEquals(false, probe(UnusedAppRestrictionsConstants.API_30_BACKPORT).read().notPaused)
        }

    @Test
    fun `paused when the status is API_30`() =
        runTest {
            assertEquals(false, probe(UnusedAppRestrictionsConstants.API_30).read().notPaused)
        }

    @Test
    fun `paused when the status is API_31`() =
        runTest {
            assertEquals(false, probe(UnusedAppRestrictionsConstants.API_31).read().notPaused)
        }

    @Test
    fun `not paused when the status is ERROR`() =
        runTest {
            assertEquals(true, probe(UnusedAppRestrictionsConstants.ERROR).read().notPaused)
        }

    @Test
    fun `not paused when reading the status throws`() =
        runTest {
            val throwing = AndroidDetectionProbe(app) { throw IllegalStateException("boom") }

            assertEquals(true, throwing.read().notPaused)
        }
}
