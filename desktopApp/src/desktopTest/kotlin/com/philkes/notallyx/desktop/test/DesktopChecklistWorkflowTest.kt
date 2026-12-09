package com.philkes.notallyx.desktop.test

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.philkes.notallyx.Res
import com.philkes.notallyx.check_all_items
import com.philkes.notallyx.convert_to_text_note
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.delete_checked_items
import com.philkes.notallyx.drag_handle
import com.philkes.notallyx.make_list
import com.philkes.notallyx.tap_for_more_options
import com.philkes.notallyx.uncheck_all_items
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopChecklistWorkflowTest : DesktopComposeUiTestBase() {

    @Test
    fun createChecklistViaFab_addItemsViaUiAndEnter_backspaceEmpty_deleteAndRestart() {
        runDesktopAppTest {
            onNodeWithContentDescriptionRes(Res.string.make_list).performClick()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("Groceries")

            // Add Item 1 via Add button
            onNodeWithTag(TestTags.CHECKLIST_ADD_BUTTON).performClick()
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[0].performTextInput("Milk")

            // Add Item 2 via IME Next action
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[0].performImeAction()
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT).assertCountEquals(2)
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[1].performTextInput("Bread")

            // Add Item 3 via IME Next action
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[1].performImeAction()
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT).assertCountEquals(3)
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[2].performTextInput("Eggs")

            // Add empty Item 4 via IME Next then remove it via Backspace on empty
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[2].performImeAction()
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT).assertCountEquals(4)
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[3].performClick()
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[3].performKeyInput {
                pressKey(Key.Backspace)
            }
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT).assertCountEquals(3)

            // Delete Bread via single-item delete button
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_DELETE)[1].performClick()
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT).assertCountEquals(2)

            // Toggle Milk checked
            val milkCheckbox =
                onNode(
                    hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and hasContentDescription("Milk")
                )
            milkCheckbox.performClick()
            milkCheckbox.assertIsOn()

            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking {
                    noteDao.getByFolder(Folder.NOTES).first().any { it.title == "Groceries" }
                }
            }
        }

        // Cold restart and verify persisted checklist state
        restartDesktopApp()

        runDesktopAppTest {
            waitForText("Groceries")
            onNodeWithText("Groceries", useUnmergedTree = true).performClick()

            onNode(hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and hasContentDescription("Milk"))
                .assertIsOn()
            onNode(hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and hasContentDescription("Eggs"))
                .assertIsOff()

            runBlocking {
                val note =
                    noteDao.getByFolder(Folder.NOTES).first().first { it.title == "Groceries" }
                assertEquals(Type.LIST, note.type)
                assertEquals(2, note.items.size)
                assertEquals(true, note.items.first { it.body == "Milk" }.checked)
                assertEquals(false, note.items.first { it.body == "Eggs" }.checked)
            }
        }
    }

    @Test
    fun bulkChecklistActions_assertIntermediateStatesAndDeleteChecked() = runDesktopAppTest {
        val noteId =
            insertChecklistNote(
                title = "Bulk Checklist",
                itemBodies = listOf("Item 1", "Item 2", "Item 3"),
            )

        waitForText("Bulk Checklist")
        onNodeWithText("Bulk Checklist", useUnmergedTree = true).performClick()
        onNode(hasTestTag(TestTags.CHECKLIST_ITEM_INPUT) and hasText("Item 1")).assertIsDisplayed()

        fun checkboxFor(label: String) =
            onNode(hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and hasContentDescription(label))

        // Initial: all unchecked
        listOf("Item 1", "Item 2", "Item 3").forEach { checkboxFor(it).assertIsOff() }

        // Check all -> assert ALL checked
        onNodeWithContentDescriptionRes(Res.string.tap_for_more_options).performClick()
        onNodeWithTextRes(Res.string.check_all_items).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTextRes(Res.string.check_all_items).fetchSemanticsNodes().isEmpty()
        }
        listOf("Item 1", "Item 2", "Item 3").forEach { checkboxFor(it).assertIsOn() }

        // Uncheck all -> assert ALL unchecked
        onNodeWithContentDescriptionRes(Res.string.tap_for_more_options).performClick()
        onNodeWithTextRes(Res.string.uncheck_all_items).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTextRes(Res.string.uncheck_all_items).fetchSemanticsNodes().isEmpty()
        }
        listOf("Item 1", "Item 2", "Item 3").forEach { checkboxFor(it).assertIsOff() }

        // Check Item 1 only -> assert intermediate checked state
        checkboxFor("Item 1").performClick()
        checkboxFor("Item 1").assertIsOn()
        checkboxFor("Item 2").assertIsOff()
        checkboxFor("Item 3").assertIsOff()

        // Delete checked items -> assert exact remaining items in UI
        onNodeWithContentDescriptionRes(Res.string.tap_for_more_options).performClick()
        onNodeWithTextRes(Res.string.delete_checked_items).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTextRes(Res.string.delete_checked_items).fetchSemanticsNodes().isEmpty()
        }

        onNode(hasTestTag(TestTags.CHECKLIST_ITEM_INPUT) and hasText("Item 1")).assertDoesNotExist()
        onNode(hasTestTag(TestTags.CHECKLIST_ITEM_INPUT) and hasText("Item 2")).assertIsDisplayed()
        onNode(hasTestTag(TestTags.CHECKLIST_ITEM_INPUT) and hasText("Item 3")).assertIsDisplayed()

        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) { runBlocking { noteDao.get(noteId)?.items?.size == 2 } }

        runBlocking {
            val note = noteDao.get(noteId)
            assertNotNull(note)
            assertEquals(listOf("Item 2", "Item 3"), note?.items?.map { it.body })
        }
    }

    @Test
    fun checklistHierarchy_indentOutdentAndPersistAcrossRestart() {
        val noteId =
            insertChecklistNote(
                title = "Hierarchy Checklist",
                itemBodies = listOf("Parent Item", "Child Item"),
            )

        runDesktopAppTest {
            waitForText("Hierarchy Checklist")
            onNodeWithText("Hierarchy Checklist", useUnmergedTree = true).performClick()

            val parentCheckbox =
                onNode(
                    hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and
                        hasContentDescription("Parent Item")
                )
            val childCheckbox =
                onNode(
                    hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and
                        hasContentDescription("Child Item")
                )
            val childInput =
                onNode(hasTestTag(TestTags.CHECKLIST_ITEM_INPUT) and hasText("Child Item"))

            val initialParentLeft = parentCheckbox.fetchSemanticsNode().boundsInRoot.left
            val initialChildLeft = childCheckbox.fetchSemanticsNode().boundsInRoot.left
            assertEquals(initialParentLeft, initialChildLeft, 2f)

            // Indent via swipeRight -> child checkbox shifts right
            childInput.performTouchInput { swipeRight() }
            waitUntil(timeoutMillis = 5_000) {
                childCheckbox.fetchSemanticsNode().boundsInRoot.left > initialParentLeft + 10f
            }
            assertTrue(
                "Expected Child Item to be visually indented",
                childCheckbox.fetchSemanticsNode().boundsInRoot.left > initialParentLeft + 10f,
            )

            // Outdent via swipeLeft -> child checkbox returns to parent column
            childInput.performTouchInput { swipeLeft() }
            waitUntil(timeoutMillis = 5_000) {
                childCheckbox.fetchSemanticsNode().boundsInRoot.left <= initialParentLeft + 2f
            }
            assertEquals(
                initialParentLeft,
                childCheckbox.fetchSemanticsNode().boundsInRoot.left,
                2f,
            )

            // Re-indent and save to verify durability across restart
            childInput.performTouchInput { swipeRight() }
            waitUntil(timeoutMillis = 5_000) {
                childCheckbox.fetchSemanticsNode().boundsInRoot.left > initialParentLeft + 10f
            }

            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.get(noteId)?.items?.getOrNull(1)?.isChild == true }
            }
        }

        restartDesktopApp()

        runDesktopAppTest {
            waitForText("Hierarchy Checklist")
            onNodeWithText("Hierarchy Checklist", useUnmergedTree = true).performClick()

            val parentLeft =
                onNode(
                        hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and
                            hasContentDescription("Parent Item")
                    )
                    .fetchSemanticsNode()
                    .boundsInRoot
                    .left
            val childLeft =
                onNode(
                        hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and
                            hasContentDescription("Child Item")
                    )
                    .fetchSemanticsNode()
                    .boundsInRoot
                    .left
            assertTrue("Expected persisted indentation after restart", childLeft > parentLeft + 10f)

            runBlocking {
                val note = noteDao.get(noteId)
                assertNotNull(note)
                assertFalse(note!!.items[0].isChild)
                assertTrue(note.items[1].isChild)
            }
        }
    }

    @Test
    fun checklistReorder_dragsItemAndPersistsOrder() {
        val noteId =
            insertChecklistNote(
                title = "Reorder Checklist",
                itemBodies = listOf("First Task", "Second Task", "Third Task"),
            )

        runDesktopAppTest {
            waitForText("Reorder Checklist")
            onNodeWithText("Reorder Checklist", useUnmergedTree = true).performClick()
            onNode(hasTestTag(TestTags.CHECKLIST_ITEM_INPUT) and hasText("First Task"))
                .assertIsDisplayed()

            val handles = onAllNodesWithContentDescriptionRes(Res.string.drag_handle)
            val firstBounds = handles[0].fetchSemanticsNode().boundsInRoot
            val secondBounds = handles[1].fetchSemanticsNode().boundsInRoot
            val totalDragY = (secondBounds.center.y - firstBounds.center.y) + 8f
            val steps = 8
            handles[0].performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 150L)
                repeat(steps) { moveBy(Offset(0f, totalDragY / steps), delayMillis = 40L) }
                advanceEventTime(50L)
                up()
            }

            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.get(noteId)?.items?.firstOrNull()?.body == "Second Task" }
            }
        }

        restartDesktopApp()

        runDesktopAppTest {
            runBlocking {
                val note = noteDao.get(noteId)
                assertNotNull(note)
                assertEquals(
                    listOf("Second Task", "First Task", "Third Task"),
                    note?.items?.map { it.body },
                )
            }
        }
    }

    @Test
    fun convertChecklistToTextNote_persistsMarkdownAcrossRestart() {
        val noteId =
            insertNote(
                title = "List to Convert",
                type = Type.LIST,
                items =
                    listOf(
                        ListItem(
                            id = 0,
                            body = "Buy coffee",
                            checked = false,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            id = 1,
                            body = "Brew coffee",
                            checked = true,
                            isChild = true,
                            order = 1,
                            children = mutableListOf(),
                        ),
                    ),
            )

        runDesktopAppTest {
            waitForText("List to Convert")
            onNodeWithText("List to Convert", useUnmergedTree = true).performClick()
            onNode(hasTestTag(TestTags.CHECKLIST_ITEM_INPUT) and hasText("Buy coffee"))
                .assertIsDisplayed()

            onNodeWithContentDescriptionRes(Res.string.tap_for_more_options).performClick()
            onNodeWithTextRes(Res.string.convert_to_text_note).performScrollTo().performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.get(noteId)?.type == Type.NOTE }
            }
        }

        restartDesktopApp()

        runDesktopAppTest {
            waitForText("List to Convert")
            onNodeWithText("List to Convert", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_BODY_INPUT)
                .assertTextContains("- [ ] Buy coffee", substring = true)
            onNodeWithTag(TestTags.NOTE_BODY_INPUT)
                .assertTextContains("    - [x] Brew coffee", substring = true)

            runBlocking {
                val note = noteDao.get(noteId)
                assertNotNull(note)
                assertEquals(Type.NOTE, note?.type)
                assertTrue(note?.items?.isEmpty() == true)
                assertTrue(note?.body?.contains("- [ ] Buy coffee") == true)
                assertTrue(note?.body?.contains("    - [x] Brew coffee") == true)
            }
        }
    }
}
