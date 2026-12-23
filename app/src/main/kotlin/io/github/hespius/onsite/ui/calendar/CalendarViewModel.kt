package io.github.hespius.onsite.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.ProFeature
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.input.EditDay
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.github.hespius.onsite.domain.port.input.ManageHolidays
import io.github.hespius.onsite.domain.port.input.ObserveDays
import io.github.hespius.onsite.domain.port.input.ObservePlan
import io.github.hespius.onsite.domain.port.input.ObserveProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** Days per kind of mark in the shown month. Manual removals ("not attended") are not counted. */
data class MarkCounts(
    val detected: Int = 0,
    val manual: Int = 0,
    val dayOff: Int = 0,
    val vacation: Int = 0,
)

/** The day sheet: what is recorded for [date] and which edits it offers. */
data class DaySheetState(
    val date: LocalDate,
    val mark: DayMark?,
    /** False for days after today: a visit cannot be recorded in the future. */
    val canMarkVisit: Boolean,
    /** True when the day has a manual mark; a detected visit has nothing to clear. */
    val canClear: Boolean,
    /** The national holiday that falls on [date], if any. It never changes which edits are offered. */
    val holiday: NationalHoliday? = null,
)

/** Whether the monthly report is part of the plan. [Unknown] until the plan is read, and when it cannot be read. */
enum class ReportEntry { Unknown, Included, Locked }

data class CalendarUiState(
    val month: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
    val marks: Map<LocalDate, DayMark> = emptyMap(),
    /** Attended days (detected + manual) of the shown month. */
    val visits: Int = 0,
    /** Target of the current monthly rule; null without a goal or when the shown month is not the current one. */
    val target: Int? = null,
    val counts: MarkCounts = MarkCounts(),
    /** National holidays of the shown month. Never part of [marks] or [counts]. */
    val holidays: Map<LocalDate, NationalHoliday> = emptyMap(),
    val sheet: DaySheetState? = null,
    val vacationDialogOpen: Boolean = false,
    val report: ReportEntry = ReportEntry.Unknown,
) {
    /** Locked always leads to the Pro screen; Included opens the report, never of a month after today's. */
    val canOpenReport: Boolean
        get() =
            when (report) {
                ReportEntry.Locked -> true
                ReportEntry.Included -> !month.isAfter(YearMonth.from(today))
                ReportEntry.Unknown -> false
            }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel
    @Inject
    constructor(
        private val observeDays: ObserveDays,
        observeProgress: ObserveProgress,
        private val editDay: EditDay,
        private val manageHolidays: ManageHolidays,
        private val clock: Clock,
        observePlan: ObservePlan,
    ) : ViewModel() {
        private val month = MutableStateFlow(YearMonth.now(clock))
        private val selected = MutableStateFlow<LocalDate?>(null)
        private val vacationDialogOpen = MutableStateFlow(false)

        private val shownDays =
            month.flatMapLatest { ym -> observeDays.month(ym).map { records -> ym to records.associate { it.date to it.mark } } }

        // Days must show before the first snapshot arrives, so the progress flow starts with null.
        private val progress = observeProgress.current().map<ProgressSnapshot, ProgressSnapshot?> { it }.onStart { emit(null) }

        // Holidays must never hold the days back, so the flow starts empty.
        private val shownHolidays =
            month.flatMapLatest { ym ->
                manageHolidays.month(ym).map { list -> ym to list.associate { it.date to it.name } }.onStart { emit(ym to emptyMap()) }
            }

        // The plan must never hold the days back or break them: the entry is unknown until the plan is read, and when it fails.
        private val reportEntry =
            observePlan
                .current()
                .map { if (it.includes(ProFeature.MONTHLY_REPORT)) ReportEntry.Included else ReportEntry.Locked }
                .catch { emit(ReportEntry.Unknown) }
                // Starts from the last shown value, so a restarted flow does not blink to Unknown before the plan arrives.
                .onStart { emit(state.value.report) }

        private val shownHolidaysAndReport = combine(shownHolidays, reportEntry) { holidays, report -> holidays to report }

        val state: StateFlow<CalendarUiState> =
            combine(shownDays, progress, selected, vacationDialogOpen, shownHolidaysAndReport) {
                (ym, marks),
                snapshot,
                date,
                dialogOpen,
                (monthHolidays, report),
                ->
                val (holidaysMonth, shownMonthHolidays) = monthHolidays
                val today = LocalDate.now(clock)
                val counts = marks.values.toCounts()
                // Both flows follow the month but switch at different moments: never show another month's holidays.
                val holidays = if (holidaysMonth == ym) shownMonthHolidays else emptyMap()
                CalendarUiState(
                    month = ym,
                    today = today,
                    marks = marks,
                    visits = counts.detected + counts.manual,
                    target = monthlyTarget(snapshot, ym),
                    counts = counts,
                    holidays = holidays,
                    sheet = date?.let { DaySheetState(it, marks[it], !it.isAfter(today), marks[it]?.isManual == true, holidays[it]) },
                    vacationDialogOpen = dialogOpen,
                    report = report,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CalendarUiState(month = month.value, today = LocalDate.now(clock)))

        fun previousMonth() = showMonth(-1)

        fun nextMonth() = showMonth(1)

        fun selectDay(date: LocalDate) {
            selected.value = date
        }

        fun dismissSheet() {
            selected.value = null
        }

        fun choose(choice: Choice) {
            val date = selected.value ?: return
            selected.value = null
            viewModelScope.launch { editDay.mark(date, choice) }
        }

        fun openVacationDialog() {
            vacationDialogOpen.value = true
        }

        fun dismissVacationDialog() {
            vacationDialogOpen.value = false
        }

        fun markVacation(
            from: LocalDate,
            to: LocalDate,
        ) {
            viewModelScope.launch {
                editDay.markRange(from, to, Choice.VACATION)
                vacationDialogOpen.value = false
            }
        }

        private fun showMonth(offset: Long) {
            selected.value = null
            month.value = month.value.plusMonths(offset)
        }

        private fun monthlyTarget(
            snapshot: ProgressSnapshot?,
            shown: YearMonth,
        ): Int? {
            val current = snapshot?.current ?: return null
            return if ((current.period as? Period.Month)?.yearMonth == shown) current.target else null
        }

        private fun Collection<DayMark>.toCounts() =
            MarkCounts(
                detected = count { it == DayMark.ATTENDED_AUTOMATIC },
                manual = count { it == DayMark.ATTENDED_MANUAL },
                dayOff = count { it == DayMark.ABSENCE },
                vacation = count { it == DayMark.VACATION },
            )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
