package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate

class EditDayServiceTest {
    private val today = LocalDate.of(2026, 12, 16)

    @Test
    fun `marking a past day as attended stores a manual visit and refreshes the widget`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            val service = EditDayService(env.days, env.progress, env.clock)

            service.mark(today.minusDays(2), Choice.ATTENDED)

            env.days.get(today.minusDays(2)) shouldBe DayRecord(today.minusDays(2), DayMark.ATTENDED_MANUAL)
            env.publisher.published.last().current.attendedDays shouldBe 1
        }

    @Test
    fun `removing an automatic visit keeps a manual 'not attended' so detection does not bring it back`() =
        runTest {
            val env = TestEnvironment()
            env.days.upsert(DayRecord(today, DayMark.ATTENDED_AUTOMATIC))
            val service = EditDayService(env.days, env.progress, env.clock)

            service.mark(today, Choice.NOT_ATTENDED)

            env.days.get(today)?.mark shouldBe DayMark.NOT_ATTENDED_MANUAL
        }

    @Test
    fun `clearing a day forgets any mark`() =
        runTest {
            val env = TestEnvironment()
            env.days.upsert(DayRecord(today, DayMark.ABSENCE))
            val service = EditDayService(env.days, env.progress, env.clock)

            service.mark(today, Choice.CLEAR)

            env.days.get(today).shouldBeNull()
        }

    @Test
    fun `a visit cannot be registered in the future`() =
        runTest {
            val env = TestEnvironment()
            val service = EditDayService(env.days, env.progress, env.clock)

            shouldThrow<IllegalArgumentException> { service.mark(today.plusDays(1), Choice.ATTENDED) }
        }

    @Test
    fun `vacation can be planned as a range of future days`() =
        runTest {
            val env = TestEnvironment()
            val service = EditDayService(env.days, env.progress, env.clock)

            service.markRange(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 8), Choice.VACATION)

            env.days.all.map { it.mark }.toSet() shouldBe setOf(DayMark.VACATION)
            env.days.all.size shouldBe 5
        }
}
