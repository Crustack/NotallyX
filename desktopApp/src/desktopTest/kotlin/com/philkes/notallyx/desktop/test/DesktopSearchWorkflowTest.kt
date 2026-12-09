package com.philkes.notallyx.desktop.test

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.philkes.notallyx.Res
import com.philkes.notallyx.archived
import com.philkes.notallyx.back
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.deleted
import com.philkes.notallyx.next
import com.philkes.notallyx.notes
import com.philkes.notallyx.previous
import com.philkes.notallyx.search
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopSearchWorkflowTest : DesktopComposeUiTestBase() {

    @Test
    fun globalSearch_matchesTitleBodyChecklistAndSwitchesFolders() = runDesktopAppTest {
        insertNote(title = "Quarterly Budget", body = "Review Q4 expenses")
        insertNote(title = "Breakfast Recipe", body = "Fresh avocado toast")
        insertChecklistNote(
            title = "Desk Hardware",
            itemBodies = listOf("Mechanical Keyboard", "USB Hub"),
        )
        insertArchivedNote(title = "Old Archive Report", body = "Archived avocado summary")
        insertDeletedNote(title = "Trashed Draft", body = "Deleted avocado scratchpad")

        waitForText("Quarterly Budget")

        // Navigate to dedicated Search screen via drawer
        openDrawerAndNavigate(Res.string.search)
        onNodeWithTag(TestTags.NAV_SEARCH).assertIsDisplayed()

        // 1. Search by title
        onNodeWithTag(TestTags.SEARCH_INPUT).performTextInput("Budget")
        waitForText("Quarterly Budget")
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(1)
        onNodeWithText("Breakfast Recipe", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Desk Hardware", useUnmergedTree = true).assertDoesNotExist()

        // Clear search restores all active notes
        onNodeWithTag(TestTags.SEARCH_CLEAR_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag(TestTags.NOTE_CARD).fetchSemanticsNodes().size == 3
        }

        // 2. Search by checklist item text
        onNodeWithTag(TestTags.SEARCH_INPUT).performTextInput("Keyboard")
        waitForText("Desk Hardware")
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(1)
        onNodeWithText("Quarterly Budget", useUnmergedTree = true).assertDoesNotExist()

        // Clear search and search by body across folders
        onNodeWithTag(TestTags.SEARCH_CLEAR_BUTTON).performClick()
        onNodeWithTag(TestTags.SEARCH_INPUT).performTextInput("avocado")

        // Default folder = NOTES
        waitForText("Breakfast Recipe")
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(1)
        onNodeWithText("Old Archive Report", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Trashed Draft", useUnmergedTree = true).assertDoesNotExist()

        // Switch folder filter to Archived
        val archivedText = runBlocking { getString(Res.string.archived) }
        onNode(hasAnyAncestor(hasTestTag(TestTags.NAV_SEARCH)) and hasText(archivedText))
            .performClick()
        waitForText("Old Archive Report")
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(1)
        onNodeWithText("Breakfast Recipe", useUnmergedTree = true).assertDoesNotExist()

        // Switch folder filter to Deleted (Trash)
        val deletedText = runBlocking { getString(Res.string.deleted) }
        onNode(hasAnyAncestor(hasTestTag(TestTags.NAV_SEARCH)) and hasText(deletedText))
            .performClick()
        waitForText("Trashed Draft")
        onAllNodesWithTag(TestTags.NOTE_CARD).assertCountEquals(1)
        onNodeWithText("Old Archive Report", useUnmergedTree = true).assertDoesNotExist()

        // Switch folder filter back to Notes and open matched note
        val notesText = runBlocking { getString(Res.string.notes) }
        onNode(hasAnyAncestor(hasTestTag(TestTags.NAV_SEARCH)) and hasText(notesText))
            .performClick()
        waitForText("Breakfast Recipe")

        onNodeWithText("Breakfast Recipe", useUnmergedTree = true).performClick()
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Breakfast Recipe")
        onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("Fresh avocado toast")
    }

    @Test
    fun inNoteSearch_stepsOccurrencesNextPrevAndCloses() = runDesktopAppTest {
        insertNote(
            title = "Fruit Inventory",
            body = "First mango in basket. Second mango on tree. Third mango on table.",
        )

        waitForText("Fruit Inventory")
        onNodeWithText("Fruit Inventory", useUnmergedTree = true).performClick()
        onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertIsDisplayed()

        val searchDesc = runBlocking { getString(Res.string.search) }

        // Open in-note search from editor TopAppBar (exclude Notes list pane's SearchInput)
        onNode(hasContentDescription(searchDesc) and hasClickAction() and !hasSetTextAction())
            .performClick()

        // Type query into editor SearchTopAppBar input (last editable node with searchDesc)
        onAllNodes(hasContentDescription(searchDesc) and hasSetTextAction())
            .onLast()
            .performTextInput("mango")

        onNodeWithText("1/3").assertIsDisplayed()

        onNodeWithContentDescriptionRes(Res.string.next).performClick()
        onNodeWithText("2/3").assertIsDisplayed()

        onNodeWithContentDescriptionRes(Res.string.next).performClick()
        onNodeWithText("3/3").assertIsDisplayed()

        onNodeWithContentDescriptionRes(Res.string.previous).performClick()
        onNodeWithText("2/3").assertIsDisplayed()

        // Close in-note search bar
        onAllNodesWithContentDescriptionRes(Res.string.back).onLast().performClick()
        onNodeWithText("2/3").assertDoesNotExist()
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
    }
}
