package com.philkes.notallyx.desktop.test

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.philkes.notallyx.Res
import com.philkes.notallyx.bold
import com.philkes.notallyx.clear_formatting
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.delete_forever
import com.philkes.notallyx.edit
import com.philkes.notallyx.italic
import com.philkes.notallyx.link
import com.philkes.notallyx.monospace
import com.philkes.notallyx.save
import com.philkes.notallyx.strikethrough
import com.philkes.notallyx.tap_for_more_options
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopEditorWorkflowTest : DesktopComposeUiTestBase() {

    @Test
    fun editExistingNote_updatesDatabaseAndPersistsAfterRestart() {
        val noteId = insertNote(title = "Existing Note", body = "Original Content")

        runDesktopAppTest {
            waitForText("Existing Note")
            onNodeWithText("Existing Note", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertIsDisplayed()

            onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput(" Updated")
            onNodeWithTag(TestTags.COLOR_PICKER_BUTTON).performClick()
            onNodeWithContentDescription(Color.CORAL.toColorString()).performClick()

            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking {
                    val note = noteDao.get(noteId)
                    note?.color == Color.CORAL.toColorString() && note.body.contains("Updated")
                }
            }
        }

        restartDesktopApp()

        runDesktopAppTest {
            waitForText("Existing Note")
            onNodeWithText("Existing Note", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("Updated", substring = true)

            runBlocking {
                val note = noteDao.get(noteId)
                assertNotNull(note)
                assertEquals("Existing Note", note?.title)
                assertTrue(note?.body?.contains("Updated") == true)
                assertEquals(Color.CORAL.toColorString(), note?.color)
            }
        }
    }

    @Test
    fun deleteNoteFromEditor_movesNoteToTrash() = runDesktopAppTest {
        val noteId = insertNote(title = "Note to trash", body = "Will be moved to trash")

        waitForText("Note to trash")
        onNodeWithText("Note to trash", useUnmergedTree = true).performClick()
        onNodeWithTag(TestTags.DELETE_NOTE_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking { noteDao.get(noteId)?.folder == Folder.DELETED }
        }
        waitUntil(timeoutMillis = 5_000) {
            runCatching { onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist() }.isSuccess
        }

        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist()
        onNodeWithTag(TestTags.EMPTY_NOTES).assertIsDisplayed()

        runBlocking {
            assertEquals(Folder.DELETED, noteDao.get(noteId)?.folder)
            assertTrue(noteDao.getByFolder(Folder.NOTES).first().isEmpty())
            assertEquals(1, noteDao.getByFolder(Folder.DELETED).first().size)
        }
    }

    @Test
    fun deleteForeverFromEditorMoreOptions_promptsDialogAndRemoves() = runDesktopAppTest {
        val noteId = insertNote(title = "Note to purge", body = "Permanent delete")

        waitForText("Note to purge")
        onNodeWithText("Note to purge", useUnmergedTree = true).performClick()
        onNodeWithContentDescriptionRes(Res.string.tap_for_more_options).performClick()
        onNodeWithTextRes(Res.string.delete_forever).performScrollTo().performClick()

        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).assertIsDisplayed()
        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()

        waitUntil(timeoutMillis = 5_000) { runBlocking { noteDao.get(noteId) == null } }
        waitUntil(timeoutMillis = 5_000) {
            runCatching { onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist() }.isSuccess
        }

        runBlocking { assertNull(noteDao.get(noteId)) }
        onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
    }

    @Test
    fun richTextFormatting_andHyperlink_persistAcrossReopenAndColdRestart() {
        val body = "Bold Italic Strike Mono Clear LinkTarget"
        val noteId = insertNote(title = "Rich Note", body = body)

        fun assertAnnotatedSpans(annotated: AnnotatedString) {
            assertTrue(
                "Expected Bold style on 0..4 in ${annotated.spanStyles}",
                annotated.spanStyles.any {
                    it.start == 0 && it.end == 4 && it.item.fontWeight == FontWeight.Bold
                },
            )
            assertTrue(
                "Expected Italic style on 5..11 in ${annotated.spanStyles}",
                annotated.spanStyles.any {
                    it.start == 5 && it.end == 11 && it.item.fontStyle == FontStyle.Italic
                },
            )
            assertTrue(
                "Expected Strikethrough style on 12..18 in ${annotated.spanStyles}",
                annotated.spanStyles.any {
                    it.start == 12 &&
                        it.end == 18 &&
                        it.item.textDecoration?.contains(TextDecoration.LineThrough) == true
                },
            )
            assertTrue(
                "Expected Monospace style on 19..23 in ${annotated.spanStyles}",
                annotated.spanStyles.any {
                    it.start == 19 && it.end == 23 && it.item.fontFamily == FontFamily.Monospace
                },
            )
            assertTrue(
                "Expected cleared subrange 24..29 to have no span styles",
                annotated.spanStyles.none { it.start < 29 && it.end > 24 },
            )
            val urlAnnotations = annotated.getStringAnnotations("URL", 0, annotated.length)
            assertTrue(
                "Expected URL annotation on 30..40 in $urlAnnotations",
                urlAnnotations.any {
                    it.start == 30 && it.end == 40 && it.item == "https://notallyx.org"
                },
            )
        }

        fun assertDatabaseSpans() = runBlocking {
            val note = noteDao.get(noteId)
            assertNotNull(note)
            val spans = note!!.spans
            assertTrue(
                "Expected DB bold span",
                spans.any { it.start == 0 && it.end == 4 && it.bold },
            )
            assertTrue(
                "Expected DB italic span",
                spans.any { it.start == 5 && it.end == 11 && it.italic },
            )
            assertTrue(
                "Expected DB strikethrough span",
                spans.any { it.start == 12 && it.end == 18 && it.strikethrough },
            )
            assertTrue(
                "Expected DB monospace span",
                spans.any { it.start == 19 && it.end == 23 && it.monospace },
            )
            assertTrue(
                "Expected DB subrange 24..29 cleared",
                spans.none { it.start < 29 && it.end > 24 },
            )
            assertTrue(
                "Expected DB link span",
                spans.any {
                    it.start == 30 &&
                        it.end == 40 &&
                        it.link &&
                        it.linkData == "https://notallyx.org"
                },
            )
        }

        runDesktopAppTest {
            waitForText("Rich Note")
            onNodeWithText("Rich Note", useUnmergedTree = true).performClick()
            val bodyNode = onNodeWithTag(TestTags.NOTE_BODY_INPUT)
            bodyNode.assertIsDisplayed()

            // Ensure formatting bar is open (on desktop it is docked and visible by default)
            val formattingVisible = runCatching {
                onNodeWithTag(TestTags.EDITOR_TOP_FORMATTING_BAR).assertIsDisplayed()
            }
                .isSuccess
            if (!formattingVisible) {
                onNodeWithContentDescriptionRes(Res.string.edit).performClick()
            }

            // Apply Bold, Italic, Strikethrough, Monospace
            bodyNode.performTextInputSelection(TextRange(0, 4))
            onNodeWithContentDescriptionRes(Res.string.bold).performClick()

            bodyNode.performTextInputSelection(TextRange(5, 11))
            onNodeWithContentDescriptionRes(Res.string.italic).performClick()

            bodyNode.performTextInputSelection(TextRange(12, 18))
            onNodeWithContentDescriptionRes(Res.string.strikethrough).performClick()

            bodyNode.performTextInputSelection(TextRange(19, 23))
            onNodeWithContentDescriptionRes(Res.string.monospace).performClick()

            // Apply Bold then Clear Formatting on "Clear" (24..29)
            bodyNode.performTextInputSelection(TextRange(24, 29))
            onNodeWithContentDescriptionRes(Res.string.bold).performClick()
            onNodeWithContentDescriptionRes(Res.string.clear_formatting).performClick()

            // Insert Hyperlink on "LinkTarget" (30..40)
            bodyNode.performTextInputSelection(TextRange(30, 40))
            onNodeWithContentDescriptionRes(Res.string.link).performClick()
            onNodeWithTextRes(Res.string.link).performTextInput("https://notallyx.org")
            onNodeWithTextRes(Res.string.save).performClick()

            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking {
                    val spans = noteDao.get(noteId)?.spans ?: emptyList()
                    spans.any { it.bold } &&
                        spans.any { it.italic } &&
                        spans.any { it.strikethrough } &&
                        spans.any { it.monospace } &&
                        spans.any { it.link }
                }
            }
            assertDatabaseSpans()

            // Reopen in same session and verify rendered AnnotatedString spans
            onNodeWithText("Rich Note", useUnmergedTree = true).performClick()
            val reopenedEditableText =
                onNodeWithTag(TestTags.NOTE_BODY_INPUT)
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.EditableText]
            assertAnnotatedSpans(reopenedEditableText)
        }

        // Cold restart and verify spans survive full shutdown/reopen
        restartDesktopApp()

        runDesktopAppTest {
            waitForText("Rich Note")
            onNodeWithText("Rich Note", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertIsDisplayed()

            val restoredEditableText =
                onNodeWithTag(TestTags.NOTE_BODY_INPUT)
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.EditableText]
            assertAnnotatedSpans(restoredEditableText)
            assertDatabaseSpans()
        }
    }
}
