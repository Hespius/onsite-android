package io.github.hespius.onsite.adapter.location

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.hespius.onsite.domain.policy.DailyPresencePolicy
import java.util.concurrent.TimeUnit

/** Re-evaluates today's presence while the user is still inside the office. */
class EvaluatePresenceWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.locationEntryPoint().recordOfficeTransition().evaluate()
        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "evaluate-presence"
        private const val MARGIN_MINUTES = 2L

        fun scheduleAfterEntering(context: Context) {
            val request =
                OneTimeWorkRequestBuilder<EvaluatePresenceWorker>()
                    .setInitialDelay(DailyPresencePolicy.DEFAULT_MINIMUM_MINUTES + MARGIN_MINUTES, TimeUnit.MINUTES)
                    .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }
    }
}
