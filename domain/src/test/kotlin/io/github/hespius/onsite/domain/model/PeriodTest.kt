package io.github.hespius.onsite.domain.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class PeriodTest {
    @Test
    fun `a month runs from its first to its last day`() {
        val period = Period.of(Cadence.MONTHLY, LocalDate.of(2026, 2, 14))

        period shouldBe Period.Month(YearMonth.of(2026, 2))
        period.start shouldBe LocalDate.of(2026, 2, 1)
        period.end shouldBe LocalDate.of(2026, 2, 28)
    }

    @Test
    fun `a week runs from Monday to Sunday, even across a month boundary`() {
        // 2026-12-31 is a Thursday
        val period = Period.of(Cadence.WEEKLY, LocalDate.of(2026, 12, 31))

        period.start shouldBe LocalDate.of(2026, 12, 28)
        period.end shouldBe LocalDate.of(2027, 1, 3)
    }

    @Test
    fun `a Sunday belongs to the week that started on the previous Monday`() {
        val period = Period.of(Cadence.WEEKLY, LocalDate.of(2026, 12, 20))

        period.start shouldBe LocalDate.of(2026, 12, 14)
    }

    @Test
    fun `workdays are Monday to Friday and holidays are not special`() {
        // December 2026: 23 weekdays, Christmas (Friday 25) included on purpose.
        Period.Month(YearMonth.of(2026, 12)).workdays().size shouldBe 23
    }

    @Test
    fun `contains is inclusive on both ends`() {
        val period = Period.Month(YearMonth.of(2026, 3))

        period.contains(LocalDate.of(2026, 3, 1)) shouldBe true
        period.contains(LocalDate.of(2026, 3, 31)) shouldBe true
        period.contains(LocalDate.of(2026, 4, 1)) shouldBe false
    }
}
