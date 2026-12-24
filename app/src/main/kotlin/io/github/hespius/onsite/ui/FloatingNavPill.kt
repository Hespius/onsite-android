package io.github.hespius.onsite.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import io.github.hespius.onsite.ui.theme.WarningColors

/** Height of the floating pill, from the design spec. */
val NavPillHeight = 76.dp

/** Distance between the pill and the screen edges, from the design spec. */
val NavPillMargin = 20.dp

/** Room a scrolling tab leaves at the bottom so its last item is not hidden by the pill. */
val NavPillClearance = NavPillHeight + NavPillMargin

/**
 * The bottom room tabs must leave for the pill: its measured height plus its margin. It grows with the font scale,
 * so [OnsiteNavHost] provides the measured value; the default is the pill at normal size.
 */
val LocalNavPillClearance = compositionLocalOf { NavPillClearance }

/** The pill stays compact on wide windows. */
private val PillMaxWidth = 400.dp

private val PillShape = RoundedCornerShape(NavPillHeight / 2)
private val IndicatorWidth = 56.dp
private val IndicatorHeight = 32.dp
private val IconSize = 22.dp
private val BadgeSize = 10.dp
private val BadgeRing = 2.dp
private val ItemTopInset = 12.dp

/**
 * The labels stop growing here: three labels share a narrow pill, and larger ones would be cut. The full name stays in the content
 * description, for TalkBack.
 */
private const val MAX_LABEL_FONT_SCALE = 1.3f

internal enum class NavTab(
    val route: String,
    @param:StringRes val label: Int,
    val icon: ImageVector,
    val tag: String,
) {
    HOME(Routes.HOME, R.string.nav_home, Icons.Filled.Home, "nav_home"),
    CALENDAR(Routes.CALENDAR, R.string.nav_calendar, Icons.Filled.CalendarMonth, "nav_calendar"),
    SETTINGS(Routes.SETTINGS, R.string.nav_settings, Icons.Filled.Tune, "nav_settings"),
}

/**
 * The bottom navigation of the design: a floating rounded bar with three tabs. Stateless. The selected tab shows its
 * icon in a filled indicator; [settingsBadge] adds an orange dot on Settings and is announced with the label.
 */
@Composable
internal fun FloatingNavPill(
    selectedRoute: String?,
    settingsBadge: Boolean,
    onSelect: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.widthIn(max = PillMaxWidth).fillMaxWidth(),
        shape = PillShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.heightIn(min = NavPillHeight).selectableGroup(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavTab.entries.forEach { tab ->
                NavPillItem(
                    modifier = Modifier.weight(1f),
                    tab = tab,
                    selected = tab.route == selectedRoute,
                    badge = tab == NavTab.SETTINGS && settingsBadge,
                    onClick = { onSelect(tab) },
                )
            }
        }
    }
}

@Composable
private fun RowScope.NavPillItem(
    modifier: Modifier,
    tab: NavTab,
    selected: Boolean,
    badge: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(tab.label)
    val description = if (badge) stringResource(R.string.nav_settings_attention) else label
    // The badge is a sibling of the tab, not inside it: the tab's merged node carries the full announcement.
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = NavPillHeight)
                .testTag(tab.tag)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .semantics { contentDescription = description }
                .padding(top = ItemTopInset, bottom = ItemTopInset),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs),
        ) {
            Box(
                Modifier
                    .size(IndicatorWidth, IndicatorHeight)
                    .clip(RoundedCornerShape(IndicatorHeight / 2))
                    .background(if (selected) colors.primary else colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    tab.icon,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize),
                    tint = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                )
            }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, MAX_LABEL_FONT_SCALE))) {
                Text(
                    label,
                    modifier = Modifier.clearAndSetSemantics {},
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badge) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(x = IndicatorWidth / 2 - BadgeSize / 2, y = ItemTopInset - BadgeRing)
                    .testTag("nav_settings_badge")
                    .size(BadgeSize)
                    .background(WarningColors.accent, CircleShape)
                    .border(BadgeRing, colors.surfaceContainerHigh, CircleShape),
            )
        }
    }
}

@OnsitePreviews
@Composable
private fun FloatingNavPillPreview() {
    OnsitePreview {
        FloatingNavPill(selectedRoute = Routes.HOME, settingsBadge = true, onSelect = {})
    }
}
