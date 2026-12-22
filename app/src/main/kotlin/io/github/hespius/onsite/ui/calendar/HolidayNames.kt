package io.github.hespius.onsite.ui.calendar

import androidx.annotation.StringRes
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.NationalHoliday

/** The display name of a national holiday. The domain only knows the holiday, never its name. */
@StringRes
internal fun NationalHoliday.nameRes(): Int =
    when (this) {
        NationalHoliday.NEW_YEAR -> R.string.holiday_new_year
        NationalHoliday.GOOD_FRIDAY -> R.string.holiday_good_friday
        NationalHoliday.TIRADENTES -> R.string.holiday_tiradentes
        NationalHoliday.LABOUR_DAY -> R.string.holiday_labour_day
        NationalHoliday.INDEPENDENCE_DAY -> R.string.holiday_independence_day
        NationalHoliday.OUR_LADY_APARECIDA -> R.string.holiday_our_lady_aparecida
        NationalHoliday.ALL_SOULS -> R.string.holiday_all_souls
        NationalHoliday.REPUBLIC_DAY -> R.string.holiday_republic_day
        NationalHoliday.BLACK_AWARENESS_DAY -> R.string.holiday_black_awareness_day
        NationalHoliday.CHRISTMAS -> R.string.holiday_christmas
    }
