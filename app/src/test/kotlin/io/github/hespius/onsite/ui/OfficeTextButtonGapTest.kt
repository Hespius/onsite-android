package io.github.hespius.onsite.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.settings.office.LocatingStatus
import io.github.hespius.onsite.ui.settings.office.OfficeCallbacks
import io.github.hespius.onsite.ui.settings.office.OfficeScreen
import io.github.hespius.onsite.ui.settings.office.OfficeUiState
import io.github.hespius.onsite.ui.setup.SetupCallbacks
import io.github.hespius.onsite.ui.setup.SetupScreen
import io.github.hespius.onsite.ui.setup.SetupUiState
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/**
 * Office step of Setup and Settings > Office: a text never sits flush against the button below it. At least 8 dp separate the
 * bottom of the text from the top of the button (the cards of the app use OnsiteSpacing.md, 12 dp).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OfficeTextButtonGapTest(
    private val name: String,
    private val qualifiers: String,
    private val fontScale: Float,
) {
    @get:Rule(order = 0)
    val device =
        object : ExternalResource() {
            override fun before() {
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(fontScale)
            }
        }

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    private val office = OfficeLocation(-23.55052, -46.63331, 150)

    private fun string(
        id: Int,
        vararg args: Any,
    ) = RuntimeEnvironment.getApplication().getString(id, *args)

    private fun settingsOffice(state: OfficeUiState) = begin { OfficeScreen(state, OfficeCallbacks(), onBack = {}) }

    private fun setupOffice(
        state: SetupUiState,
        officeState: OfficeUiState,
    ) = begin { SetupScreen(state, officeState, OfficeCallbacks(), SetupCallbacks()) }

    private fun begin(content: @Composable () -> Unit) = composeRule.setContent { OnsiteTheme { content() } }

    private fun assertGap(
        text: String,
        buttonTag: String,
    ) {
        val above = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val button = composeRule.onNodeWithTag(buttonTag).fetchSemanticsNode()
        val gap = with(composeRule.density) { (button.positionInRoot.y - (above.positionInRoot.y + above.size.height)).toDp() }
        assertTrue("[$name] '$text' is $gap above $buttonTag, at least 8 dp expected", gap >= 7.9.dp)
    }

    private fun assertOfficeFormGaps(state: OfficeUiState) {
        val status =
            state.office?.let { string(R.string.settings_office_set, it.latitude, it.longitude) }
                ?: string(R.string.settings_office_not_set)
        assertGap(status, "office_use_location")
        assertGap(string(R.string.office_radius_hint), "office_save_radius")
    }

    @Test
    fun settingsOfficeWithoutAnOfficeKeepsTheTextsOffTheButtons() {
        val state = OfficeUiState()
        settingsOffice(state)

        assertOfficeFormGaps(state)
    }

    @Test
    fun settingsOfficeWithAnOfficeAndAChangedRadiusKeepsTheTextsOffTheButtons() {
        val state = OfficeUiState(office = office, radius = 250)
        settingsOffice(state)

        assertOfficeFormGaps(state)
    }

    @Test
    fun settingsOfficeWhileLocatingOrAfterAFailureKeepsTheTextsOffTheButtons() {
        val state = OfficeUiState(office = office, radius = 150, locating = LocatingStatus.FAILED)
        settingsOffice(state)

        assertOfficeFormGaps(state)
    }

    @Test
    fun setupOfficeStepWithoutAnOfficeKeepsTheTextsOffTheButtons() {
        val officeState = OfficeUiState()
        setupOffice(SetupUiState(), officeState)

        assertOfficeFormGaps(officeState)
    }

    @Test
    fun setupOfficeStepWithAnOfficeKeepsTheTextsOffTheButtons() {
        val officeState = OfficeUiState(office = office, radius = 250, locating = LocatingStatus.LOCATING)
        setupOffice(SetupUiState(office = office), officeState)

        assertOfficeFormGaps(officeState)
    }

    @Test
    fun setupLocationDeniedTextKeepsOffTheOpenSettingsButton() {
        val health = DetectionHealth(false, true, true, true, true)
        setupOffice(SetupUiState(health = health), OfficeUiState(locating = LocatingStatus.FAILED))

        assertGap(string(R.string.setup_location_denied), "setup_open_app_settings")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun devices(): List<Array<Any>> =
            listOf("en-rUS", "pt-rBR").flatMap { language ->
                listOf("w320dp-h640dp-xhdpi", "w411dp-h891dp-420dpi").flatMap { screen ->
                    listOf(1f, 2f).map { scale -> arrayOf<Any>("$language $screen font $scale", "$language-$screen", scale) }
                }
            }
    }
}
