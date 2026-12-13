package com.philkes.notallyx.utils

import com.philkes.notallyx.core.common.NoteSplitUtils
import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.ColorString
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.createNoteUrl
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NoteSplitUtilsDbTest {

    private lateinit var tempDir: File
    private lateinit var db: NotallyDatabase
    private lateinit var dao: BaseNoteDao

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-split-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val driverFactory = DesktopDatabaseDriverFactory(pathProvider)
        db = NotallyDatabase.createDatabase(driverFactory, inMemory = true)
        dao = db.getBaseNoteDao()
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    private fun base(
        title: String = "T",
        body: String,
        spans: List<SpanRepresentation> = emptyList(),
    ): BaseNote =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT as ColorString,
            title = title,
            pinned = false,
            timestamp = 0L,
            modifiedTimestamp = 0L,
            labels = emptyList(),
            body = body,
            spans = spans,
            items = emptyList<ListItem>(),
            images = emptyList<FileAttachment>(),
            files = emptyList<FileAttachment>(),
            audios = emptyList(),
            reminders = emptyList<Reminder>(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun splitAndInsertForImport_insertsTwoParts_andAddsLinkSpan() = runTest {
        val overBy = 25
        val body = "x".repeat(MAX_BODY_CHAR_LENGTH + overBy)
        val original = base(body = body)

        val (firstId, inserted) = NoteSplitUtils.splitAndInsertForImport(original, dao)

        // We expect two parts inserted
        assertEquals(2, inserted.size)

        // Load all notes and sort by id
        val notes = dao.getAll().sortedBy { it.id }
        assertEquals(2, notes.size)
        val finalPart = notes[0]
        val firstPart = notes[1]

        // First part body must end with the link text and have length == MAX
        assertTrue(firstPart.body.endsWith(NoteSplitUtils.LINK_TEXT))
        assertEquals(MAX_BODY_CHAR_LENGTH, firstPart.body.length)

        // Final part must not contain link text and be <= MAX
        assertFalse(finalPart.body.endsWith(NoteSplitUtils.LINK_TEXT))
        assertTrue(finalPart.body.length <= MAX_BODY_CHAR_LENGTH)

        // Link span should point to the id of the next (final) part
        val linkSpan = firstPart.spans.firstOrNull { it.link }
        assertNotNull(linkSpan)
        val expectedUrl = finalPart.id.createNoteUrl(Type.NOTE)
        assertEquals(expectedUrl, linkSpan!!.linkData)

        // Link span position should map to "\n\nOpen next part" located at end
        val linkTextOnly = "Open next part"
        val linkStartExpected = firstPart.body.length - linkTextOnly.length
        val linkEndExpected = firstPart.body.length
        assertEquals(linkStartExpected, linkSpan.start)
        assertEquals(linkEndExpected, linkSpan.end)

        // Returned firstId should correspond to the first part's id (the one with link)
        assertEquals(firstPart.id, firstId)
    }

    @Test
    fun splitOversizedExistingNoteForMigration_splitsIntoThreeLinkedChunksPreservingSpans() =
        runTest {
            val allowedWithLink = MAX_BODY_CHAR_LENGTH - NoteSplitUtils.LINK_TEXT.length
            val tailLength = 100
            val chunk0Content = "a".repeat(allowedWithLink)
            val chunk1Content = "b".repeat(allowedWithLink)
            val chunk2Content = "c".repeat(tailLength)
            val fullBody = chunk0Content + chunk1Content + chunk2Content

            val spans =
                listOf(
                    SpanRepresentation(start = 10, end = 50, bold = true),
                    SpanRepresentation(
                        start = allowedWithLink - 20,
                        end = allowedWithLink + 30,
                        italic = true,
                    ),
                    SpanRepresentation(
                        start = 2 * allowedWithLink + 10,
                        end = 2 * allowedWithLink + 60,
                        monospace = true,
                    ),
                )

            val originalId = dao.insert(base(title = "Big Note", body = fullBody, spans = spans))
            val existing = dao.get(originalId)!!

            val createdCount = NoteSplitUtils.splitOversizedExistingNoteForMigration(existing, dao)
            assertEquals(2, createdCount)

            val allNotes = dao.getAll().sortedBy { it.id }
            assertEquals(3, allNotes.size)

            val part0 = dao.get(originalId)!!
            val part1 = allNotes.first { it.title == "Big Note (1)" }
            val part2 = allNotes.first { it.title == "Big Note (2)" }

            assertEquals("Big Note", part0.title)
            assertEquals(MAX_BODY_CHAR_LENGTH, part0.body.length)
            assertTrue(part0.body.endsWith(NoteSplitUtils.LINK_TEXT))
            assertEquals(chunk0Content, part0.body.removeSuffix(NoteSplitUtils.LINK_TEXT))

            assertEquals(MAX_BODY_CHAR_LENGTH, part1.body.length)
            assertTrue(part1.body.endsWith(NoteSplitUtils.LINK_TEXT))
            assertEquals(chunk1Content, part1.body.removeSuffix(NoteSplitUtils.LINK_TEXT))

            assertEquals(tailLength, part2.body.length)
            assertFalse(part2.body.endsWith(NoteSplitUtils.LINK_TEXT))
            assertEquals(chunk2Content, part2.body)

            // Verify link chain: part0 -> part1 -> part2 (no link on final part2)
            val link0 = part0.spans.single { it.link }
            assertEquals(part1.id.createNoteUrl(Type.NOTE), link0.linkData)
            assertEquals(MAX_BODY_CHAR_LENGTH - "Open next part".length, link0.start)
            assertEquals(MAX_BODY_CHAR_LENGTH, link0.end)

            val link1 = part1.spans.single { it.link }
            assertEquals(part2.id.createNoteUrl(Type.NOTE), link1.linkData)
            assertEquals(MAX_BODY_CHAR_LENGTH - "Open next part".length, link1.start)
            assertEquals(MAX_BODY_CHAR_LENGTH, link1.end)

            assertNull(part2.spans.firstOrNull { it.link })

            // Verify formatting spans were sliced and shifted accurately across chunk boundaries
            assertTrue(part0.spans.any { it.bold && it.start == 10 && it.end == 50 })
            assertTrue(
                part0.spans.any {
                    it.italic && it.start == allowedWithLink - 20 && it.end == allowedWithLink
                }
            )
            assertTrue(part1.spans.any { it.italic && it.start == 0 && it.end == 30 })
            assertTrue(part2.spans.any { it.monospace && it.start == 10 && it.end == 60 })
        }
}
