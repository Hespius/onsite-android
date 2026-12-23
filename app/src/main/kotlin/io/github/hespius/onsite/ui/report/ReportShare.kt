package io.github.hespius.onsite.ui.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.time.YearMonth
import java.util.Locale

/**
 * Writes the monthly report PDF in the cache and builds the share sheet Intent. The file is only ever
 * in `cache/reports`, which the system may clear, and is shared through a private FileProvider.
 */
class ReportShare(
    private val context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Deletes older reports, then writes [month]'s PDF through [writer] on [io]. A failing writer leaves no file and rethrows. */
    suspend fun writeReport(
        month: YearMonth,
        writer: (OutputStream) -> Unit,
    ): File =
        withContext(io) {
            // One write at a time, across instances: a second call must not delete or truncate the first one's file.
            lock.withLock {
                val dir = File(context.cacheDir, REPORTS_DIR)
                dir.listFiles()?.forEach { it.delete() }
                dir.mkdirs()
                val file = File(dir, fileName(month))
                var done = false
                try {
                    file.outputStream().use(writer)
                    done = true
                } finally {
                    // On error the partial file is deleted. If the job is cancelled while the writer runs, the writer
                    // finishes and a complete file may stay in the cache until the next report; a partial one never does.
                    if (!done) file.delete()
                }
                file
            }
        }

    /** ACTION_SEND wrapped in a chooser for [file], read-only grant. */
    fun shareIntent(file: File): Intent = shareIntent(FileProvider.getUriForFile(context, "${context.packageName}.reports", file))

    internal fun shareIntent(uri: Uri): Intent {
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        return Intent.createChooser(send, null).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    companion object {
        private const val REPORTS_DIR = "reports"
        private val lock = Mutex()

        /** For example onsite-2026-11.pdf. Locale.ROOT keeps the digits ASCII whatever the phone's language. */
        fun fileName(month: YearMonth): String = String.format(Locale.ROOT, "onsite-%04d-%02d.pdf", month.year, month.monthValue)
    }
}
