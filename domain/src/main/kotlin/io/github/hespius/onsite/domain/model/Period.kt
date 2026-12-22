package io.github.hespius.onsite.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** How often a goal resets. */
enum class Cadence { MONTHLY, WEEKLY }

/** A span of days a goal is measured over: a calendar month or a Monday-to-Sunday week. */
sealed interface Period {
    val start: LocalDate
    val end: LocalDate

    fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    fun days(): List<LocalDate> = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()

    /** Monday to Friday. Holidays and absences are left out only of the remaining workdays (see ADR 0004). */
    fun workdays(): List<LocalDate> = days().filter(LocalDate::isWorkday)

    /** The period of the same kind right before this one. */
    fun previous(): Period

    data class Month(
        val yearMonth: YearMonth,
    ) : Period {
        override val start: LocalDate get() = yearMonth.atDay(1)
        override val end: LocalDate get() = yearMonth.atEndOfMonth()

        override fun previous() = Month(yearMonth.minusMonths(1))
    }

    data class Week(
        val monday: LocalDate,
    ) : Period {
        init {
            require(monday.dayOfWeek == DayOfWeek.MONDAY) { "A week starts on Monday, got $monday" }
        }

        override val start: LocalDate get() = monday
        override val end: LocalDate get() = monday.plusDays(6)

        override fun previous() = Week(monday.minusWeeks(1))
    }

    companion object {
        fun of(
            cadence: Cadence,
            date: LocalDate,
        ): Period =
            when (cadence) {
                Cadence.MONTHLY -> Month(YearMonth.from(date))
                Cadence.WEEKLY -> Week(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
            }
    }
}

val LocalDate.isWorkday: Boolean
    get() = dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY
