package com.philkes.notallyx.desktop.test

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.preference.DesktopSecurePreferencesStore
import com.philkes.notallyx.core.preference.SECURE_PREFERENCES_FILE_NAME
import com.philkes.notallyx.core.preference.SecurePreferencesStore
import com.philkes.notallyx.desktop.DesktopPreferencesStore
import com.philkes.notallyx.desktop.di.desktopAppModules
import com.philkes.notallyx.desktop.sync.DesktopSyncBackgroundScheduler
import com.philkes.notallyx.feature.sync.SyncConfigStore
import com.philkes.notallyx.feature.sync.SyncCoordinator
import com.philkes.notallyx.feature.sync.SyncStatus
import com.philkes.notallyx.feature.sync.crypto.SyncCrypto
import com.philkes.notallyx.feature.sync.webdav.WebDavClient
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class DesktopSyncIntegrationTest {

    @Test
    fun desktopSyncBindings_resolveAndEncryptCredentialsAtRest() = runTest {
        val tempDir =
            File(System.getProperty("java.io.tmpdir"), "notallyx-desktop-sync-${System.nanoTime()}")
                .apply { mkdirs() }
        val isolatedPathModule = module {
            single<PathProvider> { DesktopPathProvider(baseDirOverride = tempDir) }
        }
        val koinApp = koinApplication {
            allowOverride(true)
            modules(desktopAppModules + isolatedPathModule)
        }
        var db: NotallyDatabase? = null
        try {
            val koin = koinApp.koin
            db = koin.get<NotallyDatabase>()
            val secureStore = koin.get<SecurePreferencesStore>()
            val webDavClient = koin.get<WebDavClient>()
            val crypto = koin.get<SyncCrypto>()
            val configStore = koin.get<SyncConfigStore>()
            val coordinator = koin.get<SyncCoordinator>()
            val scheduler = koin.get<DesktopSyncBackgroundScheduler>()

            assertTrue(secureStore is DesktopSecurePreferencesStore)
            assertNotNull(webDavClient)
            assertNotNull(crypto)
            assertNotNull(configStore)
            assertEquals(SyncStatus.Disabled, coordinator.status.value)

            // Store secrets and verify encrypted file on disk does NOT contain plaintext
            secureStore.dataStore.updateData {
                it.copy(syncPassword = "my-webdav-secret-pw", syncPassphrase = "my-e2ee-secret-key")
            }
            val loaded = secureStore.dataStore.data.first()
            assertEquals("my-webdav-secret-pw", loaded.syncPassword)
            assertEquals("my-e2ee-secret-key", loaded.syncPassphrase)

            val rawFile =
                DesktopPathProvider(baseDirOverride = tempDir)
                    .getDataStoreFile(SECURE_PREFERENCES_FILE_NAME)
            assertTrue(rawFile.exists())
            val rawDiskContent = rawFile.readBytes().decodeToString()
            assertFalse(rawDiskContent.contains("my-webdav-secret-pw"))
            assertFalse(rawDiskContent.contains("my-e2ee-secret-key"))

            // Verify DesktopPreferencesStore export never leaks sync credentials
            val prefsStore = koin.get<DesktopPreferencesStore>()
            val exportedJson = prefsStore.exportToJson()
            assertFalse(exportedJson.contains("my-webdav-secret-pw"))
            assertFalse(exportedJson.contains("my-e2ee-secret-key"))

            // Disconnect clears credentials cleanly
            coordinator.disconnect()
            val afterDisconnect = secureStore.dataStore.data.first()
            assertEquals("", afterDisconnect.syncPassword)
            assertEquals("", afterDisconnect.syncPassphrase)

            scheduler.shutdown()
        } finally {
            runCatching { db?.close() }
            NotallyDatabase.clearInstance()
            koinApp.close()
            tempDir.deleteRecursively()
        }
    }
}
