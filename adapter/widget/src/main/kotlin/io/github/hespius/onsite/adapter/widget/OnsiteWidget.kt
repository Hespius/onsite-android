package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.hespius.onsite.domain.model.Cadence
import java.time.format.TextStyle as JavaTextStyle

private val GoalMetGreen = ColorProvider(day = Color(0xFF1B5E20), night = Color(0xFF81C784))
private val GoalMetContainer = ColorProvider(day = Color(0xFFC8E6C9), night = Color(0xFF1B3A1E))

class OnsiteWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val store = WidgetStateStore(context)
        val initial = store.load()
        provideContent {
            val state by store.changes().collectAsState(initial)
            GlanceTheme { WidgetContent(state) }
        }
    }

    /** Redraws every placed instance after the state store changed. */
    suspend fun updateEverywhere(context: Context) {
        GlanceAppWidgetManager(context).getGlanceIds(OnsiteWidget::class.java).forEach { update(context, it) }
    }
}

class OnsiteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OnsiteWidget()
}

@Composable
private fun WidgetContent(state: WidgetState?) {
    val context = LocalContext.current
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
    val met = state?.isGoalMet == true
    val locale = context.resources.configuration.locales[0]
    var modifier =
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(if (met) GoalMetContainer else GlanceTheme.colors.widgetBackground)
            .padding(14.dp)
    if (launch != null) modifier = modifier.clickable(actionStartActivity(launch))

    Column(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.Start) {
        if (state == null) {
            Text(context.getString(R.string.widget_open_app), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
            return@Column
        }
        val accent = if (met) GoalMetGreen else GlanceTheme.colors.primary
        val title =
            when (state.cadence) {
                Cadence.WEEKLY -> context.getString(R.string.widget_this_week)
                Cadence.MONTHLY ->
                    state.periodStart.month
                        .getDisplayName(JavaTextStyle.FULL_STANDALONE, locale)
                        .replaceFirstChar { it.titlecase(locale) }
            }
        Text(title, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium))

        val count = state.target?.let { "${state.attended} / $it" } ?: state.attended.toString()
        Text(count, style = TextStyle(color = accent, fontSize = 34.sp, fontWeight = FontWeight.Bold))

        if (state.target != null) {
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(
                progress = state.fraction,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = accent,
                backgroundColor = GlanceTheme.colors.surfaceVariant,
            )
            Spacer(GlanceModifier.height(6.dp))
        }

        val footer =
            when {
                state.target == null -> context.getString(R.string.widget_no_goal)
                met -> context.getString(R.string.widget_goal_met)
                else -> context.getString(R.string.widget_remaining, state.remaining ?: 0)
            }
        Text(footer, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp))

        if (state.cadence == Cadence.WEEKLY) {
            Text(
                context.getString(R.string.widget_month_total, state.attendedThisMonth),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
            )
        }
    }
}
