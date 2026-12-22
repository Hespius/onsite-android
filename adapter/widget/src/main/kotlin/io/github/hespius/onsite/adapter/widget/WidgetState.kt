package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.MonthDay
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.model.ThemeMode
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate
import java.time.YearMonth

/**
 * What the widget renders: a flat copy of the latest [ProgressSnapshot].
 *
 * Kept in SharedPreferences so a widget added later, or redrawn by the launcher, can render
 * without waking up the rest of the app.
 */
data class WidgetState(
    val periodStart: LocalDate,
    val cadence: Cadence,
    val attended: Int,
    val target: Int?,
    val attendedThisMonth: Int,
    val lastVisit: LocalDate? = null,
    val remainingWorkdays: Int = 0,
    val lastWeek: List<DayVisit> = emptyList(),
    val previousPeriods: List<WidgetPeriodResult> = emptyList(),
    val canDetect: Boolean = true,
    val appearance: Appearance = Appearance.DEFAULT,
    val today: LocalDate? = null,
    val month: List<MonthDay> = emptyList(),
) {
    val isGoalMet: Boolean get() = target != null && attended >= target
    val remaining: Int? get() = target?.let { (it - attended).coerceAtLeast(0) }
    val fraction: Float get() = target?.takeIf { it > 0 }?.let { (attended.toFloat() / it).coerceAtMost(1f) } ?: 0f

    companion object {
        fun from(snapshot: ProgressSnapshot) =
            WidgetState(
                periodStart = snapshot.current.period.start,
                cadence = snapshot.current.cadence,
                attended = snapshot.current.attendedDays,
                target = snapshot.current.target,
                attendedThisMonth = snapshot.attendedThisMonth,
                lastVisit = snapshot.lastVisit,
                remainingWorkdays = snapshot.remainingWorkdays,
                lastWeek = snapshot.lastWeek,
                previousPeriods = snapshot.previousPeriods.map(WidgetPeriodResult::from),
                today = snapshot.today,
                month = snapshot.month,
            )
    }
}

/** Result of a finished period, as the large widget lists it. */
data class WidgetPeriodResult(
    val periodStart: LocalDate,
    val cadence: Cadence,
    val attended: Int,
    val target: Int?,
) {
    val isGoalMet: Boolean get() = target != null && attended >= target

    companion object {
        fun from(progress: PeriodProgress) =
            WidgetPeriodResult(progress.period.start, progress.cadence, progress.attendedDays, progress.target)
    }
}

