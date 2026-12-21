package io.github.hespius.onsite.ui.settings.notifications

import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.ui.fake.FakeManagePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalTime

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.notifications:
 *  - `data class NotificationsUiState(preferences: NotificationPreferences = NotificationPreferences())`.
 *  - `class NotificationsViewModel(managePreferences: ManagePreferences) : ViewModel()` with
 *    `val state: StateFlow<NotificationsUiState>` and functions setNotifyPresence(Boolean),
 *    setNotifyBehindSchedule(Boolean), setBehindScheduleTime(LocalTime); each saves the full updated preferences.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
    private lateinit var fake: FakeManagePreferences

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(initial: NotificationPreferences = NotificationPreferences()): NotificationsViewModel {
        fake = FakeManagePreferences(initial)
        val vm = NotificationsViewModel(fake)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    @Test
    fun exposesTheStoredPreferences() =
        runTest {
            val stored = NotificationPreferences(notifyPresence = false, behindScheduleTime = LocalTime.of(16, 30))
            val vm = viewModel(stored)

            assertEquals(stored, vm.state.value.preferences)
        }

    @Test
    fun timePickerSavesTheBehindScheduleTime() =
        runTest {
            val vm = viewModel()

            vm.setBehindScheduleTime(LocalTime.of(16, 0))

            assertEquals(LocalTime.of(16, 0), fake.saved.last().behindScheduleTime)
            assertEquals(LocalTime.of(16, 0), vm.state.value.preferences.behindScheduleTime)
        }

    @Test
    fun changingTheTimeKeepsTheSwitches() =
        runTest {
            val vm = viewModel(NotificationPreferences(notifyPresence = false, notifyBehindSchedule = true))

            vm.setBehindScheduleTime(LocalTime.of(10, 15))

            assertEquals(false, fake.saved.last().notifyPresence)
            assertEquals(true, fake.saved.last().notifyBehindSchedule)
        }

    @Test
    fun presenceSwitchSavesNotifyPresence() =
        runTest {
            val vm = viewModel()

            vm.setNotifyPresence(false)

            assertEquals(false, fake.saved.last().notifyPresence)
            assertEquals(false, vm.state.value.preferences.notifyPresence)
        }

    @Test
    fun behindScheduleSwitchSavesNotifyBehindSchedule() =
        runTest {
            val vm = viewModel()

            vm.setNotifyBehindSchedule(false)

            assertEquals(false, fake.saved.last().notifyBehindSchedule)
            assertEquals(NotificationPreferences.DEFAULT_CHECK_TIME, fake.saved.last().behindScheduleTime)
        }
}
