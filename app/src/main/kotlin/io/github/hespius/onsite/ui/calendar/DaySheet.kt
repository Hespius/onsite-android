package io.github.hespius.onsite.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.formatMedium
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.LocalDate

/** What is recorded on a day, in words. Shared by the day sheet and the accessibility description of a day cell. */
internal fun DayMark?.statusRes(): Int =
    when (this) {
        DayMark.ATTENDED_AUTOMATIC -> R.string.day_status_auto
        DayMark.ATTENDED_MANUAL -> R.string.day_status_manual
        DayMark.NOT_ATTENDED_MANUAL -> R.string.day_status_removed
        DayMark.VACATION -> R.string.day_status_vacation
        DayMark.ABSENCE -> R.string.day_status_absence
        null -> R.string.day_status_none
    }

/** Content of the bottom sheet that edits one day. The host wraps it in a modal bottom sheet. */
@Composable
fun DaySheet(
    sheet: DaySheetState,
    onChoice: (Choice) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.testTag("day_sheet").padding(bottom = OnsiteSpacing.xl)) {
        ListItem(
            headlineContent = { Text(sheet.date.formatMedium(), style = MaterialTheme.typography.titleLarge) },
            supportingContent = {
                Column {
                    sheet.holiday?.let { Text(stringResource(it.nameRes()), Modifier.testTag("day_sheet_holiday"), fontWeight = FontWeight.SemiBold) }
                    Text(stringResource(sheet.mark.statusRes()))
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.semantics { heading() },
        )
        if (sheet.canMarkVisit) SheetOption("visit", R.string.day_attended) { onChoice(Choice.ATTENDED) }
        SheetOption("not_attended", R.string.day_not_attended) { onChoice(Choice.NOT_ATTENDED) }
        SheetOption("vacation", R.string.day_vacation) { onChoice(Choice.VACATION) }
        SheetOption("absence", R.string.day_absence) { onChoice(Choice.ABSENCE) }
        if (sheet.canClear) SheetOption("clear", R.string.day_clear) { onChoice(Choice.CLEAR) }
    }
}

@Composable
private fun SheetOption(
    tag: String,
    label: Int,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier =
            Modifier
                .testTag("sheet_option_$tag")
                .heightIn(min = OnsiteSizes.touchTarget)
                .clickable(role = Role.Button, onClick = onClick),
    )
}

@OnsitePreviews
@Composable
private fun DaySheetPreview() {
    OnsitePreview {
        DaySheet(
            DaySheetState(
                LocalDate.of(2026, 12, 3),
                DayMark.VACATION,
                canMarkVisit = true,
                canClear = true,
                holiday = NationalHoliday.CHRISTMAS,
            ),
            onChoice = {
            },
        )
    }
}

@OnsitePreviews
@Composable
private fun DaySheetFuturePreview() {
    OnsitePreview {
        DaySheet(DaySheetState(LocalDate.of(2026, 12, 17), null, canMarkVisit = false, canClear = false), onChoice = {})
    }
}
