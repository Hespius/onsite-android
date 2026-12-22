package io.github.hespius.onsite.ui.fake

import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.port.input.ManageHolidays
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import java.time.YearMonth

/**
 * In-memory fake of the holidays input port. Set the holidays of a month with [holidays]; like the
 * real use case it emits an empty list while the setting is off. Writes are recorded in [setEnabledCalls].
 */
class FakeManageHolidays(
    initialEnabled: Boolean = true,
) : ManageHolidays {
    val enabled = MutableStateFlow(initialEnabled)
    val holidays = MutableStateFlow<Map<YearMonth, List<Holiday>>>(emptyMap())
    val setEnabledCalls = mutableListOf<Boolean>()

    override fun enabled(): Flow<Boolean> = enabled

    override fun month(month: YearMonth): Flow<List<Holiday>> =
        combine(enabled, holidays) { on, byMonth -> if (on) byMonth[month].orEmpty() else emptyList() }

    override suspend fun setEnabled(enabled: Boolean) {
        setEnabledCalls += enabled
        this.enabled.value = enabled
    }

    /** Sets the holidays [month] reports while the setting is on. */
    fun setHolidays(
        month: YearMonth,
        list: List<Holiday>,
    ) {
        holidays.value += month to list
    }
}
