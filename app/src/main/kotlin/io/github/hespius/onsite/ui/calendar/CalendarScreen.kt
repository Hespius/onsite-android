package io.github.hespius.onsite.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.github.hespius.onsite.ui.component.MonthRow
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.formatLong
import io.github.hespius.onsite.ui.formatMedium
import io.github.hespius.onsite.ui.pluralQuantity
import io.github.hespius.onsite.ui.theme.MarkColors
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

private val DayCellSize = 46.dp
private val DaysInWeek = DayOfWeek.entries.size
private val DayTouchHeight = 54.dp
private val TodayRing = 2.dp
private val TodayInset = 4.dp
private val HolidayDot = 6.dp
private val HolidayDotGap = 2.dp
private val DAY_MIN_SIZE = 8.sp

/** Half the height of a digit, in em: lining digits are about 0.72em tall. */
private const val DIGIT_HALF_HEIGHT = 0.37f

/** Everything the calendar can ask its host to do. Every member defaults to a no-op. */
data class CalendarCallbacks(
    val onPreviousMonth: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
    val onDayClick: (LocalDate) -> Unit = {},
    val onDismissSheet: () -> Unit = {},
    val onChoice: (Choice) -> Unit = {},
    val onMarkVacationClick: () -> Unit = {},
    val onVacationDismiss: () -> Unit = {},
    val onVacationConfirm: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val onOpenReport: (YearMonth) -> Unit = {},
    val onOpenPro: () -> Unit = {},
)

/** The calendar tab, wired to its [CalendarViewModel]. */
@Composable
fun CalendarRoute(
    onOpenReport: (YearMonth) -> Unit,
    onOpenPro: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val callbacks =
        CalendarCallbacks(
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onDayClick = viewModel::selectDay,
            onDismissSheet = viewModel::dismissSheet,
            onChoice = viewModel::choose,
            onMarkVacationClick = viewModel::openVacationDialog,
            onVacationDismiss = viewModel::dismissVacationDialog,
            onVacationConfirm = viewModel::markVacation,
            onOpenReport = onOpenReport,
            onOpenPro = onOpenPro,
        )
    CalendarScreen(state, callbacks, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    state: CalendarUiState,
    callbacks: CalendarCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = OnsiteSpacing.screen, vertical = OnsiteSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        MonthHeader(state, callbacks)
        MonthGrid(state, callbacks.onDayClick)
        MarksCard(state.counts, state.holidays.size)
        ReportButton(state, callbacks.onOpenReport, callbacks.onOpenPro)
        HolidaysCard(state.holidays)
        OutlinedButton(
            onClick = callbacks.onMarkVacationClick,
            modifier = Modifier.testTag("mark_vacation_button").fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget),
            shape = RoundedCornerShape(OnsiteRadius.chip),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Text(stringResource(R.string.calendar_mark_vacation), fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.size(OnsiteSpacing.xl))
    }

    state.sheet?.let { sheet ->
        ModalBottomSheet(onDismissRequest = callbacks.onDismissSheet, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            DaySheet(sheet, callbacks.onChoice)
        }
    }
    if (state.vacationDialogOpen) {
        VacationRangeDialog(onDismiss = callbacks.onVacationDismiss, onConfirm = callbacks.onVacationConfirm)
    }
}

