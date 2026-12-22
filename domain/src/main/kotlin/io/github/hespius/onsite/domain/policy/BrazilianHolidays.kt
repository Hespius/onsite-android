package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NationalHoliday
import java.time.LocalDate

/**
 * The Brazilian national holiday calendar: the fixed-date holidays, Good Friday (computed from
 * Easter) and Black Awareness Day (20 November, national from 2024).
 *
 * Carnival, Corpus Christi and local (state or city) holidays are not listed: the user marks
 * them by hand. Holidays never lower a target (see the vacation adjustment rules).
 */
object BrazilianHolidays {
    private const val BLACK_AWARENESS_FIRST_YEAR = 2024
    private const val GOOD_FRIDAY_BEFORE_EASTER_DAYS = 2L

    /** The holidays of [year], sorted by date. A fixed date wins over Good Friday on the same day. */
    fun inYear(year: Int): List<Holiday> {
        val fixed =
            buildList {
                add(Holiday(LocalDate.of(year, 1, 1), NationalHoliday.NEW_YEAR))
                add(Holiday(LocalDate.of(year, 4, 21), NationalHoliday.TIRADENTES))
                add(Holiday(LocalDate.of(year, 5, 1), NationalHoliday.LABOUR_DAY))
                add(Holiday(LocalDate.of(year, 9, 7), NationalHoliday.INDEPENDENCE_DAY))
                add(Holiday(LocalDate.of(year, 10, 12), NationalHoliday.OUR_LADY_APARECIDA))
                add(Holiday(LocalDate.of(year, 11, 2), NationalHoliday.ALL_SOULS))
                add(Holiday(LocalDate.of(year, 11, 15), NationalHoliday.REPUBLIC_DAY))
                if (year >= BLACK_AWARENESS_FIRST_YEAR) {
                    add(Holiday(LocalDate.of(year, 11, 20), NationalHoliday.BLACK_AWARENESS_DAY))
                }
                add(Holiday(LocalDate.of(year, 12, 25), NationalHoliday.CHRISTMAS))
            }
        val goodFriday = easterSunday(year).minusDays(GOOD_FRIDAY_BEFORE_EASTER_DAYS)
        val all =
            if (fixed.any { it.date == goodFriday }) {
                fixed
            } else {
                fixed + Holiday(goodFriday, NationalHoliday.GOOD_FRIDAY)
            }
        return all.sortedBy { it.date }
    }

    /** The holiday on [date], or null when it is not a national holiday. */
    fun on(date: LocalDate): Holiday? = inYear(date.year).firstOrNull { it.date == date }

    /** Easter Sunday in the Gregorian calendar (Meeus/Jones/Butcher computus). */
    @Suppress("MagicNumber") // The computus is defined by these constants.
    private fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }
}
