package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent

class OnsiteWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetSizes.all)

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val store = WidgetStateStore(context)
        val initial = store.load()
        provideContent {
            val state by store.changes().collectAsState(initial)
            WidgetContent(state, store.loadAppearance())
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
