package io.github.hespius.onsite.ui.home

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.ui.LocalNavPillClearance
import io.github.hespius.onsite.ui.component.MetricTile
import io.github.hespius.onsite.ui.component.MetricTiles
import io.github.hespius.onsite.ui.component.OnResumeEffect
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.SectionHeader
import io.github.hespius.onsite.ui.component.SegmentBar
import io.github.hespius.onsite.ui.component.WeekDay
import io.github.hespius.onsite.ui.component.WeekStrip
import io.github.hespius.onsite.ui.label
import io.github.hespius.onsite.ui.pluralQuantity
import io.github.hespius.onsite.ui.theme.HeroNumberStyle
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import io.github.hespius.onsite.ui.theme.WarningColors
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Formatter

private val SymbolSize = 36.dp

/** The hero count is already 96 sp: past this font scale it would push everything else off the screen. */
private const val MAX_HERO_FONT_SCALE = 1.3f

private const val UTC = "UTC"

/** What Home can ask the host to open. */
data class HomeCallbacks(
    val onOpenGoals: () -> Unit = {},
    val onOpenDetection: () -> Unit = {},
    val onOpenOffice: () -> Unit = {},
)

/** Route of Home: wires the view model and re-checks detection each time the screen resumes. */
@Composable
fun HomeScreen(
    onOpenGoals: () -> Unit,
    onOpenDetection: () -> Unit,
    onOpenOffice: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OnResumeEffect { viewModel.onResume() }
    HomeContent(state, HomeCallbacks(onOpenGoals, onOpenDetection, onOpenOffice))
}

@Composable
fun HomeContent(
    state: HomeUiState,
    callbacks: HomeCallbacks,
) {
    val snapshot = state.snapshot
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = OnsiteSpacing.screen, end = OnsiteSpacing.screen, top = OnsiteSpacing.screen, bottom = LocalNavPillClearance.current),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.lg),
    ) {
        val target = snapshot?.current?.target
        val showGoal = snapshot != null && state.hasGoal && target != null
        Header(chipCadence = if (showGoal) snapshot?.current?.cadence else null)
        if (!state.canDetect) {
            HomeBanner(
                title = stringResource(R.string.home_detection_title),
                message = stringResource(R.string.home_detection_message),
                actionLabel = stringResource(R.string.home_detection_action),
                onAction = callbacks.onOpenDetection,
                tag = "home_detection",
                actionDescription = stringResource(R.string.home_banner_detection_label),
            )
        }
        if (!state.officeSet) {
            HomeBanner(
                title = stringResource(R.string.home_office_title),
                message = stringResource(R.string.home_office_message),
                actionLabel = stringResource(R.string.home_office_action),
                onAction = callbacks.onOpenOffice,
                tag = "home_office",
                actionDescription = stringResource(R.string.home_banner_office_label),
            )
        }
        if (snapshot != null) {
            if (showGoal && target != null) {
                GoalProgress(snapshot, target)
            } else {
                NoGoalCard(callbacks.onOpenGoals)
            }
            LastWeek(snapshot.lastWeek)
            PreviousPeriods(snapshot.previousPeriods, snapshot.current.cadence)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(chipCadence: Cadence?) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
            Box(
                Modifier
                    .size(SymbolSize)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(OnsiteRadius.chip))
                    .testTag("home_symbol"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_onsite_symbol),
                    contentDescription = null,
                    modifier = Modifier.size(SymbolSize * SYMBOL_GLYPH_RATIO),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, MAX_HERO_FONT_SCALE))) {
                Text(
                    stringResource(R.string.home_wordmark),
                    modifier = Modifier.testTag("home_wordmark").semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
        if (chipCadence != null) GoalChip(chipCadence)
    }
}

private const val SYMBOL_GLYPH_RATIO = 0.7f

