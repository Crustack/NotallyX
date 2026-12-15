package com.philkes.notallyx.desktop.sync

import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.feature.sync.SyncBackgroundScheduler
import com.philkes.notallyx.feature.sync.SyncCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

class DesktopSyncBackgroundScheduler : SyncBackgroundScheduler {

    private var scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tickerJob: Job? = null

    override fun schedulePeriodicSync(intervalMinutes: Int) {
        cancelPeriodicSync()
        if (intervalMinutes <= 0) return
        if (!scope.isActive) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        }
        val intervalMillis = intervalMinutes.toLong() * 60_000L
        tickerJob = scope.launch {
            while (isActive) {
                delay(intervalMillis)
                AppLogger.d(TAG, "Running scheduled desktop sync (interval=${intervalMinutes}m)")
                runCatching { GlobalContext.getOrNull()?.getOrNull<SyncCoordinator>()?.syncNow() }
                    .onFailure { e ->
                        AppLogger.w(TAG, "Scheduled desktop sync failed: ${e.message}", e)
                    }
            }
        }
    }

    override fun cancelPeriodicSync() {
        tickerJob?.cancel()
        tickerJob = null
    }

    override fun isNetworkAvailable(): Boolean = true

    fun shutdown() {
        cancelPeriodicSync()
        scope.cancel()
    }

    companion object {
        private const val TAG = "DesktopSyncScheduler"
    }
}
