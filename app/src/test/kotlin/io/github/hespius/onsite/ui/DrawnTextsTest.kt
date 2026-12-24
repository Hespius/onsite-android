package io.github.hespius.onsite.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The control of [drawnTextsOfTheScreen]: it sees hidden texts, and [cutProblem] tells a whole one from a cut one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DrawnTextsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun textsHiddenFromScreenReadersAreSeenAndACutOneIsToldFromAWholeOne() {
        composeRule.setContent {
            Column(Modifier.testTag("sample")) {
                Text("Calendário", Modifier.clearAndSetSemantics {}, maxLines = 1)
                Text("Ajustes", Modifier.width(20.dp).clearAndSetSemantics {}, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }

        val texts = composeRule.onNodeWithTag("sample").drawnTextsOfTheScreen()

        assertEquals(listOf("Calendário", "Ajustes"), texts.map { it.text })
        assertNull(cutProblem(texts[0].text, texts[0].layout))
        assertNotNull(cutProblem(texts[1].text, texts[1].layout))
    }
}
