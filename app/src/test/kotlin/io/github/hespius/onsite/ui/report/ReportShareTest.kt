package io.github.hespius.onsite.ui.report

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.time.YearMonth
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** R8: the report file lives only in cache/reports, and it is shared read-only through a private FileProvider. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportShareTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val november = YearMonth.of(2026, 11)
    private val ioThread = Executors.newSingleThreadExecutor { Thread(it, "report-io-test") }
    private val io: CoroutineDispatcher = ioThread.asCoroutineDispatcher()
    private val reports = File(context.cacheDir, "reports")
    private val sentinel = File(context.cacheDir, "outside-reports.txt")

    @Before
    fun setUp() {
        reports.deleteRecursively()
        sentinel.writeText("keep")
    }

    @After
    fun tearDown() {
        ioThread.shutdownNow()
        reports.deleteRecursively()
        sentinel.delete()
    }

    private fun share(dispatcher: CoroutineDispatcher = io) = ReportShare(context, dispatcher)

    private fun writeNovember(content: String = "%PDF-fake") =
        runBlocking { share().writeReport(november) { it.write(content.toByteArray()) } }

    private fun provider(): ProviderInfo? {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PROVIDERS)
        return info.providers?.firstOrNull { it.name == "androidx.core.content.FileProvider" }
    }

    // Criterion 1
    @Test
    fun theReportIsWrittenInsideTheReportsFolderOfTheCache() {
        val file = writeNovember("%PDF-abc")
        assertEquals(reports.canonicalFile, file.canonicalFile.parentFile)
        assertEquals("%PDF-abc", file.readText())
    }

    @Test
    fun olderReportsAreDeletedBeforeTheNewOneIsWritten() {
        reports.mkdirs()
        val old = File(reports, "onsite-2026-10.pdf").apply { writeText("old") }
        val older = File(reports, "onsite-2026-09.pdf").apply { writeText("older") }
        val file = writeNovember()
        assertFalse(old.exists())
        assertFalse(older.exists())
        assertEquals(listOf(file.name), reports.list()!!.toList())
    }

    @Test
    fun filesOutsideTheReportsFolderAreLeftAlone() {
        writeNovember()
        assertTrue(sentinel.exists())
        assertEquals("keep", sentinel.readText())
    }

    @Test
    fun writingTheSameMonthTwiceKeepsOnlyTheLatestContent() {
        writeNovember("first")
        val file = writeNovember("second")
        assertEquals("second", file.readText())
        assertEquals(1, reports.list()!!.size)
    }

    // Criterion 2
    @Test
    fun theFileNameHasTheAppAndTheMonthOnly() {
        assertEquals("onsite-2026-11.pdf", ReportShare.fileName(november))
        assertEquals("onsite-2026-01.pdf", ReportShare.fileName(YearMonth.of(2026, 1)))
        assertEquals("onsite-2026-11.pdf", writeNovember().name)
    }

    @Test
    fun theFileNameUsesOnlySafeCharacters() {
        assertTrue(ReportShare.fileName(november).matches(Regex("[a-z0-9._-]+")))
    }

    // Criterion 3
    private val pdfUri = Uri.parse("content://${context.packageName}.reports/reports/onsite-2026-11.pdf")

    @Test
    fun theShareIntentIsAChooserAroundSendOfAPdf() {
        val chooser = share().shareIntent(pdfUri)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertNotNull(send)
        assertEquals(Intent.ACTION_SEND, send!!.action)
        assertEquals("application/pdf", send.type)
    }

    @Test
    fun theShareIntentCarriesTheUriInStreamAndClipData() {
        val send = sendOf(share().shareIntent(pdfUri))
        assertEquals(pdfUri, send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertNotNull(send.clipData)
        assertEquals(pdfUri, send.clipData!!.getItemAt(0).uri)
    }

    @Test
    fun theShareIntentCarriesAContentUriOfTheProviderInStreamAndClipData() {
        assumeTrue("androidx FileProvider compares paths with '/'", File.separatorChar == '/')
        // attachInfo clears FileProvider's static path cache, which can outlive a test.
        Robolectric.buildContentProvider(FileProvider::class.java).create(provider()!!)
        val file = writeNovember("%PDF-shared")
        val send = sendOf(share().shareIntent(file))
        val uri = send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        assertNotNull(uri)
        assertEquals("content", uri!!.scheme)
        assertEquals(provider()?.authority, uri.authority)
        assertNotNull(send.clipData)
        assertEquals(uri, send.clipData!!.getItemAt(0).uri)
        val read = context.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
        assertEquals("%PDF-shared", read)
    }

    @Test
    fun theShareIntentGrantsReadOnlyAndNeverWriteOrPersistable() {
        val chooser = share().shareIntent(pdfUri)
        for (intent in listOf(sendOf(chooser), chooser)) {
            val flags = intent.flags
            assertTrue("read grant missing", flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertEquals("write grant", 0, flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            assertEquals("persistable", 0, flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            assertEquals("prefix", 0, flags and Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        }
    }

    // Criterion 4
    @Test
    fun theProviderIsDeclaredPrivateWithUriGrants() {
        val info = provider()
        assertNotNull("androidx.core.content.FileProvider is not declared in the merged manifest", info)
        assertFalse("provider must not be exported", info!!.exported)
        assertTrue("grantUriPermissions must be true", info.grantUriPermissions)
    }

    @Test
    fun theProviderAuthorityDerivesFromTheApplicationId() {
        val info = provider()
        assertNotNull("androidx.core.content.FileProvider is not declared in the merged manifest", info)
        assertTrue(info!!.authority, info.authority.startsWith("${context.packageName}."))
        assertNotEquals(context.packageName, info.authority)
        assertEquals("${context.packageName}.reports", info.authority)
    }

    @Test
    fun reportPathsExposesOnlyTheReportsFolderOfTheCache() {
        val id = context.resources.getIdentifier("report_paths", "xml", context.packageName)
        assertNotEquals("res/xml/report_paths.xml is missing", 0, id)
        val parser = context.resources.getXml(id)
        val entries = mutableListOf<Triple<String, String?, String?>>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name != "paths") {
                entries += Triple(parser.name, parser.getAttributeValue(null, "path"), parser.getAttributeValue(null, "name"))
            }
        }
        assertEquals(1, entries.size)
        assertEquals("cache-path", entries[0].first)
        assertEquals("reports", entries[0].second?.trim('/'))
    }

    // Criterion 5
    @Test
    fun aFailingWriterLeavesNoPartialFileAndTheErrorReachesTheCaller() {
        val boom = IOException("disk full")
        val thrown =
            try {
                runBlocking {
                    share().writeReport(november) {
                        it.write("%PDF-half".toByteArray())
                        throw boom
                    }
                }
                null
            } catch (e: IOException) {
                e
            }
        assertNotNull("the error must reach the caller", thrown)
        // withContext may rethrow a copy of the exception: the class and message match, the original is in the chain.
        assertEquals(IOException::class.java, thrown!!.javaClass)
        assertEquals("disk full", thrown.message)
        assertTrue(generateSequence<Throwable>(thrown) { it.cause }.any { it === boom })
        assertTrue(reports.listFiles().orEmpty().isEmpty())
        assertTrue(sentinel.exists())
    }

    @Test
    fun aCancelledWriterLeavesNoPartialFileAndTheCancellationReachesTheCaller() {
        val thrown =
            try {
                runBlocking {
                    share().writeReport(november) {
                        it.write("%PDF-half".toByteArray())
                        throw CancellationException("cancelled")
                    }
                }
                null
            } catch (e: CancellationException) {
                e
            }
        assertNotNull("the cancellation must reach the caller", thrown)
        assertTrue(reports.listFiles().orEmpty().isEmpty())
        assertTrue(sentinel.exists())
    }

    @Test
    fun aFailingWriterStillDeletesOlderReportsButKeepsNothingNew() {
        reports.mkdirs()
        val older = File(reports, "onsite-2026-10.pdf").apply { writeText("old") }
        try {
            runBlocking { share().writeReport(november) { error("boom") } }
            fail("the error must reach the caller")
        } catch (expected: IllegalStateException) {
            assertEquals("boom", expected.message)
        }
        assertFalse(older.exists())
        assertFalse(File(reports, "onsite-2026-11.pdf").exists())
    }

    @Test
    fun theWriterRunsOnTheInjectedDispatcherNotOnTheCallingThread() {
        var writerThread: Thread? = null
        val worker = ioThread.submit(Callable { Thread.currentThread() }).get()
        runBlocking { share().writeReport(november) { writerThread = Thread.currentThread() } }
        assertSame(worker, writerThread)
        assertNotSame(Thread.currentThread(), writerThread)
    }

    @Test
    fun overlappingReportsFromTwoInstancesNeverWriteAtTheSameTime() {
        val otherThread = Executors.newSingleThreadExecutor { Thread(it, "report-io-test-2") }
        try {
            val firstStarted = CountDownLatch(1)
            val secondStarted = CountDownLatch(1)
            val firstFileIntact = AtomicBoolean(false)
            val overlapped = AtomicBoolean(false)
            runBlocking {
                val first =
                    async(Dispatchers.Default) {
                        share().writeReport(YearMonth.of(2026, 10)) {
                            it.write("first".toByteArray())
                            it.flush()
                            firstStarted.countDown()
                            // A bounded wait, not a sleep: it ends at once if the second writer ever starts.
                            overlapped.set(secondStarted.await(500, TimeUnit.MILLISECONDS))
                            firstFileIntact.set(File(reports, "onsite-2026-10.pdf").exists())
                        }
                    }
                assertTrue("the first writer never started", firstStarted.await(10, TimeUnit.SECONDS))
                val second =
                    async(Dispatchers.Default) {
                        ReportShare(context, otherThread.asCoroutineDispatcher()).writeReport(november) {
                            secondStarted.countDown()
                            it.write("second".toByteArray())
                        }
                    }
                first.await()
                second.await()
            }
            assertFalse("the second writer started while the first was writing", overlapped.get())
            assertTrue("the first file was deleted while it was being written", firstFileIntact.get())
            assertEquals(listOf("onsite-2026-11.pdf"), reports.list()!!.toList())
        } finally {
            otherThread.shutdownNow()
        }
    }

    @Test
    fun theWriterDoesNotRunUntilTheInjectedDispatcherIsAllowedToRun() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            var ran = false
            val job = launch(dispatcher) { share(dispatcher).writeReport(november) { ran = true } }
            assertFalse(ran)
            testScheduler.advanceUntilIdle()
            job.join()
            assertTrue(ran)
        }

    // Criterion 6
    @Test
    fun theMergedManifestAddsNoPermissionBeyondTheOnesAlreadyThere() {
        @Suppress("DEPRECATION")
        val requested =
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
                .orEmpty()
                .toSet()
        assertEquals(baselinePermissions(), requested)
        assertFalse(requested.contains("android.permission.INTERNET"))
    }

    private fun sendOf(chooser: Intent): Intent =
        chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!

    /** Measured on the merged manifest of base 6345ae8; the last one is AndroidX's own signature-level permission. */
    private fun baselinePermissions(): Set<String> =
        setOf(
            "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.WAKE_LOCK",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.FOREGROUND_SERVICE",
            "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
}
