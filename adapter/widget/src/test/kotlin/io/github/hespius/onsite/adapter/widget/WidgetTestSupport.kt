package io.github.hespius.onsite.adapter.widget

import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import kotlin.time.Duration.Companion.seconds

/**
 * The single entry point for rendering a widget in a test. The library default timeout is 2 seconds, which a cold
 * first render on a slow CI runner can exceed (UncompletedCoroutinesError), so every caller gets a generous one.
 */
internal fun runWidgetTest(block: GlanceAppWidgetUnitTest.() -> Unit) =
    runGlanceAppWidgetUnitTest(timeout = 30.seconds, block = block)
