package io.github.hespius.onsite.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.port.input.EditDay
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.github.hespius.onsite.domain.port.input.ObserveDays
import io.github.hespius.onsite.ui.formatLong
import io.github.hespius.onsite.ui.formatMedium
import io.github.hespius.onsite.ui.fromPickerMillis
import io.github.hespius.onsite.ui.theme.MarkColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import javax.inject.Inject

data class CalendarState(
    val month: YearMonth = YearMonth.now(),
    val marks: Map<LocalDate, DayMark> = emptyMap(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel
    @Inject
    constructor(
        private val observeDays: ObserveDays,
        private val editDay: EditDay,
    ) : ViewModel() {
        private val month = MutableStateFlow(YearMonth.now())

        val state: StateFlow<CalendarState> =
            month
                .flatMapLatest { ym -> observeDays.month(ym).map { records -> CalendarState(ym, records.associate { it.date to it.mark }) } }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarState())

        fun showMonth(offset: Long) {
            month.value = month.value.plusMonths(offset)
        }

        fun mark(
            date: LocalDate,
            choice: Choice,
        ) = viewModelScope.launch { editDay.mark(date, choice) }

        fun markVacation(
            from: LocalDate,
            to: LocalDate,
        ) = viewModelScope.launch { editDay.markRange(from, to, Choice.VACATION) }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(viewModel: CalendarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    var pickingVacation by remember { mutableStateOf(false) }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.showMonth(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.calendar_previous))
            }
            Text(state.month.formatLong(), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { viewModel.showMonth(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.calendar_next))
            }
        }
        MonthGrid(state, onDayClick = { selected = it })
        Text(
            stringResource(R.string.calendar_month_count, state.marks.values.count { it.isAttended }),
            Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        Legend()
        Spacer(Modifier.size(16.dp))
        FilledTonalButton(onClick = { pickingVacation = true }) { Text(stringResource(R.string.calendar_mark_vacation)) }
    }

    selected?.let { date ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            DaySheet(date, state.marks[date]) { choice ->
                viewModel.mark(date, choice)
                selected = null
            }
        }
    }
    if (pickingVacation) VacationRangeDialog(onDismiss = { pickingVacation = false }, onConfirm = viewModel::markVacation)
}

@Composable
private fun MonthGrid(
    state: CalendarState,
    onDayClick: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val leadingBlanks = state.month.atDay(1).dayOfWeek.value - 1 // weeks start on Monday
    val cells = List(leadingBlanks) { null } + (1..state.month.lengthOfMonth()).map { state.month.atDay(it) }
    val today = LocalDate.now()

    Row(Modifier.fillMaxWidth()) {
        DayOfWeek.entries.forEach {
            Text(
                it.getDisplayName(TextStyle.NARROW, locale),
                Modifier.weight(1f),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    cells.chunked(DayOfWeek.entries.size).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            week.forEach { date ->
                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                    if (date != null) DayCell(date, state.marks[date], date == today, onDayClick)
                }
            }
            repeat(DayOfWeek.entries.size - week.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private data class MarkStyle(
    val fill: Color,
    val content: Color,
)

@Composable
private fun DayMark?.style(): MarkStyle {
    val scheme = MaterialTheme.colorScheme
    return when (this) {
        DayMark.ATTENDED_AUTOMATIC -> MarkStyle(scheme.primary, scheme.onPrimary)
        DayMark.ATTENDED_MANUAL -> MarkStyle(scheme.tertiary, scheme.onTertiary)
        DayMark.VACATION -> MarkStyle(MarkColors.vacation, Color.Black)
        DayMark.ABSENCE -> MarkStyle(scheme.surfaceVariant, scheme.onSurfaceVariant)
        DayMark.NOT_ATTENDED_MANUAL, null -> MarkStyle(Color.Transparent, scheme.onSurface)
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    mark: DayMark?,
    isToday: Boolean,
    onClick: (LocalDate) -> Unit,
) {
    val style = mark.style()
    var modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(style.fill, CircleShape)
    if (isToday) modifier = modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
    Box(modifier.clickable { onClick(date) }, contentAlignment = Alignment.Center) {
        Text(date.dayOfMonth.toString(), color = style.content, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun Legend() {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            DayMark.ATTENDED_AUTOMATIC to R.string.calendar_legend_auto,
            DayMark.ATTENDED_MANUAL to R.string.calendar_legend_manual,
            DayMark.VACATION to R.string.calendar_legend_vacation,
            DayMark.ABSENCE to R.string.calendar_legend_absence,
        ).forEach { (mark, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(mark.style().fill, CircleShape))
                Text(stringResource(label), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DaySheet(
    date: LocalDate,
    mark: DayMark?,
    onChoice: (Choice) -> Unit,
) {
    val status =
        when (mark) {
            DayMark.ATTENDED_AUTOMATIC -> R.string.day_status_auto
            DayMark.ATTENDED_MANUAL -> R.string.day_status_manual
            DayMark.NOT_ATTENDED_MANUAL -> R.string.day_status_removed
            DayMark.VACATION -> R.string.day_status_vacation
            DayMark.ABSENCE -> R.string.day_status_absence
            null -> R.string.day_status_none
        }
    val isFuture = date.isAfter(LocalDate.now())
    Column(Modifier.padding(bottom = 24.dp)) {
        ListItem(
            headlineContent = { Text(date.formatMedium(), style = MaterialTheme.typography.titleLarge) },
            supportingContent = { Text(stringResource(status)) },
        )
        if (!isFuture) SheetOption(R.string.day_attended) { onChoice(Choice.ATTENDED) }
        SheetOption(R.string.day_not_attended) { onChoice(Choice.NOT_ATTENDED) }
        SheetOption(R.string.day_vacation) { onChoice(Choice.VACATION) }
        SheetOption(R.string.day_absence) { onChoice(Choice.ABSENCE) }
        if (mark != null) SheetOption(R.string.day_clear) { onChoice(Choice.CLEAR) }
    }
}

@Composable
private fun SheetOption(
    label: Int,
    onClick: () -> Unit,
) {
    ListItem(headlineContent = { Text(stringResource(label)) }, modifier = Modifier.clickable(onClick = onClick))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VacationRangeDialog(
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val start = state.selectedStartDateMillis!!.fromPickerMillis()
                    val end = state.selectedEndDateMillis?.fromPickerMillis() ?: start
                    onConfirm(start, end)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DateRangePicker(
            state = state,
            title = { Text(stringResource(R.string.vacation_range_title), Modifier.padding(start = 24.dp, top = 16.dp)) },
            modifier = Modifier.weight(1f),
        )
    }
}
