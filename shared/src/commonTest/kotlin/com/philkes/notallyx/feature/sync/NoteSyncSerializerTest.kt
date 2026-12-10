package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.createNoteUrl
import com.philkes.notallyx.feature.sync.engine.NoteSyncSerializer
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteSyncSerializerTest {

    @Test
    fun roundTrip_preservesSpansAttachmentsRemindersAndRemapsNoteLinks() {
        val note =
            BaseNote(
                id = 10L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = "#FAAFA9",
                title = "Rich Note",
                pinned = true,
                timestamp = 1_700_000_000_000L,
                modifiedTimestamp = 1_700_000_050_000L,
                labels = listOf("Work", "Urgent"),
                body = "Bold link to target",
                spans =
                    listOf(
                        SpanRepresentation(0, 4, bold = true),
                        SpanRepresentation(
                            5,
                            19,
                            link = true,
                            linkData = 42L.createNoteUrl(Type.LIST),
                        ),
                    ),
                items = emptyList(),
                images = listOf(FileAttachment("img_1.jpg", "photo.jpg", "image/jpeg")),
                files = listOf(FileAttachment("doc_1.pdf", "spec.pdf", "application/pdf")),
                audios = listOf(Audio("clip_1.m4a", 3_000L, 1_700_000_000_000L)),
                reminders =
                    listOf(
                        Reminder(
                            id = 9L,
                            dateTime = Date(1_700_500_000_000L),
                            repetition = Repetition(1, RepetitionTimeUnit.WEEKS),
                            isNotificationVisible = false,
                        )
                    ),
                viewMode = NoteViewMode.READ_ONLY,
                isPinnedToStatus = true,
            )

        val payload = NoteSyncSerializer.toPayload(note, localIdToSyncId = mapOf(42L to "sync-42"))
        assertEquals(
            "notallyx-sync://sync-42/LIST",
            payload.spans[1].linkData,
        )

        // Deserialize on another device where sync-42 has local id 99L
        val restored =
            NoteSyncSerializer.toBaseNote(
                payload,
                existingLocalId = 7L,
                syncIdToLocalId = mapOf("sync-42" to 99L),
            )
        assertEquals(7L, restored.id)
        assertEquals(99L.createNoteUrl(Type.LIST), restored.spans[1].linkData)
        assertEquals(note.images, restored.images)
        assertEquals(note.files, restored.files)
        assertEquals(note.audios, restored.audios)
        assertEquals(1, restored.reminders.size)
        assertEquals(Repetition(1, RepetitionTimeUnit.WEEKS), restored.reminders[0].repetition)
        assertEquals(NoteViewMode.READ_ONLY, restored.viewMode)
        assertTrue(restored.isPinnedToStatus)
    }

    @Test
    fun canonicalHash_detectsAnyFieldMutationAndIgnoresModifiedTimestampOnly() {
        val base =
            BaseNote(
                id = 1L,
                type = Type.LIST,
                folder = Folder.NOTES,
                color = BaseNote.COLOR_DEFAULT,
                title = "Groceries",
                pinned = false,
                timestamp = 1_700_000_000_000L,
                modifiedTimestamp = 1_700_000_000_000L,
                labels = listOf("Home"),
                body = "",
                spans = emptyList(),
                items = listOf(ListItem("Milk", false, false, 0, mutableListOf(), id = 0)),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )

        val h1 = NoteSyncSerializer.computeCanonicalHash(NoteSyncSerializer.toPayload(base))
        val hTimestampOnly =
            NoteSyncSerializer.computeCanonicalHash(
                NoteSyncSerializer.toPayload(base.copy(modifiedTimestamp = 1_700_999_999_000L))
            )
        val hChecked =
            NoteSyncSerializer.computeCanonicalHash(
                NoteSyncSerializer.toPayload(
                    base.copy(
                        items = listOf(ListItem("Milk", true, false, 0, mutableListOf(), id = 0))
                    )
                )
            )
        val hPinned =
            NoteSyncSerializer.computeCanonicalHash(
                NoteSyncSerializer.toPayload(base.copy(pinned = true))
            )

        assertEquals(h1, hTimestampOnly)
        assertNotEquals(h1, hChecked)
        assertNotEquals(h1, hPinned)
    }
}
