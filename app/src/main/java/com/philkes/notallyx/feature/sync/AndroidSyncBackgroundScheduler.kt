package com.philkes.notallyx.feature.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.philkes.notallyx.core.platform.AppLogger
import java.util.concurrent.TimeUnit

class AndroidSyncBackgroundScheduler(private val context: Context) : SyncBackgroundScheduler {

    private val callbackLock = Any()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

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

    override fun scheduleRetryOnNetworkAvailable(backendType: SyncBackendType) {
        if (backendType == SyncBackendType.LOCAL_FOLDER) return
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val requiredNetworkType =
            if (backendType == SyncBackendType.SMB && isOnMeteredCellularWithoutLanOrVpn()) {
                NetworkType.UNMETERED
            } else {
                NetworkType.CONNECTED
            }
        val constraints = Constraints.Builder().setRequiredNetworkType(requiredNetworkType).build()
        val request =
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
        AppLogger.i(
            TAG,
            "Scheduled one-time sync retry on network available (backend=$backendType, constraint=$requiredNetworkType)",
        )
        workManager.enqueueUniqueWork(
            SyncWorker.RETRY_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancelPendingRetry() {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(SyncWorker.RETRY_WORK_NAME)
        }
    }

    override fun startObservingNetwork(onNetworkAvailable: () -> Unit) {
        synchronized(callbackLock) {
            stopObservingNetworkLocked()
            val cm =
                runCatching {
                    context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                }
                    .getOrNull() ?: return
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        AppLogger.d(TAG, "Network available callback triggered")
                        onNetworkAvailable()
                    }
                }
            val request =
                NetworkRequest.Builder()
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                    .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .build()
            runCatching {
                cm.registerNetworkCallback(request, callback)
                networkCallback = callback
            }
                .onFailure { e ->
                    AppLogger.w(TAG, "Unable to register network callback: ${e.message}", e)
                }
        }
    }

    override fun stopObservingNetwork() {
        synchronized(callbackLock) { stopObservingNetworkLocked() }
    }

    private fun stopObservingNetworkLocked() {
        val existing = networkCallback ?: return
        networkCallback = null
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(existing)
        }
    }

    override fun isNetworkAvailable(): Boolean = isNetworkAvailable(SyncBackendType.WEBDAV)

    override fun isNetworkAvailable(backendType: SyncBackendType): Boolean {
        if (backendType == SyncBackendType.LOCAL_FOLDER) return true
        return runCatching {
                val cm =
                    context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                        ?: return@runCatching true
                val network = cm.activeNetwork ?: return@runCatching false
                val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            }
            .getOrDefault(true)
    }

    private fun isOnMeteredCellularWithoutLanOrVpn(): Boolean {
        return runCatching {
                val cm =
                    context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                        ?: return@runCatching false
                val network = cm.activeNetwork ?: return@runCatching false
                val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
                val hasLanOrVpn =
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                !hasLanOrVpn &&
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }
            .getOrDefault(false)
    }

    companion object {
        private const val TAG = "AndroidSyncScheduler"
    }
}
