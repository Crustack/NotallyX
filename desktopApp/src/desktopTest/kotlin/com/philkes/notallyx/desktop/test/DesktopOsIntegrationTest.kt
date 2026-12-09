package com.philkes.notallyx.desktop.test

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Folder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopOsIntegrationTest : DesktopComposeUiTestBase() {

    @Test
    fun keyboardShortcuts_ctrlNAndCtrlS_createAndSaveNote_andEscapeClosesEditor() =
        runDesktopAppTest {
            // 1. Ctrl+N: Launches new note editor
            onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.N) } }

            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("Shortcut Note")
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput("Saved with shortcut")

            // 2. Ctrl+S: Saves active note and closes editor
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.S) }
            }

            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.getByFolder(Folder.NOTES).first().isNotEmpty() }
            }
            waitUntil(timeoutMillis = 5_000) {
                runCatching { onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist() }
                    .isSuccess
            }
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist()

            runBlocking {
                val notes = noteDao.getByFolder(Folder.NOTES).first()
                val note = notes.firstOrNull { it.title == "Shortcut Note" }
                assertNotNull(note)
                assertEquals("Saved with shortcut", note?.body)
            }

            onNodeWithText("Shortcut Note", useUnmergedTree = true).assertIsDisplayed()

            // 3. Open saved note and press Escape -> editor MUST actually close
            onNodeWithText("Shortcut Note", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()

            onRoot().performKeyInput { pressKey(Key.Escape) }

            waitUntil(timeoutMillis = 5_000) {
                runCatching { onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist() }
                    .isSuccess
            }
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist()
            onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
        }

    @Test
    fun keyboardShortcut_metaN_opensNewNoteAndEscapeCloses() = runDesktopAppTest {
        onRoot().performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.N) } }

        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()

        onRoot().performKeyInput { pressKey(Key.Escape) }

        waitUntil(timeoutMillis = 5_000) {
            runCatching { onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist() }.isSuccess
        }
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist()
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
    }

    @Test
    fun keyboardShortcut_escapeClosesOpenNavigationDrawer() = runDesktopAppTest {
        onNodeWithTag(TestTags.NAVIGATION).performClick()
        onNodeWithTag(TestTags.NAV_DRAWER).assertIsDisplayed()

        onRoot().performKeyInput { pressKey(Key.Escape) }

        waitUntil(timeoutMillis = 5_000) {
            runCatching { onNodeWithTag(TestTags.NAV_DRAWER).assertIsNotDisplayed() }.isSuccess
        }
        onNodeWithTag(TestTags.NAV_DRAWER).assertIsNotDisplayed()
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
    }
}
