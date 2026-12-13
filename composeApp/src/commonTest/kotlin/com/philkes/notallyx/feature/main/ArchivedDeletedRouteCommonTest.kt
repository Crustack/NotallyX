package com.philkes.notallyx.feature.main

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.feature.main.routes.archived.ArchivedRoute
import com.philkes.notallyx.feature.main.routes.deleted.DeletedRoute
import com.philkes.notallyx.test.CommonComposeUiTestBase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class ArchivedDeletedRouteCommonTest : CommonComposeUiTestBase() {

    @Test
    fun archivedScreen_displaysNotesAndRestoresToNotesFolder() = runUiTest {
        val restoreNoteId =
            insertNote(title = "Archived Note 1", body = "Old content", folder = Folder.ARCHIVED)
        val keepArchivedId =
            insertNote(
                title = "Archived Note 2",
                body = "Still archived",
                folder = Folder.ARCHIVED,
            )

        setContent {
            NotallyXTheme {
                ArchivedRoute(
                    noteDao = noteDao,
                    onBack = {},
                    onOpenNote = {},
                    onOpenList = {},
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Archived Note 1").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Archived Note 1").assertIsDisplayed()
        onNodeWithText("Archived Note 2").assertIsDisplayed()

        // Long-click to enter multi-select mode and unarchive only the selected note
        onNodeWithText("Archived Note 1").performTouchInput { longClick() }
        onNodeWithTag(TestTags.UNARCHIVE_SELECTED_BUTTON).assertIsDisplayed().performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(restoreNoteId)?.folder == Folder.NOTES }
        }

        runBlocking {
            assertEquals(Folder.NOTES, noteDao.get(restoreNoteId)?.folder)
            assertEquals(Folder.ARCHIVED, noteDao.get(keepArchivedId)?.folder)
        }
    }

    @Test
    fun deletedScreen_restoresSelectedNoteToNotesFolder() = runUiTest {
        val restoreId =
            insertNote(title = "Trash Restore", body = "Bring me back", folder = Folder.DELETED)
        val stayDeletedId =
            insertNote(title = "Trash Keep", body = "Stay in trash", folder = Folder.DELETED)

        setContent {
            NotallyXTheme {
                DeletedRoute(
                    noteDao = noteDao,
                    onBack = {},
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Trash Restore").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Trash Restore").assertIsDisplayed()
        onNodeWithText("Trash Keep").assertIsDisplayed()

        // Long-click to select one trashed note and restore it to Notes
        onNodeWithText("Trash Restore").performTouchInput { longClick() }
        onNodeWithTag(TestTags.RESTORE_SELECTED_BUTTON).assertIsDisplayed().performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(restoreId)?.folder == Folder.NOTES }
        }

        runBlocking {
            assertEquals(Folder.NOTES, noteDao.get(restoreId)?.folder)
            assertEquals(Folder.DELETED, noteDao.get(stayDeletedId)?.folder)
        }
    }

    @Test
    fun deletedScreen_emptyTrash_permanentlyDeletesNotes() = runUiTest {
        val noteId1 = insertNote(title = "Trash 1", body = "Delete me", folder = Folder.DELETED)
        val noteId2 = insertNote(title = "Trash 2", body = "Delete me too", folder = Folder.DELETED)

        setContent {
            NotallyXTheme {
                DeletedRoute(
                    noteDao = noteDao,
                    onBack = {},
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Trash 1").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Trash 1").assertIsDisplayed()
        onNodeWithText("Trash 2").assertIsDisplayed()

        onNodeWithTag(TestTags.DELETE_ALL_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.getByFolder(Folder.DELETED).first().isEmpty() }
        }

        runBlocking {
            val deletedNotes = noteDao.getByFolder(Folder.DELETED).first()
            assertTrue(deletedNotes.isEmpty())
            assertEquals(null, noteDao.get(noteId1))
            assertEquals(null, noteDao.get(noteId2))
        }
    }
}
