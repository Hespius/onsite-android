package io.github.hespius.onsite.ui.report

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.MonthlyReport
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.annotation.Config
import java.util.Locale

/** R7: what the PDF tests share: the language of a page, how it is laid out and which texts it must show. */
internal abstract class ReportPdfTestBase {
    protected enum class Lang(
        val locale: Locale,
    ) {
        PT(Locale.Builder().setLanguage("pt").setRegion("BR").build()),
        EN(Locale.US),
    }

    /** What a page must show. [exact]: a PlacedText with exactly this text. [joined]: the page text, lines joined by a space, contains it. */
    protected class Expect(
        val exact: List<String> = emptyList(),
        val joined: List<String> = emptyList(),
        val absent: List<String> = emptyList(),
    )

    private lateinit var savedLocale: Locale

    @Before
    fun rememberLocale() {
        savedLocale = Locale.getDefault()
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(savedLocale)
    }

    protected fun context(
        lang: Lang,
        fontScale: Float = 1f,
        night: Boolean = false,
        densityDpi: Int? = null,
    ): Context {
        Locale.setDefault(lang.locale)
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config =
            Configuration(base.resources.configuration).apply {
                setLocale(lang.locale)
                this.fontScale = fontScale
                val nightBits = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightBits
                densityDpi?.let { this.densityDpi = it }
            }
        return base.createConfigurationContext(config)
    }

    protected fun page(
        report: MonthlyReport,
        lang: Lang,
        fontScale: Float = 1f,
        night: Boolean = false,
        densityDpi: Int? = null,
    ): ReportPage = ReportPdf(context(lang, fontScale, night, densityDpi)).page(report)

    protected fun ReportPage.lines() = texts.map { it.text }

    protected fun ReportPage.dump() = texts.joinToString("\n") { "  '${it.text}' ${it.bounds}" }

    protected fun ReportPage.joined() = lines().joinToString(" ")

    protected fun bitmapOf(page: ReportPage): Bitmap {
        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        page.draw(Canvas(bitmap))
        return bitmap
    }

    protected fun check(
        report: MonthlyReport,
        lang: Lang,
        expect: Expect,
    ) {
        val page = page(report, lang)
        val lines = page.lines()
        for (text in expect.exact) assertTrue("[$lang] no text '$text' in\n${page.dump()}", text in lines)
        for (text in expect.joined) assertTrue("[$lang] page has no '$text' in\n${page.dump()}", text in page.joined())
        for (text in expect.absent) assertFalse("[$lang] page must not show '$text'", text in page.joined())
    }

    protected fun check(
        report: MonthlyReport,
        pt: Expect,
        en: Expect,
    ) {
        check(report, Lang.PT, pt)
        check(report, Lang.EN, en)
    }
}
