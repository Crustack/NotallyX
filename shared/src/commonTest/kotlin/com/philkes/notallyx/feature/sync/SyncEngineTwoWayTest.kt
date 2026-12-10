package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.createNoteUrl
import com.philkes.notallyx.data.model.extensions.getNoteIdFromUrl
import com.philkes.notallyx.feature.sync.crypto.JvmSyncCrypto
import com.philkes.notallyx.feature.sync.engine.SyncEngine
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncEngineTwoWayTest {

    private lateinit var tempDirA: File
    private lateinit var tempDirB: File
    private lateinit var dbA: NotallyDatabase
    private lateinit var dbB: NotallyDatabase
    private lateinit var webDav: FakeWebDavClient
    private val crypto = JvmSyncCrypto()

    @Before
    fun setUp() {
        tempDirA =
            File(System.getProperty("java.io.tmpdir"), "notallyx-twoway-a-${System.nanoTime()}")
                .apply { mkdirs() }
        tempDirB =
            File(System.getProperty("java.io.tmpdir"), "notallyx-twoway-b-${System.nanoTime()}")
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

    private fun note(
        title: String,
        body: String = "",
        type: Type = Type.NOTE,
        items: List<ListItem> = emptyList(),
        spans: List<SpanRepresentation> = emptyList(),
        labels: List<String> = emptyList(),
        images: List<FileAttachment> = emptyList(),
        ts: Long = 1_700_000_000_000L,
    ) =
        BaseNote(
            id = 0L,
            type = type,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = ts,
            modifiedTimestamp = ts,
            labels = labels,
            body = body,
            spans = spans,
            items = items,
            images = images,
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun incrementalSync_transfersOnlyChangedNoteAndPreservesAttachmentReferences() = runTest {
        val engineA = SyncEngine(dbA, webDav, crypto, kdfIterations = 1_000)
        val engineB = SyncEngine(dbB, webDav, crypto, kdfIterations = 1_000)

        val img = FileAttachment("photo_1.jpg", "vacation.jpg", "image/jpeg")
        val id1 = dbA.getBaseNoteDao().insert(note("Note 1", "Body 1", images = listOf(img)))
        dbA.getBaseNoteDao().insert(note("Note 2", "Body 2"))
        dbA.getBaseNoteDao().insert(note("Note 3", "Body 3"))

        engineA.sync(cfg, "pw", "").getOrThrow()
        engineB.sync(cfg, "pw", "").getOrThrow()

        // Edit only Note 1 on Desktop (Device B) — preserve images via copy()
        webDav.resetCounters()
        val note1OnB = dbB.getBaseNoteDao().getAll().first { it.title == "Note 1" }
        assertEquals(listOf(img), note1OnB.images)
        dbB.getBaseNoteDao()
            .insert(
                note1OnB.copy(body = "Edited on Desktop", modifiedTimestamp = 1_700_000_100_000L)
            )

        val pushSummary = engineB.sync(cfg, "pw", "").getOrThrow()
        assertEquals(1, pushSummary.uploadedNotes)
        assertEquals(0, pushSummary.downloadedNotes)
        assertEquals(1, webDav.putCount.get())

        webDav.resetCounters()
        val pullSummary = engineA.sync(cfg, "pw", "").getOrThrow()
        assertEquals(0, pullSummary.uploadedNotes)
        assertEquals(1, pullSummary.downloadedNotes)

        val note1OnA = dbA.getBaseNoteDao().get(id1)!!
        assertEquals("Edited on Desktop", note1OnA.body)
        assertEquals("Attachment metadata must survive Desktop edit", listOf(img), note1OnA.images)
    }

    @Test
    fun permanentDeletion_propagatesViaTombstoneAndNeverResurrects() = runTest {
        val engineA = SyncEngine(dbA, webDav, crypto, kdfIterations = 1_000)
        val engineB = SyncEngine(dbB, webDav, crypto, kdfIterations = 1_000)

        val idA = dbA.getBaseNoteDao().insert(note("Temp Note", "Delete me"))
        engineA.sync(cfg, "pw", "").getOrThrow()
        engineB.sync(cfg, "pw", "").getOrThrow()
        assertEquals(1, dbB.getBaseNoteDao().count())

        // Permanently delete on Device B
        val idB = dbB.getBaseNoteDao().getAll().single().id
        dbB.getBaseNoteDao().delete(idB)
        engineB.sync(cfg, "pw", "").getOrThrow()

        // Sync on Device A -> must delete locally and stay deleted on subsequent syncs
        val summaryA = engineA.sync(cfg, "pw", "").getOrThrow()
        assertEquals(1, summaryA.deletedNotes)
        assertNull(dbA.getBaseNoteDao().get(idA))

        engineA.sync(cfg, "pw", "").getOrThrow()
        engineB.sync(cfg, "pw", "").getOrThrow()
        assertEquals(0, dbA.getBaseNoteDao().count())
        assertEquals(0, dbB.getBaseNoteDao().count())
    }

    @Test
    fun noteToNoteLinksAndLabelDeletes_syncAccuratelyAcrossDevices() = runTest {
        val engineA = SyncEngine(dbA, webDav, crypto, kdfIterations = 1_000)
        val engineB = SyncEngine(dbB, webDav, crypto, kdfIterations = 1_000)

        // Pre-seed an extra note on Device B so local IDs differ from Device A!
        dbB.getBaseNoteDao().insert(note("Spacer 1", "Spacer"))
        dbB.getBaseNoteDao().insert(note("Spacer 2", "Spacer"))

        dbA.getLabelDao().insert(Label("Projects", 1))
        val targetIdA =
            dbA.getBaseNoteDao()
                .insert(note("Target Note", "Target body", labels = listOf("Projects")))
        val linkSpan =
            SpanRepresentation(0, 11, link = true, linkData = targetIdA.createNoteUrl(Type.NOTE))
        dbA.getBaseNoteDao().insert(note("Source Note", "Open target", spans = listOf(linkSpan)))

        engineA.sync(cfg, "pw", "").getOrThrow()
        engineB.sync(cfg, "pw", "").getOrThrow()

        val sourceOnB = dbB.getBaseNoteDao().getAll().first { it.title == "Source Note" }
        val targetOnB = dbB.getBaseNoteDao().getAll().first { it.title == "Target Note" }
        assertNotNull(sourceOnB.spans.single().linkData)
        assertEquals(targetOnB.id, sourceOnB.spans.single().linkData!!.getNoteIdFromUrl())

        // Delete label "Projects" on Device B -> sync -> must delete on Device A
        dbB.getCommonDao().deleteLabel("Projects")
        engineB.sync(cfg, "pw", "").getOrThrow()
        engineA.sync(cfg, "pw", "").getOrThrow()

        assertTrue(dbA.getLabelDao().getAll().first().isEmpty())
    }
}
