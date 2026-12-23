package io.github.hespius.onsite.ui.report

import android.content.ActivityNotFoundException
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.formatLong
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.Month
import java.util.Locale

private val ShareButtonHeight = 56.dp
private val ShareProgress = 20.dp
private val CenteredIcon = 40.dp

/** From this font scale up, only the Share button stays fixed: everything else scrolls, so the content keeps its room. */
private const val LARGE_FONT_SCALE = 1.5f

/** Everything the report screen can ask its host to do. Every member defaults to a no-op. */
data class ReportCallbacks(
    val onBack: () -> Unit = {},
    val onPreviousMonth: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onOpenPro: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** The monthly report screen, wired to its [ReportViewModel]: it starts the share sheet of every PDF made, once. */
@Composable
fun ReportRoute(
    onBack: () -> Unit,
    onOpenPro: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner, context) {
        // Only while the screen is visible: an Intent that comes sooner waits in the view model, and is taken by one collector only.
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.shareIntents.collect { intent ->
                // No app to share with, or the system refuses: the screen says so, it does not crash.
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    viewModel.shareNotOpened()
                } catch (_: SecurityException) {
                    viewModel.shareNotOpened()
                }
            }
        }
    }
    val callbacks =
        ReportCallbacks(
            onBack = onBack,
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onShare = viewModel::share,
            onDismissError = viewModel::dismissShareError,
            onOpenPro = onOpenPro,
            onRetry = viewModel::retry,
        )
    ReportScreen(state, callbacks, modifier)
}

@Composable
fun ReportScreen(
    state: ReportUiState,
    callbacks: ReportCallbacks,
    modifier: Modifier = Modifier,
) {
    val content = state.content
    val large = LocalDensity.current.fontScale >= LARGE_FONT_SCALE
    SubScreenScaffold(
        title = stringResource(R.string.report_screen_title),
        onBack = callbacks.onBack,
        modifier = modifier,
        scrollable = false,
        bottomBar = {
            if (content is ReportContent.Loading || content is ReportContent.Ready) ShareBar(state, callbacks, large)
        },
    ) {
        if (large) LargeFontBody(state, callbacks) else NormalBody(state, callbacks)
    }
}

/** The month row stays fixed above the body, which scrolls by itself. */
@Composable
private fun ColumnScope.NormalBody(
    state: ReportUiState,
    callbacks: ReportCallbacks,
) {
    MonthRow(state, callbacks)
    Box(Modifier.weight(1f).fillMaxWidth()) { BodyContent(state.content, callbacks, fill = true) }
}

/** Month row, body, error and hint scroll together; only the Share button is fixed (see [ShareBar]). */
@Composable
private fun ColumnScope.LargeFontBody(
    state: ReportUiState,
    callbacks: ReportCallbacks,
) {
    val content = state.content
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        MonthRow(state, callbacks)
        BodyContent(content, callbacks, fill = false)
        if (content is ReportContent.Loading || content is ReportContent.Ready) {
            if (state.shareFailed) ShareError(callbacks.onDismissError, bringIntoView = true)
            ShareHint(content)
            Spacer(Modifier.height(OnsiteSpacing.sm))
        }
    }
}

/** [fill]: the body has the room left by the month row and scrolls by itself; otherwise it is as high as it needs. */
@Composable
private fun BodyContent(
    content: ReportContent,
    callbacks: ReportCallbacks,
    fill: Boolean,
) {
    when (content) {
        ReportContent.Loading -> LoadingBody(fill)
        ReportContent.Locked -> LockedBody(callbacks.onOpenPro, fill)
        ReportContent.Failed -> FailedBody(callbacks.onRetry, fill)
        is ReportContent.Ready -> {
            val scroll = if (fill) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxWidth()
            Column(scroll.padding(bottom = OnsiteSpacing.lg)) { ReportSheet(content.report) }
        }
    }
}

@Composable
private fun MonthRow(
    state: ReportUiState,
    callbacks: ReportCallbacks,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val previous = @Composable {
            MonthButton(ReportTags.PREVIOUS, true, callbacks.onPreviousMonth, Icons.AutoMirrored.Filled.KeyboardArrowLeft, R.string.calendar_previous)
        }
        val next = @Composable {
            MonthButton(ReportTags.NEXT, state.canGoNext, callbacks.onNextMonth, Icons.AutoMirrored.Filled.KeyboardArrowRight, R.string.calendar_next)
        }
        // The arrows and the label side by side, unless a month name would not fit between them: then the label takes the whole width.
        if (monthNamesFit(maxWidth - OnsiteSizes.touchTarget * 2 - OnsiteSpacing.sm * 2)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                previous()
                MonthLabel(state, Modifier.weight(1f).padding(horizontal = OnsiteSpacing.sm))
                next()
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
                MonthLabel(state, Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    previous()
                    next()
                }
            }
        }
    }
}

/** True when the longest month name of the language, on one line, fits [available]: then no name is broken over two lines. */
@Composable
private fun monthNamesFit(available: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge
    val density = LocalDensity.current
    val locale = LocalLocale.current.platformLocale
    val widest = remember(measurer, style, density, locale) { widestMonthName(measurer, style, locale) }
    // A little room over the measured width: a name that fits to the pixel can still wrap.
    return widest + with(density) { OnsiteSpacing.xs.roundToPx() } <= with(density) { available.roundToPx() }
}

