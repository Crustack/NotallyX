package com.philkes.notallyx.activity.edit

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.main.MainActivity
import com.philkes.notallyx.test.UiTestBase
import com.philkes.notallyx.test.waitUntil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android UI tests covering J3:
 * - Checklist creation, indent & outdent hierarchy, Check All / Uncheck All / Delete Checked with
 *   intermediate assertions, conversion to text note, and relaunch durability.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class ChecklistWorkflowE2ETest : UiTestBase() {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private fun itemCheckbox(text: String) = hasContentDescription(text) and isToggleable()

    private fun itemNode(text: String) = hasText(text) and hasSetTextAction()

    @Test
    fun checklistBulkActionsHierarchyAndConversion_persistAcrossRestart() {
        val makeListLabel = context.getString(R.string.make_list)
        val titleLabel = context.getString(R.string.title)
        val moreOptionsLabel = context.getString(R.string.tap_for_more_options)
        val checkAllLabel = context.getString(R.string.check_all_items)
        val uncheckAllLabel = context.getString(R.string.uncheck_all_items)
        val deleteCheckedLabel = context.getString(R.string.delete_checked_items)
        val convertToTextLabel = context.getString(R.string.convert_to_text_note)
        val backLabel = context.getString(R.string.back)

        val scenario1 = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.onNodeWithContentDescription(makeListLabel).performClick()
            composeTestRule.onNodeWithContentDescription(titleLabel).performTextInput("Errands")

            // Add 3 items via keyboard IME action
            composeTestRule.onAllNodes(hasSetTextAction()).onLast().performTextInput("Groceries")
            composeTestRule.onAllNodes(hasSetTextAction()).onLast().performImeAction()
            composeTestRule.onAllNodes(hasSetTextAction()).onLast().performTextInput("Milk")
            composeTestRule.onAllNodes(hasSetTextAction()).onLast().performImeAction()
            composeTestRule.onAllNodes(hasSetTextAction()).onLast().performTextInput("Pharmacy")

            // Indent "Milk" under "Groceries" then outdent back
            composeTestRule.onAllNodes(itemNode("Milk")).onFirst().performTouchInput {
                swipeRight()
            }
            composeTestRule.waitForIdle()
            val groceriesX =
                composeTestRule
                    .onAllNodes(itemNode("Groceries"))
                    .onFirst()
                    .fetchSemanticsNode()
                    .positionInWindow
                    .x
            val milkIndentedX =
                composeTestRule
                    .onAllNodes(itemNode("Milk"))
                    .onFirst()
                    .fetchSemanticsNode()
                    .positionInWindow
                    .x
            assertTrue("Milk should be indented", milkIndentedX > groceriesX + 10f)

            composeTestRule.onAllNodes(itemNode("Milk")).onFirst().performTouchInput { swipeLeft() }
            composeTestRule.waitForIdle()
            val milkOutdentedX =
                composeTestRule
                    .onAllNodes(itemNode("Milk"))
                    .onFirst()
                    .fetchSemanticsNode()
                    .positionInWindow
                    .x
            assertTrue(
                "Milk should outdent back to parent alignment",
                kotlin.math.abs(milkOutdentedX - groceriesX) < 10f,
            )

            // Check All -> assert all 3 items are ON
            composeTestRule.onNodeWithContentDescription(moreOptionsLabel).performClick()
            composeTestRule.onNodeWithText(checkAllLabel).performClick()
            composeTestRule.onNode(itemCheckbox("Groceries")).assertIsOn()
            composeTestRule.onNode(itemCheckbox("Milk")).assertIsOn()
            composeTestRule.onNode(itemCheckbox("Pharmacy")).assertIsOn()

            // Uncheck All -> assert all 3 items are OFF
            composeTestRule.onNodeWithContentDescription(moreOptionsLabel).performClick()
            composeTestRule.onNodeWithText(uncheckAllLabel).performClick()
            composeTestRule.onNode(itemCheckbox("Groceries")).assertIsOff()
            composeTestRule.onNode(itemCheckbox("Milk")).assertIsOff()
            composeTestRule.onNode(itemCheckbox("Pharmacy")).assertIsOff()

            // Check only "Milk", then Delete Checked -> assert only Groceries & Pharmacy remain
            composeTestRule.onNode(itemCheckbox("Milk")).performClick()
            composeTestRule.onNode(itemCheckbox("Milk")).assertIsOn()
            composeTestRule.onNodeWithContentDescription(moreOptionsLabel).performClick()
            composeTestRule.onNodeWithText(deleteCheckedLabel).performClick()

            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(itemNode("Milk")).fetchSemanticsNodes().isEmpty()
            }
            composeTestRule.onAllNodes(itemNode("Groceries")).onFirst().assertIsDisplayed()
            composeTestRule.onAllNodes(itemNode("Pharmacy")).onFirst().assertIsDisplayed()

            // Save & exit
            composeTestRule.onNodeWithContentDescription(backLabel).performClick()
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodes(hasText("Errands")).fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            scenario1.close()
        }

        // Verify persisted checklist items in DB before relaunch
        val savedChecklist = runBlocking {
            database.getBaseNoteDao().getAll().firstOrNull { it.title == "Errands" }
        }
        assertEquals(Type.LIST, savedChecklist?.type)
        assertEquals(listOf("Groceries", "Pharmacy"), savedChecklist?.items?.map { it.body })

        // Cold relaunch -> reopen -> convert to text note -> verify persistence
        val scenario2 = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodes(hasText("Errands")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Errands").performClick()
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodes(itemNode("Groceries")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithContentDescription(moreOptionsLabel).performClick()
            composeTestRule.onNodeWithText(convertToTextLabel).performClick()

            composeTestRule.onNodeWithContentDescription(backLabel).performClick()
            waitUntil(10_000) {
                runBlocking {
                    val converted =
                        database.getBaseNoteDao().getAll().firstOrNull { it.title == "Errands" }
                    converted?.type == Type.NOTE &&
                        converted.body.contains("Groceries") &&
                        converted.body.contains("Pharmacy")
                }
            }
            val converted = runBlocking {
                database.getBaseNoteDao().getAll().first { it.title == "Errands" }
            }
            assertFalse(
                "Converted note should have no checklist items",
                converted.items.isNotEmpty(),
            )
        } finally {
            scenario2.close()
        }
    }
}
