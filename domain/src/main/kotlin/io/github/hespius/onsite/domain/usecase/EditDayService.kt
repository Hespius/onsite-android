package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.port.input.EditDay
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.service.ProgressService
import java.time.Clock
import java.time.LocalDate

class EditDayService(
    private val days: DayRecordRepository,
    private val progress: ProgressService,
    private val clock: Clock,
) : EditDay {
    override suspend fun mark(
        date: LocalDate,
        choice: Choice,
    ) {
        apply(date, choice)
        progress.publish()
    }

    override suspend fun markRange(
        from: LocalDate,
        to: LocalDate,
        choice: Choice,
    ) {
        require(!to.isBefore(from)) { "Range end $to is before its start $from" }
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.forEach { apply(it, choice) }
        progress.publish()
    }

    private suspend fun apply(
        date: LocalDate,
        choice: Choice,
    ) {
        val mark =
            when (choice) {
                Choice.ATTENDED -> {
                    require(!date.isAfter(LocalDate.now(clock))) { "A visit cannot be registered in the future ($date)" }
                    DayMark.ATTENDED_MANUAL
                }
                Choice.NOT_ATTENDED -> DayMark.NOT_ATTENDED_MANUAL
                Choice.VACATION -> DayMark.VACATION
                Choice.ABSENCE -> DayMark.ABSENCE
                Choice.CLEAR -> null
            }
        if (mark == null) days.delete(date) else days.upsert(DayRecord(date, mark))
    }
}
