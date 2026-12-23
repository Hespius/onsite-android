package io.github.hespius.onsite.ui.fake

import android.content.Intent
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.ui.report.ReportExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred

/**
 * In-memory fake of [ReportExporter]. [export] records the report it got and answers with a new Intent each time.
 *
 * - [failure]: thrown by every export, after the gate.
 * - [gate]: while set and not completed, an export waits for it. Complete it to let the export finish, or complete it
 *   exceptionally to make the waiting export fail. Create it before the call to [export].
 * - [cancelled] counts exports that were cancelled while they waited; [running] counts exports that have started and not ended.
 */
class FakeReportExporter : ReportExporter {
    val exported = mutableListOf<MonthlyReport>()
    val returned = mutableListOf<Intent>()
    var failure: Throwable? = null
    var gate: CompletableDeferred<Unit>? = null
    var cancelled = 0
        private set
    var running = 0
        private set

    override suspend fun export(report: MonthlyReport): Intent {
        exported += report
        running++
        try {
            gate?.await()
            failure?.let { throw it }
            return Intent(ACTION).putExtra("call", exported.size).also { returned += it }
        } catch (e: CancellationException) {
            cancelled++
            throw e
        } finally {
            running--
        }
    }

    companion object {
        const val ACTION = "io.github.hespius.onsite.test.SHARE_REPORT"
    }
}
