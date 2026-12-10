package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.preference.SecurePreferencesStore
import com.philkes.notallyx.core.preference.model.SecurePreferences
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.sync.crypto.JvmSyncCrypto
import com.philkes.notallyx.feature.sync.engine.SyncEngine
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class InMemorySecurePreferencesStore(initial: SecurePreferences = SecurePreferences()) :
    SecurePreferencesStore {
    private val state = MutableStateFlow(initial)
    override val dataStore =
        object : androidx.datastore.core.DataStore<SecurePreferences> {
            override val data: Flow<SecurePreferences> = state

            override suspend fun updateData(
                transform: suspend (t: SecurePreferences) -> SecurePreferences
            ): SecurePreferences {
                val updated = transform(state.value)
                state.value = updated
                return updated
            }
        }
}

class SyncEngineInitialSyncTest {

    private lateinit var tempDirA: File
    private lateinit var tempDirB: File
    private lateinit var dbA: NotallyDatabase
    private lateinit var dbB: NotallyDatabase
    private lateinit var webDav: FakeWebDavClient
    private val crypto = JvmSyncCrypto()

    @Before
    fun setUp() {
        tempDirA =
            File(System.getProperty("java.io.tmpdir"), "notallyx-sync-a-${System.nanoTime()}")
                .apply { mkdirs() }
        tempDirB =
            File(System.getProperty("java.io.tmpdir"), "notallyx-sync-b-${System.nanoTime()}")
                .apply { mkdirs() }
        dbA =
            NotallyDatabase.createDatabase(
                DesktopDatabaseDriverFactory(DesktopPathProvider(baseDirOverride = tempDirA)),
                inMemory = false,
            )
        dbB =
            NotallyDatabase.createDatabase(
                DesktopDatabaseDriverFactory(DesktopPathProvider(baseDirOverride = tempDirB)),
                inMemory = false,
            )
        webDav = FakeWebDavClient()
    }

    @After
    fun tearDown() {
        dbA.close()
        dbB.close()
        tempDirA.deleteRecursively()
        tempDirB.deleteRecursively()
    }

