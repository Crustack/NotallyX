package com.philkes.notallyx.desktop.test

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.philkes.notallyx.core.ui.views.TestTags
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopShellAndShortcutsTest : DesktopComposeUiTestBase() {

    @Test
    fun wideWindow_showsPersistentSidebarWithLabelsAndCollapseToggle() {
        insertLabel("Work")
        insertNote(title = "Quarterly Plan", labels = listOf("Work"))

        runDesktopAppTest(width = 1200, height = 760) {
            onNodeWithTag(TestTags.NAV_DRAWER).assertIsDisplayed()
            waitUntil(timeoutMillis = 5_000) {
                runCatching {
                    onNode(hasAnyAncestor(hasTestTag(TestTags.NAV_DRAWER)) and hasText("Work"))
                        .assertIsDisplayed()
                }
                    .isSuccess
            }
            onNodeWithTag(TestTags.DESKTOP_SIDEBAR_TOGGLE).assertIsDisplayed()

            // Collapse sidebar to compact icon rail
            onNodeWithTag(TestTags.DESKTOP_SIDEBAR_TOGGLE).performClick()
            waitForIdle()
            onNodeWithTag(TestTags.NAV_DRAWER).assertIsDisplayed()

            // Expand back
            onNodeWithTag(TestTags.DESKTOP_SIDEBAR_TOGGLE).performClick()
            waitForIdle()
            onNode(hasAnyAncestor(hasTestTag(TestTags.NAV_DRAWER)) and hasText("Work"))
                .assertIsDisplayed()
        }
    }

    @Test
    fun narrowWindow_fallsBackToToggleableDrawer() {
        insertNote(title = "Narrow Note")

        runDesktopAppTest(width = 680, height = 640) {
            waitForText("Narrow Note")
            onNodeWithTag(TestTags.NAVIGATION).performClick()
            onNodeWithTag(TestTags.NAV_DRAWER).assertIsDisplayed()
        }
    }

    @Test
    fun openingAndClosingNote_transitionsFromTwoPaneToThreePaneAndBack() {
        insertNote(title = "Split Note", body = "Split Body")

        runDesktopAppTest(width = 1200, height = 760) {
            waitForText("Split Note")
            // 2-pane initially (no split divider)
            onNodeWithTag(TestTags.SPLIT_PANE_DIVIDER).assertDoesNotExist()

            // Open note -> 3-pane with draggable split divider
            onNodeWithText("Split Note").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(TestTags.SPLIT_PANE_DIVIDER).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(TestTags.SPLIT_PANE_DIVIDER).assertIsDisplayed()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()

            // Close editor -> collapses back to 2-pane
            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(TestTags.SPLIT_PANE_DIVIDER).fetchSemanticsNodes().isEmpty()
            }
            onNodeWithTag(TestTags.SPLIT_PANE_DIVIDER).assertDoesNotExist()
        }
    }
}
