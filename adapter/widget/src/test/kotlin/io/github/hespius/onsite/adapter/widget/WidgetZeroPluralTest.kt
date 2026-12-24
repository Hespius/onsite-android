package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Cadence
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

private const val PT_BR = "pt-rBR"
private const val PT_PT = "pt-rPT"

/**
 * The widget with zero visits, or a target lowered to 0 by vacation, reads in the plural in both Portugueses: on screen
 * (month total, the caption under the count without a goal) and in the sentence for screen readers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PT_BR)
class WidgetZeroPluralTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun texts(
        attended: Int,
        target: Int?,
        cadence: Cadence = Cadence.MONTHLY,
    ) = WidgetTexts(
        context,
        WidgetState(
            periodStart = LocalDate.of(2026, 12, if (cadence == Cadence.WEEKLY) 14 else 1),
            cadence = cadence,
            attended = attended,
            target = target,
            attendedThisMonth = attended,
        ),
    )

    private fun checkNoGoalAndNoVisit() {
        val texts = texts(attended = 0, target = null)

        assertEquals("idas neste mês", texts.visitsThisMonth)
        assertEquals("0 idas no mês", texts.monthTotal)
        assertEquals("0 idas neste mês. Definir meta", texts.description)
    }

    private fun checkTargetOfZero() {
        assertEquals("0 de 0 idas em dezembro, meta batida", texts(attended = 0, target = 0).description)
        assertEquals("0 de 0 idas esta semana, meta batida", texts(attended = 0, target = 0, cadence = Cadence.WEEKLY).description)
    }

    @Test
    fun zeroVisitsWithoutAGoalReadInThePlural() = checkNoGoalAndNoVisit()

    @Test
    @Config(qualifiers = PT_PT)
    fun zeroVisitsWithoutAGoalReadInThePluralInPortugal() = checkNoGoalAndNoVisit()

    @Test
    fun aTargetOfZeroReadsZeroIdas() = checkTargetOfZero()

    @Test
    @Config(qualifiers = PT_PT)
    fun aTargetOfZeroReadsZeroIdasInPortugal() = checkTargetOfZero()

    @Test
    fun oneVisitAndATargetOfOneStaySingular() {
        val noGoal = texts(attended = 1, target = null)

        assertEquals("ida neste mês", noGoal.visitsThisMonth)
        assertEquals("1 ida no mês", noGoal.monthTotal)
        assertEquals("1 ida neste mês. Definir meta", noGoal.description)
        assertEquals("0 de 1 ida em dezembro, falta 1", texts(attended = 0, target = 1).description)
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun zeroVisitsStayPluralInEnglish() {
        val texts = texts(attended = 0, target = null)

        assertEquals("visits this month", texts.visitsThisMonth)
    }
}