@Composable
private fun GoalChip(cadence: Cadence) {
    Surface(
        shape = RoundedCornerShape(OnsiteRadius.chip),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            stringResource(if (cadence == Cadence.WEEKLY) R.string.home_goal_chip_weekly else R.string.home_goal_chip_monthly),
            modifier = Modifier.padding(horizontal = OnsiteSpacing.md, vertical = OnsiteSpacing.sm).testTag("home_goal_chip"),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun GoalProgress(
    snapshot: ProgressSnapshot,
    target: Int,
) {
    val progress = snapshot.current
    OnsiteCard(Modifier.fillMaxWidth(), hero = true) {
        Text(
            if (progress.cadence == Cadence.WEEKLY) stringResource(R.string.home_this_week) else progress.period.label(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Count(progress.attendedDays, target)
        Box(Modifier.padding(vertical = OnsiteSpacing.md).clearAndSetSemantics {}) {
            SegmentBar(filled = progress.attendedDays, total = target)
        }
        val baseTarget = progress.baseTarget
        if (baseTarget != null && baseTarget != target) {
            Text(
                stringResource(
                    R.string.home_vacation_adjusted,
                    baseTarget,
                    pluralStringResource(
                        R.plurals.home_vacation_days,
                        pluralQuantity(progress.vacationWorkdays),
                        progress.vacationWorkdays,
                    ),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    MetricTiles {
        val remaining = progress.remaining ?: 0
        Box(Modifier.testTag("home_tile_remaining"), propagateMinConstraints = true) {
            MetricTile(
                remaining.toString(),
                stringResource(
                    if (remaining ==
                        1
                    ) {
                        R.string.home_tile_remaining_one
                    } else {
                        R.string.home_tile_remaining_other
                    },
                ),
            )
        }
        Box(Modifier.testTag("home_tile_workdays"), propagateMinConstraints = true) {
            MetricTile(
                snapshot.remainingWorkdays.toString(),
                stringResource(if (snapshot.remainingWorkdays == 1) R.string.home_tile_workdays_one else R.string.home_tile_workdays_other),
            )
        }
    }
}

/** "5 of 8 visits" read as one sentence by screen readers. */
@Composable
private fun Count(
    attended: Int,
    target: Int,
) {
    val density = LocalDensity.current
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, MAX_HERO_FONT_SCALE))) {
            Text(
                attended.toString(),
                modifier = Modifier.testTag("home_count"),
                style = HeroNumberStyle.copy(lineHeight = HeroNumberStyle.fontSize * HERO_LINE_HEIGHT_RATIO),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
        Text(
            pluralStringResource(R.plurals.home_count_of, pluralQuantity(target), target),
            modifier = Modifier.padding(bottom = OnsiteSpacing.md).testTag("home_count_of"),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val HERO_LINE_HEIGHT_RATIO = 1.1f

@Composable
private fun NoGoalCard(onOpenGoals: () -> Unit) {
    OnsiteCard(Modifier.fillMaxWidth(), hero = true) {
        Text(
            stringResource(R.string.home_no_goal),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            stringResource(R.string.home_no_goal_text),
            modifier = Modifier.padding(vertical = OnsiteSpacing.md),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onOpenGoals,
            modifier = Modifier.heightIn(min = OnsiteSizes.touchTarget).testTag("home_no_goal_cta"),
        ) { Text(stringResource(R.string.home_set_goal)) }
    }
}

@Composable
private fun LastWeek(days: List<DayVisit>) {
    val first = days.firstOrNull() ?: return
    val last = days.last()
    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val range =
        DateUtils
            .formatDateRange(
                context,
                Formatter(StringBuilder(), locale),
                first.date.toUtcMillis(),
                // An end at midnight is exclusive: the midnight after the last day keeps that day in the range.
                last.date.plusDays(1).toUtcMillis(),
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
                UTC,
            ).toString()
    OnsiteCard(Modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.home_last_week_title, range), Modifier.testTag("home_last_week_title"))
        Box(Modifier.testTag("home_last_week")) {
            WeekStrip(
                days.map { day ->
                    WeekDay(
                        label = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                        name = "${day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${day.date.dayOfMonth}",
                        visited = day.visited,
                    )
                },
            )
        }
    }
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@Composable
private fun PreviousPeriods(
    periods: List<PeriodProgress>,
    cadence: Cadence,
) {
    if (periods.isEmpty()) return
    Column(Modifier.testTag("home_previous_periods")) {
        SectionHeader(stringResource(if (cadence == Cadence.WEEKLY) R.string.home_previous_weeks else R.string.home_previous_months))
        OnsiteCard(Modifier.fillMaxWidth(), padding = OnsiteSpacing.sm) {
            periods.forEachIndexed { index, period -> PeriodRow(index, period) }
        }
    }
}

@Composable
private fun PeriodRow(
    index: Int,
    period: PeriodProgress,
) {
    val label = period.period.label()
    val target = period.target
    val met = stringResource(R.string.home_period_met_description)
    val description =
        if (target == null) {
            label
        } else {
            stringResource(R.string.home_period_row_description, label, period.attendedDays, target) + if (period.isGoalMet) ", $met" else ""
        }
    Box(Modifier.testTag("home_period_$index")) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = OnsiteSizes.touchTarget)
                .padding(horizontal = OnsiteSpacing.md)
                .clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (target != null) "${period.attendedDays} / $target" else period.attendedDays.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (period.isGoalMet) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("home_period_met"),
                )
            }
        }
    }
}

/** Orange banner of Home. Same look as the shared warning banner, but with test tags on the banner and its action. */
@Composable
private fun HomeBanner(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    tag: String,
    actionDescription: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("${tag}_banner"),
        shape = RoundedCornerShape(OnsiteRadius.card),
        color = WarningColors.container,
        border = BorderStroke(1.dp, WarningColors.accent),
    ) {
        Row(Modifier.padding(OnsiteSpacing.lg), horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = WarningColors.accent)
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    color = WarningColors.accent,
                )
                Text(message, style = MaterialTheme.typography.bodyMedium, color = WarningColors.onContainer)
                TextButton(
                    onClick = onAction,
                    modifier =
                        Modifier
                            .heightIn(min = OnsiteSizes.touchTarget)
                            .testTag("${tag}_action")
                            .semantics { contentDescription = actionDescription },
                    colors = ButtonDefaults.textButtonColors(contentColor = WarningColors.accent),
                ) { Text(actionLabel) }
            }
        }
    }
}
