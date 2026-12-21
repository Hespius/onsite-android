package io.github.hespius.onsite.ui

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Widget taps (onsite://settings/goals|detection) must resolve to MainActivity through the manifest intent-filter. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeepLinkManifestTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun resolve(uri: String): List<String> {
        val intent =
            Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                .addCategory(Intent.CATEGORY_DEFAULT)
                .setPackage(context.packageName)
        return context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.name }
    }

    @Test
    fun goalsLinkResolvesToMainActivity() {
        assertTrue(resolve("onsite://settings/goals").any { it.endsWith(".ui.MainActivity") })
    }

    @Test
    fun detectionLinkResolvesToMainActivity() {
        assertTrue(resolve("onsite://settings/detection").any { it.endsWith(".ui.MainActivity") })
    }

    @Test
    fun unrelatedSchemeDoesNotResolve() {
        assertEquals(emptyList<String>(), resolve("https://example.com/settings/goals"))
    }
}
