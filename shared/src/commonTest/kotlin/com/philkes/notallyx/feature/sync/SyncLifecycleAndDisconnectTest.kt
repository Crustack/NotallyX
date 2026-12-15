package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.sync.crypto.JvmSyncCrypto
import com.philkes.notallyx.feature.sync.engine.SyncEngine
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncLifecycleAndDisconnectTest {

    private lateinit var tempDir: File
    private lateinit var db: NotallyDatabase
    private lateinit var webDav: FakeWebDavClient
    private val crypto = JvmSyncCrypto()

    @Before
    fun setUp() {
        tempDir =
            File(System.getProperty("java.io.tmpdir"), "notallyx-lifecycle-${System.nanoTime()}")
                .apply { mkdirs() }
        db =
            NotallyDatabase.createDatabase(
                DesktopDatabaseDriverFactory(DesktopPathProvider(baseDirOverride = tempDir)),
                inMemory = false,
            )
        webDav = FakeWebDavClient()
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    private fun sampleNote(title: String) =
        BaseNote(
            id = 0L,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_700_000_000_000L,
            modifiedTimestamp = 1_700_000_000_000L,
            labels = emptyList(),
            body = "Keep local",
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun pauseDisconnectAndReconnect_preservesLocalNotesClearsSecretsAndAvoidsDuplicates() =
        runTest {
            val configStore = InMemorySyncConfigStore()
            val secretStore = InMemorySecurePreferencesStore()
            var scheduledInterval: Int? = null
            val scheduler =
                object : SyncBackgroundScheduler {
                    override fun schedulePeriodicSync(intervalMinutes: Int) {
                        scheduledInterval = intervalMinutes
                    }

                    override fun cancelPeriodicSync() {
                        scheduledInterval = null
                    }

                    override fun isNetworkAvailable(): Boolean = true
                }

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val coordinator =
                DefaultSyncCoordinator(
                    databaseProvider = { db },
                    webDavClient = webDav,
                    syncEngineFactory = {
                        SyncEngine(
                            it,
                            webDav,
                            crypto,
                            kdfIterations = 1_000,
                            encryptionFeatureEnabled = true,
                        )
                    },
                    configStore = configStore,
                    securePreferencesStore = secretStore,
                    backgroundScheduler = scheduler,
                    scope = scope,
                    debounceMillis = 50L,
                    encryptionFeatureEnabled = true,
                )

            try {
                db.getBaseNoteDao().insert(sampleNote("My Personal Note"))
                val creds =
                    WebDavCredentials(
                        serverUrl = "https://dav.example.com/dav",
                        remoteBasePath = "/NotallyX",
                        username = "alice",
                        password = "pw-123",
                    )
                coordinator
                    .saveConfiguration(
                        credentials = creds,
                        encryptionEnabled = true,
                        encryptionPassphrase = "my-e2ee-pass",
                        autoSyncEnabled = true,
                        syncIntervalMinutes = 30,
                    )
                    .getOrThrow()
                assertEquals(30, scheduledInterval)

                coordinator.syncNow().getOrThrow()
                assertEquals("pw-123", secretStore.dataStore.data.first().syncPassword)
                assertEquals("my-e2ee-pass", secretStore.dataStore.data.first().syncPassphrase)

                // Pause sync -> zero network traffic
                coordinator.setEnabled(false)
                assertEquals(null, scheduledInterval)
                webDav.resetCounters()
                coordinator.syncNow().getOrThrow()
                assertEquals(0, webDav.requestCount.get())

                // Disconnect -> secrets cleared, config reset, local note untouched
                coordinator.disconnect()
                assertEquals("", secretStore.dataStore.data.first().syncPassword)
                assertEquals("", secretStore.dataStore.data.first().syncPassphrase)
                assertEquals(false, configStore.config.value.enabled)
                assertEquals(1, db.getBaseNoteDao().count())

                // Reconnect to same remote folder -> reconciles cleanly with zero duplicates
                coordinator
                    .saveConfiguration(
                        credentials = creds,
                        encryptionEnabled = true,
                        encryptionPassphrase = "my-e2ee-pass",
                        autoSyncEnabled = true,
                        syncIntervalMinutes = 15,
                    )
                    .getOrThrow()
                coordinator.syncNow().getOrThrow()
                assertEquals(1, db.getBaseNoteDao().count())
                assertEquals("My Personal Note", db.getBaseNoteDao().getAll().single().title)
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun offlineStatusAndDebouncedAutoSync_handleConnectivityCleanly() = runTest {
        val configStore = InMemorySyncConfigStore()
        val secretStore = InMemorySecurePreferencesStore()
        var online = false
        val scheduler =
            object : SyncBackgroundScheduler {
                override fun schedulePeriodicSync(intervalMinutes: Int) {}

                override fun cancelPeriodicSync() {}

                override fun isNetworkAvailable(): Boolean = online
            }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator =
            DefaultSyncCoordinator(
                databaseProvider = { db },
                webDavClient = webDav,
                syncEngineFactory = { SyncEngine(it, webDav, crypto, kdfIterations = 1_000) },
                configStore = configStore,
                securePreferencesStore = secretStore,
                backgroundScheduler = scheduler,
                scope = scope,
                debounceMillis = 100L,
            )

        try {
            online = true
            coordinator
                .saveConfiguration(
                    credentials =
                        WebDavCredentials(
                            serverUrl = "https://dav.example.com/dav",
                            remoteBasePath = "/NotallyX",
                            username = "alice",
                            password = "pw",
                        ),
                    encryptionEnabled = false,
                    encryptionPassphrase = "",
                    autoSyncEnabled = true,
                    syncIntervalMinutes = 30,
                )
                .getOrThrow()

            // Go offline -> syncNow transitions to Offline cleanly
            online = false
            val offlineResult = coordinator.syncNow()
            assertTrue(offlineResult.isFailure)
            assertTrue(coordinator.status.value is SyncStatus.Offline)

            // Go back online and observe Room auto-sync debounce
            online = true
            coordinator.startObservingDatabase()
            // Give Invalidator collector a moment to register on Dispatchers.IO
            kotlinx.coroutines.withContext(Dispatchers.IO) { delay(100L) }
            db.getBaseNoteDao().insert(sampleNote("Auto Synced Note"))
            var synced = false
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                repeat(40) {
                    if (webDav.allFilePaths().any { it.startsWith("notes/") }) {
                        synced = true
                        return@withContext
                    }
                    delay(50L)
                }
            }
            assertTrue("Expected debounced auto-sync to upload note", synced)
        } finally {
            coordinator.stopObservingDatabase()
            scope.cancel()
        }
    }

    @Test
    fun defaultFeatureFlag_disablesEncryptionAndNeverStoresPassphrase() = runTest {
        val configStore = InMemorySyncConfigStore()
        val secretStore = InMemorySecurePreferencesStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator =
            DefaultSyncCoordinator(
                databaseProvider = { db },
                webDavClient = webDav,
                syncEngineFactory = { SyncEngine(it, webDav, crypto, kdfIterations = 1_000) },
                configStore = configStore,
                securePreferencesStore = secretStore,
                scope = scope,
            )
        try {
            coordinator
                .saveConfiguration(
                    credentials =
                        WebDavCredentials(
                            serverUrl = "https://dav.example.com/dav",
                            remoteBasePath = "/NotallyX",
                            username = "alice",
                            password = "pw",
                        ),
                    encryptionEnabled = true,
                    encryptionPassphrase = "should-not-be-saved",
                    autoSyncEnabled = true,
                    syncIntervalMinutes = 30,
                )
                .getOrThrow()
            assertEquals(false, configStore.config.value.encryptionEnabled)
            assertEquals("", secretStore.dataStore.data.first().syncPassphrase)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun offlineSync_schedulesOneTimeRetryAndAutoRetriesWhenNetworkReturns() = runTest {
        val configStore = InMemorySyncConfigStore()
        val secretStore = InMemorySecurePreferencesStore()
        var online = false
        var retryScheduledFor: SyncBackendType? = null
        var retryCancelledCount = 0
        var networkCallback: (() -> Unit)? = null
        val scheduler =
            object : SyncBackgroundScheduler {
                override fun schedulePeriodicSync(intervalMinutes: Int) {}

                override fun cancelPeriodicSync() {}

                override fun scheduleRetryOnNetworkAvailable(backendType: SyncBackendType) {
                    retryScheduledFor = backendType
                }

                override fun cancelPendingRetry() {
                    retryCancelledCount++
                }

                override fun startObservingNetwork(onNetworkAvailable: () -> Unit) {
                    networkCallback = onNetworkAvailable
                }

                override fun stopObservingNetwork() {
                    networkCallback = null
                }

                override fun isNetworkAvailable(): Boolean = online
            }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator =
            DefaultSyncCoordinator(
                databaseProvider = { db },
                webDavClient = webDav,
                syncEngineFactory = { SyncEngine(it, webDav, crypto, kdfIterations = 1_000) },
                configStore = configStore,
                securePreferencesStore = secretStore,
                backgroundScheduler = scheduler,
                scope = scope,
                debounceMillis = 50L,
                reconnectDelayMillis = 20L,
            )

        try {
            online = true
            coordinator
                .saveConfiguration(
                    credentials =
                        WebDavCredentials(
                            serverUrl = "https://dav.example.com/dav",
                            remoteBasePath = "/NotallyX",
                            username = "alice",
                            password = "pw",
                        ),
                    encryptionEnabled = false,
                    encryptionPassphrase = "",
                    autoSyncEnabled = true,
                    syncIntervalMinutes = 0, // Manual & on-edit only — still retries on reconnect!
                )
                .getOrThrow()

            // Device goes offline and user creates a note -> syncNow marks Offline & schedules
            // retry
            online = false
            db.getBaseNoteDao().insert(sampleNote("Offline Note"))
            val offlineResult = coordinator.syncNow()
            assertTrue(offlineResult.isFailure)
            assertTrue(coordinator.status.value is SyncStatus.Offline)
            assertEquals(SyncBackendType.WEBDAV, retryScheduledFor)

            // Wi-Fi reconnects -> NetworkCallback fires -> coordinator automatically retries sync
            val cancelCountBeforeReconnect = retryCancelledCount
            online = true
            networkCallback?.invoke()

            var synced = false
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                repeat(40) {
                    if (
                        coordinator.status.value is SyncStatus.Idle &&
                            webDav.allFilePaths().any { it.startsWith("notes/") }
                    ) {
                        synced = true
                        return@withContext
                    }
                    delay(50L)
                }
            }
            assertTrue("Expected offline note to auto-sync once network returned", synced)
            assertTrue(
                "Expected pending retry job to be cancelled after sync succeeded",
                retryCancelledCount > cancelCountBeforeReconnect,
            )
        } finally {
            coordinator.stopObservingDatabase()
            scope.cancel()
        }
    }
}
