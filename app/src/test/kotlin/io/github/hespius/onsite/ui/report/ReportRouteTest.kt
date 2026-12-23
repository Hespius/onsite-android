package io.github.hespius.onsite.ui.report

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.MonthlyReportResult
import io.github.hespius.onsite.ui.fake.FakeObserveMonthlyReport
import io.github.hespius.onsite.ui.fake.FakeReportExporter
import io.github.hespius.onsite.ui.fake.MutableClock
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException
import java.time.Instant
import java.time.YearMonth

/**
 * R9 criterion 14, and the wiring of the route. Target API (package io.github.hespius.onsite.ui.report):
 *
 *  @Composable fun ReportRoute(onBack: () -> Unit, onOpenPro: () -> Unit, modifier: Modifier = Modifier, viewModel: ReportViewModel = hiltViewModel())
 *
 * The route starts every Intent of viewModel.shareIntents with startActivity of the activity, exactly once.
 * The real view model runs here with the fakes, on the real main looper.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
internal class ReportRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val clock = MutableClock(Instant.parse("2026-12-16T08:00:00Z"))
    private val observe = FakeObserveMonthlyReport(clock)
    private val exporter = FakeReportExporter()
    private val november = YearMonth.of(2026, 11)
    private var backs = 0
    private var proOpens = 0

    private fun viewModel() = ReportViewModel(SavedStateHandle(mapOf(ReportViewModel.MONTH_ARG to "2026-11")), observe, exporter, clock)

    private fun showRoute(viewModel: ReportViewModel) =
        composeRule.setContent {
            OnsiteTheme { ReportRoute(onBack = { backs++ }, onOpenPro = { proOpens++ }, viewModel = viewModel) }
        }

    private fun waitUntil(condition: () -> Boolean) = composeRule.waitUntil(timeoutMillis = 5_000, condition)

    private fun shareEnabled() =
        composeRule.onAllNodesWithTag("report_share").fetchSemanticsNodes().isNotEmpty() &&
            composeRule.onAllNodes(hasTestTag("report_share").and(isEnabled())).fetchSemanticsNodes().isNotEmpty()

    private fun nextStarted(): Intent? = shadowOf(composeRule.activity).nextStartedActivity

    private fun withReport() = observe.emit(november, MonthlyReportResult.Available(ReportFixtures.monthlyReached))

    @Test
    fun theShareIntentIsStartedExactlyOnce() {
        withReport()
        showRoute(viewModel())
        waitUntil(::shareEnabled)

        composeRule.onNodeWithTag("report_share").performClick()
        waitUntil { exporter.returned.isNotEmpty() }
        composeRule.waitForIdle()

        val started = nextStarted()
        assertNotNull("the share Intent was not started", started)
        assertEquals(FakeReportExporter.ACTION, started!!.action)
        assertEquals(1, started.getIntExtra("call", 0))
        composeRule.waitForIdle()
        assertNull("the share Intent was started twice", nextStarted())
    }

    @Test
    fun theShareIntentIsNotStartedAgainAfterTheScreenIsRecreated() {
        withReport()
        val viewModel = viewModel()
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { OnsiteTheme { ReportRoute(onBack = {}, onOpenPro = {}, viewModel = viewModel) } }
        waitUntil(::shareEnabled)
        composeRule.onNodeWithTag("report_share").performClick()
        waitUntil { exporter.returned.isNotEmpty() }
        composeRule.waitForIdle()
        assertNotNull(nextStarted())

        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        waitUntil(::shareEnabled)

        assertNull("the share Intent came back after the recreation", nextStarted())
        assertEquals(1, exporter.returned.size)
    }

    @Test
    fun anIntentThatArrivesWhileTheScreenIsStoppedIsStartedOnceWhenItIsBack() {
        withReport()
        showRoute(viewModel())
        waitUntil(::shareEnabled)
        exporter.gate = CompletableDeferred()
        composeRule.onNodeWithTag("report_share").performClick()
        waitUntil { exporter.exported.size == 1 }

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        exporter.gate!!.complete(Unit)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitUntil { exporter.returned.isNotEmpty() }
        composeRule.waitForIdle()

        val first = nextStarted()
        assertNotNull("the share Intent was lost while the screen was stopped", first)
        assertEquals(FakeReportExporter.ACTION, first!!.action)
        composeRule.waitForIdle()
        assertNull("the share Intent was started twice", nextStarted())
    }

    @Test
    fun aFailedExportShowsTheMessageAndStartsNothingAndDismissHidesIt() {
        withReport()
        showRoute(viewModel())
        waitUntil(::shareEnabled)
        exporter.failure = IOException("disk full")

        composeRule.onNodeWithTag("report_share").performClick()
        waitUntil { composeRule.onAllNodesWithTag("report_share_error").fetchSemanticsNodes().isNotEmpty() }
        assertNull(nextStarted())

        composeRule.onNodeWithTag("report_share_error_dismiss").performClick()
        waitUntil { composeRule.onAllNodesWithTag("report_share_error").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theMonthButtonsMoveTheViewModelAndTheLabel() {
        withReport()
        showRoute(viewModel())
        waitUntil { composeRule.onAllNodesWithTag("report_sheet").fetchSemanticsNodes().isNotEmpty() }

        composeRule.onNodeWithTag("report_previous").performClick()
        waitUntil { composeRule.onAllNodesWithTag("report_sheet").fetchSemanticsNodes().isEmpty() }

        composeRule.onNodeWithTag("report_month").assertTextEquals("October 2026")
        assertEquals(listOf(YearMonth.of(2026, 10)), observe.attempted.filter { it == YearMonth.of(2026, 10) }.distinct())
    }

    @Test
    fun theBackArrowAndTheProButtonCallTheirHosts() {
        observe.emit(november, MonthlyReportResult.Locked)
        showRoute(viewModel())
        waitUntil { composeRule.onAllNodesWithTag("report_open_pro").fetchSemanticsNodes().isNotEmpty() }

        composeRule.onNodeWithTag("report_open_pro").performClick()
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.back)).performClick()

        assertEquals(1, proOpens)
        assertEquals(1, backs)
    }

    // ------------------------------------------------------------------------------------------ rework 1, item 2: startActivity fails

    /** The activity, except that startActivity throws [failure] while it is set. Every try is recorded, also the failed ones. */
    private class RefusingContext(
        base: Context,
        var failure: RuntimeException?,
    ) : ContextWrapper(base) {
        val tried = mutableListOf<Intent>()

        override fun startActivity(intent: Intent) {
            tried += intent
            failure?.let { throw it }
            super.startActivity(intent)
        }

        override fun startActivity(
            intent: Intent,
            options: Bundle?,
        ) {
            tried += intent
            failure?.let { throw it }
            super.startActivity(intent, options)
        }
    }

    private fun showRouteWith(
        context: Context,
        viewModel: ReportViewModel,
    ) = composeRule.setContent {
        CompositionLocalProvider(LocalContext provides context) {
            OnsiteTheme { ReportRoute(onBack = { backs++ }, onOpenPro = { proOpens++ }, viewModel = viewModel) }
        }
    }

    private fun errorShown() = composeRule.onAllNodesWithTag("report_share_error").fetchSemanticsNodes().isNotEmpty()

    private fun shareFailsToStartAndWorksAgain(failure: RuntimeException) {
        withReport()
        val refusing = RefusingContext(composeRule.activity, failure)
        showRouteWith(refusing, viewModel())
        waitUntil(::shareEnabled)

        composeRule.onNodeWithTag("report_share").performClick()
        waitUntil { refusing.tried.isNotEmpty() }
        waitUntil(::errorShown)

        composeRule.onNodeWithTag("report_share_error").assertIsDisplayed()
        assertNull("the refused Intent must not have been started", nextStarted())
        waitUntil(::shareEnabled)
        refusing.failure = null
        composeRule.onNodeWithTag("report_share").performClick()
        waitUntil { exporter.returned.size == 2 }
        composeRule.waitForIdle()

        val started = nextStarted()
        assertNotNull("the share Intent was not started after the failure", started)
        assertEquals(2, started!!.getIntExtra("call", 0))
        assertEquals(2, refusing.tried.size)
        assertTrue("the message must go when a new share starts", !errorShown())
    }

    @Test
    fun whenNoAppCanHandleTheShareIntentTheScreenSurvivesShowsTheShareErrorAndSharesAgain() =
        shareFailsToStartAndWorksAgain(ActivityNotFoundException("no activity found to handle the share intent"))

    @Test
    fun whenTheSystemRefusesToStartTheShareIntentTheScreenSurvivesShowsTheShareErrorAndSharesAgain() =
        shareFailsToStartAndWorksAgain(SecurityException("not allowed to start"))
}
