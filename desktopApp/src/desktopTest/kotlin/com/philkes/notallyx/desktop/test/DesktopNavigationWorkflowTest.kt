package com.philkes.notallyx.desktop.test

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.philkes.notallyx.Res
import com.philkes.notallyx.archived
import com.philkes.notallyx.back
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.deleted
import com.philkes.notallyx.labels
import com.philkes.notallyx.notes
import com.philkes.notallyx.reminders
import com.philkes.notallyx.search
import com.philkes.notallyx.settings
import com.philkes.notallyx.unlabeled
import java.util.Date
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopNavigationWorkflowTest : DesktopComposeUiTestBase() {

    @Test
    fun drawerNavigation_visitsAllEightDestinationsAndLabelFilter() = runDesktopAppTest {
        insertLabeledNote(title = "Work Project", labels = listOf("Work"), body = "Work details")
        insertNote(title = "Solo Unlabeled Note", body = "No labels attached")
        insertNote(
            title = "Upcoming Reminder Note",
            body = "Reminder body",
            reminders =
                listOf(
                    Reminder(
                        id = 1L,
                        dateTime = Date(System.currentTimeMillis() + 3_600_000L),
                        repetition = null,
                    )
                ),
        )
        insertArchivedNote(title = "Old Archived Note", body = "Archived Content")
        insertDeletedNote(title = "Old Trash Note", body = "Trash Content")

        // 1. Notes (start route)
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
        waitForText("Work Project")
        waitForText("Solo Unlabeled Note")

        // 2. Search
        openDrawerAndNavigate(Res.string.search)
        onNodeWithTag(TestTags.NAV_SEARCH).assertIsDisplayed()
        onNodeWithTag(TestTags.SEARCH_INPUT).assertIsDisplayed()
        onNodeWithContentDescriptionRes(Res.string.back).performClick()
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()

        // 3. Labels + clicking a label navigates to filtered Search
        openDrawerAndNavigate(Res.string.labels)
        onNodeWithTag(TestTags.NAV_LABELS).assertIsDisplayed()
        onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work")).assertIsDisplayed()
        onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work")).performClick()

        onNodeWithTag(TestTags.NAV_SEARCH).assertIsDisplayed()
        onNodeWithTag(TestTags.SEARCH_INPUT).assertTextContains("Work")
        waitForText("Work Project")

        // Back from Search -> Labels -> Notes
        onNodeWithContentDescriptionRes(Res.string.back).performClick()
        onNodeWithTag(TestTags.NAV_LABELS).assertIsDisplayed()
        onNodeWithContentDescriptionRes(Res.string.back).performClick()
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()

        // 4. Unlabeled
        openDrawerAndNavigate(Res.string.unlabeled)
        onNodeWithTag(TestTags.NAV_UNLABELED).assertIsDisplayed()
        waitForText("Solo Unlabeled Note")
        onNodeWithText("Work Project", useUnmergedTree = true).assertDoesNotExist()

        // 5. Reminders (asserting TestTags.NAV_REMINDERS)
        openDrawerAndNavigate(Res.string.reminders)
        onNodeWithTag(TestTags.NAV_REMINDERS).assertIsDisplayed()
        waitForText("Upcoming Reminder Note")

        // 6. Archive
        openDrawerAndNavigate(Res.string.archived)
        onNodeWithTag(TestTags.NAV_ARCHIVED).assertIsDisplayed()
        waitForText("Old Archived Note")
        onNodeWithContentDescriptionRes(Res.string.back).performClick()
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()

        // 7. Trash (Deleted)
        openDrawerAndNavigate(Res.string.deleted)
        onNodeWithTag(TestTags.NAV_DELETED).assertIsDisplayed()
        waitForText("Old Trash Note")
        onNodeWithContentDescriptionRes(Res.string.back).performClick()
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()

        // 8. Settings
        openDrawerAndNavigate(Res.string.settings)
        onNodeWithTag(TestTags.NAV_SETTINGS).assertIsDisplayed()
        onNodeWithTag(TestTags.SETTINGS_LIST).assertIsDisplayed()
        onNodeWithContentDescriptionRes(Res.string.back).performClick()

        // Navigate explicitly via Notes drawer item
        openDrawerAndNavigate(Res.string.notes)
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
    }

    @Test
    fun adaptiveListDetail_twoPaneNoteSwitchPreservesPendingEdits() =
        runDesktopAppTest(width = 1024, height = 768) {
            val noteAId = insertNote(title = "Note Alpha", body = "Alpha original")
            insertNote(title = "Note Beta", body = "Beta original")

            waitForText("Note Alpha")
            waitForText("Note Beta")

            // Open Note A in expanded two-pane layout
            onNodeWithText("Note Alpha", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Note Alpha")
            onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()

            // Edit Note A without explicitly closing
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput(" edited")
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("edited", substring = true)

            // Click Note B directly in list pane
            onNodeWithText("Note Beta", useUnmergedTree = true).performClick()
            waitUntil(timeoutMillis = 5_000) {
                runCatching {
                    onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Note Beta")
                }
                    .isSuccess
            }
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("Beta original")

            // Verify Note A's pending edit was auto-saved on dispose
            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.get(noteAId)?.body?.contains("edited") == true }
            }
            runBlocking { assertTrue(noteDao.get(noteAId)?.body?.contains("edited") == true) }

            // Re-open Note A and verify edited body renders in detail pane
            onNodeWithText("Note Alpha", useUnmergedTree = true).performClick()
            waitUntil(timeoutMillis = 5_000) {
                runCatching {
                    onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Note Alpha")
                }
                    .isSuccess
            }
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("edited", substring = true)
        }

    @Test
    fun adaptiveListDetail_compactWidthShowsSinglePaneAndBackReturnsToList() =
        runDesktopAppTest(width = 400, height = 700) {
            val noteId = insertNote(title = "Compact Note", body = "Compact initial")

            waitForText("Compact Note")
            onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()

            // Open note in compact width (<600dp): list pane is replaced by single-pane detail view
            onNodeWithText("Compact Note", useUnmergedTree = true).performClick()

            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Compact Note")
            onNodeWithTag(TestTags.NAV_NOTES).assertDoesNotExist()

            // Edit body and use Back button to return to list pane
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput(" saved")
            onNodeWithContentDescriptionRes(Res.string.back).assertIsDisplayed()
            onNodeWithContentDescriptionRes(Res.string.back).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runCatching { onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed() }.isSuccess
            }
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist()
            onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.get(noteId)?.body?.contains("saved") == true }
            }
        }
}
