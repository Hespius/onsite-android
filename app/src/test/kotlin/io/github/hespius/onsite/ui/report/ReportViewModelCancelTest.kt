package io.github.hespius.onsite.ui.report

import androidx.lifecycle.SavedStateHandle
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.MonthlyReportResult
import io.github.hespius.onsite.ui.fake.FakeObserveMonthlyReport
import io.github.hespius.onsite.ui.fake.FakeReportExporter
import io.github.hespius.onsite.ui.fake.MutableClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.time.Duration.Companion.seconds

/**
 * R10, item 7 carried over from the review of R9: an exporter that throws a CancellationException by itself, while the share
 * job is still active, has given up. That share ends with sharing false and shareFailed true, never stuck on "sharing".
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportViewModelCancelTest {
    private val clock = MutableClock(Instant.parse("2026-12-16T08:00:00Z"))
    private val november = YearMonth.of(2026, 11)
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

    private fun novemberReport(): MonthlyReport =
        ReportFixtures.report(
            november,
            periods = listOf(ReportFixtures.monthPeriod(november, listOf(november.atDay(3), november.atDay(4)), base = 8)),
            detected = listOf(november.atDay(3), november.atDay(4)),
            generatedOn = LocalDate.of(2026, 12, 16),
            inProgress = false,
        )

    private fun TestScope.viewModel(): ReportViewModel {
        observe.emit(november, MonthlyReportResult.Available(novemberReport()))
        val vm = ReportViewModel(SavedStateHandle(mapOf(ReportViewModel.MONTH_ARG to "2026-11")), observe, exporter, clock)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    @Test
    fun anExporterThatCancelsItselfEndsTheShareWithTheErrorAndNotSharing() =
        test {
            val vm = viewModel()
            exporter.failure = CancellationException("the exporter gave up")

            vm.share()

            assertFalse("sharing must end", vm.state.value.sharing)
            assertTrue("the share must report the failure", vm.state.value.shareFailed)
            assertEquals(1, exporter.exported.size)
        }

    @Test
    fun anExporterThatCancelsItselfAfterWaitingEndsTheShareWithTheError() =
        test {
            val vm = viewModel()
            val gate = CompletableDeferred<Unit>()
            exporter.gate = gate
            exporter.failure = CancellationException("the exporter gave up")

            vm.share()
            assertTrue(vm.state.value.sharing)
            gate.complete(Unit)

            assertFalse(vm.state.value.sharing)
            assertTrue(vm.state.value.shareFailed)
        }

    @Test
    fun shareWorksAgainAfterAnExporterCancelledItself() =
        test {
            val vm = viewModel()
            exporter.failure = CancellationException("the exporter gave up")
            vm.share()
            exporter.failure = null

            vm.share()

            assertFalse(vm.state.value.sharing)
            assertFalse("a new share clears the error", vm.state.value.shareFailed)
            assertEquals(2, exporter.exported.size)
            assertEquals(1, exporter.returned.size)
        }
}
