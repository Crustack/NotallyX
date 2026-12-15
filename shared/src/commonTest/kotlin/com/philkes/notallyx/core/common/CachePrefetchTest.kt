package com.philkes.notallyx.core.common

import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.BaseNoteOverview
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CachePrefetchTest {

    @After
    fun tearDown() {
        Cache.clearPending()
    }

    private fun sampleNote(id: Long, body: String = "Short body"): BaseNote =
        BaseNote(
            id = id,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = "Note $id",
            pinned = false,
            timestamp = 1_700_000_000_000L,
            modifiedTimestamp = 1_700_000_000_000L,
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

    private fun sampleOverview(id: Long, hasMoreBody: Boolean): BaseNoteOverview =
        BaseNoteOverview(
            id = id,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = "Note $id",
            pinned = false,
            timestamp = 1_700_000_000_000L,
            modifiedTimestamp = 1_700_000_000_000L,
            labelsJson = "[]",
            bodyPreview = "Preview",
            hasMoreBody = hasMoreBody,
            spansJson = "[]",
            itemsJson = "[]",
            imagesJson = "[]",
            filesJson = "[]",
            audiosJson = "[]",
            remindersJson = "[]",
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun toCanonicalBaseNoteOrNull_returnsNullOnlyWhenBodyIsTruncated() {
        val complete = sampleOverview(id = 10L, hasMoreBody = false)
        val truncated = sampleOverview(id = 11L, hasMoreBody = true)

        val canonical = complete.toCanonicalBaseNoteOrNull()
        assertNotNull(canonical)
        assertEquals(10L, canonical!!.id)
        assertEquals("Preview", canonical.body)

        assertNull(truncated.toCanonicalBaseNoteOrNull())
    }

    @Test
    fun prefetch_returnsSynchronouslyViaConsumePendingOnceCompleted(): Unit = runBlocking {
        val expected = sampleNote(id = 42L, body = "Full 20KB content")
        val doneSignal = CompletableDeferred<Unit>()
        Cache.prefetch(42L, this) { expected.also { doneSignal.complete(Unit) } }
        assertTrue(Cache.hasPendingOrInFlight(42L))
        doneSignal.await()
        // Wait briefly for the prefetch coroutine to store pendingNote / mark Deferred completed
        delay(20)

        val consumed = Cache.consumePending(42L)
        assertNotNull(consumed)
        assertEquals("Full 20KB content", consumed!!.body)
        assertFalse(Cache.hasPendingOrInFlight(42L))
    }

    @Test
    fun awaitPending_joinsInFlightPrefetchWithoutDuplicateLoad(): Unit = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var loadCalls = 0
        Cache.prefetch(77L, this) {
            loadCalls++
            gate.await()
            sampleNote(id = 77L, body = "Prefetched")
        }
        // Duplicate prefetch for same id is ignored while in-flight
        Cache.prefetch(77L, this) {
            loadCalls++
            sampleNote(id = 77L, body = "Duplicate")
        }
        gate.complete(Unit)

        val awaited = Cache.awaitPending(77L)
        assertNotNull(awaited)
        assertEquals("Prefetched", awaited!!.body)
        assertEquals(1, loadCalls)
        assertFalse(Cache.hasPendingOrInFlight(77L))
    }

    @Test
    fun clearPending_cancelsInFlightPrefetchAndClearsPendingNote(): Unit = runBlocking {
        val gate = CompletableDeferred<Unit>()
        Cache.prefetch(88L, this) {
            gate.await()
            sampleNote(id = 88L)
        }
        assertTrue(Cache.hasPendingOrInFlight(88L))

        Cache.clearPending(88L)
        assertFalse(Cache.hasPendingOrInFlight(88L))
        assertNull(Cache.consumePending(88L))
    }
}
