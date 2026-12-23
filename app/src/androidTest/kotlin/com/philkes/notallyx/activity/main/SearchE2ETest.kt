package com.philkes.notallyx.activity.main

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.feature.main.MainActivity
import com.philkes.notallyx.test.UiTestBase
import com.philkes.notallyx.test.createBaseNote
import com.philkes.notallyx.test.createListItem
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android UI tests covering J4:
 * - Global search across title, body, and checklist items
 * - Folder filter switching (Notes, Archived, Deleted)
 * - Opening a search result and stepping through In-Note Search occurrences
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class SearchE2ETest : UiTestBase() {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    @Test
    fun globalSearchFolderFiltersAndInNoteSearch_workEndToEnd() {
        runBlocking {
            database.getLabelDao().insert(listOf(Label("Work", 0)))
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(
                            title = "Alpha Project",
                            body = "alpha one, alpha two, alpha three",
                            folder = Folder.NOTES,
                            labels = listOf("Work"),
                        ),
                        createBaseNote(
                            title = "Shopping Checklist",
                            folder = Folder.NOTES,
                            items = listOf(createListItem("Buy alpha vitamins")),
                        ),
                        createBaseNote(
                            title = "Archived Alpha",
                            body = "Old alpha details",
                            folder = Folder.ARCHIVED,
                        ),
                        createBaseNote(
                            title = "Deleted Alpha",
                            body = "Trashed alpha details",
                            folder = Folder.DELETED,
                        ),
                        createBaseNote(
                            title = "Unrelated Beta",
                            body = "Nothing matching here",
                            folder = Folder.NOTES,
                        ),
                    )
                )
        }

        val searchLabel = context.getString(R.string.search)
        val archivedLabel = context.getString(R.string.archived)
        val deletedLabel = context.getString(R.string.deleted)
        val notesLabel = context.getString(R.string.notes)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            // Open Global Search from top bar
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(searchLabel))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithContentDescription(searchLabel).performClick()

            // Type query "alpha" -> matches title/body note AND checklist note, hides Beta
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onAllNodes(hasSetTextAction()).onFirst().assertIsFocused()
            composeTestRule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("alpha")

            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasText("Alpha Project"))
                    .fetchSemanticsNodes()
                    .isNotEmpty() &&
                    composeTestRule
                        .onAllNodes(hasText("Shopping Checklist"))
                        .fetchSemanticsNodes()
                        .isNotEmpty() &&
                    composeTestRule
                        .onAllNodes(hasText("Unrelated Beta"))
                        .fetchSemanticsNodes()
                        .isEmpty()
            }
            composeTestRule.onNodeWithText("Alpha Project").assertIsDisplayed()
            composeTestRule.onNodeWithText("Shopping Checklist").assertIsDisplayed()
            composeTestRule.onNodeWithText("Unrelated Beta").assertDoesNotExist()

            val isFilterChip = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)

            // Switch folder chip to Archived
            composeTestRule.onNode(hasText(archivedLabel) and isFilterChip).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasText("Archived Alpha"))
                    .fetchSemanticsNodes()
                    .isNotEmpty() &&
                    composeTestRule
                        .onAllNodes(hasText("Alpha Project"))
                        .fetchSemanticsNodes()
                        .isEmpty()
            }
            composeTestRule.onNodeWithText("Archived Alpha").assertIsDisplayed()

            // Switch folder chip to Deleted
            composeTestRule.onNode(hasText(deletedLabel) and isFilterChip).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasText("Deleted Alpha"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithText("Deleted Alpha").assertIsDisplayed()

            // Switch back to Notes and open "Alpha Project"
            composeTestRule.onNode(hasText(notesLabel) and isFilterChip).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasText("Alpha Project"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithText("Alpha Project").performClick()

            // Invoke In-Note Search and verify 3 occurrences of "alpha"
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(searchLabel))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithContentDescription(searchLabel).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(searchLabel) and hasSetTextAction())
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule
                .onNode(hasContentDescription(searchLabel) and hasSetTextAction())
                .performTextInput("alpha")

            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasText("1/3", substring = true))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithText("1/3", substring = true).assertIsDisplayed()
        } finally {
            scenario.close()
        }
    }
}
