package com.philkes.notallyx.desktop.test

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.philkes.notallyx.Res
import com.philkes.notallyx.archive
import com.philkes.notallyx.archived
import com.philkes.notallyx.back
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.deleted
import com.philkes.notallyx.pin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopOrganizationWorkflowTest : DesktopComposeUiTestBase() {

    @Test
    fun bulkActions_archiveUnarchive_trashRestoreAndEmptyTrash() = runDesktopAppTest {
        val alphaId = insertNote(title = "Alpha Note", body = "Alpha body")
        val betaId = insertNote(title = "Beta Note", body = "Beta body")
        val gammaId = insertNote(title = "Gamma Note", body = "Gamma body")

        waitForText("Alpha Note")
        waitForText("Beta Note")
        waitForText("Gamma Note")

        fun noteCard(title: String) = onNode(hasTestTag(TestTags.NOTE_CARD) and hasText(title))

        // 1. Multi-select Gamma + Beta -> Bulk Pin
        noteCard("Gamma Note").performTouchInput { longClick() }
        onNodeWithText("1").assertIsDisplayed()
        noteCard("Beta Note").performClick()
        onNodeWithText("2").assertIsDisplayed()

        onNodeWithContentDescriptionRes(Res.string.pin).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                noteDao.get(betaId)?.pinned == true && noteDao.get(gammaId)?.pinned == true
            }
        }
        runBlocking {
            assertFalse(noteDao.get(alphaId)!!.pinned)
            assertTrue(noteDao.get(betaId)!!.pinned)
            assertTrue(noteDao.get(gammaId)!!.pinned)
        }

        // 2. Multi-select Beta + Gamma -> Bulk Change Color to Coral
        noteCard("Beta Note").performTouchInput { longClick() }
        noteCard("Gamma Note").performClick()
        onNodeWithTag(TestTags.COLOR_PICKER_BUTTON).performClick()
        onNodeWithContentDescription(Color.CORAL.toColorString()).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                noteDao.get(betaId)?.color == Color.CORAL.toColorString() &&
                    noteDao.get(gammaId)?.color == Color.CORAL.toColorString()
            }
        }

        // 3. Multi-select Beta -> Bulk Archive
        noteCard("Beta Note").performTouchInput { longClick() }
        onNodeWithContentDescriptionRes(Res.string.archive).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(betaId)?.folder == Folder.ARCHIVED }
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Beta Note", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }

        // 4. Navigate to Archive -> Select Beta -> Unarchive to Notes
        openDrawerAndNavigate(Res.string.archived)
        onNodeWithTag(TestTags.NAV_ARCHIVED).assertIsDisplayed()
        waitForText("Beta Note")

        noteCard("Beta Note").performTouchInput { longClick() }
        onNodeWithTag(TestTags.UNARCHIVE_SELECTED_BUTTON).assertIsDisplayed()
        onNodeWithTag(TestTags.UNARCHIVE_SELECTED_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(betaId)?.folder == Folder.NOTES }
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Beta Note", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag(TestTags.EMPTY_NOTES, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        onNodeWithTag(TestTags.EMPTY_NOTES, useUnmergedTree = true).assertIsDisplayed()

        // Back to Notes -> verify Beta restored
        onNodeWithContentDescriptionRes(Res.string.back).performClick()
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
        waitForText("Beta Note")

        // 5. Move Alpha to Trash from overview multi-select
        noteCard("Alpha Note").performTouchInput { longClick() }
        onNodeWithTag(TestTags.DELETE_NOTE_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(alphaId)?.folder == Folder.DELETED }
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Alpha Note", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }

        // 6. Move Gamma to Trash from inside the editor
        noteCard("Gamma Note").performClick()
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
        onNodeWithTag(TestTags.DELETE_NOTE_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(gammaId)?.folder == Folder.DELETED }
        }
        waitUntil(timeoutMillis = 5_000) {
            runCatching { onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist() }.isSuccess
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Gamma Note", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }

        // 7. Open Trash -> Restore Alpha to Notes -> Empty Trash (permanently deletes Gamma)
        openDrawerAndNavigate(Res.string.deleted)
        onNodeWithTag(TestTags.NAV_DELETED).assertIsDisplayed()
        waitForText("Alpha Note")
        waitForText("Gamma Note")

        noteCard("Alpha Note").performTouchInput { longClick() }
        onNodeWithTag(TestTags.RESTORE_SELECTED_BUTTON).assertIsDisplayed()
        onNodeWithTag(TestTags.RESTORE_SELECTED_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(alphaId)?.folder == Folder.NOTES }
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Alpha Note", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
        onNodeWithText("Gamma Note", useUnmergedTree = true).assertIsDisplayed()

        // Empty Trash -> confirm dialog permanently deletes remaining trashed note
        onNodeWithTag(TestTags.DELETE_ALL_BUTTON).performClick()
        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).assertIsDisplayed()
        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                noteDao.get(gammaId) == null &&
                    noteDao.getByFolder(Folder.DELETED).first().isEmpty()
            }
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag(TestTags.EMPTY_NOTES, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        onNodeWithTag(TestTags.EMPTY_NOTES, useUnmergedTree = true).assertIsDisplayed()

        // Return to Notes -> Alpha & Beta present, Gamma permanently gone
        onNodeWithContentDescriptionRes(Res.string.back).performClick()
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
        waitForText("Alpha Note")
        waitForText("Beta Note")
        onNodeWithText("Gamma Note", useUnmergedTree = true).assertDoesNotExist()

        runBlocking {
            val activeTitles = noteDao.getByFolder(Folder.NOTES).first().map { it.title }.toSet()
            assertEquals(setOf("Alpha Note", "Beta Note"), activeTitles)
            assertNull(noteDao.get(gammaId))
            assertTrue(noteDao.getByFolder(Folder.DELETED).first().isEmpty())
            assertTrue(noteDao.getByFolder(Folder.ARCHIVED).first().isEmpty())
        }
    }
}
