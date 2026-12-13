package com.philkes.notallyx.utils

import com.philkes.notallyx.core.common.NoteRepairUtils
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
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NoteRepairUtilsDbTest {

    private lateinit var tempDir: File
    private lateinit var db: NotallyDatabase
    private lateinit var dao: BaseNoteDao

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-repair-test-${System.nanoTime()}",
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

    private fun oversizedNote(spans: List<SpanRepresentation>): BaseNote {
        val body = "x".repeat(MAX_BODY_CHAR_LENGTH + 50)
        return BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT as ColorString,
            title = "Oversized",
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
    }

    @Test
    fun truncateBodyAndFixSpans_clipsBodyAndSpans() = runTest {
        // Span goes beyond the max and should be clipped to MAX after repair
        val spans =
            listOf(
                SpanRepresentation(10, MAX_BODY_CHAR_LENGTH + 20, bold = true),
                SpanRepresentation(
                    MAX_BODY_CHAR_LENGTH + 5,
                    MAX_BODY_CHAR_LENGTH + 40,
                    italic = true,
                ),
            )
        val id = dao.insert(oversizedNote(spans))

        // Sanity: inserted body is oversized in this in-memory DB context
        val before = dao.get(id)!!
        assertTrue(before.body.length > MAX_BODY_CHAR_LENGTH)
        assertTrue(before.spans.first().end > MAX_BODY_CHAR_LENGTH)

        NoteRepairUtils.truncateBodyAndFixSpans(dao, id)

        val after = dao.get(id)!!
        assertEquals(MAX_BODY_CHAR_LENGTH, after.body.length)
        // Out-of-bounds span completely past MAX is dropped; intersecting span is clipped
        assertEquals(1, after.spans.size)
        val span = after.spans.first()
        assertEquals(10, span.start)
        assertEquals(MAX_BODY_CHAR_LENGTH, span.end)
        assertTrue(span.bold)
    }
}