    private fun testNote(title: String, body: String, ts: Long = 1_700_000_000_000L) =
        BaseNote(
            id = 0L,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = ts,
            modifiedTimestamp = ts,
            labels = emptyList(),
            body = body,
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    private fun syncConfig(encryptionEnabled: Boolean = false) =
        SyncConfig(
            enabled = true,
            serverUrl = "https://dav.example.com/files/alice",
            remoteBasePath = "/NotallyX",
            username = "alice",
            encryptionEnabled = encryptionEnabled,
        )

    @Test
    fun initialSync_mergesPreExistingNotesFromAndroidAndDesktopWithoutDataLoss() = runTest {
        dbA.getBaseNoteDao().insert(testNote("Android A", "Body A"))
        dbA.getBaseNoteDao().insert(testNote("Android B", "Body B"))
        dbA.getLabelDao().insert(Label("Phone", 0))

        dbB.getBaseNoteDao().insert(testNote("Desktop C", "Body C"))
        dbB.getLabelDao().insert(Label("PC", 0))

        val engineA =
            SyncEngine(
                dbA,
                webDav,
                crypto,
                kdfIterations = 1_000,
                encryptionFeatureEnabled = true,
            )
        val engineB =
            SyncEngine(
                dbB,
                webDav,
                crypto,
                kdfIterations = 1_000,
                encryptionFeatureEnabled = true,
            )

        engineA.sync(syncConfig(), "secret", "").getOrThrow()
        engineB.sync(syncConfig(), "secret", "").getOrThrow()
        engineA.sync(syncConfig(), "secret", "").getOrThrow()

        val titlesA = dbA.getBaseNoteDao().getAll().map { it.title }.sorted()
        val titlesB = dbB.getBaseNoteDao().getAll().map { it.title }.sorted()
        assertEquals(listOf("Android A", "Android B", "Desktop C"), titlesA)
        assertEquals(titlesA, titlesB)

        val labelsA = dbA.getLabelDao().getAll().first().map { it.value }.sorted()
        val labelsB = dbB.getLabelDao().getAll().first().map { it.value }.sorted()
        assertEquals(listOf("PC", "Phone"), labelsA)
        assertEquals(labelsA, labelsB)
    }

    @Test
    fun initialSync_deduplicatesIdenticalPreExistingNotesOnBothDevices() = runTest {
        dbA.getBaseNoteDao().insert(testNote("Shared Note", "Exact same body"))
        dbB.getBaseNoteDao().insert(testNote("Shared Note", "Exact same body"))

        val engineA =
            SyncEngine(
                dbA,
                webDav,
                crypto,
                kdfIterations = 1_000,
                encryptionFeatureEnabled = true,
            )
        val engineB =
            SyncEngine(
                dbB,
                webDav,
                crypto,
                kdfIterations = 1_000,
                encryptionFeatureEnabled = true,
            )

        engineA.sync(syncConfig(), "secret", "").getOrThrow()
        engineB.sync(syncConfig(), "secret", "").getOrThrow()

        assertEquals(1, dbA.getBaseNoteDao().count())
        assertEquals(1, dbB.getBaseNoteDao().count())
    }

    @Test
    fun initialSync_withE2EE_encryptsRemotePayloadAndRejectsWrongPassphrase() = runTest {
        dbA.getBaseNoteDao().insert(testNote("Top Secret", "Super confidential text"))

        val engineA =
            SyncEngine(
                dbA,
                webDav,
                crypto,
                kdfIterations = 1_000,
                encryptionFeatureEnabled = true,
            )
        val engineB =
            SyncEngine(
                dbB,
                webDav,
                crypto,
                kdfIterations = 1_000,
                encryptionFeatureEnabled = true,
            )

        engineA.sync(syncConfig(encryptionEnabled = true), "secret", "my-passphrase").getOrThrow()

        // Verify remote note file does not contain plaintext
        val noteFiles = webDav.allFilePaths().filter { it.startsWith("notes/") }
        assertEquals(1, noteFiles.size)
        val rawText = webDav.getRawFile(noteFiles.single())!!.bytes.decodeToString()
        assertTrue(!rawText.contains("Super confidential text"))
        assertTrue(rawText.contains("AES-256-GCM"))

        // Wrong passphrase on Device B must fail cleanly without modifying remote
        val wrongPass =
            engineB.sync(syncConfig(encryptionEnabled = true), "secret", "wrong-passphrase")
        assertTrue(wrongPass.isFailure)
        assertEquals(
            SyncError.InvalidPassphrase,
            (wrongPass.exceptionOrNull() as SyncException).error,
        )

        // Missing passphrase on Device B must require passphrase
        val missingPass = engineB.sync(syncConfig(encryptionEnabled = true), "secret", "")
        assertTrue(missingPass.isFailure)
        assertEquals(
            SyncError.PassphraseRequired,
            (missingPass.exceptionOrNull() as SyncException).error,
        )

        // Correct passphrase decrypts and restores note on Device B
        engineB.sync(syncConfig(encryptionEnabled = true), "secret", "my-passphrase").getOrThrow()
        val notesB = dbB.getBaseNoteDao().getAll()
        assertEquals(1, notesB.size)
        assertEquals("Top Secret", notesB[0].title)
        assertEquals("Super confidential text", notesB[0].body)
    }

    @Test
    fun syncEngine_whenEncryptionFeatureDisabled_ignoresEncryptionFlagAndSyncsPlaintext() =
        runTest {
            dbA.getBaseNoteDao().insert(testNote("Plain Note", "Hello world"))
            val engineA = SyncEngine(dbA, webDav, crypto, kdfIterations = 1_000)
            engineA
                .sync(syncConfig(encryptionEnabled = true), "secret", "ignored-pass")
                .getOrThrow()

            val noteFiles = webDav.allFilePaths().filter { it.startsWith("notes/") }
            assertEquals(1, noteFiles.size)
            val rawText = webDav.getRawFile(noteFiles.single())!!.bytes.decodeToString()
            assertTrue(rawText.contains("Hello world"))
            assertTrue(!rawText.contains("AES-256-GCM"))
        }

    @Test
    fun disabledSync_makesZeroNetworkRequests() = runTest {
        val configStore = InMemorySyncConfigStore(SyncConfig(enabled = false))
        val secretStore = InMemorySecurePreferencesStore()
        val coordinator =
            DefaultSyncCoordinator(
                databaseProvider = { dbA },
                webDavClient = webDav,
                syncEngineFactory = { SyncEngine(it, webDav, crypto, kdfIterations = 1_000) },
                configStore = configStore,
                securePreferencesStore = secretStore,
            )

        coordinator.syncNow().getOrThrow()
        assertEquals(0, webDav.requestCount.get())
        assertEquals(SyncStatus.Disabled, coordinator.status.value)
    }
}
