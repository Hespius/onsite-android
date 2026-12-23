package io.github.hespius.onsite.ui.report

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.MonthlyReportResult
import io.github.hespius.onsite.ui.fake.FakeObserveMonthlyReport
import io.github.hespius.onsite.ui.fake.FakeReportExporter
import io.github.hespius.onsite.ui.fake.MutableClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.time.Duration.Companion.seconds

/**
 * R9 rework 1, items 2 to 4 at the view model:
 *
 *  - fun shareNotOpened(): the share sheet could not be started (no app to handle it, or a SecurityException): sets shareFailed,
 *    the same message as a failed export. It must work whatever the state is (not sharing, no export running).
 *  - An Intent made for a month that is no longer on show is never delivered: not to a collector that comes later, not to one
 *    that was already waiting and whose resume is queued on its dispatcher.
 *  - The clock can be set back, so the month on show becomes a future month. From then on observe() is never called with a
 *    future month; the month on show, the handle and canGoNext follow the current month at that moment.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportViewModelStaleTest {
    private val clock = MutableClock(Instant.parse("2026-12-16T08:00:00Z"))
    private val today = LocalDate.of(2026, 12, 16)
    private val december = YearMonth.of(2026, 12)
    private val november = YearMonth.of(2026, 11)
    private val october = YearMonth.of(2026, 10)
    private lateinit var observe: FakeObserveMonthlyReport
    private lateinit var exporter: FakeReportExporter

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        observe = FakeObserveMonthlyReport(clock)
        exporter = FakeReportExporter()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(timeout = 20.seconds, testBody = body)

    private fun reportOf(
        month: YearMonth,
        visits: Int = 2,
    ): MonthlyReport =
        ReportFixtures.report(
            month,
            periods = listOf(ReportFixtures.monthPeriod(month, (1..visits).map { month.atDay(it + 2) }, base = 8)),
            detected = (1..visits).map { month.atDay(it + 2) },
            generatedOn = today,
            inProgress = month == december,
        )

    private fun available(report: MonthlyReport) = MonthlyReportResult.Available(report)

    private fun handleOf(month: String) = SavedStateHandle(mapOf(ReportViewModel.MONTH_ARG to month))

    private fun create(handle: SavedStateHandle) = ReportViewModel(handle, observe, exporter, clock)

    /** The state is collected from now on, until the returned job is cancelled. */
    private fun TestScope.subscribe(vm: ReportViewModel): Job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

    private fun setClock(text: String) {
        clock.now = Instant.parse(text)
    }

    /** The months asked of observe() after [mark] calls that the clock of this moment calls a future month. */
    private fun futureSince(mark: Int): List<YearMonth> = observe.attempted.drop(mark).filter { it.isAfter(YearMonth.now(clock)) }

    private fun assertNoFutureSince(mark: Int) = assertTrue("observe was called with a future month: ${futureSince(mark)}", futureSince(mark).isEmpty())

    private fun assertShowsCurrentMonth(
        vm: ReportViewModel,
        handle: SavedStateHandle,
    ) {
        val current = YearMonth.now(clock)
        assertEquals(current, vm.state.value.month)
        assertEquals(current.toString(), handle.get<String>(ReportViewModel.MONTH_ARG))
        assertFalse("the current month has no next", vm.state.value.canGoNext)
    }

    // ------------------------------------------------------------------------------------------ item 2: shareNotOpened

    @Test
    fun shareNotOpenedShowsTheShareErrorAndShareWorksAgain() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = create(handleOf("2026-11"))
            subscribe(vm)
            vm.share()
            assertFalse(vm.state.value.shareFailed)

            vm.shareNotOpened()

            assertTrue(vm.state.value.shareFailed)
            assertFalse(vm.state.value.sharing)
            assertTrue("share must be possible again", vm.state.value.canShare)
            assertTrue(vm.state.value.content is ReportContent.Ready)

            vm.dismissShareError()
            assertFalse(vm.state.value.shareFailed)

            vm.shareNotOpened()
            exporter.gate = CompletableDeferred()
            vm.share()
            assertFalse("a new share clears the error at once", vm.state.value.shareFailed)
            assertTrue(vm.state.value.sharing)
        }

    @Test
    fun shareNotOpenedKeepsTheMonthAndTheContentAsTheyWere() =
        test {
            val report = reportOf(november)
            observe.emit(november, available(report))
            val handle = handleOf("2026-11")
            val vm = create(handle)
            subscribe(vm)

            vm.shareNotOpened()

            assertEquals(ReportUiState(november, ReportContent.Ready(report), canGoNext = true, sharing = false, shareFailed = true), vm.state.value)
            assertEquals("2026-11", handle.get<String>(ReportViewModel.MONTH_ARG))
        }

    // ------------------------------------------------------------------------------------------ item 3: the intent of another month

    @Test
    fun anIntentThatWaitsWhileNobodyCollectsIsDroppedWhenTheMonthChanges() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = create(handleOf("2026-11"))
            subscribe(vm)
            vm.share()
            assertEquals("the export of November finished", 1, exporter.returned.size)

            vm.previousMonth()

            vm.shareIntents.test(timeout = 5.seconds) { expectNoEvents() }
        }

    @Test
    fun afterTheOldIntentIsDroppedTheNewMonthStillDeliversItsOwnIntentOnce() =
        test {
            observe.emit(november, available(reportOf(november)))
            val octoberReport = reportOf(october)
            observe.emit(october, available(octoberReport))
            val vm = create(handleOf("2026-11"))
            subscribe(vm)
            vm.share()
            vm.previousMonth()

            vm.shareIntents.test(timeout = 5.seconds) {
                vm.share()
                assertEquals(octoberReport, exporter.exported.last())
                val delivered = awaitItem()
                assertSame(exporter.returned.last(), delivered)
                assertEquals("the Intent is the one of October", 2, delivered.getIntExtra("call", 0))
                expectNoEvents()
            }
            vm.shareIntents.test(timeout = 5.seconds) { expectNoEvents() }
        }

    @Test
    fun anIntentIsStillKeptWhileNobodyCollectsAndTheMonthDoesNotChange() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = create(handleOf("2026-11"))
            subscribe(vm)
            vm.share()

            vm.shareIntents.test(timeout = 5.seconds) {
                assertSame(exporter.returned.single(), awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun anIntentHandedToACollectorWhoseResumeIsQueuedIsNotDeliveredIfTheMonthChangesBeforeItRuns() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = create(handleOf("2026-11"))
            subscribe(vm)
            val delivered = mutableListOf<Intent>()
            // Standard dispatcher: what the collector is given runs only when the test lets the scheduler run.
            backgroundScope.launch(StandardTestDispatcher(testScheduler)) { vm.shareIntents.collect { delivered += it } }
            runCurrent()

            vm.share()
            assertEquals("the export finished and handed its Intent over", 1, exporter.returned.size)
            vm.previousMonth()
            runCurrent()

            assertTrue("an Intent of November was delivered over October: $delivered", delivered.isEmpty())
        }

    @Test
    fun aWaitingCollectorStillGetsTheIntentWhenTheMonthDoesNotChange() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = create(handleOf("2026-11"))
            subscribe(vm)
            val delivered = mutableListOf<Intent>()
            backgroundScope.launch(StandardTestDispatcher(testScheduler)) { vm.shareIntents.collect { delivered += it } }
            runCurrent()

            vm.share()
            runCurrent()

            assertEquals(exporter.returned, delivered)
        }

    // ------------------------------------------------------------------------------------------ item 4: the clock set back

    @Test
    fun resubscribingAfterTheTimeoutWithTheClockSetBackShowsTheCurrentMonthAndNeverAsksForAFutureOne() =
        test {
            val handle = handleOf("2026-12")
            val vm = create(handle)
            val first = subscribe(vm)
            observe.emit(december, available(reportOf(december)))
            assertEquals(december, vm.state.value.month)

            first.cancel()
            setClock("2026-11-20T08:00:00Z")
            advanceTimeBy(6.seconds)
            runCurrent()
            val mark = observe.attempted.size
            subscribe(vm)

            assertNoFutureSince(mark)
            assertShowsCurrentMonth(vm, handle)
            assertEquals(november, vm.state.value.month)
        }

    @Test
    fun resubscribingWithTheClockSetBackByMoreThanAMonthLandsOnTheCurrentMonth() =
        test {
            val handle = handleOf("2026-12")
            val vm = create(handle)
            val first = subscribe(vm)
            first.cancel()
            setClock("2026-10-02T08:00:00Z")
            advanceTimeBy(6.seconds)
            runCurrent()
            val mark = observe.attempted.size
            subscribe(vm)

            assertNoFutureSince(mark)
            assertShowsCurrentMonth(vm, handle)
            assertEquals(october, vm.state.value.month)
        }

    @Test
    fun retryWithTheClockSetBackNeverAsksForAFutureMonthAndShowsTheCurrentOne() =
        test {
            observe.callFailure = IllegalStateException("boom")
            val handle = handleOf("2026-12")
            val vm = create(handle)
            subscribe(vm)
            assertEquals(ReportContent.Failed, vm.state.value.content)
            setClock("2026-11-20T08:00:00Z")
            observe.callFailure = null
            val report = reportOf(november)
            observe.emit(november, available(report))
            val mark = observe.attempted.size

            vm.retry()

            assertNoFutureSince(mark)
            assertShowsCurrentMonth(vm, handle)
            assertEquals(ReportContent.Ready(report), vm.state.value.content)
        }

    @Test
    fun shareWithTheClockSetBackNeverAsksForAFutureMonthNorExportsIt() =
        test {
            val handle = handleOf("2026-12")
            val vm = create(handle)
            subscribe(vm)
            observe.emit(december, available(reportOf(december)))
            assertTrue(vm.state.value.canShare)
            setClock("2026-11-20T08:00:00Z")
            val mark = observe.attempted.size

            vm.share()

            assertNoFutureSince(mark)
            assertShowsCurrentMonth(vm, handle)
            assertTrue("a report of the future month was exported", exporter.exported.none { it.month == december })
        }

    @Test
    fun previousMonthWithTheClockSetBackLandsOnAMonthThatIsNotInTheFuture() =
        test {
            for ((now, shown) in listOf("2026-11-20T08:00:00Z" to "2026-12", "2026-10-02T08:00:00Z" to "2026-12", "2026-09-10T08:00:00Z" to "2026-11")) {
                setClock("2026-12-16T08:00:00Z")
                val handle = handleOf(shown)
                val vm = create(handle)
                subscribe(vm)
                setClock(now)
                val mark = observe.attempted.size

                vm.previousMonth()

                val month = vm.state.value.month
                val current = YearMonth.now(clock)
                assertNoFutureSince(mark)
                assertFalse("clock $now, shown $shown: the month on show, $month, is in the future", month.isAfter(current))
                assertEquals("clock $now, shown $shown: the handle follows the month on show", month.toString(), handle.get<String>(ReportViewModel.MONTH_ARG))
                assertEquals("clock $now, shown $shown: canGoNext", month.isBefore(current), vm.state.value.canGoNext)
            }
        }

    @Test
    fun theCurrentMonthStillWorksNormallyAfterTheClockWasSetBack() =
        test {
            val handle = handleOf("2026-12")
            val vm = create(handle)
            subscribe(vm)
            setClock("2026-11-20T08:00:00Z")
            vm.retry()
            val report = reportOf(november)
            observe.emit(november, available(report))
            assertEquals(ReportContent.Ready(report), vm.state.value.content)

            vm.previousMonth()
            assertEquals(october, vm.state.value.month)
            vm.nextMonth()

            assertEquals(november, vm.state.value.month)
            assertFalse(vm.state.value.canGoNext)
            exporter.failure = IOException("disk full")
            vm.share()
            assertTrue(vm.state.value.shareFailed)
        }
}
