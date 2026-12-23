package io.github.hespius.onsite.ui.report

import android.graphics.pdf.PdfDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

/** R7: write puts the page in a PDF file. Robolectric has no PdfDocument, so these are skipped there by assumption. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal class ReportPdfWriteTest : ReportPdfTestBase() {
    // ---------------------------------------------------------------------------------------------- write

    private fun pdfDocumentWorks(): Boolean =
        try {
            val document = PdfDocument()
            try {
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
                document.finishPage(page)
                document.writeTo(ByteArrayOutputStream())
                true
            } finally {
                document.close()
            }
        } catch (_: Throwable) {
            false
        }

    // Robolectric 4.18's PdfDocument throws "document is closed!" on startPage (no native document), so the three write tests
    // are skipped there by assumption. They run on a runtime where PdfDocument works.
    private fun assumePdfDocumentWorks() = assumeTrue("PdfDocument is not supported by this Robolectric runtime", pdfDocumentWorks())

    @Test
    fun writeProducesAPdfFile() {
        assumePdfDocumentWorks()
        val out = ByteArrayOutputStream()
        ReportPdf(context(Lang.PT)).write(ReportFixtures.monthlyReached, out)
        val bytes = out.toByteArray()
        assertEquals("%PDF", String(bytes, 0, minOf(4, bytes.size), Charsets.ISO_8859_1))
        assertTrue("the PDF has no page", String(bytes, Charsets.ISO_8859_1).contains("/Type /Page"))
    }

    @Test
    fun writeDoesNotCloseTheStreamItDoesNotOwn() {
        assumePdfDocumentWorks()
        var closed = false
        val out =
            object : ByteArrayOutputStream() {
                override fun close() {
                    closed = true
                    super.close()
                }
            }
        ReportPdf(context(Lang.PT)).write(ReportFixtures.monthlyReached, out)
        assertFalse("write closed the caller's stream", closed)
        assertTrue(out.size() > 0)
    }

    @Test
    fun writeLetsAFailingStreamErrorReachTheCaller() {
        assumePdfDocumentWorks()
        val boom = IOException("disk full")
        val out =
            object : OutputStream() {
                override fun write(b: Int) = throw boom

                override fun write(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ) = throw boom
            }
        try {
            ReportPdf(context(Lang.PT)).write(ReportFixtures.monthlyReached, out)
            fail("the IOException must reach the caller")
        } catch (e: IOException) {
            assertEquals("disk full", e.message)
        }
    }
}
