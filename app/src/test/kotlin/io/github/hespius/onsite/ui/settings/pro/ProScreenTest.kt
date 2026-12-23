package io.github.hespius.onsite.ui.settings.pro

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.ProFeature
import io.github.hespius.onsite.ui.cutProblem
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.pro:
 *  - `@Composable fun ProScreen(onBack: () -> Unit)` stateless, inside SubScreenScaffold.
 *  - One node per [ProFeature] with testTag `pro_feature_<ENTRY NAME>` (e.g. pro_feature_MONTH_WIDGET) holding a title
 *    (heading) and one description line, merged into one node.
 *  - Strings in values and values-pt (strings_pro.xml), per feature, keys derived from the entry name in lower case:
 *    `pro_feature_<entry>_title` and `pro_feature_<entry>_description` (e.g. pro_feature_month_widget_title);
 *    plus `pro_title` ("Onsite Pro") and `pro_not_on_sale` (English contains "not on sale yet", Portuguese "à venda").
 *  - No price and no purchase action: the only clickable node is the back arrow.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class ProScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun tag(feature: ProFeature) = "pro_feature_${feature.name}"

    private fun resId(
        name: String,
        ctx: Context = context,
    ): Int = ctx.resources.getIdentifier(name, "string", ctx.packageName).also { assertTrue("missing string $name", it != 0) }

    private fun text(
        key: String,
        language: String? = null,
    ): String {
        val ctx =
            if (language == null) {
                context
            } else {
                val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
                context.createConfigurationContext(config)
            }
        return ctx.getString(resId(key, ctx))
    }

    private fun title(
        feature: ProFeature,
        language: String? = null,
    ) = text("pro_feature_${feature.name.lowercase()}_title", language)

    private fun description(
        feature: ProFeature,
        language: String? = null,
    ) = text("pro_feature_${feature.name.lowercase()}_description", language)

    private fun show(
        fontScale: Float? = null,
        onBack: () -> Unit = {},
    ) = composeRule.setContent {
        OnsiteTheme {
            if (fontScale == null) {
                ProScreen(onBack)
            } else {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) { ProScreen(onBack) }
            }
        }
    }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun listsEveryProFeatureWithItsTitleAndDescription() {
        show()

        ProFeature.entries.forEach { feature ->
            composeRule.onNodeWithTag(tag(feature)).performScrollTo().assertIsDisplayed()
            composeRule.onNode(hasText(title(feature)).and(hasAnyAncestor(hasTestTag(tag(feature)))), useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNode(hasText(description(feature)).and(hasAnyAncestor(hasTestTag(tag(feature)))), useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun everyFeatureHasDistinctNonBlankEnglishAndPortugueseTexts() {
        val texts =
            ProFeature.entries.flatMap { feature ->
                listOf(title(feature, "en"), description(feature, "en"), title(feature, "pt"), description(feature, "pt"))
            }

        texts.forEach { assertTrue(it.isNotBlank()) }
        assertEquals(texts.size, texts.toSet().size)
        ProFeature.entries.forEach { feature ->
            assertNotEquals(title(feature, "en"), title(feature, "pt"))
            assertNotEquals(description(feature, "en"), description(feature, "pt"))
        }
    }

    @Test
    fun theScreenTitleIsOnsiteProAndIsAHeading() {
        show()

        composeRule.onNode(hasText("Onsite Pro").and(isHeading)).assertIsDisplayed()
    }

    @Test
    fun monthlyReportHasItsEnglishAndPortugueseTexts() {
        val feature = ProFeature.MONTHLY_REPORT

        assertEquals("Monthly report", title(feature, "en"))
        assertEquals("Make a one-page PDF with the month's visits to send to HR or your manager.", description(feature, "en"))
        assertEquals("Relatório do mês", title(feature, "pt"))
        assertEquals("Gere um PDF de uma página com as idas do mês para enviar ao RH ou ao gestor.", description(feature, "pt"))
    }

    @Test
    fun monthlyReportIsListedWithTitleAndDescription() {
        show()

        composeRule.onNodeWithTag(tag(ProFeature.MONTHLY_REPORT)).performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Monthly report").and(isHeading), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Make a one-page PDF", substring = true), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "pt-w411dp-h891dp")
    fun monthlyReportIsListedInPortuguese() {
        show()

        composeRule.onNodeWithTag(tag(ProFeature.MONTHLY_REPORT)).performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Relatório do mês").and(isHeading), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Gere um PDF de uma página", substring = true), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun eachFeatureTitleIsAHeading() {
        show()

        ProFeature.entries.forEach { feature ->
            composeRule.onNode(hasText(title(feature)).and(isHeading), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun sayPlainlyThatProIsNotOnSaleYet() {
        show()

        composeRule.onNode(hasText("not on sale yet", substring = true, ignoreCase = true)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun hasNoPriceAndNoPurchaseWords() {
        show()

        listOf("$", "€", "R$", "/month", "/year", "buy", "purchase", "subscribe", "upgrade", "trial").forEach {
            composeRule.onAllNodesWithText(it, substring = true, ignoreCase = true, useUnmergedTree = true).assertCountEquals(0)
        }
        ProFeature.entries.forEach { feature ->
            assertFalse((title(feature) + description(feature)).any { it.isDigit() })
        }
    }

    @Test
    fun hasNoPurchaseButtonTheOnlyActionIsBack() {
        show()

        composeRule.onAllNodes(hasClickAction()).assertCountEquals(1)
        composeRule.onNodeWithContentDescription("Back").assertHasClickAction()
    }

    @Test
    fun backArrowCallsOnBackOnce() {
        var backs = 0
        show(onBack = { backs++ })

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun backArrowIsAtLeast48dp() {
        show()

        composeRule.onNodeWithContentDescription("Back").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun featureRowsAreAtLeast48dpTall() {
        show()

        ProFeature.entries.forEach { composeRule.onNodeWithTag(tag(it)).performScrollTo().assertHeightIsAtLeast(48.dp) }
    }

    @Test
    @Config(sdk = [34], qualifiers = "pt-w411dp-h891dp")
    fun listsEveryFeatureInPortuguese() {
        show()

        ProFeature.entries.forEach { feature ->
            composeRule.onNodeWithTag(tag(feature)).performScrollTo().assertIsDisplayed()
            composeRule.onNode(hasText(title(feature, "pt")).and(hasAnyAncestor(hasTestTag(tag(feature)))), useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNode(hasText(description(feature, "pt")).and(hasAnyAncestor(hasTestTag(tag(feature)))), useUnmergedTree = true).assertIsDisplayed()
        }
        composeRule.onNode(hasText("à venda", substring = true, ignoreCase = true)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Voltar").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h568dp")
    fun everythingIsReachableAndUncutAtFontScale13OnANarrowScreen() = checkUncut("en")

    @Test
    @Config(sdk = [34], qualifiers = "pt-w320dp-h568dp")
    fun everythingIsReachableAndUncutAtFontScale13OnANarrowScreenInPortuguese() = checkUncut("pt")

    private fun checkUncut(language: String) {
        show(fontScale = 1.3f)
        val rootWidth = composeRule.onRoot().getBoundsInRoot().right

        ProFeature.entries.forEach { feature ->
            composeRule.onNodeWithTag(tag(feature)).performScrollTo().assertIsDisplayed()
            val bounds = composeRule.onNodeWithTag(tag(feature)).getBoundsInRoot()
            assertTrue("${feature.name} spills past the screen width", bounds.left >= 0.dp && bounds.right <= rootWidth)
            listOf(title(feature, language), description(feature, language)).forEach { shown ->
                val node = composeRule.onNode(hasText(shown).and(hasAnyAncestor(hasTestTag(tag(feature)))), useUnmergedTree = true).performScrollTo()
                val layout = mutableListOf<TextLayoutResult>()
                node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layout)
                assertTrue("text of ${feature.name} not measured", layout.isNotEmpty())
                assertNull("text of ${feature.name} is cut", cutProblem(shown, layout.first()))
            }
        }
        composeRule.onNode(hasText(if (language == "pt") "à venda" else "not on sale yet", substring = true, ignoreCase = true))
            .performScrollTo()
            .assertIsDisplayed()
    }
}
