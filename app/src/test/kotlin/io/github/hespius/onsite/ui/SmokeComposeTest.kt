package io.github.hespius.onsite.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmokeComposeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersTextUnderRobolectric() {
        composeRule.setContent { Text("Onsite") }

        composeRule.onNodeWithText("Onsite").assertExists()
    }
}
