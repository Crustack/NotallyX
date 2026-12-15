package com.philkes.notallyx.feature.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import com.philkes.notallyx.Res
import com.philkes.notallyx.bold
import com.philkes.notallyx.clear_formatting
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.edit
import com.philkes.notallyx.italic
import com.philkes.notallyx.labels
import com.philkes.notallyx.link
import com.philkes.notallyx.monospace
import com.philkes.notallyx.next
import com.philkes.notallyx.pin
import com.philkes.notallyx.previous
import com.philkes.notallyx.redo
import com.philkes.notallyx.save
import com.philkes.notallyx.search
import com.philkes.notallyx.strikethrough
import com.philkes.notallyx.tap_for_more_options
import com.philkes.notallyx.test.CommonComposeUiTestBase
import com.philkes.notallyx.undo
import com.philkes.notallyx.unpin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class EditRouteCommonTest : CommonComposeUiTestBase() {

    @Test
    fun createNewNote_savesTitleAndBodyToDatabase() = runUiTest {
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = 0L,
                    noteDao = noteDao,
                    onBack = { backCalled = true },
                )
            }
        }

        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("Grocery Planning")
        onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput("Buy milk, bread, and apples.")

        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        assertTrue("Expected onBack to be called after saving note", backCalled)

        runBlocking {
            val notes = noteDao.getByFolder(Folder.NOTES).first()
            assertEquals(1, notes.size)
            val note = notes.first()
            assertEquals("Grocery Planning", note.title)
            assertEquals("Buy milk, bread, and apples.", note.body)
        }
    }

    @Test
    fun editExistingNote_displaysAndUpdatesContent() = runUiTest {
        val noteId = insertNote(title = "Initial Title", body = "Initial Body")
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = noteId,
                    noteDao = noteDao,
                    onBack = { backCalled = true },
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Initial Title").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Initial Title")
        onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("Initial Body")

        onNodeWithTag(TestTags.NOTE_BODY_INPUT).performTextInput(" with appended text")
        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        assertTrue("Expected onBack callback", backCalled)

        runBlocking {
            val note = noteDao.get(noteId)
            assertNotNull(note)
            assertEquals("Initial Title", note?.title)
            assertTrue(note?.body?.contains("with appended text") == true)
        }
    }

    @Test
    fun deleteExistingNote_movesNoteToTrash() = runUiTest {
        val noteId = insertNote(title = "Note to trash", body = "Move me to trash")
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = noteId,
                    noteDao = noteDao,
                    onBack = { backCalled = true },
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Note to trash").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Note to trash")

        onNodeWithTag(TestTags.DELETE_NOTE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        assertTrue("Expected onBack to be called after moving note to trash", backCalled)

        runBlocking {
            val note = noteDao.get(noteId)
            assertNotNull(note)
            assertEquals(Folder.DELETED, note?.folder)
        }
    }

    @Test
    fun deleteTrashedNote_removesFromDatabaseAfterConfirmation() = runUiTest {
        val noteId =
            insertNote(
                title = "Trashed note to delete",
                body = "Delete me permanently",
                folder = Folder.DELETED,
            )
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = noteId,
                    noteDao = noteDao,
                    onBack = { backCalled = true },
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Trashed note to delete").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Trashed note to delete")

        onNodeWithTag(TestTags.DELETE_NOTE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        assertTrue("Expected onBack to be called after permanently deleting note", backCalled)

        runBlocking {
            val note = noteDao.get(noteId)
            assertEquals(null, note)
        }
    }

    @Test
    fun pinAndUnpinNote_persistsPinStateToDatabase() = runUiTest {
        val noteId = insertNote(title = "Pin Test", body = "Testing pin", pinned = false)
        var backCalled = false
        var openEditor by mutableStateOf(true)
        var editorKey by mutableStateOf(0)

        setContent {
            NotallyXTheme {
                if (openEditor) {
                    key(editorKey) {
                        EditNoteRoute(
                            noteId = noteId,
                            noteDao = noteDao,
                            onBack = { backCalled = true },
                        )
                    }
                }
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Pin Test").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("Pin Test")

        // Pin the note and save
        onNodeWithContentDescriptionRes(Res.string.pin).performClick()
        onNodeWithContentDescriptionRes(Res.string.unpin).assertIsDisplayed()
        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        runBlocking {
            val note = noteDao.get(noteId)
            assertNotNull(note)
            assertEquals(true, note?.pinned)
        }

        // Reopen the note, verify pinned state loaded, then unpin and save
        openEditor = false
        waitForIdle()
        backCalled = false
        editorKey++
        openEditor = true

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithContentDescriptionRes(Res.string.unpin).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithContentDescriptionRes(Res.string.unpin).performClick()
        onNodeWithContentDescriptionRes(Res.string.pin).assertIsDisplayed()
        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        runBlocking {
            val note = noteDao.get(noteId)
            assertNotNull(note)
            assertEquals(false, note?.pinned)
        }
    }

    @Test
    fun changeNoteColor_persistsSelectedColorToDatabase() = runUiTest {
        val noteId = insertNote(title = "Color Test", body = "Testing color")
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = noteId,
                    noteDao = noteDao,
                    onBack = { backCalled = true },
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Color Test").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(TestTags.COLOR_PICKER_BUTTON).performClick()
        onNodeWithContentDescription(Color.CORAL.toColorString()).performClick()
        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        runBlocking {
            val note = noteDao.get(noteId)
            assertNotNull(note)
            assertEquals(Color.CORAL.toColorString(), note?.color)
        }
    }

    @Test
    fun textFormattingSpans_appliesRichTextAndSavesToDatabase() = runUiTest {
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = 0L,
                    noteDao = noteDao,
                    onBack = { backCalled = true },
                )
            }
        }

        val text = "Lorem ipsum dolor sit amet"
        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("Formatting Note")
        val bodyNode = onNodeWithTag(TestTags.NOTE_BODY_INPUT)
        bodyNode.performTextInput(text)

        // Open formatting bar if not already docked open (Desktop docks it by default)
        if (onAllNodesWithTag(TestTags.EDITOR_TOP_FORMATTING_BAR).fetchSemanticsNodes().isEmpty()) {
            onNodeWithContentDescriptionRes(Res.string.edit).performClick()
        }

        // Select and format "Lorem" as bold
        bodyNode.performTextInputSelection(TextRange(0, 5))
        onNodeWithContentDescriptionRes(Res.string.bold).performClick()

        // Select and format "ipsum" as italic
        bodyNode.performTextInputSelection(TextRange(6, 11))
        onNodeWithContentDescriptionRes(Res.string.italic).performClick()

        // Select and format "dolor" as strikethrough
        bodyNode.performTextInputSelection(TextRange(12, 17))
        onNodeWithContentDescriptionRes(Res.string.strikethrough).performClick()

        // Select and format "sit" as monospace
        bodyNode.performTextInputSelection(TextRange(18, 21))
        onNodeWithContentDescriptionRes(Res.string.monospace).performClick()

        // Select "amet", format as bold and then clear formatting
        bodyNode.performTextInputSelection(TextRange(22, 26))
        onNodeWithContentDescriptionRes(Res.string.bold).performClick()
        onNodeWithContentDescriptionRes(Res.string.clear_formatting).performClick()

        // Save note
        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        runBlocking {
            val notes = noteDao.getByFolder(Folder.NOTES).first()
            val note = notes.first { it.title == "Formatting Note" }
            assertNotNull(note)
            assertTrue(
                "Expected bold span",
                note.spans.any { it.start == 0 && it.end == 5 && it.bold },
            )
            assertTrue(
                "Expected italic span",
                note.spans.any { it.start == 6 && it.end == 11 && it.italic },
            )
            assertTrue(
                "Expected strikethrough span",
                note.spans.any { it.start == 12 && it.end == 17 && it.strikethrough },
            )
            assertTrue(
                "Expected monospace span",
                note.spans.any { it.start == 18 && it.end == 21 && it.monospace },
            )
            assertTrue(
                "Expected range 22-26 cleared",
                note.spans.none { it.start == 22 && it.end == 26 },
            )
        }
    }

    @Test
    fun insertHyperlinkDialog_addsUrlSpanToDatabase() = runUiTest {
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = 0L,
                    noteDao = noteDao,
                    onBack = { backCalled = true },
                )
            }
        }

        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("Link Note")
        val bodyNode = onNodeWithTag(TestTags.NOTE_BODY_INPUT)
        bodyNode.performTextInput("Visit website for info")

        // Open formatting bar if not already docked open (Desktop docks it by default)
        if (onAllNodesWithTag(TestTags.EDITOR_TOP_FORMATTING_BAR).fetchSemanticsNodes().isEmpty()) {
            onNodeWithContentDescriptionRes(Res.string.edit).performClick()
        }

        // Select "website" (range 6 to 13)
        bodyNode.performTextInputSelection(TextRange(6, 13))
        onNodeWithContentDescriptionRes(Res.string.link).performClick()

        // Enter URL into DualTextInputDialog
        onNodeWithTextRes(Res.string.link).performTextInput("https://notallyx.org")
        onNodeWithTextRes(Res.string.save).performClick()

        // Save note
        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        runBlocking {
            val notes = noteDao.getByFolder(Folder.NOTES).first()
            val note = notes.first { it.title == "Link Note" }
            assertNotNull(note)
            val linkSpan = note.spans.firstOrNull { it.link }
            assertNotNull("Expected link span", linkSpan)
            assertEquals("https://notallyx.org", linkSpan?.linkData)
        }
    }

    @Test
    fun undoAndRedoStack_restoresTextStates() = runUiTest {
        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = 0L,
                    noteDao = noteDao,
                    onBack = {},
                )
            }
        }

        onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("Undo Test")
        val bodyNode = onNodeWithTag(TestTags.NOTE_BODY_INPUT)

        bodyNode.performTextInput("Step 1")
        bodyNode.performTextInput(" Step 2")
        bodyNode.assertTextContains("Step 1 Step 2")

        onNodeWithContentDescriptionRes(Res.string.undo).performClick()
        bodyNode.assertTextContains("Step 1")

        onNodeWithContentDescriptionRes(Res.string.redo).performClick()
        bodyNode.assertTextContains("Step 1 Step 2")
    }

    @Test
    fun searchWithinNote_navigatesOccurrences() = runUiTest {
        val noteId =
            insertNote(
                title = "Search In Note",
                body = "First apple in basket. Second apple on tree. Third apple on table.",
            )

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = noteId,
                    noteDao = noteDao,
                    onBack = {},
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Search In Note").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithContentDescriptionRes(Res.string.search).performClick()
        val searchDesc = runBlocking {
            org.jetbrains.compose.resources.getString(Res.string.search)
        }
        onNode(hasContentDescription(searchDesc) and hasSetTextAction()).performTextInput("apple")

        onNodeWithText("1/3").assertIsDisplayed()

        onNodeWithContentDescriptionRes(Res.string.next).performClick()
        onNodeWithText("2/3").assertIsDisplayed()

        onNodeWithContentDescriptionRes(Res.string.next).performClick()
        onNodeWithText("3/3").assertIsDisplayed()

        onNodeWithContentDescriptionRes(Res.string.previous).performClick()
        onNodeWithText("2/3").assertIsDisplayed()
    }

    @Test
    fun noteLabelsAssignment_persistsToDatabase() = runUiTest {
        insertLabel("Personal")
        insertLabel("Finance")
        insertLabel("Work")
        val noteId =
            insertNote(
                title = "Labeled Note",
                body = "Content",
                labels = listOf("Personal"),
            )
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = noteId,
                    noteDao = noteDao,
                    labelDao = labelDao,
                    onBack = { backCalled = true },
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Personal").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Personal").assertIsDisplayed()

        // Open More options -> Labels dialog and toggle labels via UI
        onNodeWithContentDescriptionRes(Res.string.tap_for_more_options).performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTextRes(Res.string.labels).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTextRes(Res.string.labels).performScrollTo().performClick()

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).fetchSemanticsNodes().isNotEmpty()
        }

        // Add "Work" and remove "Personal"
        onNode(hasText("Work") and hasAnyAncestor(isDialog())).performClick()
        onNode(hasText("Personal") and hasAnyAncestor(isDialog())).performClick()
        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).fetchSemanticsNodes().isEmpty()
        }

        onNodeWithText("Work").assertIsDisplayed()
        onNodeWithText("Personal").assertDoesNotExist()

        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        runBlocking {
            val note = noteDao.get(noteId)
            assertNotNull(note)
            assertEquals(listOf("Work"), note?.labels)
        }
    }

    @Test
    fun editRichTextNote_typingPreservesAndShiftsFormattingSpans() = runUiTest {
        val originalBody = "BoldWord and ItalicWord"
        val noteId = runBlocking {
            noteDao.insert(
                BaseNote(
                    id = 0L,
                    type = Type.NOTE,
                    folder = Folder.NOTES,
                    color = BaseNote.COLOR_DEFAULT,
                    title = "Formatted Note",
                    pinned = false,
                    timestamp = 1_700_000_000_000L,
                    modifiedTimestamp = 1_700_000_000_000L,
                    labels = emptyList(),
                    body = originalBody,
                    spans =
                        listOf(
                            SpanRepresentation(start = 0, end = 8, bold = true),
                            SpanRepresentation(start = 13, end = 23, italic = true),
                        ),
                    items = emptyList(),
                    images = emptyList(),
                    files = emptyList(),
                    audios = emptyList(),
                    reminders = emptyList(),
                    viewMode = NoteViewMode.EDIT,
                    isPinnedToStatus = false,
                )
            )
        }
        var backCalled = false

        setContent {
            NotallyXTheme {
                EditNoteRoute(
                    noteId = noteId,
                    noteDao = noteDao,
                    onBack = { backCalled = true },
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Formatted Note").fetchSemanticsNodes().isNotEmpty()
        }

        val bodyNode = onNodeWithTag(TestTags.NOTE_BODY_INPUT)
        bodyNode.performClick()
        bodyNode.performTextInput("X")

        onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
        waitUntil(timeoutMillis = 5_000) { backCalled }

        runBlocking {
            val saved = noteDao.get(noteId)
            assertNotNull(saved)
            assertTrue("Expected typed text to be saved", saved!!.body.contains("X"))
            assertTrue("Expected bold span to be preserved", saved.spans.any { it.bold })
            assertTrue("Expected italic span to be preserved", saved.spans.any { it.italic })
        }
    }
}
