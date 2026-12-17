package io.github.hespius.onsite

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.hespius.onsite.domain.port.input.ManagePreferences
import io.github.hespius.onsite.domain.port.input.RecordOfficeTransition
import io.github.hespius.onsite.domain.port.input.RefreshProgress
import io.github.hespius.onsite.work.DailyWorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class OnsiteApplication : Application() {
    @Inject lateinit var preferences: ManagePreferences

    @Inject lateinit var transitions: RecordOfficeTransition

    @Inject lateinit var refresh: RefreshProgress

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
            // Keep the "behind schedule" check aligned with the time chosen in settings.
            preferences
                .observe()
                .map { it.behindScheduleTime }
                .distinctUntilChanged()
                .collect { DailyWorkScheduler.scheduleScheduleCheck(this@OnsiteApplication, it) }
        }
    }
}
