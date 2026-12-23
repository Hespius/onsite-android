package io.github.hespius.onsite.ui.report

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * R9: PdfReportExporter(pdf, share) writes the report's PDF with share.writeReport(report.month) { pdf.write(report, it) } and
 * answers share.shareIntent(file). No seam: the real ReportPdf and ReportShare run. Robolectric 4.18 has no working PdfDocument, so
 * the test that needs a real PDF is skipped there by assumption (as in ReportPdfWriteTest); the failure test runs everywhere,
 * because the cache folder fails before the PDF is drawn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfReportExporterTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val reports = File(context.cacheDir, "reports")
    private val exporter = PdfReportExporter(ReportPdf(context), ReportShare(context))

    @Before
    fun setUp() {
        reports.deleteRecursively()
    }

    @After
    fun tearDown() {
        reports.deleteRecursively()
    }

    private fun pdfDocumentWorks(): Boolean =
        try {
            val document = PdfDocument()
            try {
                document.finishPage(document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create()))
                document.writeTo(ByteArrayOutputStream())
                true
            } finally {
                document.close()
            }
        } catch (_: Throwable) {
            false
        }

    @Test
    fun aFileSystemErrorReachesTheCallerAndNoIntentIsMade() {
        // cache/reports is a regular file, so the folder cannot be created and the PDF cannot be written.
        assertTrue(reports.createNewFile())

        var intent: Intent? = null
        try {
            intent = runBlocking { exporter.export(ReportFixtures.monthlyReached) }
            fail("the IOException must reach the caller")
        } catch (_: IOException) {
            // expected
        }
        assertEquals(null, intent)
    }

    @Test
    fun exportWritesThePdfOfTheMonthInTheCacheAndReturnsAChooserForIt() {
        assumeTrue("PdfDocument is not supported by this Robolectric runtime", pdfDocumentWorks())
        assumeTrue("androidx FileProvider compares paths with '/'", File.separatorChar == '/')
        @Suppress("DEPRECATION")
        val provider =
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_PROVIDERS)
                .providers
                ?.firstOrNull { it.name == "androidx.core.content.FileProvider" }
        Robolectric.buildContentProvider(FileProvider::class.java).create(provider!!)

        val chooser = runBlocking { exporter.export(ReportFixtures.monthlyReached) }

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertNotNull(send)
        assertEquals("application/pdf", send!!.type)
        val uri = send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        assertTrue("the Uri names the month: $uri", uri.toString().endsWith("onsite-2026-11.pdf"))
        val file = File(reports, "onsite-2026-11.pdf")
        assertEquals(listOf(file.name), reports.list()!!.toList())
        assertEquals("%PDF", file.readBytes().copyOf(4).toString(Charsets.ISO_8859_1))
    }
}