private fun widestMonthName(
    measurer: androidx.compose.ui.text.TextMeasurer,
    style: TextStyle,
    locale: Locale,
): Int =
    Month.entries.maxOf { month ->
        val name = month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, locale)
        measurer.measure(name, style, softWrap = false, maxLines = 1).size.width
    }

@Composable
private fun MonthButton(
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: Int,
) {
    FilledTonalIconButton(onClick = onClick, enabled = enabled, modifier = Modifier.testTag(tag).size(OnsiteSizes.touchTarget)) {
        Icon(icon, stringResource(description))
    }
}

@Composable
private fun MonthLabel(
    state: ReportUiState,
    modifier: Modifier,
) {
    Text(
        state.month.formatLong(),
        modifier = modifier.testTag(ReportTags.MONTH).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
    )
}

private fun Modifier.bodyFill(fill: Boolean): Modifier = if (fill) fillMaxSize() else fillMaxWidth().padding(vertical = OnsiteSpacing.xl)

@Composable
private fun LoadingBody(fill: Boolean) {
    val description = stringResource(R.string.report_loading)
    Box(Modifier.bodyFill(fill), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            Modifier.testTag(ReportTags.LOADING).semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
        )
    }
}

@Composable
private fun LockedBody(
    onOpenPro: () -> Unit,
    fill: Boolean,
) {
    CenteredMessage(
        text = stringResource(R.string.report_locked),
        textTag = null,
        fill = fill,
        icon = {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(CenteredIcon), tint = MaterialTheme.colorScheme.primary)
        },
    ) {
        Button(onClick = onOpenPro, modifier = Modifier.testTag(ReportTags.OPEN_PRO).heightIn(min = OnsiteSizes.touchTarget)) {
            Text(stringResource(R.string.report_open_pro))
        }
    }
}

@Composable
private fun FailedBody(
    onRetry: () -> Unit,
    fill: Boolean,
) {
    CenteredMessage(
        text = stringResource(R.string.report_failed),
        textTag = ReportTags.FAILED,
        fill = fill,
        announce = true,
        icon = {
            Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(CenteredIcon), tint = MaterialTheme.colorScheme.error)
        },
    ) {
        FilledTonalButton(onClick = onRetry, modifier = Modifier.testTag(ReportTags.RETRY).heightIn(min = OnsiteSizes.touchTarget)) {
            Text(stringResource(R.string.report_retry))
        }
    }
}

@Composable
private fun CenteredMessage(
    text: String,
    textTag: String?,
    fill: Boolean,
    icon: @Composable () -> Unit,
    announce: Boolean = false,
    action: @Composable () -> Unit,
) {
    Column(
        (if (fill) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxWidth()).padding(vertical = OnsiteSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.lg, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Text(
            text,
            modifier =
                (if (textTag == null) Modifier else Modifier.testTag(textTag))
                    .then(if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        action()
    }
}

/**
 * Fixed under the body. At the normal font: the failed-share message when there is one, the Share button and its hint. At a large
 * font only the button (the message and the hint scroll with the content, see [LargeFontBody]).
 */
@Composable
private fun ShareBar(
    state: ReportUiState,
    callbacks: ReportCallbacks,
    large: Boolean,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            Modifier.padding(horizontal = OnsiteSpacing.screen, vertical = OnsiteSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!large && state.shareFailed) ShareError(callbacks.onDismissError, bringIntoView = false)
            ShareButton(state, callbacks.onShare)
            if (!large) ShareHint(state.content)
        }
    }
}

@Composable
private fun ShareHint(content: ReportContent) {
    val noRecords = content is ReportContent.Ready && !content.report.hasRecords
    Text(
        stringResource(if (noRecords) R.string.report_choose_month_hint else R.string.report_share_hint),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ShareButton(
    state: ReportUiState,
    onShare: () -> Unit,
) {
    // While the PDF is made the button is off, but it keeps readable colours: the stock disabled ones are 38% grey.
    val sharingColors =
        ButtonDefaults.buttonColors(
            disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    Button(
        onClick = onShare,
        enabled = state.canShare,
        modifier =
            Modifier
                .testTag(ReportTags.SHARE)
                .fillMaxWidth()
                .heightIn(min = ShareButtonHeight)
                .then(if (state.sharing) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
        shape = RoundedCornerShape(OnsiteRadius.chip),
        colors = if (state.sharing) sharingColors else ButtonDefaults.buttonColors(),
    ) {
        if (state.sharing) {
            CircularProgressIndicator(Modifier.size(ShareProgress), strokeWidth = 2.dp, color = LocalContentColor.current)
        } else {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(ShareProgress))
        }
        Text(
            stringResource(if (state.sharing) R.string.report_sharing else R.string.report_share),
            modifier = Modifier.padding(start = OnsiteSpacing.sm),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ShareError(
    onDismiss: () -> Unit,
    bringIntoView: Boolean,
) {
    val requester = remember { BringIntoViewRequester() }
    if (bringIntoView) LaunchedEffect(requester) { requester.bringIntoView() }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (bringIntoView) Modifier.bringIntoViewRequester(requester) else Modifier)
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(OnsiteRadius.chip))
            .padding(start = OnsiteSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.report_share_failed),
            modifier =
                Modifier
                    .weight(1f)
                    .padding(vertical = OnsiteSpacing.sm)
                    .testTag(ReportTags.SHARE_ERROR)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        IconButton(onClick = onDismiss, modifier = Modifier.testTag(ReportTags.SHARE_ERROR_DISMISS).size(OnsiteSizes.touchTarget)) {
            Icon(Icons.Filled.Close, stringResource(R.string.report_share_error_dismiss), tint = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}
