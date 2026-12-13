package com.philkes.notallyx.desktop.test

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import com.philkes.notallyx.Res
import com.philkes.notallyx.archive
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.delete_forever
import com.philkes.notallyx.deleted
import com.philkes.notallyx.duplicate
import com.philkes.notallyx.labels
import com.philkes.notallyx.select_all
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopMultiSelectAndContextMenuTest : DesktopComposeUiTestBase() {

    @Test
    fun hoverCheckboxSelectAllDuplicateAndEscape_workOnDesktopOverview() = runDesktopAppTest {
        insertNote(title = "First Card", body = "Body 1")
        insertNote(title = "Second Card", body = "Body 2")

        waitForText("First Card")
        waitForText("Second Card")

        // Hover over First Card and click hover-reveal selection checkbox
        onNode(hasTestTag(TestTags.NOTE_CARD) and hasText("First Card")).performMouseInput {
            enter(center)
        }
        onNode(
                hasTestTag(TestTags.NOTE_CARD_SELECT_CHECKBOX) and
                    hasAnyAncestor(hasTestTag(TestTags.NOTE_CARD) and hasText("First Card"))
            )
            .assertIsDisplayed()
            .performClick()

        onNodeWithText("1").assertIsDisplayed()

        // Click Select All in selection toolbar
        onNodeWithContentDescriptionRes(Res.string.select_all).performClick()
        onNodeWithText("2").assertIsDisplayed()

        // Duplicate both selected notes
        onNodeWithContentDescriptionRes(Res.string.duplicate).performClick()
        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.getByFolder(Folder.NOTES).first().size == 4 }
        }
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(4)
    }

    @Test
    fun rightClickContextMenu_archivesNoteDirectly() = runDesktopAppTest {
        val noteId = insertNote(title = "Context Menu Note", body = "Right click me")
        waitForText("Context Menu Note")

        onNode(hasTestTag(TestTags.NOTE_CARD) and hasText("Context Menu Note")).performMouseInput {
            rightClick(center)
        }

        onNodeWithTextRes(Res.string.archive).assertIsDisplayed().performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(noteId)?.folder == Folder.ARCHIVED }
        }
    }

    @Test
    fun displayLabelRoute_filtersByExactLabelMembershipOnly() = runDesktopAppTest {
        runBlocking { labelDao.insert(Label(value = "Work", order = 0)) }
        insertLabeledNote(
            title = "Exact Work Note",
            labels = listOf("Work"),
            body = "Quarterly OKRs",
        )
        insertNote(title = "Workshop Summary", body = "Woodworking workshop notes")

        waitForText("Exact Work Note")
        waitForText("Workshop Summary")

        // Click "Work" directly in persistent sidebar
        onNode(hasAnyAncestor(hasTestTag(TestTags.NAV_DRAWER)) and hasText("Work")).performClick()

        onNodeWithTag(TestTags.NAV_DISPLAY_LABEL).assertIsDisplayed()
        waitForText("Exact Work Note")
        onNodeWithText("Workshop Summary", useUnmergedTree = true).assertDoesNotExist()
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(1)
    }

    @Test
    fun labelsRoute_enterKeyCreatesLabel() = runDesktopAppTest {
        openDrawerAndNavigate(Res.string.labels)
        onNodeWithTag(TestTags.NAV_LABELS).assertIsDisplayed()

        onNodeWithTag(TestTags.ADD_LABEL_INPUT).performTextInput("Projects")
        onNodeWithTag(TestTags.ADD_LABEL_INPUT).performKeyInput { pressKey(Key.Enter) }

        waitUntil(timeoutMillis = 5_000) { runBlocking { labelDao.exists("Projects") } }
        onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Projects")).assertIsDisplayed()
    }

    @Test
    fun deletedRoute_permanentDeleteRemovesLocalAttachmentFiles() = runDesktopAppTest {
        val imagesDir = pathProvider.getMediaDirectory("Images").apply { mkdirs() }
        val dummyImage = File(imagesDir, "trash_cleanup_test.png").apply { writeText("img") }
        assertTrue(dummyImage.exists())

        val trashedId = runBlocking {
            val now = System.currentTimeMillis()
            noteDao.insert(
                com.philkes.notallyx.data.model.BaseNote(
                    id = 0L,
                    type = com.philkes.notallyx.data.model.Type.NOTE,
                    folder = Folder.DELETED,
                    color = com.philkes.notallyx.data.model.BaseNote.COLOR_DEFAULT,
                    title = "Trashed With Image",
                    pinned = false,
                    timestamp = now,
                    modifiedTimestamp = now,
                    labels = emptyList(),
                    body = "Has attachment",
                    spans = emptyList(),
                    items = emptyList(),
                    images =
                        listOf(FileAttachment("trash_cleanup_test.png", "photo.png", "image/png")),
                    files = emptyList(),
                    audios = emptyList(),
                    reminders = emptyList(),
                    viewMode = com.philkes.notallyx.data.model.NoteViewMode.EDIT,
                    isPinnedToStatus = false,
                )
            )
        }

        openDrawerAndNavigate(Res.string.deleted)
        onNodeWithTag(TestTags.NAV_DELETED).assertIsDisplayed()
        waitForText("Trashed With Image")

        onNode(hasTestTag(TestTags.NOTE_CARD) and hasText("Trashed With Image")).performTouchInput {
            longClick()
        }
        onNodeWithContentDescriptionRes(Res.string.delete_forever).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(trashedId) == null && !dummyImage.exists() }
        }
        assertFalse("Expected local attachment file to be deleted", dummyImage.exists())
        assertEquals(0, runBlocking { noteDao.getByFolder(Folder.DELETED).first().size })
    }
}
