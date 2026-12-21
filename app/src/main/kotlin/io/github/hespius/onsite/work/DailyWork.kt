package io.github.hespius.onsite.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.CheckSchedule
import io.github.hespius.onsite.domain.port.input.RecordOfficeTransition
import io.github.hespius.onsite.domain.port.input.RefreshProgress
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkEntryPoint {
    fun refreshProgress(): RefreshProgress

    fun recordOfficeTransition(): RecordOfficeTransition

    fun checkSchedule(): CheckSchedule

    fun checkDetection(): CheckDetection
}

private fun Context.workEntryPoint() = EntryPointAccessors.fromApplication(applicationContext, WorkEntryPoint::class.java)

/** Just after midnight: closes yesterday's open session and redraws the widget for the new day/period. */
class MidnightRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            runMidnightRefresh(applicationContext.workEntryPoint())
        } finally {
            // Rescheduling must survive a failing refresh or detection check.
            DailyWorkScheduler.scheduleMidnightRefresh(applicationContext)
        }
        return Result.success()
    }
}

/** Closes yesterday's open session, redraws for the new day and re-checks detection health. */
internal suspend fun runMidnightRefresh(entryPoint: WorkEntryPoint) {
    entryPoint.recordOfficeTransition().evaluate()
    entryPoint.refreshProgress().refresh()
    entryPoint.checkDetection().check()
}

/** At the configured time on each day: warns when the goal is at risk. */
class ScheduleCheckWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.workEntryPoint().checkSchedule().check()
        val time = LocalTime.ofSecondOfDay(inputData.getLong(KEY_SECOND_OF_DAY, DEFAULT_SECOND_OF_DAY))
        DailyWorkScheduler.scheduleScheduleCheck(applicationContext, time)
        return Result.success()
    }

    companion object {
        const val KEY_SECOND_OF_DAY = "second_of_day"
        private val DEFAULT_SECOND_OF_DAY = NotificationPreferences.DEFAULT_CHECK_TIME.toSecondOfDay().toLong()
    }
}

/** Daily jobs as self-rescheduling one-time work: exact enough, and survives reboots through WorkManager. */
object DailyWorkScheduler {
    private const val MIDNIGHT = "midnight-refresh"
    private const val SCHEDULE_CHECK = "schedule-check"
    private val MIDNIGHT_MARGIN: LocalTime = LocalTime.of(0, 1)

    fun scheduleMidnightRefresh(context: Context) {
        val request =
            OneTimeWorkRequestBuilder<MidnightRefreshWorker>()
                .setInitialDelay(delayUntil(MIDNIGHT_MARGIN), TimeUnit.MILLISECONDS)
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork(MIDNIGHT, ExistingWorkPolicy.REPLACE, request)
    }

    fun scheduleScheduleCheck(
        context: Context,
        time: LocalTime,
    ) {
        val request =
            OneTimeWorkRequestBuilder<ScheduleCheckWorker>()
                .setInitialDelay(delayUntil(time), TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(ScheduleCheckWorker.KEY_SECOND_OF_DAY to time.toSecondOfDay().toLong()))
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork(SCHEDULE_CHECK, ExistingWorkPolicy.REPLACE, request)
    }

    /** Milliseconds until the next occurrence of [time] (tomorrow if it already passed today). */
    internal fun delayUntil(
        time: LocalTime,
        now: LocalDateTime = LocalDateTime.now(),
    ): Long {
        var next = now.toLocalDate().atTime(time)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis()
    }
}
