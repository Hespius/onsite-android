package io.github.hespius.onsite.domain.model

import java.time.LocalDate

/** The national holidays of the Brazilian calendar. Display names belong to the UI layer. */
enum class NationalHoliday {
    NEW_YEAR,
    GOOD_FRIDAY,
    TIRADENTES,
    LABOUR_DAY,
    INDEPENDENCE_DAY,
    OUR_LADY_APARECIDA,
    ALL_SOULS,
    REPUBLIC_DAY,
    BLACK_AWARENESS_DAY,
    CHRISTMAS,
}

/** A national holiday on a given [date]. */
data class Holiday(
    val date: LocalDate,
    val name: NationalHoliday,
)
