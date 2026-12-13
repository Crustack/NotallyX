package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.core.platform.DesktopPathProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncSecurityRedactionTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-security-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun syncConfigFile_neverContainsSecrets() = runTest {
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = DataStoreSyncConfigStore(pathProvider, scope)
            store.update {
                it.copy(
                    enabled = true,
                    serverUrl = "https://dav.example.com/dav",
                    remoteBasePath = "/NotallyX",
                    username = "alice",
                    encryptionEnabled = true,
                )
            }
            val configFile = pathProvider.getDataStoreFile(SYNC_CONFIG_FILE_NAME)
            assertTrue(configFile.exists())
            val raw = configFile.readText()
            assertFalse(raw.contains("syncPassword"))
            assertFalse(raw.contains("syncPassphrase"))
            assertFalse(raw.contains("super-secret"))
        } finally {
            scope.cancel()
        }
    }
}
