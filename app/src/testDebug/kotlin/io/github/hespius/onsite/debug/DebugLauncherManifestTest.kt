package io.github.hespius.onsite.debug

import android.content.Intent
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The debug build has two MAIN/LAUNCHER activities. The widget tap and the notifications open the app through
 * getLaunchIntentForPackage, which must resolve to MainActivity, not to the plan switch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DebugLauncherManifestTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun launchers(): List<ResolveInfo> {
        val intent =
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(context.packageName)
        return context.packageManager.queryIntentActivities(intent, 0)
    }

    @Test
    fun theLaunchIntentOfThePackageOpensMainActivity() {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        assertEquals("io.github.hespius.onsite.ui.MainActivity", launch?.component?.className)
    }

    @Test
    fun thePlanSwitchKeepsItsOwnLauncherEntry() {
        assertTrue(launchers().any { it.activityInfo.name == "io.github.hespius.onsite.debug.PlanSwitchActivity" })
    }

    @Test
    fun mainActivityOutranksThePlanSwitchAsLauncher() {
        val byName = launchers().associateBy { it.activityInfo.name }
        val main = byName.getValue("io.github.hespius.onsite.ui.MainActivity")
        val switch = byName.getValue("io.github.hespius.onsite.debug.PlanSwitchActivity")
        assertTrue("${main.priority} must be > ${switch.priority}", main.priority > switch.priority)
    }
}