@Composable
private fun MonthHeader(
    state: CalendarUiState,
    callbacks: CalendarCallbacks,
) {
    // At a large font the arrows move under the title (see MonthRow), so a month name is never split over two lines.
    MonthRow(
        previous = { MonthButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, R.string.calendar_previous, "calendar_previous", callbacks.onPreviousMonth) },
        next = { MonthButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, R.string.calendar_next, "calendar_next", callbacks.onNextMonth) },
    ) { labelModifier ->
        Column(labelModifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                state.month.formatLong(),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                headerCount(state.visits, state.target),
                modifier = Modifier.testTag("calendar_header_count"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun headerCount(
    visits: Int,
    target: Int?,
): String =
    if (target == null) {
        pluralStringResource(R.plurals.calendar_header_visits, pluralQuantity(visits), visits)
    } else {
        pluralStringResource(R.plurals.calendar_header_goal, pluralQuantity(target), visits, target)
    }

@Composable
private fun MonthButton(
    icon: ImageVector,
    label: Int,
    tag: String,
    onClick: () -> Unit,
) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.testTag(tag).size(OnsiteSizes.touchTarget)) {
        Icon(icon, stringResource(label))
    }
}

@Composable
private fun MonthGrid(
    state: CalendarUiState,
    onDayClick: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val leadingBlanks = state.month.atDay(1).dayOfWeek.value - 1 // weeks start on Monday
    val cells = List(leadingBlanks) { null } + (1..state.month.lengthOfMonth()).map { state.month.atDay(it) }

    Row(Modifier.fillMaxWidth()) {
        DayOfWeek.entries.forEach {
            Text(
                it.getDisplayName(TextStyle.NARROW, locale),
                Modifier.weight(1f).clearAndSetSemantics {},
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Column(Modifier.fillMaxWidth()) {
        cells.chunked(DaysInWeek).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    if (date == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayCell(date, state.marks[date], state.holidays[date], date == state.today, onDayClick, Modifier.weight(1f))
                    }
                }
                repeat(DaysInWeek - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private data class DayLook(
    val fill: Color,
    val content: Color,
    val outline: Color? = null,
    val struck: Boolean = false,
    val bold: Boolean = false,
)

/** The look of the mark itself. "Today" is never part of it, so a marked day keeps its mark. */
@Composable
private fun dayLook(
    mark: DayMark?,
    isWeekend: Boolean,
): DayLook {
    val scheme = MaterialTheme.colorScheme
    return when {
        mark == DayMark.ATTENDED_AUTOMATIC -> DayLook(scheme.primary, scheme.onPrimary, bold = true)
        mark == DayMark.ATTENDED_MANUAL -> DayLook(Color.Transparent, scheme.onSurface, outline = scheme.primary, bold = true)
        mark == DayMark.VACATION -> DayLook(MarkColors.vacation(scheme), MarkColors.onVacation(scheme), bold = true)
        mark == DayMark.ABSENCE -> DayLook(scheme.surfaceVariant, scheme.onSurfaceVariant, struck = true)
        isWeekend -> DayLook(Color.Transparent, scheme.onSurfaceVariant)
        else -> DayLook(scheme.surfaceContainerLow, scheme.onSurface)
    }
}

/**
 * One day. The touch area is the whole grid slot (at least 48dp tall and wide); the visible, tagged cell is 46dp.
 * Today is an onSurface ring around the mark's own look, so the mark stays readable.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DayCell(
    date: LocalDate,
    mark: DayMark?,
    holiday: NationalHoliday?,
    isToday: Boolean,
    onClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val look = dayLook(mark, isWeekend)
    val shape = RoundedCornerShape(OnsiteRadius.chip)
    val innerShape = if (isToday) RoundedCornerShape(OnsiteRadius.chip - TodayInset) else shape
    val description =
        listOfNotNull(
            if (isToday) stringResource(R.string.calendar_today) else null,
            if (isWeekend) stringResource(R.string.calendar_weekend) else null,
            holiday?.let { stringResource(it.nameRes()) },
            // A holiday without a mark is announced by its name alone, not as "nothing recorded".
            if (mark != null || holiday == null) stringResource(mark.statusRes()) else null,
        ).joinToString(", ")
    val label = stringResource(R.string.day_edit_action, date.formatMedium())
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val cellPressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    var slotPressed by remember { mutableStateOf(false) }
    val ringColor = if (focused) scheme.primary else scheme.onSurface
    Box(
        modifier
            .heightIn(min = DayTouchHeight)
            // Taps in the slot margin around the 46dp cell; taps on the cell itself are consumed by its own clickable.
            .pointerInput(date) {
                detectTapGestures(
                    onPress = {
                        slotPressed = true
                        tryAwaitRelease()
                        slotPressed = false
                    },
                    onTap = { onClick(date) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .testTag("day_$date")
                .size(DayCellSize)
                .semantics { stateDescription = description }
                .clickable(interactionSource = source, indication = null, onClickLabel = label, role = Role.Button) { onClick(date) }
                .then(if (isToday || focused) Modifier.border(TodayRing, ringColor, shape) else Modifier)
                .padding(if (isToday || focused) TodayInset else 0.dp)
                .clip(innerShape)
                .background(look.fill)
                .then(if (look.outline != null) Modifier.border(2.dp, look.outline, innerShape) else Modifier)
                .background(if (cellPressed || slotPressed) scheme.onSurface.copy(alpha = PRESSED_ALPHA) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            // The number stays whole on one line, also with a very large font: the size gives way only as far as it must.
            Text(
                date.dayOfMonth.toString(),
                color = look.content,
                // No fixed line height: it would stay as high as the full-size number when autoSize shrinks the font.
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = TextUnit.Unspecified),
                fontWeight = if (look.bold || isToday) FontWeight.Bold else FontWeight.Normal,
                textDecoration = if (look.struck) TextDecoration.LineThrough else null,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = DAY_MIN_SIZE, maxFontSize = MaterialTheme.typography.bodyMedium.fontSize),
            )
            // The holiday mark is a dot under the number: a shape, in the cell's own content colour so it keeps contrast on every fill.
            // The dot hangs below the digits' real height, so it keeps clear of the number at any font scale.
            if (holiday != null) {
                val digitsHalf = with(LocalDensity.current) { MaterialTheme.typography.bodyMedium.fontSize.toDp() } * DIGIT_HALF_HEIGHT
                Box(
                    Modifier
                        .testTag("holiday_dot_$date")
                        .offset(y = digitsHalf + HolidayDotGap + HolidayDot / 2)
                        .size(HolidayDot)
                        .background(look.content, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun MarksCard(
    counts: MarkCounts,
    holidays: Int,
) {
    OnsiteCard(Modifier.fillMaxWidth().testTag("marks_card"), padding = OnsiteSpacing.md) {
        MarkRow(MarkSwatch.Detected, R.string.calendar_legend_auto, counts.detected, "mark_count_detected")
        MarkRow(MarkSwatch.Manual, R.string.calendar_legend_manual, counts.manual, "mark_count_manual")
        MarkRow(MarkSwatch.DayOff, R.string.calendar_legend_absence, counts.dayOff, "mark_count_dayoff")
        MarkRow(MarkSwatch.Vacation, R.string.calendar_legend_vacation, counts.vacation, "mark_count_vacation")
        if (holidays > 0) MarkRow(MarkSwatch.Holiday, R.string.calendar_legend_holiday, holidays, "mark_count_holiday")
    }
}

private enum class MarkSwatch { Detected, Manual, DayOff, Vacation, Holiday }

@Composable
private fun MarkRow(
    swatch: MarkSwatch,
    label: Int,
    count: Int,
    countTag: String,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(OnsiteSpacing.xs)
    val swatchModifier =
        when (swatch) {
            MarkSwatch.Detected -> Modifier.background(scheme.primary, shape)
            MarkSwatch.Manual -> Modifier.border(2.dp, scheme.primary, shape)
            MarkSwatch.DayOff -> Modifier.background(scheme.surfaceVariant, shape).border(1.dp, scheme.outline, shape)
            MarkSwatch.Vacation -> Modifier.background(MarkColors.vacation(scheme), shape)
            MarkSwatch.Holiday -> Modifier
        }
    Row(
        Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        Box(swatchModifier.size(OnsiteSpacing.md), contentAlignment = Alignment.Center) {
            if (swatch == MarkSwatch.Holiday) Box(Modifier.size(HolidayDot).background(scheme.onSurface, CircleShape))
        }
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
        Text(
            count.toString(),
            Modifier.testTag(countTag),
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HolidaysCard(holidays: Map<LocalDate, NationalHoliday>) {
    if (holidays.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    OnsiteCard(Modifier.fillMaxWidth(), padding = OnsiteSpacing.md) {
        Text(
            stringResource(R.string.calendar_holidays_title),
            Modifier.testTag("holidays_card").padding(bottom = OnsiteSpacing.xs).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurface,
        )
        holidays.toSortedMap().forEach { (date, holiday) ->
            val name = stringResource(holiday.nameRes())
            val dateText = date.formatMedium()
            Row(
                Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget).padding(vertical = OnsiteSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
            ) {
                Box(Modifier.size(HolidayDot).background(scheme.onSurface, CircleShape))
                Text(
                    buildAnnotatedString {
                        append(name)
                        append("\n")
                        withStyle(SpanStyle(color = scheme.onSurfaceVariant)) { append(dateText) }
                    },
                    Modifier.weight(1f).testTag("holiday_$date"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
            }
        }
    }
}

private const val PRESSED_ALPHA = 0.12f

private val PreviewState =
    CalendarUiState(
        month = YearMonth.of(2026, 12),
        today = LocalDate.of(2026, 12, 16),
        marks =
            mapOf(
                LocalDate.of(2026, 12, 1) to DayMark.ATTENDED_AUTOMATIC,
                LocalDate.of(2026, 12, 2) to DayMark.ATTENDED_AUTOMATIC,
                LocalDate.of(2026, 12, 3) to DayMark.ATTENDED_MANUAL,
                LocalDate.of(2026, 12, 4) to DayMark.ABSENCE,
                LocalDate.of(2026, 12, 8) to DayMark.ATTENDED_AUTOMATIC,
                LocalDate.of(2026, 12, 9) to DayMark.NOT_ATTENDED_MANUAL,
                LocalDate.of(2026, 12, 16) to DayMark.ATTENDED_AUTOMATIC,
                LocalDate.of(2026, 12, 28) to DayMark.VACATION,
                LocalDate.of(2026, 12, 29) to DayMark.VACATION,
            ),
        visits = 5,
        target = 8,
        counts = MarkCounts(detected = 4, manual = 1, dayOff = 1, vacation = 2),
        holidays = mapOf(LocalDate.of(2026, 12, 25) to NationalHoliday.CHRISTMAS),
    )

@OnsitePreviews
@Composable
private fun CalendarScreenPreview() {
    OnsitePreview { CalendarScreen(PreviewState, CalendarCallbacks()) }
}

@OnsitePreviews
@Composable
private fun CalendarScreenNoGoalPreview() {
    OnsitePreview { CalendarScreen(PreviewState.copy(target = null, visits = 3), CalendarCallbacks()) }
}
