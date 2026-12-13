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
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ConflictResolutionTest {

    private lateinit var tempDirA: File
    private lateinit var tempDirB: File
    private lateinit var dbA: NotallyDatabase
    private lateinit var dbB: NotallyDatabase
    private lateinit var webDav: FakeWebDavClient
    private val crypto = JvmSyncCrypto()

    @Before
    fun setUp() {
        tempDirA =
            File(System.getProperty("java.io.tmpdir"), "notallyx-conflict-a-${System.nanoTime()}")
                .apply { mkdirs() }
        tempDirB =
            File(System.getProperty("java.io.tmpdir"), "notallyx-conflict-b-${System.nanoTime()}")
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

    private val cfg =
        SyncConfig(
            enabled = true,
            serverUrl = "https://dav.example.com/dav",
            remoteBasePath = "/NotallyX",
            username = "user",
        )

    private fun note(title: String, body: String, modTs: Long = 1_700_000_000_000L) =
        BaseNote(
            id = 0L,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_700_000_000_000L,
            modifiedTimestamp = modTs,
            labels = listOf("Shared"),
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

    @Test
    fun concurrentEditsToSameNote_preservesBothVersionsViaConflictCopy() = runTest {
        val engineA = SyncEngine(dbA, webDav, crypto, kdfIterations = 1_000)
        val engineB = SyncEngine(dbB, webDav, crypto, kdfIterations = 1_000)

        dbA.getBaseNoteDao().insert(note("Meeting Notes", "Initial"))
        engineA.sync(cfg, "pw", "").getOrThrow()
        engineB.sync(cfg, "pw", "").getOrThrow()

        // Both edit offline with different bodies; Desktop (B) edit is newer
        val noteA = dbA.getBaseNoteDao().getAll().single()
        val noteB = dbB.getBaseNoteDao().getAll().single()
        dbA.getBaseNoteDao()
            .insert(noteA.copy(body = "Edit from Android", modifiedTimestamp = 1_700_000_010_000L))
        dbB.getBaseNoteDao()
            .insert(noteB.copy(body = "Edit from Desktop", modifiedTimestamp = 1_700_000_020_000L))

        // Android pushes first, then Desktop syncs and hits conflict
        engineA.sync(cfg, "pw", "").getOrThrow()
        val summaryB = engineB.sync(cfg, "pw", "").getOrThrow()
        assertEquals(1, summaryB.conflictsCreated)

        // Android pulls the converged result + conflict copy
        engineA.sync(cfg, "pw", "").getOrThrow()

        val allA = dbA.getBaseNoteDao().getAll()
        val allB = dbB.getBaseNoteDao().getAll()
        assertEquals(2, allA.size)
        assertEquals(2, allB.size)

        val primaryA = allA.first { it.title == "Meeting Notes" }
        val conflictA = allA.first { it.title.startsWith("Meeting Notes (Conflict ") }
        assertEquals("Edit from Desktop", primaryA.body)
        assertEquals("Edit from Android", conflictA.body)
        assertEquals(listOf("Shared"), conflictA.labels)
    }

    @Test
    fun deleteOnOneDeviceWhileEditedOnOther_preservesUnsyncedEdit() = runTest {
        val engineA = SyncEngine(dbA, webDav, crypto, kdfIterations = 1_000)
        val engineB = SyncEngine(dbB, webDav, crypto, kdfIterations = 1_000)

        dbA.getBaseNoteDao().insert(note("Important", "v1"))
        engineA.sync(cfg, "pw", "").getOrThrow()
        engineB.sync(cfg, "pw", "").getOrThrow()

        // Device A permanently deletes while Device B edits offline
        val idA = dbA.getBaseNoteDao().getAll().single().id
        dbA.getBaseNoteDao().delete(idA)
        val noteB = dbB.getBaseNoteDao().getAll().single()
        dbB.getBaseNoteDao()
            .insert(
                noteB.copy(body = "Critical unsynced edit", modifiedTimestamp = 1_700_000_050_000L)
            )

        engineA.sync(cfg, "pw", "").getOrThrow()
        engineB.sync(cfg, "pw", "").getOrThrow()
        engineA.sync(cfg, "pw", "").getOrThrow()

        // Both devices must preserve "Critical unsynced edit"
        assertEquals("Critical unsynced edit", dbA.getBaseNoteDao().getAll().single().body)
        assertEquals("Critical unsynced edit", dbB.getBaseNoteDao().getAll().single().body)
    }

    @Test
    fun midSyncNetworkDrop_leavesZeroCorruptionAndConvergesOnRetry() = runTest {
        val engineA = SyncEngine(dbA, webDav, crypto, kdfIterations = 1_000)
        val engineB = SyncEngine(dbB, webDav, crypto, kdfIterations = 1_000)

        dbA.getBaseNoteDao().insert(note("Note 1", "Body 1"))
        dbA.getBaseNoteDao().insert(note("Note 2", "Body 2"))
        dbA.getBaseNoteDao().insert(note("Note 3", "Body 3"))

        // Inject drop on the 3rd PUT (mid-sync)
        webDav.failOnPutNumber = 3
        val failed = engineA.sync(cfg, "pw", "")
        assertTrue(failed.isFailure)
        assertEquals(
            SyncError.NetworkUnavailable,
            (failed.exceptionOrNull() as SyncException).error,
        )

        // Clear fault and retry -> all 3 notes converge cleanly
        webDav.failOnPutNumber = null
        engineA.sync(cfg, "pw", "").getOrThrow()
        engineB.sync(cfg, "pw", "").getOrThrow()

        assertEquals(
            listOf("Note 1", "Note 2", "Note 3"),
            dbB.getBaseNoteDao().getAll().map { it.title }.sorted(),
        )
    }
}
