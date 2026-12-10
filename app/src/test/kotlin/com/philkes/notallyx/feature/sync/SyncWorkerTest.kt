package com.philkes.notallyx.feature.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
}
