package com.philkes.notallyx.core.database

import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import java.io.File
import java.util.Date
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contract S4 tests verifying bidirectional write/checkpoint/close/reopen/read SQLite compatibility
 * across independent [DesktopDatabaseDriverFactory] instances pointing to the exact same file on
 * disk. Runs identically on Android Host JVM and Desktop JVM.
 */
class CrossDriverStorageCompatibilityTest {

    private lateinit var tempDir: File
    private val openedDatabases = mutableListOf<NotallyDatabase>()

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-cross-driver-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
    }

    @After
    fun tearDown() {
        openedDatabases.forEach { db -> runCatching { db.close() } }
        openedDatabases.clear()
        tempDir.deleteRecursively()
    }

    private fun openFreshInstance(dataInPublic: Boolean): NotallyDatabase {
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val driverFactory = DesktopDatabaseDriverFactory(pathProvider)
        return NotallyDatabase.createDatabase(
                driverFactory = driverFactory,
                dataInPublic = dataInPublic,
                inMemory = false,
            )
            .also { openedDatabases.add(it) }
    }

    @Test
    fun bidirectionalWriteCheckpointReopenRead_preservesAllNoteTypesAndLabels() = runTest {
        verifyBidirectionalRoundTrip(dataInPublic = false)
    }

    @Test
    fun bidirectionalWriteCheckpointReopenRead_inPublicFolderLayout_preservesAllData() = runTest {
        verifyBidirectionalRoundTrip(dataInPublic = true)
    }

    private suspend fun verifyBidirectionalRoundTrip(dataInPublic: Boolean) {
        val textNote =
            BaseNote(
                id = 0L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = "#FAAFA9",
                title = "Writer A Text Note",
                pinned = true,
                timestamp = 1_700_000_000_000L,
                modifiedTimestamp = 1_700_000_010_000L,
                labels = listOf("Sync", "Shared"),
                body = "Rich formatted body written by Instance A",
                spans =
                    listOf(
                        SpanRepresentation(start = 0, end = 4, bold = true),
                        SpanRepresentation(
                            start = 5,
                            end = 14,
                            italic = true,
                            link = true,
                            linkData = "https://example.com",
                        ),
                    ),
                items = emptyList(),
                images = listOf(FileAttachment("img_a.jpg", "photo.jpg", "image/jpeg")),
                files = listOf(FileAttachment("doc_a.pdf", "spec.pdf", "application/pdf")),
                audios = listOf(Audio("clip_a.m4a", 4_500L, 1_700_000_000_000L)),
                reminders =
                    listOf(
                        Reminder(
                            id = 7L,
                            dateTime = Date(1_700_100_000_000L),
                            repetition = Repetition(2, RepetitionTimeUnit.DAYS),
                            isNotificationVisible = false,
                        )
                    ),
                viewMode = NoteViewMode.READ_ONLY,
                isPinnedToStatus = true,
            )

        val listNote =
            BaseNote(
                id = 0L,
                type = Type.LIST,
                folder = Folder.ARCHIVED,
                color = BaseNote.COLOR_DEFAULT,
                title = "Writer A Checklist",
                pinned = false,
                timestamp = 1_700_000_020_000L,
                modifiedTimestamp = 1_700_000_020_000L,
                labels = listOf("Shared"),
                body = "",
                spans = emptyList(),
                items =
                    listOf(
                        ListItem(
                            "Parent Task",
                            checked = true,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            "Child Task",
                            checked = false,
                            isChild = true,
                            order = 1,
                            children = mutableListOf(),
                        ),
                    ),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )

        // 1. Instance A writes rich data, checkpoints, and closes
        val dbA = openFreshInstance(dataInPublic)
        val textNoteId = dbA.getBaseNoteDao().insert(textNote)
        val listNoteId = dbA.getBaseNoteDao().insert(listNote)
        dbA.getLabelDao().insert(Label("Sync", 1))
        dbA.getLabelDao().insert(Label("Shared", 0))
        assertTrue(dbA.checkpoint())
        assertTrue(dbA.ping())
        dbA.close()
        openedDatabases.remove(dbA)

        // 2. Independent Instance B opens the same file, verifies all data, then mutates back
        val dbB = openFreshInstance(dataInPublic)
        assertTrue(dbB.ping())

        val readTextNote = dbB.getBaseNoteDao().get(textNoteId)
        assertNotNull(readTextNote)
        assertEquals("Writer A Text Note", readTextNote!!.title)
        assertEquals("#FAAFA9", readTextNote.color)
        assertTrue(readTextNote.pinned)
        assertEquals(listOf("Sync", "Shared"), readTextNote.labels)
        assertEquals("Rich formatted body written by Instance A", readTextNote.body)
        assertEquals(2, readTextNote.spans.size)
        assertEquals(1, readTextNote.images.size)
        assertEquals(1, readTextNote.files.size)
        assertEquals(1, readTextNote.audios.size)
        assertEquals(1, readTextNote.reminders.size)
        assertEquals(
            Repetition(2, RepetitionTimeUnit.DAYS),
            readTextNote.reminders.single().repetition,
        )
        assertEquals(NoteViewMode.READ_ONLY, readTextNote.viewMode)
        assertTrue(readTextNote.isPinnedToStatus)

        val readListNote = dbB.getBaseNoteDao().get(listNoteId)
        assertNotNull(readListNote)
        assertEquals(Folder.ARCHIVED, readListNote!!.folder)
        assertEquals(2, readListNote.items.size)
        assertTrue(readListNote.items[0].checked)
        assertTrue(readListNote.items[1].isChild)

        assertEquals(listOf("Sync", "Shared"), dbB.getLabelDao().getAll().first().map { it.value })

        // Instance B updates existing note, inserts a reverse note, and removes a label
        dbB.getBaseNoteDao()
            .insert(
                readTextNote.copy(
                    title = "Updated By Instance B",
                    body = "Mutated across fresh driver",
                    modifiedTimestamp = 1_700_000_099_000L,
                )
            )
        val reverseNoteId =
            dbB.getBaseNoteDao()
                .insert(
                    listNote.copy(
                        id = 0L,
                        type = Type.NOTE,
                        folder = Folder.NOTES,
                        title = "Created By Instance B",
                        body = "Reverse direction payload",
                        items = emptyList(),
                        labels = listOf("Shared"),
                    )
                )
        dbB.getCommonDao().deleteLabel("Sync")
        assertTrue(dbB.checkpoint())
        dbB.close()
        openedDatabases.remove(dbB)

        // 3. Independent Instance C reopens the same file and verifies Instance B's mutations
        val dbC = openFreshInstance(dataInPublic)
        assertTrue(dbC.ping())

        val reloadedUpdated = dbC.getBaseNoteDao().get(textNoteId)!!
        assertEquals("Updated By Instance B", reloadedUpdated.title)
        assertEquals("Mutated across fresh driver", reloadedUpdated.body)
        assertEquals(1_700_000_099_000L, reloadedUpdated.modifiedTimestamp)
        assertEquals(listOf("Shared"), reloadedUpdated.labels)

        val reloadedReverse = dbC.getBaseNoteDao().get(reverseNoteId)!!
        assertEquals("Created By Instance B", reloadedReverse.title)
        assertEquals("Reverse direction payload", reloadedReverse.body)

        assertEquals(listOf("Shared"), dbC.getLabelDao().getAll().first().map { it.value })
        dbC.close()
        openedDatabases.remove(dbC)
    }
}
