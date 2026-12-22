package io.github.hespius.onsite

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import io.github.hespius.onsite.domain.port.input.ApplyPlan
import io.github.hespius.onsite.domain.port.input.ManagePreferences
import io.github.hespius.onsite.domain.port.input.RecordOfficeTransition
import io.github.hespius.onsite.domain.port.input.RefreshProgress
import io.github.hespius.onsite.work.DailyWorkScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class OnsiteApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var preferences: ManagePreferences

    @Inject lateinit var transitions: RecordOfficeTransition

    @Inject lateinit var refresh: RefreshProgress

    @Inject lateinit var plan: ApplyPlan

    // Lets WorkManager initialize itself on first use, including where the startup provider has not run yet.
    override val workManagerConfiguration: Configuration = Configuration.Builder().build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        DailyWorkScheduler.scheduleMidnightRefresh(this)
        scope.launch {
            // Close a session left open on an earlier day, count today if due, and refresh the widget.
            transitions.evaluate()
            refresh.refresh()
        }
        scope.launch {
            // Republish progress and appearance on every plan change. run() never returns, so it has its own
            // coroutine, and a failure here must not stop the work above and below nor crash the process.
            try {
                plan.run()
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                Log.w(TAG, "Plan collection stopped", e)
            }
        }
        scope.launch {
            // Keep the "behind schedule" check aligned with the time chosen in settings.
            preferences
                .observe()
                .map { it.behindScheduleTime }
                .distinctUntilChanged()
                .collect { DailyWorkScheduler.scheduleScheduleCheck(this@OnsiteApplication, it) }
        }
    }

    private companion object {
        const val TAG = "OnsiteApplication"
    }
}
