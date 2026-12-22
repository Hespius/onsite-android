package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate

class BrazilianHolidaysTest {
    @Test
    fun `2026 has exactly the ten national holidays with their names in date order`() {
        BrazilianHolidays.inYear(2026) shouldBe
            listOf(
                Holiday(LocalDate.of(2026, 1, 1), NationalHoliday.NEW_YEAR),
                Holiday(LocalDate.of(2026, 4, 3), NationalHoliday.GOOD_FRIDAY),
                Holiday(LocalDate.of(2026, 4, 21), NationalHoliday.TIRADENTES),
                Holiday(LocalDate.of(2026, 5, 1), NationalHoliday.LABOUR_DAY),
                Holiday(LocalDate.of(2026, 9, 7), NationalHoliday.INDEPENDENCE_DAY),
                Holiday(LocalDate.of(2026, 10, 12), NationalHoliday.OUR_LADY_APARECIDA),
                Holiday(LocalDate.of(2026, 11, 2), NationalHoliday.ALL_SOULS),
                Holiday(LocalDate.of(2026, 11, 15), NationalHoliday.REPUBLIC_DAY),
                Holiday(LocalDate.of(2026, 11, 20), NationalHoliday.BLACK_AWARENESS_DAY),
                Holiday(LocalDate.of(2026, 12, 25), NationalHoliday.CHRISTMAS),
            )
    }

    @Test
    fun `Good Friday falls on the right date in each known year`() {
        val expected =
            mapOf(
                2024 to LocalDate.of(2024, 3, 29),
                2025 to LocalDate.of(2025, 4, 18),
                2026 to LocalDate.of(2026, 4, 3),
                2027 to LocalDate.of(2027, 3, 26),
                2028 to LocalDate.of(2028, 4, 14),
                2038 to LocalDate.of(2038, 4, 23),
            )
        expected.forEach { (year, date) ->
            BrazilianHolidays.inYear(year).first { it.name == NationalHoliday.GOOD_FRIDAY }.date shouldBe date
        }
    }

    @Test
    fun `Black Awareness Day is a holiday only from 2024`() {
        BrazilianHolidays.on(LocalDate.of(2023, 11, 20)).shouldBeNull()
        BrazilianHolidays.on(LocalDate.of(2024, 11, 20)) shouldBe
            Holiday(LocalDate.of(2024, 11, 20), NationalHoliday.BLACK_AWARENESS_DAY)
    }

    @Test
    fun `Carnival, Corpus Christi and ordinary workdays are not holidays`() {
        BrazilianHolidays.on(LocalDate.of(2026, 2, 17)).shouldBeNull()
        BrazilianHolidays.on(LocalDate.of(2026, 6, 4)).shouldBeNull()
        BrazilianHolidays.on(LocalDate.of(2026, 12, 22)).shouldBeNull()
    }

    @Test
    fun `when Good Friday and Tiradentes coincide there is a single entry named Tiradentes`() {
        val entries = BrazilianHolidays.inYear(2000).filter { it.date == LocalDate.of(2000, 4, 21) }
        entries shouldBe listOf(Holiday(LocalDate.of(2000, 4, 21), NationalHoliday.TIRADENTES))
        BrazilianHolidays.inYear(2000) shouldHaveSize 8
        BrazilianHolidays.on(LocalDate.of(2000, 4, 21))?.name shouldBe NationalHoliday.TIRADENTES
    }

    @Test
    fun `looking up a date agrees with the list of its year`() {
        for (year in listOf(2000, 2024, 2026, 2027)) {
            val holidays = BrazilianHolidays.inYear(year)
            holidays.forEach { BrazilianHolidays.on(it.date) shouldBe it }
            var day = LocalDate.of(year, 1, 1)
            while (day.year == year) {
                BrazilianHolidays.on(day) shouldBe holidays.firstOrNull { it.date == day }
                day = day.plusDays(1)
            }
        }
    }
}
