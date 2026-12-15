package com.philkes.notallyx.feature.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.philkes.notallyx.core.platform.AppLogger

class SyncWorker(
    context: Context,
    params: WorkerParameters,
    private val syncCoordinator: SyncCoordinator,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!syncCoordinator.config.value.enabled) {
            return Result.success()
        }
        AppLogger.i(TAG, "Starting periodic background sync worker")
        val outcome = syncCoordinator.syncNow()
        return outcome.fold(
            onSuccess = { summary ->
                AppLogger.i(
                    TAG,
                    "Background sync worker completed: uploaded=${summary.uploadedNotes}, downloaded=${summary.downloadedNotes}",
                )
                Result.success()
            },
            onFailure = { throwable ->
                val error = (throwable as? SyncException)?.error
                AppLogger.w(TAG, "Background sync worker failed: $error", throwable)
                when (error) {
                    is SyncError.NetworkUnavailable,
                    is SyncError.RateLimited,
                    is SyncError.ServerError -> Result.retry()
                    else -> Result.failure()
                }
            },
        )
    }

    companion object {
        const val WORK_NAME = "com.philkes.notallyx.WebDavPeriodicSync"
        const val RETRY_WORK_NAME = "com.philkes.notallyx.SyncNetworkRetry"
        private const val TAG = "SyncWorker"
    }
}
