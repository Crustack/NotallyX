package com.philkes.notallyx.desktop.test

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.philkes.notallyx.Res
import com.philkes.notallyx.archived
import com.philkes.notallyx.ascending
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.deleted
import com.philkes.notallyx.descending
import com.philkes.notallyx.empty_list
import com.philkes.notallyx.labels
import com.philkes.notallyx.make_list
import com.philkes.notallyx.notes
import com.philkes.notallyx.pin
import com.philkes.notallyx.redo
import com.philkes.notallyx.reminders
import com.philkes.notallyx.save
import com.philkes.notallyx.search
import com.philkes.notallyx.settings
import com.philkes.notallyx.take_note
import com.philkes.notallyx.title
import com.philkes.notallyx.undo
import com.philkes.notallyx.unlabeled
import com.philkes.notallyx.unpin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopNotesWorkflowTest : DesktopComposeUiTestBase() {

    @Test
    fun launchDesktopApp_displaysNotesAndDrawer() = runDesktopAppTest {
        onNodeWithTag(TestTags.EMPTY_NOTES).assertIsDisplayed()
        onNodeWithContentDescriptionRes(Res.string.empty_list).assertIsDisplayed()

        // Open navigation drawer
        onNodeWithTag(TestTags.NAVIGATION).performClick()

        onNodeWithTag(TestTags.NAV_DRAWER).assertIsDisplayed()
        onDrawerItem(Res.string.notes).assertIsDisplayed()
        onDrawerItem(Res.string.search).assertIsDisplayed()
        onDrawerItem(Res.string.labels).assertIsDisplayed()
        onDrawerItem(Res.string.unlabeled).assertIsDisplayed()
        onDrawerItem(Res.string.reminders).assertIsDisplayed()
        onDrawerItem(Res.string.archived).assertIsDisplayed()
        onDrawerItem(Res.string.deleted).assertIsDisplayed()
        onDrawerItem(Res.string.settings).assertIsDisplayed()
    }

    @Test
    fun createNote_pinColorEditUndoRedo_andColdRestart() {
        insertNote(title = "AAA Unpinned Baseline", body = "Baseline content")

        runDesktopAppTest {
            waitForText("AAA Unpinned Baseline")

            // Create note via FAB
            onNodeWithContentDescriptionRes(Res.string.take_note).performClick()

            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("ZZZ Pinned Coral Note")
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput("Line 1\nLine 2")

            // Pin note and verify icon toggles to unpin
            onNodeWithContentDescriptionRes(Res.string.pin).performClick()
            onNodeWithContentDescriptionRes(Res.string.unpin).assertIsDisplayed()

            // Pick Coral color
            onNodeWithTag(TestTags.COLOR_PICKER_BUTTON).performClick()
            onNodeWithContentDescription(Color.CORAL.toColorString()).performClick()

            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runCatching { onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist() }
                    .isSuccess
            }
            waitUntil(timeoutMillis = 5_000) {
                runBlocking {
                    noteDao.getByFolder(Folder.NOTES).first().any {
                        it.title == "ZZZ Pinned Coral Note"
                    }
                }
            }

            // Sort Title Asc to prove pinned note still renders strictly ahead of "AAA..."
            onNodeWithTag(TestTags.SETTINGS_SORTING).performClick()
            onNodeWithTextRes(Res.string.title).performClick()
            onNodeWithTextRes(Res.string.ascending).performClick()
            onNodeWithTextRes(Res.string.save).performClick()

            assertNoteCardsOrdered("ZZZ Pinned Coral Note", "AAA Unpinned Baseline")

            runBlocking {
                val created =
                    noteDao.getByFolder(Folder.NOTES).first().first {
                        it.title == "ZZZ Pinned Coral Note"
                    }
                assertTrue(created.pinned)
                assertEquals(Color.CORAL.toColorString(), created.color)
                assertEquals("Line 1\nLine 2", created.body)
            }

            // Reopen, edit body, Undo -> Redo, save
            onNodeWithText("ZZZ Pinned Coral Note", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertIsDisplayed()
            onNodeWithContentDescriptionRes(Res.string.unpin).assertIsDisplayed()

            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput("\nLine 3")
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("Line 3", substring = true)

            onNodeWithContentDescriptionRes(Res.string.undo).performClick()
            val afterUndoText =
                onNodeWithTag(TestTags.NOTE_BODY_INPUT)
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.EditableText]
                    .text
            assertFalse("Expected Undo to remove Line 3", afterUndoText.contains("Line 3"))

            onNodeWithContentDescriptionRes(Res.string.redo).performClick()
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("Line 3", substring = true)

            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking {
                    noteDao
                        .getByFolder(Folder.NOTES)
                        .first()
                        .firstOrNull { it.title == "ZZZ Pinned Coral Note" }
                        ?.body
                        ?.contains("Line 3") == true
                }
            }
        }

        // Full cold restart against the same on-disk database & preferences
        restartDesktopApp()

        runDesktopAppTest {
            assertNoteCardsOrdered("ZZZ Pinned Coral Note", "AAA Unpinned Baseline")

            onNodeWithText("ZZZ Pinned Coral Note", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("ZZZ Pinned Coral Note")
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("Line 3", substring = true)
            onNodeWithContentDescriptionRes(Res.string.unpin).assertIsDisplayed()

            runBlocking {
                val restored =
                    noteDao.getByFolder(Folder.NOTES).first().first {
                        it.title == "ZZZ Pinned Coral Note"
                    }
                assertTrue(restored.pinned)
                assertEquals(Color.CORAL.toColorString(), restored.color)
                assertTrue(restored.body.contains("Line 3"))
            }
        }
    }

    @Test
    fun emptyNote_isDiscardedOnExit() = runDesktopAppTest {
        onNodeWithContentDescriptionRes(Res.string.take_note).performClick()
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()

        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runCatching { onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist() }.isSuccess
        }
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist()
        onNodeWithTag(TestTags.EMPTY_NOTES).assertIsDisplayed()

        runBlocking {
            val notes = noteDao.getByFolder(Folder.NOTES).first()
            assertTrue("Expected empty note to be discarded", notes.isEmpty())
        }
    }

    @Test
    fun createChecklist_addsItemsAndToggles() = runDesktopAppTest {
        onNodeWithContentDescriptionRes(Res.string.make_list).performClick()

        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("Desktop Tasks")

        onNodeWithTag(TestTags.CHECKLIST_ADD_BUTTON).performClick()
        onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[0].performTextInput("Task 1")

        onNodeWithTag(TestTags.CHECKLIST_ADD_BUTTON).performClick()
        onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[1].performTextInput("Task 2")

        // Toggle Task 1 checkbox and assert intermediate states
        val task1Checkbox =
            onNode(hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and hasContentDescription("Task 1"))
        val task2Checkbox =
            onNode(hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and hasContentDescription("Task 2"))
        task1Checkbox.assertIsOff()
        task2Checkbox.assertIsOff()

        task1Checkbox.performClick()
        task1Checkbox.assertIsOn()
        task2Checkbox.assertIsOff()

        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.getByFolder(Folder.NOTES).first().isNotEmpty() }
        }

        onNodeWithText("Desktop Tasks", useUnmergedTree = true).assertIsDisplayed()

        runBlocking {
            val notes = noteDao.getByFolder(Folder.NOTES).first()
            val listNote = notes.firstOrNull { it.title == "Desktop Tasks" }
            assertNotNull(listNote)
            assertEquals(Type.LIST, listNote?.type)
            assertEquals(2, listNote?.items?.size)
            val task1 = listNote?.items?.firstOrNull { it.body == "Task 1" }
            val task2 = listNote?.items?.firstOrNull { it.body == "Task 2" }
            assertEquals(true, task1?.checked)
            assertEquals(false, task2?.checked)
        }
    }

    @Test
    fun searchInNotes_filtersGrid() = runDesktopAppTest {
        insertNote(title = "Shopping List", body = "Apples, Milk")
        insertNote(title = "Work Meeting", body = "Sprint planning")

        waitForText("Shopping List")
        waitForText("Work Meeting")

        onNodeWithText("Shopping List", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithText("Work Meeting", useUnmergedTree = true).assertIsDisplayed()

        onNodeWithTag(TestTags.SEARCH_INPUT).performTextInput("Meeting")

        onNodeWithText("Work Meeting", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithText("Shopping List", useUnmergedTree = true).assertDoesNotExist()
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(1)

        onNodeWithTag(TestTags.SEARCH_CLEAR_BUTTON).performClick()

        waitForText("Shopping List")
        onNodeWithText("Shopping List", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithText("Work Meeting", useUnmergedTree = true).assertIsDisplayed()
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(2)
    }

    @Test
    fun sortNotes_changesGridOrder() = runDesktopAppTest {
        insertNote(title = "Zebra", body = "Zebra details")
        insertNote(title = "Apple", body = "Apple details")
        insertNote(title = "Mango", body = "Mango details")

        waitForText("Zebra")
        waitForText("Apple")
        waitForText("Mango")

        onNodeWithTag(TestTags.SETTINGS_SORTING).performClick()
        onNodeWithTextRes(Res.string.title).performClick()
        onNodeWithTextRes(Res.string.ascending).performClick()
        onNodeWithTextRes(Res.string.save).performClick()

        assertNoteCardsOrdered("Apple", "Mango", "Zebra")

        onNodeWithTag(TestTags.SETTINGS_SORTING).performClick()
        onNodeWithTextRes(Res.string.title).performClick()
        onNodeWithTextRes(Res.string.descending).performClick()
        onNodeWithTextRes(Res.string.save).performClick()

        assertNoteCardsOrdered("Zebra", "Mango", "Apple")
    }
}
