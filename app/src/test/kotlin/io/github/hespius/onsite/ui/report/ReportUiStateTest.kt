package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.domain.model.MonthlyReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/**
 * R9 criterion 4: what ReportUiState.canShare means. Target API (package io.github.hespius.onsite.ui.report):
 *
 *  sealed interface ReportContent { data object Loading; data object Locked; data object Failed; data class Ready(val report: MonthlyReport) }
 *  data class ReportUiState(val month: YearMonth, val content: ReportContent, val canGoNext: Boolean,
 *                           val sharing: Boolean = false, val shareFailed: Boolean = false) { val canShare: Boolean }
 */
class ReportUiStateTest {
    private val november = YearMonth.of(2026, 11)

    private fun state(
        content: ReportContent,
        sharing: Boolean = false,
        shareFailed: Boolean = false,
    ) = ReportUiState(november, content, canGoNext = true, sharing = sharing, shareFailed = shareFailed)

    private val withRecords: MonthlyReport = ReportFixtures.monthlyReached
    private val withoutRecords: MonthlyReport = ReportFixtures.noRecords.copy(month = november)

    @Test
    fun aReadyReportWithRecordsCanBeShared() {
        assertTrue(state(ReportContent.Ready(withRecords)).canShare)
    }

    @Test
    fun aReadyReportWithoutRecordsCannotBeShared() {
        assertTrue(withoutRecords.holidays.isNotEmpty()) // holidays alone are not records
        assertFalse(state(ReportContent.Ready(withoutRecords)).canShare)
    }

    @Test
    fun nothingCanBeSharedWhileLoadingLockedOrFailed() {
        assertFalse(state(ReportContent.Loading).canShare)
        assertFalse(state(ReportContent.Locked).canShare)
        assertFalse(state(ReportContent.Failed).canShare)
    }

    @Test
    fun nothingCanBeSharedWhileAnExportRuns() {
        assertFalse(state(ReportContent.Ready(withRecords), sharing = true).canShare)
    }

    @Test
    fun aFailedShareDoesNotStopTheNextOne() {
        assertTrue(state(ReportContent.Ready(withRecords), shareFailed = true).canShare)
    }

    @Test
    fun sharingAndShareFailedStartOff() {
        val fresh = ReportUiState(november, ReportContent.Loading, canGoNext = false)
        assertFalse(fresh.sharing)
        assertFalse(fresh.shareFailed)
        assertEquals(november, fresh.month)
    }
}
