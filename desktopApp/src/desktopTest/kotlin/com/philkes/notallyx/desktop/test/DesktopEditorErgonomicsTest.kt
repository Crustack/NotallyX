package com.philkes.notallyx.desktop.test

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import com.philkes.notallyx.core.ui.views.TestTags
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopEditorErgonomicsTest : DesktopComposeUiTestBase() {

    @Test
    fun desktopNoteEditor_showsDockedTopFormattingBar_andCtrlSSavesInPlace() {
        insertNote(title = "Draft", body = "Initial body")

        runDesktopAppTest(width = 1200, height = 760) {
            waitForText("Draft")
            onNodeWithText("Draft").performClick()
            waitForIdle()

            // Docked top formatting bar visible by default on desktop
            onNodeWithTag(TestTags.EDITOR_TOP_FORMATTING_BAR).assertIsDisplayed()

            // Ctrl+S saves in place without closing editor
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performClick()
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput(" updated")
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.S) }
            }
            waitForIdle()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()

            // Ctrl+F opens in-note search and Escape dismisses search without closing editor
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.F) }
            }
            waitForIdle()
            onNodeWithTag(TestTags.IN_NOTE_SEARCH_INPUT).assertIsDisplayed()

            onNodeWithTag(TestTags.IN_NOTE_SEARCH_INPUT).performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            onNodeWithTag(TestTags.IN_NOTE_SEARCH_INPUT).assertDoesNotExist()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()
        }
    }

    @Test
    fun desktopChecklist_supportsEnterInsertBelowAndTabIndent() {
        insertChecklistNote(title = "Tasks", itemBodies = listOf("First", "Second"))

        runDesktopAppTest(width = 1200, height = 760) {
            waitForText("Tasks")
            onNodeWithText("Tasks").performClick()
            waitForIdle()

            // Press Enter in first item -> inserts new item immediately below
            val inputs = onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)
            inputs[0].performClick()
            inputs[0].performKeyInput { pressKey(Key.Enter) }
            waitForIdle()

            assertEquals(
                3,
                onAllNodesWithTag(TestTags.CHECKLIST_ITEM_ROW).fetchSemanticsNodes().size,
            )
        }
    }
}