internal class WidgetStateStore(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences("onsite_widget", Context.MODE_PRIVATE)

    fun save(state: WidgetState) =
        prefs.edit {
            putString(KEY_START, state.periodStart.toString())
            putString(KEY_CADENCE, state.cadence.name)
            putInt(KEY_ATTENDED, state.attended)
            putInt(KEY_TARGET, state.target ?: NO_TARGET)
            putInt(KEY_MONTH, state.attendedThisMonth)
            putString(KEY_LAST_VISIT, state.lastVisit?.toString())
            putInt(KEY_REMAINING_WORKDAYS, state.remainingWorkdays)
            putString(KEY_LAST_WEEK, state.lastWeek.joinToString(ITEM_SEPARATOR) { "${it.date}$FIELD_SEPARATOR${if (it.visited) 1 else 0}" })
            putString(KEY_PREVIOUS, state.previousPeriods.joinToString(ITEM_SEPARATOR, transform = ::encode))
            putString(KEY_TODAY, state.today?.toString())
            putString(KEY_MONTH_DAYS, state.month.joinToString(ITEM_SEPARATOR, transform = ::encodeDay))
        }

    /** Stores whether visits can be detected; the widget turns into a warning when they cannot. */
    fun saveDetection(health: DetectionHealth): Boolean {
        val changed = prefs.getBoolean(KEY_CAN_DETECT, true) != health.canDetect
        prefs.edit { putBoolean(KEY_CAN_DETECT, health.canDetect) }
        return changed
    }

    /** Returns whether the stored appearance changed. */
    fun saveAppearance(appearance: Appearance): Boolean {
        val changed = loadAppearance() != appearance
        prefs.edit {
            putString(KEY_THEME, appearance.themeMode.name)
            when (val source = appearance.colorSource) {
                ColorSource.Wallpaper -> putString(KEY_COLOR_SOURCE, SOURCE_WALLPAPER)
                is ColorSource.Seed -> {
                    putString(KEY_COLOR_SOURCE, SOURCE_SEED)
                    putInt(KEY_SEED, source.argb)
                }
            }
        }
        return changed
    }

    fun loadAppearance(): Appearance {
        val mode = prefs.getString(KEY_THEME, null)?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
        return when {
            mode == null -> Appearance.DEFAULT
            prefs.getString(KEY_COLOR_SOURCE, null) == SOURCE_WALLPAPER -> Appearance(mode, ColorSource.Wallpaper)
            prefs.contains(KEY_SEED) -> Appearance(mode, runCatching { ColorSource.Seed(prefs.getInt(KEY_SEED, 0)) }.getOrDefault(DEFAULT_SOURCE))
            else -> Appearance(mode, DEFAULT_SOURCE)
        }
    }

    fun load(): WidgetState? {
        val start = prefs.getString(KEY_START, null) ?: return null
        return WidgetState(
            periodStart = LocalDate.parse(start),
            cadence = Cadence.valueOf(prefs.getString(KEY_CADENCE, Cadence.MONTHLY.name)!!),
            attended = prefs.getInt(KEY_ATTENDED, 0),
            target = prefs.getInt(KEY_TARGET, NO_TARGET).takeIf { it != NO_TARGET },
            attendedThisMonth = prefs.getInt(KEY_MONTH, 0),
            lastVisit = prefs.getString(KEY_LAST_VISIT, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            remainingWorkdays = prefs.getInt(KEY_REMAINING_WORKDAYS, 0),
            lastWeek = decodeList(prefs.getString(KEY_LAST_WEEK, null)) { DayVisit(LocalDate.parse(it[0]), it[1] == "1") },
            previousPeriods = decodeList(prefs.getString(KEY_PREVIOUS, null), ::decodePeriod),
            canDetect = prefs.getBoolean(KEY_CAN_DETECT, true),
            appearance = loadAppearance(),
            today = prefs.getString(KEY_TODAY, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            month = decodeMonth(prefs.getString(KEY_MONTH_DAYS, null)),
        )
    }

    /**
     * The current state, then every change. A running Glance session keeps its composition alive,
     * so the widget must observe the store instead of reading it once.
     */
    fun changes(): Flow<WidgetState?> =
        callbackFlow {
            trySend(load())
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(load()) }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.conflate().distinctUntilChanged()

    private companion object {
        const val KEY_START = "period_start"
        const val KEY_CADENCE = "cadence"
        const val KEY_ATTENDED = "attended"
        const val KEY_TARGET = "target"
        const val KEY_MONTH = "attended_this_month"
        const val KEY_LAST_VISIT = "last_visit"
        const val KEY_REMAINING_WORKDAYS = "remaining_workdays"
        const val KEY_LAST_WEEK = "last_week"
        const val KEY_PREVIOUS = "previous_periods"
        const val KEY_TODAY = "today"
        const val KEY_MONTH_DAYS = "month"
        const val KEY_CAN_DETECT = "can_detect"
        const val KEY_THEME = "theme_mode"
        const val KEY_COLOR_SOURCE = "color_source"
        const val KEY_SEED = "seed_argb"
        const val SOURCE_WALLPAPER = "WALLPAPER"
        const val SOURCE_SEED = "SEED"
        const val NO_TARGET = -1
        const val DAY_FIELDS = 3
        const val ITEM_SEPARATOR = ";"
        const val FIELD_SEPARATOR = "|"
        val DEFAULT_SOURCE = Appearance.DEFAULT.colorSource

        fun encode(result: WidgetPeriodResult) =
            listOf(result.periodStart, result.cadence.name, result.attended, result.target ?: NO_TARGET).joinToString(FIELD_SEPARATOR)

        fun encodeDay(day: MonthDay) = listOf(day.date, day.mark?.name.orEmpty(), if (day.isHoliday) 1 else 0).joinToString(FIELD_SEPARATOR)

        fun decodeDay(fields: List<String>): MonthDay {
            require(fields.size == DAY_FIELDS)
            val holiday =
                when (fields[2]) {
                    "1" -> true
                    "0" -> false
                    else -> error("bad holiday flag")
                }
            return MonthDay(LocalDate.parse(fields[0]), fields[1].takeIf { it.isNotEmpty() }?.let { DayMark.valueOf(it) }, holiday)
        }

        /** All or nothing: a month with an unreadable item or a gap would draw wrong days, so it becomes empty. */
        fun decodeMonth(raw: String?): List<MonthDay> {
            val items = raw?.takeIf { it.isNotEmpty() }?.split(ITEM_SEPARATOR) ?: return emptyList()
            val days = runCatching { items.map { decodeDay(it.split(FIELD_SEPARATOR)) } }.getOrNull() ?: return emptyList()
            val first = days.first().date
            val whole =
                first.dayOfMonth == 1 &&
                    days.size == YearMonth.from(first).lengthOfMonth() &&
                    days.withIndex().all { (index, day) -> day.date == first.plusDays(index.toLong()) }
            return if (whole) days else emptyList()
        }

        fun decodePeriod(fields: List<String>) =
            WidgetPeriodResult(
                periodStart = LocalDate.parse(fields[0]),
                cadence = Cadence.valueOf(fields[1]),
                attended = fields[2].toInt(),
                target = fields[3].toInt().takeIf { it != NO_TARGET },
            )

        /** Tolerant of anything unreadable: a damaged value shows as empty rather than crashing the widget. */
        fun <T> decodeList(
            raw: String?,
            parse: (List<String>) -> T,
        ): List<T> =
            raw
                ?.takeIf { it.isNotEmpty() }
                ?.split(ITEM_SEPARATOR)
                ?.mapNotNull { item -> runCatching { parse(item.split(FIELD_SEPARATOR)) }.getOrNull() }
                .orEmpty()
    }
}
