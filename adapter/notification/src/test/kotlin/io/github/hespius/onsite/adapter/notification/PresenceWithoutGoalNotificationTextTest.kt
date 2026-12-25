package io.github.hespius.onsite.adapter.notification

import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * The "visit registered" notification of a person without a goal counts the visits of the current month. The count is 0 when
 * the visit registered is the one of the last day of the previous month, closed after midnight.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class PresenceWithoutGoalNotificationTextTest(
    private val qualifiers: String,
    private val visits: Int,
    private val expected: String,
) {
    @Test
    fun theTextAgreesWithTheVisitsOfTheMonth() {
        val today = LocalDate.of(2026, 12, 16)
        val snapshot =
            ProgressSnapshot(
                today = today,
                current = PeriodProgress(Period.Month(YearMonth.of(2026, 12)), visits, null, null, 0),
                attendedThisMonth = visits,
            )

        shownNotificationText(qualifiers) { it.presenceRegistered(today, snapshot) } shouldBe expected
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}, {1} visits")
        fun cases(): List<Array<Any>> =
            listOf(
                arrayOf("en-rUS", 0, "0 visits this month"),
                arrayOf("en-rUS", 1, "1 visit this month"),
                arrayOf("en-rUS", 3, "3 visits this month"),
                arrayOf("pt-rBR", 0, "0 idas neste mês"),
                arrayOf("pt-rBR", 1, "1 ida neste mês"),
                arrayOf("pt-rBR", 3, "3 idas neste mês"),
                arrayOf("pt-rPT", 0, "0 idas neste mês"),
                arrayOf("pt-rPT", 1, "1 ida neste mês"),
                arrayOf("pt-rPT", 3, "3 idas neste mês"),
            )
    }
}
