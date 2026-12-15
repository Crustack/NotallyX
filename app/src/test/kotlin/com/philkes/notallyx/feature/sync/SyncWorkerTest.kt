package com.philkes.notallyx.feature.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class SyncWorkerTest {

    private class FakeSyncCoordinator(
        initialConfig: SyncConfig,
        private val syncResult: Result<SyncSummary>,
    ) : SyncCoordinator {
        var syncNowCalls = 0
        override val status: StateFlow<SyncStatus> = MutableStateFlow(SyncStatus.Disabled)
        override val config: StateFlow<SyncConfig> = MutableStateFlow(initialConfig)

        override fun startObservingDatabase() {}

        override fun stopObservingDatabase() {}

        override suspend fun testConnection(credentials: WebDavCredentials) = Result.success(Unit)

        override suspend fun saveConfiguration(
            credentials: WebDavCredentials,
            encryptionEnabled: Boolean,
            encryptionPassphrase: String,
            autoSyncEnabled: Boolean,
            syncIntervalMinutes: Int,
            enableSync: Boolean,
            localFolderDisplayName: String,
        ) = Result.success(Unit)

        override suspend fun syncNow(): Result<SyncSummary> {
            syncNowCalls++
            return syncResult
        }

        override fun onAppForegrounded() {}

        override suspend fun setEnabled(enabled: Boolean) {}

        override suspend fun setAutoSync(autoSyncEnabled: Boolean, intervalMinutes: Int) {}

        override suspend fun disconnect() {}

        override suspend fun dismissConflictNotice() {}
    }

    private fun buildWorker(coordinator: SyncCoordinator): SyncWorker {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = SyncWorker(appContext, workerParameters, coordinator)
            }
        return TestListenableWorkerBuilder<SyncWorker>(context).setWorkerFactory(factory).build()
    }

    @Test
    fun doWork_skipsWhenDisabled() = runTest {
        val coordinator =
            FakeSyncCoordinator(SyncConfig(enabled = false), Result.success(SyncSummary()))
        val result = buildWorker(coordinator).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(0, coordinator.syncNowCalls)
    }

    @Test
    fun doWork_succeedsWhenEnabledAndSyncSucceeds() = runTest {
        val coordinator =
            FakeSyncCoordinator(SyncConfig(enabled = true), Result.success(SyncSummary()))
        val result = buildWorker(coordinator).doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(1, coordinator.syncNowCalls)
    }

    @Test
    fun doWork_retriesOnNetworkUnavailable() = runTest {
        val coordinator =
            FakeSyncCoordinator(
                SyncConfig(enabled = true),
                Result.failure(SyncException(SyncError.NetworkUnavailable)),
            )
        val result = buildWorker(coordinator).doWork()
        assertEquals(ListenableWorker.Result.retry(), result)
    }

    @Test
    fun doWork_failsWithoutRetryOnAuthenticationError() = runTest {
        val coordinator =
            FakeSyncCoordinator(
                SyncConfig(enabled = true),
                Result.failure(SyncException(SyncError.AuthenticationFailed)),
            )
        val result = buildWorker(coordinator).doWork()
        assertEquals(ListenableWorker.Result.failure(), result)
    }

    @Test
    fun androidScheduler_isNetworkAvailableSupportsLocalWifiAndDetectsOffline() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val scheduler = AndroidSyncBackgroundScheduler(context)

        // No active network -> offline
        shadowOf(cm).setActiveNetworkInfo(null)
        shadowOf(cm).setDefaultNetworkActive(false)
        val network = cm.activeNetwork
        if (network != null) {
            shadowOf(cm).setNetworkCapabilities(network, ShadowNetworkCapabilities.newInstance())
            assertFalse(scheduler.isNetworkAvailable(SyncBackendType.SMB))
            assertTrue(scheduler.isNetworkAvailable(SyncBackendType.LOCAL_FOLDER))

            // Local-only Wi-Fi (no NET_CAPABILITY_INTERNET) -> still usable for LAN SMB
            val localWifiCaps = ShadowNetworkCapabilities.newInstance()
            shadowOf(localWifiCaps).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowOf(cm).setNetworkCapabilities(network, localWifiCaps)
            assertTrue(scheduler.isNetworkAvailable(SyncBackendType.SMB))
        }
    }

    @Test
    fun androidScheduler_schedulesAndCancelsOneTimeNetworkRetryWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().build(),
        )
        val workManager = WorkManager.getInstance(context)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val scheduler = AndroidSyncBackgroundScheduler(context)

        // On metered cellular (no Wi-Fi/VPN), SMB retry requires UNMETERED (Wi-Fi)
        val activeNetwork = cm.activeNetwork
        if (activeNetwork != null) {
            val cellularCaps = ShadowNetworkCapabilities.newInstance()
            shadowOf(cellularCaps).addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            shadowOf(cellularCaps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowOf(cm).setNetworkCapabilities(activeNetwork, cellularCaps)

            scheduler.scheduleRetryOnNetworkAvailable(SyncBackendType.SMB)
            val smbInfos = workManager.getWorkInfosForUniqueWork(SyncWorker.RETRY_WORK_NAME).get()
            assertEquals(1, smbInfos.size)
            assertEquals(WorkInfo.State.ENQUEUED, smbInfos.single().state)
            assertEquals(NetworkType.UNMETERED, smbInfos.single().constraints.requiredNetworkType)
        }

        // WebDAV retry uses CONNECTED
        scheduler.scheduleRetryOnNetworkAvailable(SyncBackendType.WEBDAV)
        val davInfos = workManager.getWorkInfosForUniqueWork(SyncWorker.RETRY_WORK_NAME).get()
        assertEquals(1, davInfos.size)
        assertEquals(NetworkType.CONNECTED, davInfos.single().constraints.requiredNetworkType)

        // Cancelling removes pending retry
        scheduler.cancelPendingRetry()
        val afterCancel = workManager.getWorkInfosForUniqueWork(SyncWorker.RETRY_WORK_NAME).get()
        assertTrue(afterCancel.all { it.state == WorkInfo.State.CANCELLED })

        // Observing network registers and unregisters cleanly without throwing
        scheduler.startObservingNetwork {}
        scheduler.stopObservingNetwork()
    }
}
