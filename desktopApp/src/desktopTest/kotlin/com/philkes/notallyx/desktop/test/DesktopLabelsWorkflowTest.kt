package com.philkes.notallyx.desktop.test

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.philkes.notallyx.Res
import com.philkes.notallyx.back
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.drag_handle
import com.philkes.notallyx.edit
import com.philkes.notallyx.labels
import com.philkes.notallyx.save
import com.philkes.notallyx.tap_for_more_options
import com.philkes.notallyx.unlabeled
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopLabelsWorkflowTest : DesktopComposeUiTestBase() {

    @Test
    fun labelsLifecycle_createRenameReorderAssignFilterAndDelete() {
        val labeledTargetId = insertNote(title = "Work2 Sprint Plan", body = "Release milestones")
        insertNote(title = "Unlabeled Memo", body = "Random thoughts")

        runDesktopAppTest {
            waitForText("Work2 Sprint Plan")

            // 1. Open Labels via drawer and create "Work" & "Personal"
            openDrawerAndNavigate(Res.string.labels)
            onNodeWithTag(TestTags.NAV_LABELS).assertIsDisplayed()

            onNodeWithTag(TestTags.ADD_LABEL_INPUT).performTextInput("Work")
            onNodeWithTag(TestTags.ADD_LABEL_BUTTON).performClick()
            waitUntil(timeoutMillis = 5_000) { runBlocking { labelDao.exists("Work") } }

            onNodeWithTag(TestTags.ADD_LABEL_INPUT).performTextInput("Personal")
            onNodeWithTag(TestTags.ADD_LABEL_BUTTON).performClick()
            waitUntil(timeoutMillis = 5_000) { runBlocking { labelDao.exists("Personal") } }

            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work")).assertIsDisplayed()
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Personal")).assertIsDisplayed()

            // 2. Rename "Work" -> "Work2"
            val editDesc = runBlocking { getString(Res.string.edit) }
            onNode(
                    hasContentDescription(editDesc) and
                        hasAnyAncestor(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work"))
                )
                .performClick()

            onNode(hasSetTextAction() and hasText("Work")).performTextReplacement("Work2")
            onNodeWithTextRes(Res.string.save).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking { labelDao.exists("Work2") && !labelDao.exists("Work") }
            }
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work2")).assertIsDisplayed()
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work")).assertDoesNotExist()

            // 3. Reorder labels via drag handle
            val dragHandles = onAllNodesWithContentDescriptionRes(Res.string.drag_handle)
            val firstBounds = dragHandles[0].fetchSemanticsNode().boundsInRoot
            val secondBounds = dragHandles[1].fetchSemanticsNode().boundsInRoot
            val deltaY = secondBounds.center.y - firstBounds.center.y
            dragHandles[0].performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
                moveBy(Offset(0f, deltaY), delayMillis = 50L)
                moveBy(Offset(0f, 10f), delayMillis = 50L)
                up()
            }

            // Return to Notes overview
            onNodeWithContentDescriptionRes(Res.string.back).performClick()
            onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()

            // 4. Open note editor and assign "Work2" via More -> Labels -> SelectLabels dialog
            onNodeWithText("Work2 Sprint Plan", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertIsDisplayed()

            onNodeWithContentDescriptionRes(Res.string.tap_for_more_options).performClick()
            val labelsText = runBlocking { getString(Res.string.labels) }
            onNode(hasText(labelsText) and !hasAnyAncestor(hasTestTag(TestTags.NAV_DRAWER)))
                .performScrollTo()
                .performClick()

            onNode(
                    hasText("Work2") and
                        !hasAnyAncestor(hasTestTag(TestTags.NAV_NOTES)) and
                        !hasAnyAncestor(hasTestTag(TestTags.NAV_DRAWER))
                )
                .performClick()
            onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()
            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.get(labeledTargetId)?.labels == listOf("Work2") }
            }

            // Verify label chip appears on card in Notes overview
            onNode(hasTestTag(TestTags.NOTE_CARD) and hasText("Work2")).assertIsDisplayed()

            // 5. Filter via Unlabeled drawer destination: labeled note excluded, unlabeled shown
            openDrawerAndNavigate(Res.string.unlabeled)
            onNodeWithTag(TestTags.NAV_UNLABELED).assertIsDisplayed()
            waitForText("Unlabeled Memo")
            onNodeWithText("Unlabeled Memo", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("Work2 Sprint Plan", useUnmergedTree = true).assertDoesNotExist()

            // 6. Click "Work2" in Labels screen -> navigates to exact DisplayLabel view
            openDrawerAndNavigate(Res.string.labels)
            onNodeWithTag(TestTags.NAV_LABELS).assertIsDisplayed()
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work2")).performClick()

            onNodeWithTag(TestTags.NAV_DISPLAY_LABEL).assertIsDisplayed()
            waitForText("Work2 Sprint Plan")
            onNodeWithText("Unlabeled Memo", useUnmergedTree = true).assertDoesNotExist()

            // Back to Labels screen and delete "Work2"
            onNodeWithContentDescriptionRes(Res.string.back).performClick()
            onNodeWithTag(TestTags.NAV_LABELS).assertIsDisplayed()

            onNode(
                    hasTestTag(TestTags.LABEL_DELETE) and
                        hasAnyAncestor(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work2"))
                )
                .performClick()
            onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).assertIsDisplayed()
            onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()

            waitUntil(timeoutMillis = 5_000) { runBlocking { !labelDao.exists("Work2") } }
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work2")).assertDoesNotExist()
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Personal")).assertIsDisplayed()
        }

        // Verify label changes survive cold restart
        restartDesktopApp()

        runDesktopAppTest {
            openDrawerAndNavigate(Res.string.labels)
            onNodeWithTag(TestTags.NAV_LABELS).assertIsDisplayed()
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Personal")).assertIsDisplayed()
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("Work2")).assertDoesNotExist()

            runBlocking {
                val labels = labelDao.getAll().first().map { it.value }
                assertEquals(listOf("Personal"), labels)
                assertFalse(labelDao.exists("Work2"))
                assertTrue(labelDao.exists("Personal"))
            }
        }
    }
}
