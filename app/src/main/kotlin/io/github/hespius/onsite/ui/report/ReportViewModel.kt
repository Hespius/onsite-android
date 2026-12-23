package io.github.hespius.onsite.ui.report

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.MonthlyReportResult
import io.github.hespius.onsite.domain.port.input.ObserveMonthlyReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.YearMonth
import javax.inject.Inject

/** The month, its body, and whether next is possible, as one value: they never disagree. */
private data class Shown(
    val month: YearMonth,
    val content: ReportContent,
    val canGoNext: Boolean,
)

private data class ShareStatus(
    val sharing: Boolean = false,
    val failed: Boolean = false,
)

private data class Request(
    val month: YearMonth,
    val attempt: Int,
)

/** An Intent waiting to be started. A plain class: two of them are never equal, so one is claimed by identity. */
private class Pending(
    val intent: Intent,
)

/**
 * The monthly report screen: the month on show (kept in the [SavedStateHandle] as "yyyy-MM", never after the current
 * month, also when the clock is set back), its report, and the PDF export. One export runs at a time and changing the month
 * cancels it, and drops its Intent if that was already made.
 */
@Suppress("TooGenericExceptionCaught") // any failure of the data or of the file becomes a message, never a crash
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        private val observeMonthlyReport: ObserveMonthlyReport,
        private val exporter: ReportExporter,
        private val clock: Clock,
    ) : ViewModel() {
        private val request = MutableStateFlow(Request(initialMonth(), attempt = 0))
        private val shareStatus = MutableStateFlow(ShareStatus())
        private val pending = MutableStateFlow<Pending?>(null)
        private var shareJob: Job? = null

        /**
         * One Intent per share, delivered to one collector once. It is kept while nobody collects, claimed (taken out) at the
         * moment of delivery, and dropped when the month changes: no Intent of another month is ever handed out.
         */
        val shareIntents: Flow<Intent> =
            flow {
                pending.collect { waiting ->
                    if (waiting != null && pending.compareAndSet(waiting, null)) emit(waiting.intent)
                }
            }

        val state: StateFlow<ReportUiState> =
            combine(request.onStart { current() }.flatMapLatest { shown(it.month) }, shareStatus) { shown, share ->
                ReportUiState(shown.month, shown.content, shown.canGoNext, share.sharing, share.failed)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = ReportUiState(request.value.month, ReportContent.Loading, canGoNext = canGoNext(request.value.month)),
            )

        fun previousMonth() {
            moveTo(current().month.minusMonths(1))
        }

        fun nextMonth() {
            val month = current().month
            if (canGoNext(month)) moveTo(month.plusMonths(1))
        }

        fun retry() {
            val before = request.value
            val now = current()
            if (now === before) request.value = now.copy(attempt = now.attempt + 1)
        }

        fun dismissShareError() {
            shareStatus.value = shareStatus.value.copy(failed = false)
        }

        /** The share sheet could not be started (no app to handle it, or the system refused): the same message as a failed export. */
        fun shareNotOpened() {
            shareStatus.value = shareStatus.value.copy(failed = true)
        }

        /** Reads the report again, so the PDF is the data of this moment, and exports it. Nothing happens without records. */
        fun share() {
            val month = current().month
            if (shareStatus.value.sharing) return
            val content = state.value.content
            if (content !is ReportContent.Ready || !content.report.hasRecords || content.report.month != month) return
            shareStatus.value = ShareStatus(sharing = true)
            shareJob = viewModelScope.launch { runShare(month) }
        }

        private suspend fun runShare(month: YearMonth) {
            try {
                val intent = exportFresh(month)
                currentCoroutineContext().ensureActive() // a result that comes after a change of month is dropped
                // The status goes back before the Intent is handed over, and nothing is assigned after: a collector that
                // fails to start it reports shareNotOpened() at once, and it must not be overwritten.
                shareStatus.value = ShareStatus()
                if (intent != null) pending.value = Pending(intent)
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                shareStatus.value = ShareStatus(failed = true) // the exporter gave up by itself: this share is over, with a message
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive() // an export of another month is dropped, with its error
                shareStatus.value = ShareStatus(failed = true)
            }
        }

        private suspend fun exportFresh(month: YearMonth): Intent? {
            val result = observeMonthlyReport.observe(month).first()
            if (result !is MonthlyReportResult.Available || !result.report.hasRecords) return null
            return exporter.export(result.report)
        }

        private fun moveTo(month: YearMonth): Request {
            shareJob?.cancel()
            shareJob = null
            shareStatus.value = ShareStatus()
            pending.value = null
            savedStateHandle[MONTH_ARG] = month.toString()
            return Request(month, attempt = 0).also { request.value = it }
        }

        /** The request, after the month on show was brought back to the current month if the clock was set back behind it. */
        private fun current(): Request {
            val now = YearMonth.now(clock)
            val requested = request.value
            return if (requested.month.isAfter(now)) moveTo(now) else requested
        }

        private fun shown(month: YearMonth): Flow<Shown> =
            flow {
                emit(Shown(month, ReportContent.Loading, canGoNext(month)))
                try {
                    observeMonthlyReport.observe(month).collect { result ->
                        val content =
                            when (result) {
                                MonthlyReportResult.Locked -> ReportContent.Locked
                                is MonthlyReportResult.Available -> ReportContent.Ready(result.report)
                            }
                        emit(Shown(month, content, canGoNext(month)))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emit(Shown(month, ReportContent.Failed, canGoNext(month)))
                }
            }

        /** Read at each use: the clock can pass into a new month while the screen is open. */
        private fun canGoNext(month: YearMonth): Boolean = month.isBefore(YearMonth.now(clock))

        private fun initialMonth(): YearMonth {
            val now = YearMonth.now(clock)
            val saved = runCatching { YearMonth.parse(savedStateHandle.get<String>(MONTH_ARG)) }.getOrNull()
            return if (saved == null || saved.isAfter(now)) now else saved
        }

        companion object {
            const val MONTH_ARG = "month"
            private const val STOP_TIMEOUT_MS = 5_000L
        }
    }
