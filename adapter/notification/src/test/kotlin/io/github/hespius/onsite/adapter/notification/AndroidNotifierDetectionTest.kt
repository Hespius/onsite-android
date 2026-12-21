package io.github.hespius.onsite.adapter.notification

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AndroidNotifierDetectionTest {
    private lateinit var context: Context
    private lateinit var manager: NotificationManager
    private lateinit var notifier: AndroidNotifier

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        manager = context.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationsEnabled(true)
        notifier = AndroidNotifier(context)
    }

    private fun health(
        location: Boolean = true,
        backgroundLocation: Boolean = true,
    ) = DetectionHealth(
        location = location,
        backgroundLocation = backgroundLocation,
        notifications = true,
        unrestrictedBattery = true,
        notPaused = true,
    )

    private fun posted(): Notification {
        val all = shadowOf(manager).allNotifications
        all.size shouldBe 1
        return all.single()
    }

    private fun Notification.text(): String = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    @Test
    fun `detection stopped creates the detection channel with a name`() =
        runTest {
            notifier.detectionStopped(health(location = false))

            val channel = manager.getNotificationChannel("detection")
            channel shouldNotBe null
            channel.name.toString().isNotBlank() shouldBe true
            channel.name.toString() shouldNotBe "detection"
            posted().channelId shouldBe "detection"
        }

    @Test
    @Config(sdk = [34], qualifiers = "pt")
    fun `detection channel name is translated to portuguese`() =
        runTest {
            notifier.detectionStopped(health(location = false))

            manager.getNotificationChannel("detection").name.toString() shouldBe "Alertas de detecção"
        }

    @Test
    @Config(sdk = [34], qualifiers = "pt")
    fun `detection title is in portuguese with accents intact`() =
        runTest {
            notifier.detectionStopped(health(location = false))

            posted().extras.getCharSequence(Notification.EXTRA_TITLE).toString() shouldContain "Detecção"
        }

    @Test
    fun `text names location when location is the failing item`() =
        runTest {
            notifier.detectionStopped(health(location = false))

            val text = posted().text()
            text.lowercase() shouldContain "location"
            text.lowercase() shouldNotContain "background"
        }

    @Test
    fun `text names background location when only background location is failing`() =
        runTest {
            notifier.detectionStopped(health(backgroundLocation = false))

            posted().text().lowercase() shouldContain "background"
        }

    @Test
    @Config(sdk = [34], qualifiers = "pt")
    fun `text naming background location is in portuguese`() =
        runTest {
            notifier.detectionStopped(health(backgroundLocation = false))

            posted().text().lowercase() shouldContain "segundo plano"
        }

    @Test
    fun `tapping the notification opens the detection settings deep link`() =
        runTest {
            notifier.detectionStopped(health(location = false))

            val intent = shadowOf(posted().contentIntent).savedIntent
            intent.data.toString() shouldBe "onsite://settings/detection"
        }

    @Test
    fun `notification uses the monochrome status icon`() =
        runTest {
            notifier.detectionStopped(health(location = false))

            posted().smallIcon.resId shouldBe R.drawable.ic_stat_onsite
        }

    @Test
    fun `nothing is posted when notifications are disabled`() =
        runTest {
            shadowOf(manager).setNotificationsEnabled(false)

            notifier.detectionStopped(health(location = false))

            shadowOf(manager).allNotifications.size shouldBe 0
        }
}
