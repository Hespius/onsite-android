package io.github.hespius.onsite.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Period
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private val mediumDate: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

fun LocalDate.formatMedium(): String = format(mediumDate)

fun java.time.YearMonth.formatLong(): String {
    val locale = Locale.getDefault()
    val name = month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
    return "$name $year"
}

@Composable
fun Period.label(): String =
    when (this) {
        is Period.Month -> yearMonth.formatLong()
        is Period.Week -> stringResource(R.string.home_week_of, monday.formatMedium())
    }

/** Material date pickers speak UTC midnight milliseconds. */
fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun Long.fromPickerMillis(): LocalDate = java.time.Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
