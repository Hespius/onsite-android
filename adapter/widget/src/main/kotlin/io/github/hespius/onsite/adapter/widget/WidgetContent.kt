package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import io.github.hespius.onsite.domain.model.Appearance

internal const val GOALS_URI = "onsite://settings/goals"
internal const val DETECTION_URI = "onsite://settings/detection"

private val WIDGET_RADIUS = 28.dp
private val WARNING_BORDER = 2.dp

/** Deep link a tap opens: detection trouble first, then a missing goal; null just opens the app. */
internal fun widgetTapUri(state: WidgetState?): String? =
    when {
        state == null -> null
        !state.canDetect -> DETECTION_URI
        state.target == null -> GOALS_URI
        else -> null
    }

/**
 * What one widget instance draws; the layout follows the size the launcher gave it.
 * [fallbackAppearance] colors the "open the app" screen, which has no state to carry an appearance.
 */
@Composable
internal fun WidgetContent(
    state: WidgetState?,
    fallbackAppearance: Appearance = Appearance.DEFAULT,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val isSystemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val warning = state != null && !state.canDetect
    val met = state?.isGoalMet == true && !warning
    val theme = widgetTheme(state?.appearance ?: fallbackAppearance, isSystemDark, context, warning, met)
    val texts = state?.let { WidgetTexts(context, it) }

    var modifier = GlanceModifier.fillMaxSize().cornerRadius(WIDGET_RADIUS)
    tapIntent(context, widgetTapUri(state))?.let { modifier = modifier.clickable(actionStartActivity(it)) }
    if (texts != null) modifier = modifier.semantics { contentDescription = texts.description }
    val border = if (warning) WARNING_BORDER else 0.dp

    Box(modifier = modifier.background(theme.accent).padding(border)) {
        Box(
            modifier = GlanceModifier.fillMaxSize().cornerRadius(WIDGET_RADIUS - border).background(theme.background),
            contentAlignment = Alignment.Center,
        ) {
            if (state == null || texts == null) {
                OpenApp(context.getString(R.string.widget_open_app), theme)
            } else {
                val step = stepFor(size)
                when (layoutFor(size)) {
                    WidgetLayout.Ring -> RingLayout(state, texts, theme)
                    WidgetLayout.Wide -> WideLayout(state, texts, theme)
                    WidgetLayout.Strip -> StripLayout(state, texts, theme)
                    WidgetLayout.Square -> SquareLayout(state, texts, theme, step)
                    WidgetLayout.Large -> LargeLayout(state, texts, theme, step, declaredSizeFor(size).width)
                }
            }
        }
    }
}

private fun tapIntent(
    context: Context,
    uri: String?,
): Intent? =
    if (uri != null) {
        Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
