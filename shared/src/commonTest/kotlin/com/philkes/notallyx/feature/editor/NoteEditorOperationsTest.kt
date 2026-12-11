package com.philkes.notallyx.feature.editor

import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Type
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteEditorOperationsTest {

    private val sampleImage = FileAttachment("img-1.png", "photo.png", "image/png")
    private val sampleFile = FileAttachment("doc-1.pdf", "doc.pdf", "application/pdf")
    private val sampleAudio = Audio("rec-1.m4a", 5_000L, 1_700_000_000_000L)
    private val sampleReminder = Reminder(1L, Date(1_700_001_000_000L), null)

    private fun textNote(body: String) =
        BaseNote(
            id = 42L,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = "#AABBCC",
            title = "Shopping",
            pinned = true,
            timestamp = 1_700_000_000_000L,
            modifiedTimestamp = 1_700_000_000_000L,
            labels = listOf("Home"),
            body = body,
            spans = emptyList(),
            items = emptyList(),
            images = listOf(sampleImage),
            files = listOf(sampleFile),
            audios = listOf(sampleAudio),
            reminders = listOf(sampleReminder),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun convertNoteToList_splitsLinesAndPreservesMetadataAndAttachments() {
        val note = textNote("Milk\r\n\r\n- [x] Bread\n    - [ ] Sourdough\nEggs")
        val list = NoteEditorOperations.convertNoteToList(note, now = 1_800_000_000_000L)

        assertEquals(Type.LIST, list.type)
        assertEquals("", list.body)
        assertEquals("Shopping", list.title)
        assertEquals("#AABBCC", list.color)
        assertTrue(list.pinned)
        assertEquals(listOf("Home"), list.labels)
        assertEquals(listOf(sampleImage), list.images)
        assertEquals(listOf(sampleFile), list.files)
        assertEquals(listOf(sampleAudio), list.audios)
        assertEquals(listOf(sampleReminder), list.reminders)

        assertEquals(4, list.items.size)
        assertEquals("Milk", list.items[0].body)
        assertFalse(list.items[0].checked)
        assertEquals("Bread", list.items[1].body)
        assertTrue(list.items[1].checked)
        assertEquals("Sourdough", list.items[2].body)
        assertTrue(list.items[2].isChild)
        assertEquals("Eggs", list.items[3].body)
    }

    @Test
    fun convertListToNote_formatsMarkdownAndPreservesAttachments() {
        val list =
            textNote("")
                .copy(
                    type = Type.LIST,
                    items =
                        listOf(
                            ListItem("Task 1", false, false, 0, mutableListOf(), 0),
                            ListItem("Subtask", true, true, 1, mutableListOf(), 1),
                        ),
                )
        val note = NoteEditorOperations.convertListToNote(list, now = 1_800_000_000_000L)
        assertEquals(Type.NOTE, note.type)
        assertTrue(note.items.isEmpty())
        assertEquals("- [ ] Task 1\n    - [x] Subtask", note.body)
        assertEquals(listOf(sampleImage), note.images)
    }

    @Test
    fun createDuplicate_resetsIdAndUpdatesTimestampsWhileKeepingAttachments() {
        val original = textNote("Original content")
        val dup = NoteEditorOperations.createDuplicate(original, now = 1_900_000_000_000L)
        assertEquals(0L, dup.id)
        assertEquals(1_900_000_000_000L, dup.timestamp)
        assertEquals(1_900_000_000_000L, dup.modifiedTimestamp)
        assertEquals(original.title, dup.title)
        assertEquals(original.body, dup.body)
        assertEquals(original.images, dup.images)
    }

    @Test
    fun formatForShare_returnsTitleAndFormattedBody() {
        val (title, body) = NoteEditorOperations.formatForShare(textNote("Hello world"))
        assertEquals("Shopping", title)
        assertEquals("Hello world", body)
    }
}
