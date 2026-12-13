package com.philkes.notallyx.activity.main

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.feature.main.MainActivity
import com.philkes.notallyx.test.UiTestBase
import com.philkes.notallyx.test.createBaseNote
import com.philkes.notallyx.test.waitUntil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android UI tests covering A2 and A4:
 * - Share-To-NotallyX ACTION_SEND intents (plain text / URL)
 * - onNewIntent deep-link switching while an editor is already open
 * - Read-Only / View mode toggling inside the note editor
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class SystemIntegrationE2ETest : UiTestBase() {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    @Test
    fun actionSendPlainTextIntent_opensEditorPopulatedAndSavesNote() {
        val shareIntent =
            Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Shared Headline")
                putExtra(Intent.EXTRA_TEXT, "Shared article body https://example.com")
            }

        val titleLabel = context.getString(R.string.title)
        val bodyLabel = context.getString(R.string.note)
        val backLabel = context.getString(R.string.back)

        val scenario = ActivityScenario.launch<MainActivity>(shareIntent)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(titleLabel) and hasText("Shared Headline"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule
                .onNode(
                    hasContentDescription(bodyLabel) and
                        hasText("Shared article body https://example.com")
                )
                .assertIsDisplayed()

            composeTestRule.onNodeWithContentDescription(backLabel).performClick()

            waitUntil(10_000) {
                runBlocking {
                    database.getBaseNoteDao().getAll().any {
                        it.title == "Shared Headline" &&
                            it.body == "Shared article body https://example.com"
                    }
                }
            }
        } finally {
            scenario.close()
        }
    }

    @Test
    fun onNewIntentWhileEditing_switchesToTargetNotePreservingExistingEdits() {
        val ids = runBlocking {
            val idA =
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(title = "Note A", body = "Initial A"))
            val idB =
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(title = "Note B", body = "Initial B"))
            idA to idB
        }

        val titleLabel = context.getString(R.string.title)
        val bodyLabel = context.getString(R.string.note)

        val launchA =
            Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_SELECTED_BASE_NOTE, ids.first)
            }

        val scenario = ActivityScenario.launch<MainActivity>(launchA)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(titleLabel) and hasText("Note A"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithContentDescription(bodyLabel).performTextInput(" Edited")

            // Deliver deep-link intent targeting Note B via ActivityManager/SINGLE_TOP
            val switchToB =
                Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_SELECTED_BASE_NOTE, ids.second)
                }
            context.startActivity(switchToB)

            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(titleLabel) and hasText("Note B"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule
                .onNode(hasContentDescription(bodyLabel) and hasText("Initial B"))
                .assertIsDisplayed()

            waitUntil(10_000) {
                runBlocking {
                    database.getBaseNoteDao().get(ids.first)?.body?.contains("Edited") == true
                }
            }
        } finally {
            scenario.close()
        }
    }

    @Test
    fun readOnlyViewMode_togglesAndPersistsNoteViewMode() {
        val noteId = runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        title = "Read Only Note",
                        body = "Immutable text when locked",
                    )
                )
        }

        val readOnlyLabel = context.getString(R.string.view)
        val backLabel = context.getString(R.string.back)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasText("Read Only Note"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithText("Read Only Note").performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasContentDescription(readOnlyLabel))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }

            composeTestRule.onNodeWithContentDescription(readOnlyLabel).performClick()

            composeTestRule.onNodeWithContentDescription(backLabel).performClick()
            waitUntil(10_000) {
                runBlocking {
                    database.getBaseNoteDao().get(noteId)?.viewMode == NoteViewMode.READ_ONLY
                }
            }
            assertEquals(
                NoteViewMode.READ_ONLY,
                runBlocking { database.getBaseNoteDao().get(noteId)?.viewMode },
            )
            assertTrue(
                "Note content preserved in Read Only mode",
                runBlocking {
                    database.getBaseNoteDao().get(noteId)?.body == "Immutable text when locked"
                },
            )
        } finally {
            scenario.close()
        }
    }
}
