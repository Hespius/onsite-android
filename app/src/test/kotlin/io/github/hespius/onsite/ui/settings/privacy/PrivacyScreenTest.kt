package io.github.hespius.onsite.ui.settings.privacy

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates): `@Composable fun PrivacyScreen(onBack: () -> Unit)` in
 * io.github.hespius.onsite.ui.settings.privacy, inside SubScreenScaffold. English copy must contain the
 * phrases "no internet" and "no backup" (case-insensitive, in any text node).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(onBack: () -> Unit = {}) = composeRule.setContent { OnsiteTheme { PrivacyScreen(onBack) } }

    @Test
    fun explainsThereIsNoInternetAccess() {
        show()

        composeRule.onNode(hasText("no internet", substring = true, ignoreCase = true)).assertIsDisplayed()
    }

    @Test
    fun explainsThereIsNoBackup() {
        show()

        composeRule.onNode(hasText("no backup", substring = true, ignoreCase = true)).assertIsDisplayed()
    }

    @Test
    fun backArrowCallsOnBack() {
        var backs = 0
        show { backs++ }

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }
}
