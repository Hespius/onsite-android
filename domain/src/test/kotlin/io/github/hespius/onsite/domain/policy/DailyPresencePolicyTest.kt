package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.PresenceSession
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DailyPresencePolicyTest {
    private val zone = ZoneId.of("America/Sao_Paulo")
    private val policy = DailyPresencePolicy(minimum = Duration.ofMinutes(60))
    private val day = LocalDate.of(2026, 12, 16)

    private fun at(
        hour: Int,
        minute: Int = 0,
        date: LocalDate = day,
    ) = LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)).atZone(zone).toInstant()

    @Test
    fun `sums every session of the day, so a lunch break does not reset the count`() {
        val sessions =
            listOf(
                PresenceSession(enteredAt = at(9), exitedAt = at(9, 40)),
                PresenceSession(enteredAt = at(13), exitedAt = at(13, 25)),
            )

        policy.timeInOffice(day, sessions, zone, now = at(18)) shouldBe Duration.ofMinutes(65)
        policy.qualifies(day, sessions, zone, now = at(18)) shouldBe true
    }

    @Test
    fun `less than the minimum does not count as a visit`() {
        val sessions = listOf(PresenceSession(enteredAt = at(9), exitedAt = at(9, 59)))

        policy.qualifies(day, sessions, zone, now = at(18)) shouldBe false
    }

    @Test
    fun `an open session counts until now`() {
        val sessions = listOf(PresenceSession(enteredAt = at(9)))

        policy.timeInOffice(day, sessions, zone, now = at(9, 30)) shouldBe Duration.ofMinutes(30)
        policy.qualifies(day, sessions, zone, now = at(10, 5)) shouldBe true
    }

    @Test
    fun `an open session from a previous day is closed at 23h59 of that day`() {
        val yesterday = day.minusDays(1)
        val sessions = listOf(PresenceSession(enteredAt = at(23, 0, yesterday)))

        policy.timeInOffice(yesterday, sessions, zone, now = at(10)) shouldBe Duration.ofMinutes(59)
        policy.timeInOffice(day, sessions, zone, now = at(10)) shouldBe Duration.ZERO
    }

    @Test
    fun `a closed session crossing midnight is split between the two days`() {
        val sessions = listOf(PresenceSession(enteredAt = at(23, 0, day.minusDays(1)), exitedAt = at(1, 0)))

        policy.timeInOffice(day, sessions, zone, now = at(10)) shouldBe Duration.ofMinutes(60)
    }
}
