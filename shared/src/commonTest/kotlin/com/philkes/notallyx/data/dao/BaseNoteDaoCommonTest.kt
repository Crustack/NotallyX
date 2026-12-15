package com.philkes.notallyx.data.dao

import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * Contract S1 tests for [BaseNoteDao] and [LabelDao] running identically on Android Host JVM and
 * Desktop JVM via [DesktopDatabaseDriverFactory].
 */
class BaseNoteDaoCommonTest {

    private lateinit var tempDir: File
    private lateinit var db: NotallyDatabase
    private lateinit var baseNoteDao: BaseNoteDao
    private lateinit var labelDao: LabelDao

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "basenotedao-common-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val driverFactory = DesktopDatabaseDriverFactory(pathProvider)
        db = NotallyDatabase.createDatabase(driverFactory, inMemory = true)
        baseNoteDao = db.getBaseNoteDao()
        labelDao = db.getLabelDao()
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    private fun note(
        title: String,
        body: String = "",
        type: Type = Type.NOTE,
        folder: Folder = Folder.NOTES,
        pinned: Boolean = false,
        timestamp: Long = 1_000L,
        modifiedTimestamp: Long = timestamp,
        labels: List<String> = emptyList(),
        spans: List<SpanRepresentation> = emptyList(),
        items: List<ListItem> = emptyList(),
    ): BaseNote =
        BaseNote(
            id = 0L,
            type = type,
            folder = folder,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = pinned,
            timestamp = timestamp,
            modifiedTimestamp = modifiedTimestamp,
            labels = labels,
            body = body,
            spans = spans,
            items = items,
            images = emptyList<FileAttachment>(),
            files = emptyList<FileAttachment>(),
            audios = emptyList(),
            reminders = emptyList<Reminder>(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun getByKeyword_supportsAllThreeLabelModesFolderFilteringAndChecklistItems() = runTest {
        baseNoteDao.insert(
            note(
                title = "Sprint Unlabeled",
                body = "alpha roadmap",
                folder = Folder.NOTES,
                timestamp = 100L,
                labels = emptyList(),
            )
        )
        baseNoteDao.insert(
            note(
                title = "Sprint Work",
                body = "beta deliverables",
                folder = Folder.NOTES,
                timestamp = 200L,
                labels = listOf("Work"),
            )
        )
        baseNoteDao.insert(
            note(
                title = "Groceries",
                type = Type.LIST,
                folder = Folder.NOTES,
                timestamp = 300L,
                labels = listOf("Personal"),
                items =
                    listOf(
                        ListItem(
                            body = "Buy ALPHA milk",
                            checked = false,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                        )
                    ),
            )
        )
        baseNoteDao.insert(
            note(
                title = "Archived Alpha",
                body = "alpha archive",
                folder = Folder.ARCHIVED,
                timestamp = 400L,
                labels = listOf("Work"),
            )
        )
        baseNoteDao.insert(
            note(
                title = "Deleted Alpha",
                body = "alpha trash",
                folder = Folder.DELETED,
                timestamp = 500L,
                labels = listOf("Work"),
            )
        )

        // Mode 1: label == null -> unlabeled notes only
        val unlabeledMatches = baseNoteDao.getByKeyword("alpha", Folder.NOTES, label = null).first()
        assertEquals(listOf("Sprint Unlabeled"), unlabeledMatches.map { it.title })

        // Mode 2: label == "" -> all notes in folder (matching title, body, checklist item, or
        // label)
        val allNotesAlpha = baseNoteDao.getByKeyword("alpha", Folder.NOTES, label = "").first()
        assertEquals(listOf("Groceries", "Sprint Unlabeled"), allNotesAlpha.map { it.title })

        val labelKeywordMatches = baseNoteDao.getByKeyword("Work", Folder.NOTES, label = "").first()
        assertEquals(listOf("Sprint Work"), labelKeywordMatches.map { it.title })

        // Mode 3: specific label -> only notes carrying that label
        val workBeta = baseNoteDao.getByKeyword("beta", Folder.NOTES, label = "Work").first()
        assertEquals(listOf("Sprint Work"), workBeta.map { it.title })

        val workAlpha = baseNoteDao.getByKeyword("alpha", Folder.NOTES, label = "Work").first()
        assertTrue(workAlpha.isEmpty())

        // Folder filtering across ARCHIVED and DELETED
        val archivedMatches = baseNoteDao.getByKeyword("alpha", Folder.ARCHIVED, label = "").first()
        assertEquals(listOf("Archived Alpha"), archivedMatches.map { it.title })

        val deletedMatches = baseNoteDao.getByKeyword("alpha", Folder.DELETED, label = "").first()
        assertEquals(listOf("Deleted Alpha"), deletedMatches.map { it.title })

        // Serialized ListItem JSON field names (e.g. "checked") must not produce false positives
        val jsonKeyMatches = baseNoteDao.getByKeyword("checked", Folder.NOTES, label = "").first()
        assertTrue(jsonKeyMatches.isEmpty())
    }

    @Test
    fun getByLabel_rejectsSubstringFalsePositivesAndExcludesDeleted() = runTest {
        baseNoteDao.insert(
            note(
                title = "Work Note",
                folder = Folder.NOTES,
                labels = listOf("Work"),
                timestamp = 10,
            )
        )
        baseNoteDao.insert(
            note(
                title = "Homework Note",
                folder = Folder.NOTES,
                labels = listOf("Homework"),
                timestamp = 20,
            )
        )
        baseNoteDao.insert(
            note(
                title = "Multi Label Note",
                folder = Folder.NOTES,
                labels = listOf("Personal", "Work"),
                timestamp = 30,
            )
        )
        baseNoteDao.insert(
            note(
                title = "Archived Work Note",
                folder = Folder.ARCHIVED,
                labels = listOf("Work"),
                timestamp = 40,
            )
        )
        baseNoteDao.insert(
            note(
                title = "Deleted Work Note",
                folder = Folder.DELETED,
                labels = listOf("Work"),
                timestamp = 50,
            )
        )

        val byLabel = baseNoteDao.getByLabel("Work").first()
        assertEquals(
            setOf("Work Note", "Multi Label Note", "Archived Work Note"),
            byLabel.map { it.title }.toSet(),
        )
        assertFalse(byLabel.any { it.title == "Homework Note" })
        assertFalse(byLabel.any { it.title == "Deleted Work Note" })

        val listByLabel = baseNoteDao.getListByLabel("Work")
        assertEquals(
            setOf("Work Note", "Multi Label Note", "Archived Work Note", "Deleted Work Note"),
            listByLabel.map { it.title }.toSet(),
        )
        assertFalse(listByLabel.any { it.title == "Homework Note" })
    }

    @Test
    fun getWithoutLabel_returnsOnlyUnlabeledNotesInFolderOrderedByPinnedThenTimestamp() = runTest {
        baseNoteDao.insert(note(title = "Unlabeled Older Pinned", pinned = true, timestamp = 100L))
        baseNoteDao.insert(
            note(title = "Unlabeled Newer Unpinned", pinned = false, timestamp = 200L)
        )
        baseNoteDao.insert(note(title = "Labeled Note", labels = listOf("Work"), timestamp = 300L))
        baseNoteDao.insert(
            note(title = "Archived Unlabeled", folder = Folder.ARCHIVED, timestamp = 400L)
        )

        val unlabeledInNotes = baseNoteDao.getWithoutLabel(Folder.NOTES).first()
        assertEquals(
            listOf("Unlabeled Older Pinned", "Unlabeled Newer Unpinned"),
            unlabeledInNotes.map { it.title },
        )

        val unlabeledInArchived = baseNoteDao.getWithoutLabel(Folder.ARCHIVED).first()
        assertEquals(listOf("Archived Unlabeled"), unlabeledInArchived.map { it.title })
    }

    @Test
    fun insertSafe_truncatesOversizedNoteAndInvokesCallback() = runTest {
        var normalCallbackCalled = false
        val normalId =
            baseNoteDao.insertSafe(note(title = "Normal", body = "Short body")) { _, _ ->
                normalCallbackCalled = true
            }
        assertFalse(normalCallbackCalled)
        assertEquals("Short body", baseNoteDao.get(normalId)!!.body)

        val originalLength = MAX_BODY_CHAR_LENGTH + 75
        val oversizedNote =
            note(
                title = "Oversized",
                body = "z".repeat(originalLength),
                spans =
                    listOf(
                        SpanRepresentation(start = 0, end = 15, bold = true),
                        SpanRepresentation(
                            start = 5,
                            end = MAX_BODY_CHAR_LENGTH + 20,
                            italic = true,
                        ),
                    ),
            )

        var reportedTruncatedLen = -1
        var reportedOriginalLen = -1
        val oversizedId =
            baseNoteDao.insertSafe(oversizedNote) { truncatedLen, origLen ->
                reportedTruncatedLen = truncatedLen
                reportedOriginalLen = origLen
            }

        assertEquals(MAX_BODY_CHAR_LENGTH, reportedTruncatedLen)
        assertEquals(originalLength, reportedOriginalLen)

        val stored = baseNoteDao.get(oversizedId)
        assertNotNull(stored)
        assertEquals(MAX_BODY_CHAR_LENGTH, stored!!.body.length)
        assertEquals(1, stored.spans.size)
        assertEquals(SpanRepresentation(start = 0, end = 15, bold = true), stored.spans.single())
    }

    @Test
    fun updateChecked_updatesSingleAndMultiplePositionsAndThrowsForInvalidId() = runTest {
        val listId =
            baseNoteDao.insert(
                note(
                    title = "Checklist",
                    type = Type.LIST,
                    items =
                        listOf(
                            ListItem("Item 0", false, false, 0, mutableListOf()),
                            ListItem("Item 1", false, false, 1, mutableListOf()),
                            ListItem("Item 2", false, false, 2, mutableListOf()),
                        ),
                )
            )

        baseNoteDao.updateChecked(listId, position = 1, checked = true)
        assertEquals(listOf(false, true, false), baseNoteDao.get(listId)!!.items.map { it.checked })

        baseNoteDao.updateChecked(listId, positions = listOf(0, 2), checked = true)
        assertEquals(listOf(true, true, true), baseNoteDao.get(listId)!!.items.map { it.checked })

        baseNoteDao.updateChecked(listId, positions = listOf(1, 2), checked = false)
        assertEquals(listOf(true, false, false), baseNoteDao.get(listId)!!.items.map { it.checked })

        try {
            baseNoteDao.updateChecked(id = 999_999L, position = 0, checked = true)
            fail("Expected IllegalArgumentException for non-existent note id")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    @Test
    fun move_transitionsAcrossNotesArchivedAndDeletedFolders() = runTest {
        val noteId =
            baseNoteDao.insert(
                note(title = "Movable Note", folder = Folder.NOTES, modifiedTimestamp = 1_000L)
            )

        assertEquals(1, baseNoteDao.getByFolder(Folder.NOTES).first().size)

        baseNoteDao.move(longArrayOf(noteId), Folder.ARCHIVED)
        assertTrue(baseNoteDao.getByFolder(Folder.NOTES).first().isEmpty())
        assertEquals(listOf(noteId), baseNoteDao.getByFolder(Folder.ARCHIVED).first().map { it.id })

        baseNoteDao.move(longArrayOf(noteId), Folder.DELETED, timestamp = 5_000L)
        assertTrue(baseNoteDao.getByFolder(Folder.ARCHIVED).first().isEmpty())
        val deleted = baseNoteDao.getByFolder(Folder.DELETED).first()
        assertEquals(listOf(noteId), deleted.map { it.id })
        assertEquals(5_000L, deleted.single().modifiedTimestamp)
    }

    @Test
    fun getDeletedNoteIdsOlderThan_returnsOnlyDeletedNotesStrictlyBeforeCutoff() = runTest {
        val oldDeleted1 =
            baseNoteDao.insert(
                note(title = "Old 1", folder = Folder.DELETED, modifiedTimestamp = 1_000L)
            )
        val oldDeleted2 =
            baseNoteDao.insert(
                note(title = "Old 2", folder = Folder.DELETED, modifiedTimestamp = 2_000L)
            )
        baseNoteDao.insert(
            note(title = "Recent Deleted", folder = Folder.DELETED, modifiedTimestamp = 3_000L)
        )
        baseNoteDao.insert(
            note(title = "Old Active", folder = Folder.NOTES, modifiedTimestamp = 500L)
        )
        baseNoteDao.insert(
            note(title = "Old Archived", folder = Folder.ARCHIVED, modifiedTimestamp = 500L)
        )

        val olderThan2500 = baseNoteDao.getDeletedNoteIdsOlderThan(2_500L).toSet()
        assertEquals(setOf(oldDeleted1, oldDeleted2), olderThan2500)

        val olderThan2000 = baseNoteDao.getDeletedNoteIdsOlderThan(2_000L).toSet()
        assertEquals(setOf(oldDeleted1), olderThan2000)
    }

    @Test
    fun labelDao_ordersByOrderDescThenValueAsc_andSupportsExistsMaxOrderDeleteAll() = runTest {
        assertNull(labelDao.getMaxOrder())
        assertFalse(labelDao.exists("Alpha"))

        labelDao.insert(Label("Charlie", order = 1))
        labelDao.insert(Label("Alpha", order = 1))
        labelDao.insert(Label("Bravo", order = 3))
        labelDao.insert(Label("Delta", order = 0))

        val expectedOrder = listOf("Bravo", "Alpha", "Charlie", "Delta")
        assertEquals(expectedOrder, labelDao.getAll().first().map { it.value })
        assertEquals(expectedOrder, labelDao.getArrayOfAll().toList())
        assertTrue(labelDao.exists("Bravo"))
        assertFalse(labelDao.exists("NonExistent"))
        assertEquals(3, labelDao.getMaxOrder())

        labelDao.deleteAll()
        assertTrue(labelDao.getAll().first().isEmpty())
        assertNull(labelDao.getMaxOrder())
        assertFalse(labelDao.exists("Bravo"))
    }

    @Test
    fun getOverviewByFolder_truncatesLongBodyAndClampsSpansWhilePreservingFullDbRow() = runTest {
        val longBody = "A".repeat(2_500)
        val spans =
            listOf(
                SpanRepresentation(start = 0, end = 20, bold = true),
                SpanRepresentation(start = 1_190, end = 1_250, italic = true),
                SpanRepresentation(start = 1_500, end = 1_600, monospace = true),
            )
        val id =
            baseNoteDao.insert(
                note(
                    title = "Long Overview Note",
                    body = longBody,
                    spans = spans,
                    labels = listOf("Work", "Urgent"),
                )
            )
        baseNoteDao.insert(
            note(title = "Unlabeled Note", body = "Short body", labels = emptyList())
        )

        val overviews = baseNoteDao.getOverviewByFolder(Folder.NOTES).first()
        assertEquals(2, overviews.size)

        val longOverview = overviews.first { it.id == id }
        assertTrue(longOverview.hasMoreBody)
        assertEquals(1_200, longOverview.bodyPreview.length)
        assertEquals(listOf("Work", "Urgent"), longOverview.labels)

        val preview = longOverview.previewBaseNote
        assertEquals(1_200, preview.body.length)
        assertEquals(2, preview.spans.size)
        assertEquals(SpanRepresentation(start = 0, end = 20, bold = true), preview.spans[0])
        assertEquals(
            SpanRepresentation(start = 1_190, end = 1_200, italic = true),
            preview.spans[1],
        )

        // Verify canonical full note in Room is completely untouched
        val full = baseNoteDao.get(id)!!
        assertEquals(2_500, full.body.length)
        assertEquals(3, full.spans.size)

        // Verify unlabeled and label overview queries
        val unlabeled = baseNoteDao.getOverviewWithoutLabel(Folder.NOTES).first()
        assertEquals(listOf("Unlabeled Note"), unlabeled.map { it.title })

        val labeled = baseNoteDao.getOverviewByLabel("Work").first()
        assertEquals(listOf("Long Overview Note"), labeled.map { it.title })
    }
}
