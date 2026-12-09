package com.philkes.notallyx.activity.edit

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog as isComposeDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.philkes.notallyx.R
import com.philkes.notallyx.feature.main.MainActivity
import com.philkes.notallyx.test.UiTestBase
import com.philkes.notallyx.test.assertSubtextHasLink
import com.philkes.notallyx.test.assertSubtextHasNoFormatting
import com.philkes.notallyx.test.assertSubtextHasStrikethrough
import com.philkes.notallyx.test.assertSubtextIsBold
import com.philkes.notallyx.test.assertSubtextIsItalic
import com.philkes.notallyx.test.assertSubtextIsMonospace
import com.philkes.notallyx.test.createBaseNote
import com.philkes.notallyx.test.performClickOnSubtext
import com.philkes.notallyx.test.waitUntil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android UI tests covering:
 * - J1: Note edit undo/redo and cold-restart persistence
 * - J2: Rich-text formatting (Bold, Italic, Strikethrough, Monospace, Clear) & hyperlinks across
 *   reopen and Activity relaunch
 * - A1: Internal note-to-note links via PickNote and navigation on tap
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class EditFormattingAndLinksE2ETest : UiTestBase() {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    @Test
    fun richTextFormattingAndHyperlink_persistAcrossReopenAndRelaunch() {
        val takeNoteLabel = context.getString(R.string.take_note)
        val titleLabel = context.getString(R.string.title)
        val bodyLabel = context.getString(R.string.note)
        val backLabel = context.getString(R.string.back)
        val editLabel = context.getString(R.string.edit)
        val boldLabel = context.getString(R.string.bold)
        val italicLabel = context.getString(R.string.italic)
        val strikeLabel = context.getString(R.string.strikethrough)
        val monoLabel = context.getString(R.string.monospace)
        val clearLabel = context.getString(R.string.clear_formatting)
        val linkLabel = context.getString(R.string.link)
        val saveLabel = context.getString(R.string.save)

        val bodyText = "Bold Italic Strike Mono Clear Link"
        val scenario1 = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.onNodeWithContentDescription(takeNoteLabel).performClick()
            composeTestRule.onNodeWithContentDescription(titleLabel).performTextInput("Rich Note")
            composeTestRule.onNodeWithContentDescription(bodyLabel).performTextInput(bodyText)

            // Open formatting toolbar
            composeTestRule.onNodeWithContentDescription(editLabel).performClick()

            // Apply Bold to "Bold" (0..4)
            composeTestRule
                .onNodeWithContentDescription(bodyLabel)
                .performTextInputSelection(TextRange(0, 4))
            composeTestRule.onNodeWithContentDescription(boldLabel).performClick()

            // Apply Italic to "Italic" (5..11)
            composeTestRule
                .onNodeWithContentDescription(bodyLabel)
                .performTextInputSelection(TextRange(5, 11))
            composeTestRule.onNodeWithContentDescription(italicLabel).performClick()

            // Apply Strikethrough to "Strike" (12..18)
            composeTestRule
                .onNodeWithContentDescription(bodyLabel)
                .performTextInputSelection(TextRange(12, 18))
            composeTestRule.onNodeWithContentDescription(strikeLabel).performClick()

            // Apply Monospace to "Mono" (19..23)
            composeTestRule
                .onNodeWithContentDescription(bodyLabel)
                .performTextInputSelection(TextRange(19, 23))
            composeTestRule.onNodeWithContentDescription(monoLabel).performClick()

            // Apply Bold then Clear Formatting to "Clear" (24..29)
            composeTestRule
                .onNodeWithContentDescription(bodyLabel)
                .performTextInputSelection(TextRange(24, 29))
            composeTestRule.onNodeWithContentDescription(boldLabel).performClick()
            composeTestRule.onNodeWithContentDescription(clearLabel).performClick()

            // Insert hyperlink on "Link" (30..34)
            composeTestRule
                .onNodeWithContentDescription(bodyLabel)
                .performTextInputSelection(TextRange(30, 34))
            composeTestRule.onNodeWithContentDescription(linkLabel).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasSetTextAction() and hasAnyAncestor(isComposeDialog()))
                    .fetchSemanticsNodes()
                    .size >= 2
            }
            composeTestRule
                .onAllNodes(hasSetTextAction() and hasAnyAncestor(isComposeDialog()))
                .onLast()
                .performTextInput("https://notallyx.example.org")
            composeTestRule.onNodeWithText(saveLabel).performClick()

            // Save & exit editor
            composeTestRule.onNodeWithContentDescription(backLabel).performClick()
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodesWithText("Rich Note").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            scenario1.close()
        }

        // Verify persisted spans in DB
        val savedNote = runBlocking {
            database.getBaseNoteDao().getAll().firstOrNull { it.title == "Rich Note" }
        }
        assertTrue("Rich Note should be saved in DB", savedNote != null)
        assertTrue("Bold span should persist", savedNote!!.spans.any { it.bold })
        assertTrue("Italic span should persist", savedNote.spans.any { it.italic })
        assertTrue("Strikethrough span should persist", savedNote.spans.any { it.strikethrough })
        assertTrue("Monospace span should persist", savedNote.spans.any { it.monospace })
        assertTrue(
            "Link span should persist",
            savedNote.spans.any { it.link && it.linkData == "https://notallyx.example.org" },
        )

        // Cold relaunch MainActivity and reopen note to verify rendered spans survive restart
        val scenario2 = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodesWithText("Rich Note").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Rich Note").performClick()
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(bodyLabel))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }

            val bodyNode = composeTestRule.onNodeWithContentDescription(bodyLabel)
            bodyNode.assertSubtextIsBold("Bold")
            bodyNode.assertSubtextIsItalic("Italic")
            bodyNode.assertSubtextHasStrikethrough("Strike")
            bodyNode.assertSubtextIsMonospace("Mono")
            bodyNode.assertSubtextHasNoFormatting("Clear")
            bodyNode.assertSubtextHasLink("Link", "https://notallyx.example.org")
        } finally {
            scenario2.close()
        }
    }

    @Test
    fun undoAndRedo_restoreBodyEditsAndPersist() {
        val takeNoteLabel = context.getString(R.string.take_note)
        val titleLabel = context.getString(R.string.title)
        val bodyLabel = context.getString(R.string.note)
        val undoLabel = context.getString(R.string.undo)
        val redoLabel = context.getString(R.string.redo)
        val backLabel = context.getString(R.string.back)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.onNodeWithContentDescription(takeNoteLabel).performClick()
            composeTestRule.onNodeWithContentDescription(titleLabel).performTextInput("Undo Note")
            composeTestRule.onNodeWithContentDescription(bodyLabel).performTextInput("Initial")
            composeTestRule.onNodeWithContentDescription(bodyLabel).performTextInput(" Extra")

            // Undo removes " Extra"
            composeTestRule.onNodeWithContentDescription(undoLabel).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(bodyLabel) and hasText("Initial"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }

            // Redo restores "Initial Extra"
            composeTestRule.onNodeWithContentDescription(redoLabel).performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(bodyLabel) and hasText("Initial Extra"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }

            composeTestRule.onNodeWithContentDescription(backLabel).performClick()
            waitUntil(10_000) {
                runBlocking {
                    database.getBaseNoteDao().getAll().any {
                        it.title == "Undo Note" && it.body == "Initial Extra"
                    }
                }
            }
        } finally {
            scenario.close()
        }
    }

    @Test
    fun internalNoteLink_picksTargetNoteAndNavigatesOnTap() {
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(title = "Source Note", body = "See target: "),
                        createBaseNote(title = "Target Note", body = "Target Note Body"),
                    )
                )
        }

        val addLabel = context.getString(R.string.add_item)
        val linkNoteLabel = context.getString(R.string.link_note)
        val bodyLabel = context.getString(R.string.note)
        val titleLabel = context.getString(R.string.title)
        val openLinkLabel = context.getString(R.string.open_note)
        val backLabel = context.getString(R.string.back)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodesWithText("Source Note").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Source Note").performClick()
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(bodyLabel))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }

            // Open Add sheet -> Link Note -> Pick "Target Note"
            composeTestRule.onNodeWithContentDescription(addLabel).performClick()
            composeTestRule.onNodeWithText(linkNoteLabel).performClick()
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodesWithText("Target Note").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onAllNodesWithText("Target Note").onFirst().performClick()

            // Wait for internal link text to appear in Source Note body
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(
                        hasContentDescription(bodyLabel) and
                            hasText("Target Note", substring = true)
                    )
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }

            // Save & reopen Source Note
            composeTestRule.onNodeWithContentDescription(backLabel).performClick()
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodesWithText("Source Note").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Source Note").performClick()
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(bodyLabel))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }

            // Tap the internal link text and choose Open Link
            composeTestRule
                .onNodeWithContentDescription(bodyLabel)
                .performClickOnSubtext("Target Note")
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText(openLinkLabel).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText(openLinkLabel).performClick()

            // Assert navigation opened Target Note
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(titleLabel) and hasText("Target Note"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithText("Target Note Body").assertIsDisplayed()
            assertEquals(
                2,
                runBlocking { database.getBaseNoteDao().getAll().size },
            )
        } finally {
            scenario.close()
        }
    }
}
