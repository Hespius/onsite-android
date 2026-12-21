package io.github.hespius.onsite.ui.settings.office

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.office:
 *  - `@Composable fun OfficeScreen(state: OfficeUiState, callbacks: OfficeCallbacks, onBack: () -> Unit)` stateless,
 *    inside SubScreenScaffold.
 *  - `@Composable fun OfficeForm(state: OfficeUiState, callbacks: OfficeCallbacks, modifier: Modifier = Modifier)`
 *    stateless and reusable; includes the removal confirmation dialog.
 *  - `data class OfficeCallbacks(onUseCurrentLocation: () -> Unit, onRadiusChange: (Int) -> Unit, onSaveRadius: () -> Unit,
 *    onRequestRemove: () -> Unit, onConfirmRemove: () -> Unit, onCancelRemove: () -> Unit)`, all defaulting to no-ops.
 *  - Test tags: "office_use_location" (button), "office_locating" (shown only while LOCATING), "office_location_error"
 *    (shown only when FAILED), "office_save_radius" (button, enabled only when office != null and radius != office radius),
 *    "office_remove" (button, shown only when an office is set), dialog "confirm_remove_office_dialog" shown when
 *    state.confirmingRemoval, with buttons "confirm_remove" and "cancel_remove".
 *  - Back arrow has contentDescription "Back" (SubScreenScaffold).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfficeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val saved = OfficeLocation(-23.5, -46.6, 200)

    private fun show(
        state: OfficeUiState,
        callbacks: OfficeCallbacks = OfficeCallbacks(),
        onBack: () -> Unit = {},
    ) = composeRule.setContent { OnsiteTheme { OfficeScreen(state, callbacks, onBack) } }

    @Test
    fun showsLocatingWhileWaitingForTheFix() {
        show(OfficeUiState(locating = LocatingStatus.LOCATING))

        composeRule.onNodeWithTag("office_locating").assertIsDisplayed()
        composeRule.onNodeWithTag("office_use_location").assertIsNotEnabled()
    }

    @Test
    fun showsAnErrorWhenTheLocationFailed() {
        show(OfficeUiState(locating = LocatingStatus.FAILED))

        composeRule.onNodeWithTag("office_location_error").assertIsDisplayed()
        composeRule.onNodeWithTag("office_use_location").assertIsEnabled()
    }

    @Test
    fun idleStateShowsNeitherLocatingNorError() {
        show(OfficeUiState())

        composeRule.onNodeWithTag("office_locating").assertDoesNotExist()
        composeRule.onNodeWithTag("office_location_error").assertDoesNotExist()
    }

    @Test
    fun useCurrentLocationButtonCallsBack() {
        var taps = 0
        show(OfficeUiState(), OfficeCallbacks(onUseCurrentLocation = { taps++ }))

        composeRule.onNodeWithTag("office_use_location").performClick()

        assertEquals(1, taps)
    }

    @Test
    fun saveRadiusIsDisabledWhenTheRadiusIsUnchanged() {
        show(OfficeUiState(office = saved, radius = 200))

        composeRule.onNodeWithTag("office_save_radius").assertIsNotEnabled()
    }

    @Test
    fun saveRadiusIsEnabledOnceTheRadiusChanges() {
        var saves = 0
        show(OfficeUiState(office = saved, radius = 300), OfficeCallbacks(onSaveRadius = { saves++ }))

        composeRule.onNodeWithTag("office_save_radius").assertIsEnabled().performClick()

        assertEquals(1, saves)
    }

    @Test
    fun removeOfficeIsHiddenWithoutAnOffice() {
        show(OfficeUiState())

        composeRule.onNodeWithTag("office_remove").assertDoesNotExist()
    }

    @Test
    fun removeButtonAsksForConfirmationInsteadOfRemoving() {
        var requests = 0
        var confirms = 0
        show(
            OfficeUiState(office = saved, radius = 200),
            OfficeCallbacks(onRequestRemove = { requests++ }, onConfirmRemove = { confirms++ }),
        )

        composeRule.onNodeWithTag("office_remove").performClick()

        assertEquals(1, requests)
        assertEquals(0, confirms)
    }

    @Test
    fun confirmationDialogConfirmsRemoval() {
        var confirms = 0
        show(
            OfficeUiState(office = saved, radius = 200, confirmingRemoval = true),
            OfficeCallbacks(onConfirmRemove = { confirms++ }),
        )

        composeRule.onNodeWithTag("confirm_remove_office_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_remove").performClick()

        assertEquals(1, confirms)
    }

    @Test
    fun confirmationDialogCanBeCancelled() {
        var cancels = 0
        show(
            OfficeUiState(office = saved, radius = 200, confirmingRemoval = true),
            OfficeCallbacks(onCancelRemove = { cancels++ }),
        )

        composeRule.onNodeWithTag("cancel_remove").performClick()

        assertEquals(1, cancels)
    }

    @Test
    fun noDialogUnlessRemovalWasRequested() {
        show(OfficeUiState(office = saved, radius = 200))

        composeRule.onNodeWithTag("confirm_remove_office_dialog").assertDoesNotExist()
    }

    @Test
    fun backArrowCallsOnBack() {
        var backs = 0
        show(OfficeUiState(), onBack = { backs++ })

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }
}
