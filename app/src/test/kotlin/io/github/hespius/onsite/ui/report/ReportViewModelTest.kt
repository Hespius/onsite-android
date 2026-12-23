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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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
 * R9 criteria 1 to 6. Target API (package io.github.hespius.onsite.ui.report):
 *
 *  interface ReportExporter { suspend fun export(report: MonthlyReport): Intent }
 *  sealed interface ReportContent { data object Loading; data object Locked; data object Failed; data class Ready(val report: MonthlyReport) }
 *  data class ReportUiState(month, content, canGoNext, sharing = false, shareFailed = false) { val canShare: Boolean }
 *  class ReportViewModel(savedStateHandle: SavedStateHandle, observeMonthlyReport: ObserveMonthlyReport, exporter: ReportExporter, clock: Clock) : ViewModel()
 *    companion object { const val MONTH_ARG = "month" }   // the handle holds "yyyy-MM"
 *    val state: StateFlow<ReportUiState>; val shareIntents: Flow<Intent>
 *    fun previousMonth(); fun nextMonth(); fun share(); fun dismissShareError(); fun retry()
 *
 * The state may be shared WhileSubscribed: every test keeps one collector alive. Robolectric is only here for android.content.Intent.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportViewModelTest {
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

    /** [visits] 0 is a month with nothing marked. The dates are real days of [month]. */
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

    private fun handleOf(month: String?) = SavedStateHandle(if (month == null) emptyMap() else mapOf(ReportViewModel.MONTH_ARG to month))

    private fun TestScope.viewModel(
        month: String? = "2026-11",
        handle: SavedStateHandle = handleOf(month),
    ): ReportViewModel {
        val vm = ReportViewModel(handle, observe, exporter, clock)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    /** Every state the view model publishes from now on. */
    private fun TestScope.record(vm: ReportViewModel): List<ReportUiState> {
        val seen = mutableListOf<ReportUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { seen += it } }
        return seen
    }

    private val ReportViewModel.now get() = state.value

    private fun ready(report: MonthlyReport) = ReportContent.Ready(report)

    private fun assertNoFutureMonthWasAsked() {
        val future = observe.attempted.filter { it.isAfter(YearMonth.now(clock)) }
        assertTrue("observe was called with a future month: $future", future.isEmpty())
    }

    // ------------------------------------------------------------------------------------------ criterion 1: the month

    @Test
    fun showsTheMonthOfTheHandleLoadingFirstAndThenItsReport() =
        test {
            val vm = viewModel("2026-11")
            assertEquals(ReportUiState(november, ReportContent.Loading, canGoNext = true), vm.now)

            val report = reportOf(november)
            observe.emit(november, available(report))

            assertEquals(ReportUiState(november, ready(report), canGoNext = true), vm.now)
        }

    @Test
    fun aMissingInvalidOrFutureMonthInTheHandleMeansTheCurrentMonth() =
        test {
            for (arg in listOf(null, "", "garbage", "2026-13", "2026-1", "2026-12-01", "2027-01", "2099-05", "0000-00")) {
                val vm = viewModel(arg)
                assertEquals("handle <$arg>", december, vm.now.month)
                assertFalse("handle <$arg>: the current month has no next", vm.now.canGoNext)
            }
            assertNoFutureMonthWasAsked()
        }

    @Test
    fun previousMonthAlwaysWorksAndGoesBackAcrossTheYear() =
        test {
            val vm = viewModel("2026-02")

            vm.previousMonth()
            vm.previousMonth()
            vm.previousMonth()

            assertEquals(YearMonth.of(2025, 11), vm.now.month)
            assertTrue(vm.now.canGoNext)
        }

    @Test
    fun nextMonthMovesForwardAndStopsAtTheCurrentMonth() =
        test {
            val vm = viewModel("2026-10")
            assertTrue(vm.now.canGoNext)

            vm.nextMonth()
            assertEquals(november, vm.now.month)
            assertTrue(vm.now.canGoNext)

            vm.nextMonth()
            assertEquals(december, vm.now.month)
            assertFalse(vm.now.canGoNext)

            vm.nextMonth()
            vm.nextMonth()
            assertEquals(december, vm.now.month)
            assertFalse(vm.now.canGoNext)
            assertNoFutureMonthWasAsked()
        }

    @Test
    fun theMonthIsKeptInTheHandleSoItSurvivesProcessDeath() =
        test {
            val handle = handleOf("2026-11")
            val vm = viewModel(handle = handle)

            vm.previousMonth()
            assertEquals("2026-10", handle.get<String>(ReportViewModel.MONTH_ARG))
            vm.nextMonth()
            assertEquals("2026-11", handle.get<String>(ReportViewModel.MONTH_ARG))
            vm.previousMonth()

            val restored = viewModel(handle = handle)
            assertEquals(october, restored.now.month)
        }

    @Test
    fun noFutureMonthIsEverObservedWhateverIsTappedAndTheHandleSays() =
        test {
            val vm = viewModel("2026-12")
            repeat(5) { vm.nextMonth() }
            repeat(3) { vm.previousMonth() }
            repeat(9) { vm.nextMonth() }
            viewModel("2030-01")

            assertEquals(december, vm.now.month)
            assertNoFutureMonthWasAsked()
        }

    @Test
    fun whenTheClockCrossesIntoANewMonthNextBecomesPossibleAfterTheNextChangeOfStateWithoutACrash() =
        test {
            clock.now = Instant.parse("2026-12-31T23:30:00Z")
            val vm = viewModel("2026-12")
            observe.emit(december, available(reportOf(december)))
            assertFalse(vm.now.canGoNext)

            clock.now = Instant.parse("2027-01-01T00:30:00Z")
            val changed = reportOf(december, visits = 3)
            observe.emit(december, available(changed))

            assertEquals(ready(changed), vm.now.content)
            assertTrue("next must be possible in the new month", vm.now.canGoNext)
            vm.nextMonth()
            assertEquals(YearMonth.of(2027, 1), vm.now.month)
            assertFalse(vm.now.canGoNext)
            assertNoFutureMonthWasAsked()
        }

    @Test
    fun tappingNextRightAfterTheClockCrossesIntoANewMonthNeverCrashesNorAsksForAFutureMonth() =
        test {
            clock.now = Instant.parse("2026-12-31T23:59:59Z")
            val vm = viewModel("2026-12")

            clock.now = Instant.parse("2027-01-01T00:00:01Z")
            vm.nextMonth()

            assertTrue(vm.now.month in listOf(december, YearMonth.of(2027, 1)))
            assertNoFutureMonthWasAsked()
        }

    // ------------------------------------------------------------------------------------------ criterion 2: loading

    @Test
    fun whileANewMonthLoadsTheOldReportIsNeverShownUnderTheNewTitle() =
        test {
            val vm = viewModel("2026-11")
            val novemberReport = reportOf(november)
            observe.emit(november, available(novemberReport))
            val seen = record(vm)

            vm.previousMonth()
            assertEquals(october, vm.now.month)
            assertEquals(ReportContent.Loading, vm.now.content)

            val octoberReport = reportOf(october)
            observe.emit(october, available(octoberReport))
            assertEquals(ready(octoberReport), vm.now.content)

            vm.nextMonth()
            vm.previousMonth()

            val mismatched = seen.filter { state -> state.content.let { it is ReportContent.Ready && it.report.month != state.month } }
            assertTrue("a report is shown under another month's title: $mismatched", mismatched.isEmpty())
        }

    // ------------------------------------------------------------------------------------------ criterion 3: locked

    @Test
    fun lockedFromTheUseCaseShowsLockedAndShareDoesNothing() =
        test {
            observe.emit(november, MonthlyReportResult.Locked)
            val vm = viewModel("2026-11")
            val intents = mutableListOf<Intent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.shareIntents.collect { intents += it } }

            assertEquals(ReportContent.Locked, vm.now.content)
            assertFalse(vm.now.canShare)
            vm.share()

            assertTrue(exporter.exported.isEmpty())
            assertFalse(vm.now.sharing)
            assertFalse(vm.now.shareFailed)
            assertTrue(intents.isEmpty())
        }

    @Test
    fun changingThePlanWhileTheScreenIsOpenSwitchesTheContent() =
        test {
            val report = reportOf(november)
            observe.emit(november, available(report))
            val vm = viewModel("2026-11")
            assertEquals(ready(report), vm.now.content)

            observe.emit(november, MonthlyReportResult.Locked)
            assertEquals(ReportContent.Locked, vm.now.content)

            observe.emit(november, available(report))
            assertEquals(ready(report), vm.now.content)
        }

    // ------------------------------------------------------------------------------------------ criterion 4: share reads again

    @Test
    fun shareExportsTheReportReadAtThatMomentNotTheOneInTheState() =
        test {
            val onScreen = reportOf(november, visits = 2)
            val freshOne = reportOf(november, visits = 3)
            observe.script(
                november,
                flow {
                    emit(available(onScreen))
                    awaitCancellation()
                },
            )
            observe.script(november, flowOf(available(freshOne)))
            val vm = viewModel("2026-11")
            assertEquals(ready(onScreen), vm.now.content)

            vm.share()

            assertEquals(listOf(freshOne), exporter.exported)
        }

    @Test
    fun shareExportsNothingWhenTheReportIsLockedAtThatMoment() =
        test {
            observe.script(
                november,
                flow {
                    emit(available(reportOf(november)))
                    awaitCancellation()
                },
            )
            observe.script(november, flowOf(MonthlyReportResult.Locked))
            val vm = viewModel("2026-11")

            vm.share()

            assertTrue(exporter.exported.isEmpty())
            assertFalse(vm.now.sharing)
            assertFalse(vm.now.shareFailed)
        }

    @Test
    fun shareExportsNothingWhenTheReportHasNoRecordsAtThatMoment() =
        test {
            observe.script(
                november,
                flow {
                    emit(available(reportOf(november)))
                    awaitCancellation()
                },
            )
            observe.script(november, flowOf(available(reportOf(november, visits = 0))))
            val vm = viewModel("2026-11")

            vm.share()

            assertTrue(exporter.exported.isEmpty())
            assertFalse(vm.now.sharing)
            assertFalse(vm.now.shareFailed)
        }

    @Test
    fun shareDoesNothingWhileTheScreenIsLoadingLockedFailedOrWithoutRecords() =
        test {
            val loading = viewModel("2026-11")
            loading.share()

            observe.emit(october, MonthlyReportResult.Locked)
            viewModel("2026-10").share()

            observe.emit(YearMonth.of(2026, 9), available(reportOf(YearMonth.of(2026, 9), visits = 0)))
            viewModel("2026-09").share()

            observe.callFailure = IllegalStateException("boom")
            val failed = viewModel("2026-08")
            assertEquals(ReportContent.Failed, failed.now.content)
            failed.share()

            assertTrue(exporter.exported.isEmpty())
        }

    @Test
    fun sharingIsTrueWhileTheExportRunsAndCallsMeanwhileAreIgnored() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")
            exporter.gate = CompletableDeferred()

            vm.share()
            assertTrue(vm.now.sharing)
            assertFalse(vm.now.canShare)
            vm.share()
            vm.share()
            assertEquals("one export at a time", 1, exporter.exported.size)
            assertEquals(1, exporter.running)

            exporter.gate!!.complete(Unit)

            assertFalse(vm.now.sharing)
            assertEquals(1, exporter.exported.size)
            assertEquals(1, exporter.returned.size)
        }

    // ------------------------------------------------------------------------------------------ criterion 5: result

    @Test
    fun aSuccessfulShareDeliversExactlyOneIntent() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")

            vm.shareIntents.test(timeout = 5.seconds) {
                vm.share()
                assertSame(exporter.returned.single(), awaitItem())
                expectNoEvents()
            }

            assertFalse(vm.now.sharing)
            assertFalse(vm.now.shareFailed)
        }

    @Test
    fun theIntentIsNotLostWhileNobodyCollectsAndIsDeliveredOnlyOnce() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")

            vm.share()

            vm.shareIntents.test(timeout = 5.seconds) {
                assertSame(exporter.returned.single(), awaitItem())
                expectNoEvents()
            }
            vm.shareIntents.test(timeout = 5.seconds) { expectNoEvents() }
        }

    @Test
    fun aFailedExportShowsTheErrorStopsSharingAndAllowsAnotherTry() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")
            for (failure in listOf(IOException("disk full"), IllegalStateException("no pdf"), SecurityException("denied"))) {
                exporter.failure = failure
                vm.shareIntents.test(timeout = 5.seconds) {
                    vm.share()
                    expectNoEvents()
                }
                assertTrue("$failure", vm.now.shareFailed)
                assertFalse("$failure", vm.now.sharing)
                assertTrue("$failure: share must be possible again", vm.now.canShare)
            }

            exporter.failure = null
            vm.shareIntents.test(timeout = 5.seconds) {
                vm.share()
                assertSame(exporter.returned.last(), awaitItem())
            }
            assertFalse(vm.now.shareFailed)
            assertEquals(4, exporter.exported.size)
        }

    @Test
    fun aFailureOfTheReadShowsTheErrorAndExportsNothing() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")
            observe.script(november, flow { throw IOException("database closed") })

            vm.shareIntents.test(timeout = 5.seconds) {
                vm.share()
                expectNoEvents()
            }

            assertTrue(vm.now.shareFailed)
            assertFalse(vm.now.sharing)
            assertTrue(exporter.exported.isEmpty())
            assertTrue(vm.now.canShare)
        }

    @Test
    fun aFailureOfTheReadCallItselfAlsoShowsTheErrorWithoutACrash() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")
            observe.callFailure = IllegalStateException("boom")

            vm.share()

            assertTrue(vm.now.shareFailed)
            assertFalse(vm.now.sharing)
            assertTrue(exporter.exported.isEmpty())
        }

    @Test
    fun dismissShareErrorClearsTheError() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")
            exporter.failure = IOException("disk full")
            vm.share()
            assertTrue(vm.now.shareFailed)

            vm.dismissShareError()

            assertFalse(vm.now.shareFailed)
            assertTrue(vm.now.content is ReportContent.Ready)
        }

    @Test
    fun aNewShareClearsTheErrorAtOnce() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")
            exporter.failure = IOException("disk full")
            vm.share()
            assertTrue(vm.now.shareFailed)
            exporter.failure = null
            exporter.gate = CompletableDeferred()

            vm.share()

            assertFalse(vm.now.shareFailed)
            assertTrue(vm.now.sharing)
        }

    @Test
    fun changingTheMonthWhileAnExportRunsNeverOpensTheShareSheetForAnotherMonth() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")
            exporter.gate = CompletableDeferred()
            vm.shareIntents.test(timeout = 5.seconds) {
                vm.share()
                assertTrue(vm.now.sharing)

                vm.previousMonth()

                assertEquals(october, vm.now.month)
                assertFalse("sharing goes back to false at once", vm.now.sharing)
                exporter.gate!!.complete(Unit)
                expectNoEvents()
            }
            assertFalse(vm.now.sharing)
            assertFalse(vm.now.shareFailed)
        }

    @Test
    fun aFailureOfTheOldMonthsExportAfterTheChangeShowsNoErrorOnTheNewMonth() =
        test {
            observe.emit(november, available(reportOf(november)))
            val vm = viewModel("2026-11")
            exporter.gate = CompletableDeferred()
            vm.share()

            vm.nextMonth()
            vm.previousMonth()
            exporter.gate!!.completeExceptionally(IOException("disk full"))

            assertFalse(vm.now.sharing)
            assertFalse(vm.now.shareFailed)
        }

    @Test
    fun aNewMonthCanBeSharedRightAfterTheChangeEvenIfTheOldExportIsStillRunning() =
        test {
            observe.emit(november, available(reportOf(november)))
            val octoberReport = reportOf(october)
            observe.emit(october, available(octoberReport))
            val vm = viewModel("2026-11")
            exporter.gate = CompletableDeferred()
            vm.share()
            vm.previousMonth()
            val second = CompletableDeferred<Unit>()
            exporter.gate = second

            vm.shareIntents.test(timeout = 5.seconds) {
                vm.share()
                assertEquals(octoberReport, exporter.exported.last())
                second.complete(Unit)
                assertSame(exporter.returned.last(), awaitItem())
                expectNoEvents()
            }
        }

    // ------------------------------------------------------------------------------------------ criterion 6: observe fails

    @Test
    fun anErrorWhenObservingShowsFailedAndNeverACrashOrEndlessLoading() =
        test {
            observe.callFailure = IllegalStateException("boom")
            val vm = viewModel("2026-11")

            assertEquals(ReportContent.Failed, vm.now.content)
            assertFalse(vm.now.canShare)
            assertEquals(november, vm.now.month)
        }

    @Test
    fun anErrorWhileCollectingShowsFailed() =
        test {
            observe.collectFailure = IOException("database closed")
            val vm = viewModel("2026-11")

            assertEquals(ReportContent.Failed, vm.now.content)
        }

    @Test
    fun anErrorAfterTheReportWasShownAlsoShowsFailed() =
        test {
            observe.script(
                november,
                flow {
                    emit(available(reportOf(november)))
                    throw IOException("database closed")
                },
            )
            val vm = viewModel("2026-11")

            assertEquals(ReportContent.Failed, vm.now.content)
        }

    @Test
    fun retryObservesTheMonthAgain() =
        test {
            observe.callFailure = IllegalStateException("boom")
            val vm = viewModel("2026-11")
            assertEquals(ReportContent.Failed, vm.now.content)

            val report = reportOf(november)
            observe.emit(november, available(report))
            observe.callFailure = null
            vm.retry()

            assertEquals(ready(report), vm.now.content)
        }

    @Test
    fun aFailedMonthDoesNotStopTheNextOneFromLoading() =
        test {
            observe.callFailure = IllegalStateException("boom")
            val vm = viewModel("2026-11")
            assertEquals(ReportContent.Failed, vm.now.content)

            observe.callFailure = null
            val report = reportOf(october)
            observe.emit(october, available(report))
            vm.previousMonth()

            assertEquals(october, vm.now.month)
            assertEquals(ready(report), vm.now.content)
        }
}
