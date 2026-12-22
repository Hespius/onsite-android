package io.github.hespius.onsite.ui.settings.appearance

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.ui.cutProblem
import io.github.hespius.onsite.ui.textLayout
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertNotNull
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
 * The locked company color item must be whole on the narrowest screen at font scale 1.3, in both languages
 * (native graphics measure real text). Strings: `appearance_company` (title) and `appearance_company_locked_hint`
 * (one line saying the color is part of Onsite Pro), in values and values-pt.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h568dp")
class AppearanceCompanyLockedFitTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun string(
        key: String,
        language: String,
    ): String {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
        val ctx = context.createConfigurationContext(config)
        val id = ctx.resources.getIdentifier(key, "string", ctx.packageName)
        assertTrue("missing string $key", id != 0)
        return ctx.getString(id)
    }

    private fun check(language: String) {
        composeRule.setContent {
            OnsiteTheme {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, 1.3f)) {
                    AppearanceScreen(AppearanceUiState(companyColorLocked = true), AppearanceCallbacks(), onBack = {}, wallpaperSupported = true)
                }
            }
        }
        val rootWidth = composeRule.onRoot().getBoundsInRoot().right
        val item = composeRule.onNodeWithTag("appearance_company_locked").performScrollTo()
        item.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        val bounds = item.getBoundsInRoot()
        assertTrue("the locked item spills past the screen width", bounds.left >= 0.dp && bounds.right <= rootWidth)
        listOf(string("appearance_company", language), string("appearance_company_locked_hint", language)).forEach { shown ->
            val node =
                composeRule
                    .onNode(hasText(shown).and(hasAnyAncestor(hasTestTag("appearance_company_locked"))), useUnmergedTree = true)
                    .performScrollTo()
            val layout = node.textLayout()
            assertNotNull("text '$shown' not measured", layout)
            assertNull("text of the locked item is cut", cutProblem(shown, layout!!))
        }
    }

    @Test
    fun theLockedItemIsWholeAtFontScale13OnANarrowScreen() = check("en")

    @Test
    @Config(sdk = [34], qualifiers = "pt-w320dp-h568dp")
    fun theLockedItemIsWholeAtFontScale13OnANarrowScreenInPortuguese() = check("pt")
}
