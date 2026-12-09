package com.philkes.notallyx.activity.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.feature.main.MainActivity
import com.philkes.notallyx.navigation.NotallyNavKey
import com.philkes.notallyx.test.UiTestBase
import com.philkes.notallyx.test.assertNoteCardsOrdered
import com.philkes.notallyx.test.createBaseNote
import com.philkes.notallyx.test.navigateTo
import com.philkes.notallyx.test.waitUntil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android UI tests covering J1, J5, and J6:
 * - Top-of-list Pinning (Pinned vs Others ordering + relaunch persistence)
 * - Bulk multi-select actions (range select, bulk delete -> Trash -> Restore + Undo snackbar)
 * - Editor SelectLabels assignment & DisplayLabel new-note label inheritance
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class NotesOrganizationE2ETest : UiTestBase() {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    @Test
    fun pinNote_placesAboveOthersAndPersistsAcrossRestart() {
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(title = "First Note", body = "Alpha", timestamp = 2000L),
                        createBaseNote(title = "Second Note", body = "Beta", timestamp = 1000L),
                    )
                )
        }

        val pinLabel = context.getString(R.string.pin)
        val backLabel = context.getString(R.string.back)

        val scenario1 = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasText("Second Note"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithText("Second Note").performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(pinLabel))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithContentDescription(pinLabel).performClick()
            composeTestRule.onNodeWithContentDescription(backLabel).performClick()

            composeTestRule.assertNoteCardsOrdered("Second Note", "First Note")
        } finally {
            scenario1.close()
        }

        // Cold relaunch verifies pinned ordering persists
        val scenario2 = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.assertNoteCardsOrdered("Second Note", "First Note")
            val pinnedNote = runBlocking {
                database.getBaseNoteDao().getAll().first { it.title == "Second Note" }
            }
            assertTrue("Second Note should remain pinned", pinnedNote.pinned)
        } finally {
            scenario2.close()
        }
    }

    @Test
    fun bulkMultiSelectDelete_restoreFromTrashAndUndoSnackbar() {
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(title = "Note One", body = "One", timestamp = 3000L),
                        createBaseNote(title = "Note Two", body = "Two", timestamp = 2000L),
                        createBaseNote(title = "Note Three", body = "Three", timestamp = 1000L),
                    )
                )
        }

        val deleteLabel = context.getString(R.string.delete)
        val restoreLabel = context.getString(R.string.restore)
        val undoLabel = context.getString(R.string.undo)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodes(hasText("Note One")).fetchSemanticsNodes().isNotEmpty()
            }
            // Long-press Note One, then tap Note Two for multi-select
            composeTestRule.onNodeWithText("Note One").performTouchInput { longClick() }
            composeTestRule.onNodeWithText("Note Two").performClick()

            // Bulk delete both selected notes to Trash
            composeTestRule.onNodeWithContentDescription(deleteLabel).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasText("Note One")).fetchSemanticsNodes().isEmpty() &&
                    composeTestRule.onAllNodes(hasText("Note Two")).fetchSemanticsNodes().isEmpty()
            }
            composeTestRule.onNodeWithText("Note Three").assertIsDisplayed()

            // Navigate to Trash and restore "Note One" back to Notes
            composeTestRule.navigateTo(NotallyNavKey.Deleted)
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasText("Note One")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Note One").performTouchInput { longClick() }
            composeTestRule.onNodeWithContentDescription(restoreLabel).performClick()

            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasText("Note One")).fetchSemanticsNodes().isEmpty()
            }

            // Verify restored in DB and Notes screen
            val restored = runBlocking {
                database.getBaseNoteDao().getAll().first { it.title == "Note One" }
            }
            assertEquals(Folder.NOTES, restored.folder)

            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasText("Note One")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Note One").assertIsDisplayed()

            // Delete "Note Three" and immediately tap Undo on the Material View Snackbar
            composeTestRule.onNodeWithText("Note Three").performTouchInput { longClick() }
            composeTestRule.onNodeWithContentDescription(deleteLabel).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasText("Note Three")).fetchSemanticsNodes().isEmpty()
            }
            waitUntil(5_000) {
                runCatching {
                        onView(withText(undoLabel)).perform(click())
                        true
                    }
                    .getOrDefault(false)
            }
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasText("Note Three")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Note Three").assertIsDisplayed()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun editorSelectLabelsAndDisplayLabelCreation_persistLabels() {
        runBlocking {
            database.getLabelDao().insert(listOf(Label("Work", 0), Label("Personal", 1)))
            database
                .getBaseNoteDao()
                .insert(listOf(createBaseNote(title = "Unlabeled Draft", body = "Assign me")))
        }

        val moreOptionsLabel = context.getString(R.string.tap_for_more_options)
        val labelsLabel = context.getString(R.string.labels)
        val backLabel = context.getString(R.string.back)
        val takeNoteLabel = context.getString(R.string.take_note)
        val titleLabel = context.getString(R.string.title)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasText("Unlabeled Draft"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            // Open note -> More -> Labels -> check "Work" -> back
            composeTestRule.onNodeWithText("Unlabeled Draft").performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(moreOptionsLabel))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithContentDescription(moreOptionsLabel).performClick()
            composeTestRule.onAllNodes(hasText(labelsLabel)).onLast().performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasText("Work")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onAllNodes(hasText("Work")).onFirst().performClick()
            composeTestRule.onNodeWithContentDescription(backLabel).performClick()
            composeTestRule.onNodeWithContentDescription(backLabel).performClick()

            waitUntil(10_000) {
                runBlocking {
                    database
                        .getBaseNoteDao()
                        .getAll()
                        .firstOrNull { it.title == "Unlabeled Draft" }
                        ?.labels
                        ?.contains("Work") == true
                }
            }

            // Navigate to Work label view and create a new note -> should auto-inherit "Work"
            composeTestRule.navigateTo(NotallyNavKey.DisplayLabel("Work"))
            composeTestRule.onNodeWithContentDescription(takeNoteLabel).performClick()
            composeTestRule
                .onNodeWithContentDescription(titleLabel)
                .performTextInput("Inherited Work Note")
            composeTestRule.onNodeWithContentDescription(backLabel).performClick()

            waitUntil(10_000) {
                runBlocking {
                    database
                        .getBaseNoteDao()
                        .getAll()
                        .firstOrNull { it.title == "Inherited Work Note" }
                        ?.labels
                        ?.contains("Work") == true
                }
            }
        } finally {
            scenario.close()
        }
    }
}
