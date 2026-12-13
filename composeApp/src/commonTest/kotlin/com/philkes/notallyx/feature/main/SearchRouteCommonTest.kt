package com.philkes.notallyx.feature.main

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import com.philkes.notallyx.Res
import com.philkes.notallyx.archived
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.deleted
import com.philkes.notallyx.feature.main.routes.search.SearchRoute
import com.philkes.notallyx.notes
import com.philkes.notallyx.test.CommonComposeUiTestBase
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SearchRouteCommonTest : CommonComposeUiTestBase() {

    @Test
    fun searchScreen_filtersNotesByKeyword() = runUiTest {
        insertNote(title = "Meeting Notes", body = "Discussion about Q4 goals")
        insertNote(title = "Grocery List", body = "Tomatoes, onions")

        setContent {
            NotallyXTheme {
                SearchRoute(
                    noteDao = noteDao,
                    onBack = {},
                    onOpenNote = {},
                    onOpenList = {},
                )
            }
        }

        onNodeWithText("Meeting Notes").assertIsDisplayed()
        onNodeWithText("Grocery List").assertIsDisplayed()

        // Filter by typing "Meeting"
        onNodeWithTag(TestTags.SEARCH_INPUT).performTextInput("Meeting")

        onNodeWithText("Meeting Notes").assertIsDisplayed()
        onNodeWithText("Grocery List").assertDoesNotExist()
        assertEquals(1, onAllNodesWithTag(TestTags.NOTE_CARD).fetchSemanticsNodes().size)

        // Clear search
        onNodeWithTag(TestTags.SEARCH_CLEAR_BUTTON).performClick()

        onNodeWithText("Meeting Notes").assertIsDisplayed()
        onNodeWithText("Grocery List").assertIsDisplayed()
        assertEquals(2, onAllNodesWithTag(TestTags.NOTE_CARD).fetchSemanticsNodes().size)
    }

    @Test
    fun searchScreen_switchesFolders() = runUiTest {
        insertNote(title = "Active Note", body = "Notes folder", folder = Folder.NOTES)
        insertNote(title = "Archived Note", body = "Archived folder", folder = Folder.ARCHIVED)
        insertNote(title = "Deleted Note", body = "Trash folder", folder = Folder.DELETED)

        setContent {
            NotallyXTheme {
                SearchRoute(
                    noteDao = noteDao,
                    onBack = {},
                    onOpenNote = {},
                    onOpenList = {},
                )
            }
        }

        // Initially Notes folder is selected
        onNodeWithText("Active Note").assertIsDisplayed()
        onNodeWithText("Archived Note").assertDoesNotExist()
        onNodeWithText("Deleted Note").assertDoesNotExist()

        // Switch to Archived folder chip
        onNodeWithTextRes(Res.string.archived).performClick()
        waitUntilAtLeastOneExists(hasText("Archived Note"))
        onNodeWithText("Archived Note").assertIsDisplayed()
        onNodeWithText("Active Note").assertDoesNotExist()
        onNodeWithText("Deleted Note").assertDoesNotExist()

        // Switch to Deleted (Trash) folder chip
        onNodeWithTextRes(Res.string.deleted).performClick()
        waitUntilAtLeastOneExists(hasText("Deleted Note"))
        onNodeWithText("Deleted Note").assertIsDisplayed()
        onNodeWithText("Active Note").assertDoesNotExist()
        onNodeWithText("Archived Note").assertDoesNotExist()

        // Switch back to Notes folder chip
        onNodeWithTextRes(Res.string.notes).performClick()
        waitUntilAtLeastOneExists(hasText("Active Note"))
        onNodeWithText("Active Note").assertIsDisplayed()
        onNodeWithText("Archived Note").assertDoesNotExist()
        onNodeWithText("Deleted Note").assertDoesNotExist()
    }
}
