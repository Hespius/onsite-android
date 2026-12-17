package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.core.content.edit
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import java.time.LocalDate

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
            )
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
        }

    fun load(): WidgetState? {
        val start = prefs.getString(KEY_START, null) ?: return null
        return WidgetState(
            periodStart = LocalDate.parse(start),
            cadence = Cadence.valueOf(prefs.getString(KEY_CADENCE, Cadence.MONTHLY.name)!!),
            attended = prefs.getInt(KEY_ATTENDED, 0),
            target = prefs.getInt(KEY_TARGET, NO_TARGET).takeIf { it != NO_TARGET },
            attendedThisMonth = prefs.getInt(KEY_MONTH, 0),
        )
    }

    private companion object {
        const val KEY_START = "period_start"
        const val KEY_CADENCE = "cadence"
        const val KEY_ATTENDED = "attended"
        const val KEY_TARGET = "target"
        const val KEY_MONTH = "attended_this_month"
        const val NO_TARGET = -1
    }
}
