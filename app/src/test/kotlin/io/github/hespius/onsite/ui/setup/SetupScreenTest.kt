package io.github.hespius.onsite.ui.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.DetectionItem
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.settings.office.LocatingStatus
import io.github.hespius.onsite.ui.settings.office.OfficeCallbacks
import io.github.hespius.onsite.ui.settings.office.OfficeUiState
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.setup:
 *  - `data class SetupCallbacks(onNext: () -> Unit, onSkip: () -> Unit, onOpenPermissions: () -> Unit,
 *    onOpenAppSettings: () -> Unit, onFix: (DetectionItem) -> Unit, onDone: () -> Unit)`, all defaulting to no-ops.
 *  - `@Composable fun SetupScreen(state: SetupUiState, officeState: OfficeUiState, officeCallbacks: OfficeCallbacks,
 *    callbacks: SetupCallbacks, modifier: Modifier = Modifier)` stateless. Shows the step of `state.step`:
 *      OFFICE: root testTag "setup_step_office" holding OfficeForm (tags "office_use_location", ...);
 *      EXPLAINER: root "setup_step_explainer" holding BackgroundLocationExplainerContent(onOpenPermissions)
 *        (its button "Open Android permissions" calls callbacks.onOpenPermissions);
 *      PERMISSIONS: root "setup_step_permissions" holding DetectionStatusBlock(health) and one "Fix" button per
 *        failing item, testTag "fix_<DetectionItem.name>" calling callbacks.onFix(item); none for ok items.
 *    OFFICE and EXPLAINER always have "Skip" (testTag "setup_skip", text "Skip"; pt "Pular") calling callbacks.onSkip.
 *    PERMISSIONS shows "setup_skip" only while !health.canDetect (or health unknown); when canDetect it shows
 *    instead a "Done" button (testTag "setup_done", text "Done") calling callbacks.onDone, and no "setup_skip".
 *    OFFICE and EXPLAINER have a "Continue" button (testTag "setup_next") calling callbacks.onNext; on OFFICE it is
 *    enabled only when state.office != null. PERMISSIONS has no "setup_next".
 *  - On OFFICE, when state.isLocationPermissionMissing(officeState.locating): a block testTag
 *    "setup_location_denied" (own text, not the generic office_location_error, whose en text contains "precise location" because
 *    approximate-only location is refused too) with a button testTag
 *    "setup_open_app_settings" ("Open app settings") calling callbacks.onOpenAppSettings. A failed fix with the
 *    permission granted keeps the generic "office_location_error" and no denied block.
 *  - Also `@Composable fun SetupRoute(onFinish: () -> Unit, ...)` (Hilt, not covered here): calls onFinish when
 *    state.complete or on skip, check() on ON_RESUME, check() when the fix failed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class SetupScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val office = OfficeLocation(-23.5, -46.6, 150)
    private val perfect = DetectionHealth(true, true, true, true, true)

    private val preciseText = hasText("precise location", substring = true, ignoreCase = true)

    private fun show(
        state: SetupUiState,
        officeState: OfficeUiState = OfficeUiState(office = state.office),
        callbacks: SetupCallbacks = SetupCallbacks(),
        officeCallbacks: OfficeCallbacks = OfficeCallbacks(),
    ) = composeRule.setContent { OnsiteTheme { SetupScreen(state, officeState, officeCallbacks, callbacks) } }

    @Test
    fun officeStepShowsTheOfficeForm() {
        show(SetupUiState(step = SetupStep.OFFICE))

        composeRule.onNodeWithTag("setup_step_office").assertIsDisplayed()
        composeRule.onNodeWithTag("office_use_location").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_step_explainer").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_step_permissions").assertDoesNotExist()
    }

    @Test
    fun officeStepUseLocationCallsTheOfficeCallback() {
        var used = 0
        show(SetupUiState(), officeCallbacks = OfficeCallbacks(onUseCurrentLocation = { used++ }))

        composeRule.onNodeWithTag("office_use_location").performScrollTo().performClick()

        assertEquals(1, used)
    }

    @Test
    fun officeStepCannotContinueUntilTheOfficeIsSet() {
        show(SetupUiState(step = SetupStep.OFFICE, office = null))

        composeRule.onNodeWithTag("setup_next").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun officeStepContinuesOnceTheOfficeIsSet() {
        var next = 0
        show(SetupUiState(step = SetupStep.OFFICE, office = office), callbacks = SetupCallbacks(onNext = { next++ }))

        composeRule.onNodeWithTag("setup_next").performScrollTo().assertIsEnabled().performClick()

        assertEquals(1, next)
    }

    @Test
    fun explainerStepShowsTheBackgroundLocationExplanation() {
        show(SetupUiState(step = SetupStep.EXPLAINER, office = office))

        composeRule.onNodeWithTag("setup_step_explainer").assertIsDisplayed()
        composeRule.onNodeWithText("Open Android permissions").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("office_use_location").assertDoesNotExist()
    }

    @Test
    fun explainerStepOpensAndroidPermissionsAndCanContinue() {
        var opened = 0
        var next = 0
        show(
            SetupUiState(step = SetupStep.EXPLAINER, office = office),
            callbacks = SetupCallbacks(onNext = { next++ }, onOpenPermissions = { opened++ }),
        )

        composeRule.onNodeWithText("Open Android permissions").performScrollTo().performClick()
        composeRule.onNodeWithTag("setup_next").performScrollTo().assertIsEnabled().performClick()

        assertEquals(1, opened)
        assertEquals(1, next)
    }

    @Test
    fun permissionsStepShowsTheStatusBlockAndAFixForEachFailingItem() {
        show(SetupUiState(step = SetupStep.PERMISSIONS, office = office, health = perfect.copy(backgroundLocation = false, notPaused = false)))

        composeRule.onNodeWithTag("setup_step_permissions").assertIsDisplayed()
        composeRule.onNodeWithTag("detection_status_block").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Detection stopped").assertIsDisplayed()
        composeRule.onNodeWithTag("fix_BACKGROUND_LOCATION").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("fix_NOT_PAUSED").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("fix_LOCATION").assertDoesNotExist()
        composeRule.onNodeWithTag("fix_NOTIFICATIONS").assertDoesNotExist()
        composeRule.onNodeWithTag("fix_UNRESTRICTED_BATTERY").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_next").assertDoesNotExist()
    }

    @Test
    fun permissionsStepFixCallsBackWithTheItem() {
        val fixed = mutableListOf<DetectionItem>()
        show(
            SetupUiState(step = SetupStep.PERMISSIONS, office = office, health = perfect.copy(location = false)),
            callbacks = SetupCallbacks(onFix = { fixed += it }),
        )

        composeRule.onNodeWithTag("fix_LOCATION").performScrollTo().performClick()

        assertEquals(listOf(DetectionItem.LOCATION), fixed)
    }

    @Test
    fun permissionsStepWithUnknownHealthStillOffersSkip() {
        var skipped = 0
        show(SetupUiState(step = SetupStep.PERMISSIONS, health = null), callbacks = SetupCallbacks(onSkip = { skipped++ }))

        composeRule.onNodeWithTag("setup_skip").performScrollTo().performClick()

        assertEquals(1, skipped)
    }

    @Test
    fun skipIsAvailableOnEveryStepAndCallsBack() {
        var step by mutableStateOf(SetupStep.OFFICE)
        var skipped = 0
        composeRule.setContent {
            OnsiteTheme {
                SetupScreen(
                    SetupUiState(step = step, office = office, health = perfect.copy(location = false)),
                    OfficeUiState(office = office),
                    OfficeCallbacks(),
                    SetupCallbacks(onSkip = { skipped++ }),
                )
            }
        }

        SetupStep.entries.forEachIndexed { index, current ->
            step = current
            composeRule.waitForIdle()

            composeRule.onNodeWithText("Skip").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("setup_skip").performScrollTo().performClick()

            assertEquals("step $current", index + 1, skipped)
        }
    }

    @Test
    fun skipIsAvailableWhenTheLocationPermissionWasRefused() {
        var skipped = 0
        show(
            SetupUiState(step = SetupStep.OFFICE, health = perfect.copy(location = false)),
            officeState = OfficeUiState(locating = LocatingStatus.FAILED),
            callbacks = SetupCallbacks(onSkip = { skipped++ }),
        )

        composeRule.onNodeWithTag("setup_skip").performScrollTo().performClick()

        assertEquals(1, skipped)
    }

    @Test
    fun refusedLocationPermissionShowsItsOwnErrorWithOpenAppSettings() {
        var opened = 0
        show(
            SetupUiState(step = SetupStep.OFFICE, health = perfect.copy(location = false)),
            officeState = OfficeUiState(locating = LocatingStatus.FAILED),
            callbacks = SetupCallbacks(onOpenAppSettings = { opened++ }),
        )

        composeRule.onNodeWithTag("setup_location_denied").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Open app settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_open_app_settings").performScrollTo().performClick()

        assertEquals(1, opened)
    }

    @Test
    fun failedFixWithPermissionGrantedKeepsTheGenericLocationError() {
        show(
            SetupUiState(step = SetupStep.OFFICE, health = perfect),
            officeState = OfficeUiState(locating = LocatingStatus.FAILED),
        )

        composeRule.onNodeWithTag("office_location_error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_location_denied").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_open_app_settings").assertDoesNotExist()
    }

    @Test
    fun noPermissionErrorBeforeAnyFixWasTried() {
        show(SetupUiState(step = SetupStep.OFFICE, health = perfect.copy(location = false)), officeState = OfficeUiState())

        composeRule.onNodeWithTag("setup_location_denied").assertDoesNotExist()
    }

    @Test
    fun permissionsStepOffersDoneInsteadOfSkipOnceDetectionIsPossible() {
        var done = 0
        var skipped = 0
        show(
            SetupUiState(step = SetupStep.PERMISSIONS, office = office, health = perfect.copy(notifications = false)),
            callbacks = SetupCallbacks(onDone = { done++ }, onSkip = { skipped++ }),
        )

        composeRule.onNodeWithText("Done").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_skip").assertDoesNotExist()
        composeRule.onNodeWithTag("fix_NOTIFICATIONS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_done").performScrollTo().performClick()

        assertEquals(1, done)
        assertEquals(0, skipped)
    }

    @Test
    fun permissionsStepOffersSkipAndNoDoneWhileDetectionIsImpossible() {
        show(SetupUiState(step = SetupStep.PERMISSIONS, office = office, health = perfect.copy(location = false)))

        composeRule.onNodeWithText("Skip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_done").assertDoesNotExist()
    }

    @Test
    fun officeAndExplainerStepsNeverShowDone() {
        var step by mutableStateOf(SetupStep.OFFICE)
        composeRule.setContent {
            OnsiteTheme {
                SetupScreen(SetupUiState(step = step, office = office, health = perfect), OfficeUiState(office = office), OfficeCallbacks(), SetupCallbacks())
            }
        }

        listOf(SetupStep.OFFICE, SetupStep.EXPLAINER).forEach {
            step = it
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("setup_done").assertDoesNotExist()
            composeRule.onNodeWithTag("setup_skip").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun locationDeniedBlockMentionsPreciseLocationSoApproximateOnlyIsCovered() {
        show(
            SetupUiState(step = SetupStep.OFFICE, health = perfect.copy(location = false)),
            officeState = OfficeUiState(locating = LocatingStatus.FAILED),
        )

        composeRule
            .onNodeWithTag("setup_location_denied")
            .performScrollTo()
            .assert(hasAnyDescendant(preciseText) or preciseText)
    }
}
