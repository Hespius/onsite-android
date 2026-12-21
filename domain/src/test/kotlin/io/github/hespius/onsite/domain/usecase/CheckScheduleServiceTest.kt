package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime

class CheckScheduleServiceTest {
    // Mon 2026-12-28: 4 workdays left in December (28, 29, 30, 31).
    private val monday = LocalDate.of(2026, 12, 28)

    private suspend fun TestEnvironment.attend(count: Int) =
        (1..count).forEach {
            days.upsert(DayRecord(LocalDate.of(2026, 12, it), DayMark.ATTENDED_AUTOMATIC))
        }

    private fun service(env: TestEnvironment) = CheckScheduleService(env.days, env.preferences, env.notifier, env.progress, env.clock)

    @Test
    fun `warns when only one spare workday is left`() =
        runTest {
            val env = TestEnvironment(today = monday, time = LocalTime.of(9, 0)).apply { eightPerMonth() }
            env.attend(5) // 3 still needed, 4 workdays left

            service(env).check()

            env.notifier.behind.single().second shouldBe 4
        }

    @Test
    fun `stays quiet when there is room`() =
        runTest {
            val env = TestEnvironment(today = monday, time = LocalTime.of(9, 0)).apply { eightPerMonth() }
            env.attend(6) // 2 still needed, 4 workdays left

            service(env).check()

            env.notifier.behind.shouldBeEmpty()
        }

    @Test
    fun `never warns on weekends`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2026, 12, 27), time = LocalTime.of(9, 0)).apply { eightPerMonth() }

            service(env).check()

            env.notifier.behind.shouldBeEmpty()
        }

    @Test
    fun `never warns on a vacation day`() =
        runTest {
            val env = TestEnvironment(today = monday, time = LocalTime.of(9, 0)).apply { eightPerMonth() }
            env.days.upsert(DayRecord(monday, DayMark.VACATION))

            service(env).check()

            env.notifier.behind.shouldBeEmpty()
        }

    @Test
    fun `respects the setting that turns the warning off`() =
        runTest {
            val env =
                TestEnvironment(today = monday, time = LocalTime.of(9, 0), preferences = NotificationPreferences(notifyBehindSchedule = false))
                    .apply { eightPerMonth() }

            service(env).check()

            env.notifier.behind.shouldBeEmpty()
        }

    @Test
    fun `today counts as available only while it is not attended yet`() =
        runTest {
            val env = TestEnvironment(today = monday, time = LocalTime.of(9, 0)).apply { eightPerMonth() }
            env.attend(4)
            env.days.upsert(DayRecord(monday, DayMark.ATTENDED_AUTOMATIC)) // 5 attended, 3 needed, 3 workdays after today

            service(env).check()

            env.notifier.behind.single().second shouldBe 3
        }

    @Test
    fun `the remaining workdays warned about equal the ones in the snapshot`() =
        runTest {
            val env = TestEnvironment(today = monday, time = LocalTime.of(9, 0)).apply { eightPerMonth() }
            env.attend(5)
            env.days.upsert(DayRecord(LocalDate.of(2026, 12, 30), DayMark.VACATION))

            service(env).check()

            // Mon 28 .. Thu 31 minus the vacation day on the 30th
            env.notifier.behind.single().second shouldBe 3
            env.progress.snapshot().remainingWorkdays shouldBe 3
        }

    @Test
    fun `the snapshot and the check agree once today is attended`() =
        runTest {
            val env = TestEnvironment(today = monday, time = LocalTime.of(9, 0)).apply { eightPerMonth() }
            env.attend(4)
            env.days.upsert(DayRecord(monday, DayMark.ATTENDED_AUTOMATIC))

            service(env).check()

            env.notifier.behind.single().second shouldBe env.progress.snapshot().remainingWorkdays
        }

    @Test
    fun `warns when the weekly goal can no longer be met with spare days`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2026, 12, 17), time = LocalTime.of(9, 0)) // Thursday
            env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 3, cadence = Cadence.WEEKLY))
            env.days.upsert(DayRecord(LocalDate.of(2026, 12, 14), DayMark.ATTENDED_AUTOMATIC))

            service(env).check() // 2 needed, Thu + Fri left

            env.notifier.behind.single().second shouldBe 2
            env.progress.snapshot().remainingWorkdays shouldBe 2
        }
}
