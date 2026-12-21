package io.github.hespius.onsite.ui.goals

import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.ui.fake.FakeManageGoalRules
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Target API (implementer creates):
 *  - `class GoalsViewModel(manageGoalRules: ManageGoalRules, clock: Clock) : ViewModel()` with
 *    `val state: StateFlow<GoalsUiState>` and the functions used below.
 *  - `data class GoalsUiState(rules: List<GoalRule>, inForceId: Long?, draft: GoalDraft?, pendingRemoval: GoalRule?)`
 *    (rules newest first by effectiveFrom; draft null while the add sheet is closed).
 *  - `data class GoalDraft(cadence: Cadence, target: Int, effectiveFrom: LocalDate, maxTarget: Int)`.
 *  - VM functions: startAdding(), dismissAdding(), selectCadence(Cadence), increment(), decrement(),
 *    setStart(LocalDate), confirmAdd(), requestRemove(Long), confirmRemove(), cancelRemove().
 * New draft defaults: MONTHLY, target 8, effectiveFrom = first day of the current month (clock).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GoalsViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-16T11:00:00Z"), ZoneId.of("UTC"))
    private val first = GoalRule(1, LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY)
    private val second = GoalRule(2, LocalDate.of(2026, 6, 1), 3, Cadence.WEEKLY)
    private val future = GoalRule(3, LocalDate.of(2027, 3, 1), 10, Cadence.MONTHLY)
    private lateinit var fake: FakeManageGoalRules

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fake = FakeManageGoalRules()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    // Keeps one collector alive so state.value is current even if the state is shared WhileSubscribed.
    private fun TestScope.viewModel(vararg rules: GoalRule): GoalsViewModel {
        fake.rules.value = rules.toList()
        val vm = GoalsViewModel(fake, clock)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    @Test
    fun listsRulesNewestFirstAndMarksTheRuleInForce() =
        runTest {
            val vm = viewModel(first, second, future)
            vm.state.test {
                var s = awaitItem()
                while (s.rules.isEmpty()) s = awaitItem()
                assertEquals(listOf(3L, 2L, 1L), s.rules.map { it.id })
                assertEquals(2L, s.inForceId)
            }
        }

    @Test
    fun hasNoRuleInForceWhenAllRulesStartInTheFuture() =
        runTest {
            val vm = viewModel(future)
            vm.state.test {
                var s = awaitItem()
                while (s.rules.isEmpty()) s = awaitItem()
                assertNull(s.inForceId)
            }
        }

    @Test
    fun startAddingOpensADraftWithMonthlyEightFromTheStartOfThisMonth() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitItem()
                vm.startAdding()
                val draft = awaitItem().draft
                assertNotNull(draft)
                assertEquals(Cadence.MONTHLY, draft!!.cadence)
                assertEquals(8, draft.target)
                assertEquals(LocalDate.of(2026, 12, 1), draft.effectiveFrom)
                assertEquals(GoalRule.MAX_PER_MONTH, draft.maxTarget)
            }
        }

    @Test
    fun stepperIsBoundedBelowByOneAndAboveByTheCadenceMaximum() =
        runTest {
            val vm = viewModel()
            vm.startAdding()
            vm.selectCadence(Cadence.WEEKLY)
            repeat(20) { vm.increment() }
            assertEquals(GoalRule.MAX_PER_WEEK, vm.state.value.draft!!.target)
            repeat(20) { vm.decrement() }
            assertEquals(1, vm.state.value.draft!!.target)
        }

    @Test
    fun switchingToWeeklyClampsATargetAboveTheWeeklyMaximum() =
        runTest {
            val vm = viewModel()
            vm.startAdding()
            repeat(10) { vm.increment() } // 18 monthly
            vm.selectCadence(Cadence.WEEKLY)

            val draft = vm.state.value.draft!!
            assertEquals(Cadence.WEEKLY, draft.cadence)
            assertEquals(GoalRule.MAX_PER_WEEK, draft.target)
            assertEquals(GoalRule.MAX_PER_WEEK, draft.maxTarget)
        }

    @Test
    fun switchingBackToMonthlyKeepsTheTargetAndRaisesTheMaximum() =
        runTest {
            val vm = viewModel()
            vm.startAdding()
            vm.selectCadence(Cadence.WEEKLY)
            vm.selectCadence(Cadence.MONTHLY)

            assertEquals(GoalRule.MAX_PER_MONTH, vm.state.value.draft!!.maxTarget)
            assertEquals(GoalRule.MAX_PER_WEEK, vm.state.value.draft!!.target)
        }

    @Test
    fun confirmAddCreatesTheRuleAndClosesTheSheet() =
        runTest {
            val vm = viewModel()
            vm.startAdding()
            vm.selectCadence(Cadence.WEEKLY)
            vm.decrement()
            vm.setStart(LocalDate.of(2027, 1, 4))
            vm.confirmAdd()

            assertEquals(listOf(FakeManageGoalRules.Added(LocalDate.of(2027, 1, 4), 6, Cadence.WEEKLY)), fake.added)
            assertNull(vm.state.value.draft)
        }

    @Test
    fun dismissAddingClosesTheSheetWithoutCreatingARule() =
        runTest {
            val vm = viewModel()
            vm.startAdding()
            vm.dismissAdding()

            assertNull(vm.state.value.draft)
            assertEquals(emptyList<FakeManageGoalRules.Added>(), fake.added)
        }

    @Test
    fun requestRemoveOnlyMarksTheRulePendingRemoval() =
        runTest {
            val vm = viewModel(first, second)
            vm.state.test {
                var s = awaitItem()
                while (s.rules.isEmpty()) s = awaitItem()
                vm.requestRemove(1)
                assertEquals(first, awaitItem().pendingRemoval)
            }
            assertEquals(emptyList<Long>(), fake.removed)
        }

    @Test
    fun confirmRemoveRemovesTheRuleAndClearsThePendingRemoval() =
        runTest {
            val vm = viewModel(first, second)
            vm.state.test {
                var s = awaitItem()
                while (s.rules.isEmpty()) s = awaitItem()
                vm.requestRemove(1)
                awaitItem()
                vm.confirmRemove()
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(listOf(1L), fake.removed)
            assertNull(vm.state.value.pendingRemoval)
        }

    @Test
    fun cancelRemoveKeepsTheRule() =
        runTest {
            val vm = viewModel(first, second)
            vm.state.test {
                var s = awaitItem()
                while (s.rules.isEmpty()) s = awaitItem()
                vm.requestRemove(1)
                awaitItem()
                vm.cancelRemove()
                assertNull(awaitItem().pendingRemoval)
            }
            assertEquals(emptyList<Long>(), fake.removed)
            assertEquals(2, fake.rules.value.size)
        }
}
