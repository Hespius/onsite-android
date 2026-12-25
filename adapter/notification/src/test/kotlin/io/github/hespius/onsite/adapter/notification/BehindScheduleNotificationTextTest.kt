package io.github.hespius.onsite.adapter.notification

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * The "behind schedule" notification names the visits still needed and the workdays left, each in its own number. No workday
 * is left when today, the last workday of the period, already has its visit and the goal is still not met.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class BehindScheduleNotificationTextTest(
    private val qualifiers: String,
    private val needed: Int,
    private val workdaysLeft: Int,
    private val expected: String,
) {
    @Test
    fun theTextAgreesWithBothNumbers() {
        val snapshot =
            ProgressSnapshot(
                today = LocalDate.of(2026, 12, 31),
                current = PeriodProgress(Period.Month(YearMonth.of(2026, 12)), 8 - needed, 8, 8, 0),
                attendedThisMonth = 8 - needed,
                remainingWorkdays = workdaysLeft,
            )

        shownNotificationText(qualifiers) { it.behindSchedule(snapshot, workdaysLeft) } shouldBe expected
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, {1} needed, {2} workdays left")
        fun cases(): List<Array<Any>> =
            listOf(
                arrayOf("en-rUS", 1, 0, "1 more visit needed and no workdays left"),
                arrayOf("en-rUS", 1, 1, "1 more visit needed and 1 workday left"),
                arrayOf("en-rUS", 1, 3, "1 more visit needed and 3 workdays left"),
                arrayOf("en-rUS", 2, 0, "2 more visits needed and no workdays left"),
                arrayOf("en-rUS", 2, 1, "2 more visits needed and 1 workday left"),
                arrayOf("en-rUS", 2, 3, "2 more visits needed and 3 workdays left"),
                arrayOf("pt-rBR", 1, 0, "Falta 1 ida e não restam dias úteis"),
                arrayOf("pt-rBR", 1, 1, "Falta 1 ida e resta 1 dia útil"),
                arrayOf("pt-rBR", 1, 3, "Falta 1 ida e restam 3 dias úteis"),
                arrayOf("pt-rBR", 2, 0, "Faltam 2 idas e não restam dias úteis"),
                arrayOf("pt-rBR", 2, 1, "Faltam 2 idas e resta 1 dia útil"),
                arrayOf("pt-rBR", 2, 3, "Faltam 2 idas e restam 3 dias úteis"),
                arrayOf("pt-rPT", 1, 0, "Falta 1 ida e não restam dias úteis"),
                arrayOf("pt-rPT", 1, 1, "Falta 1 ida e resta 1 dia útil"),
                arrayOf("pt-rPT", 1, 3, "Falta 1 ida e restam 3 dias úteis"),
                arrayOf("pt-rPT", 2, 0, "Faltam 2 idas e não restam dias úteis"),
                arrayOf("pt-rPT", 2, 1, "Faltam 2 idas e resta 1 dia útil"),
                arrayOf("pt-rPT", 2, 3, "Faltam 2 idas e restam 3 dias úteis"),
            )
    }
}

/** The text the one posted notification shows, with the device in [qualifiers]. */
internal fun shownNotificationText(
    qualifiers: String,
    send: suspend (AndroidNotifier) -> Unit,
): String {
    RuntimeEnvironment.setQualifiers(qualifiers)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = context.getSystemService(NotificationManager::class.java)
    shadowOf(manager).setNotificationsEnabled(true)
    runTest { send(AndroidNotifier(context)) }
    return shadowOf(manager)
        .allNotifications
        .single()
        .extras
        .getCharSequence(Notification.EXTRA_TEXT)
        .toString()
}
