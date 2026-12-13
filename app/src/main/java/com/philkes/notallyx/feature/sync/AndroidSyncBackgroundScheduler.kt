package com.philkes.notallyx.feature.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class AndroidSyncBackgroundScheduler(private val context: Context) : SyncBackgroundScheduler {

    override fun schedulePeriodicSync(intervalMinutes: Int) {
        if (intervalMinutes <= 0) {
            cancelPeriodicSync()
            return
        }
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val clampedMinutes = intervalMinutes.coerceAtLeast(15).toLong()
        val constraints =
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val request =
            PeriodicWorkRequestBuilder<SyncWorker>(clampedMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
        workManager.enqueueUniquePeriodicWork(
            SyncWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    override fun cancelPeriodicSync() {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(SyncWorker.WORK_NAME) }
    }

    override fun isNetworkAvailable(): Boolean {
        return runCatching {
                val cm =
                    context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                        ?: return@runCatching true
                val network = cm.activeNetwork ?: return@runCatching false
                val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
            .getOrDefault(true)
    }
}
