package com.philkes.notallyx.feature.editor

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.input.TextFieldValue
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.feature.editor.bottomsheet.createAddNoteActions
import com.philkes.notallyx.feature.editor.screens.EditListScreen
import com.philkes.notallyx.feature.editor.screens.EditNotePreferences
import com.philkes.notallyx.feature.editor.screens.EditNoteScreen
import com.philkes.notallyx.feature.media.audio.PlayAudioActions
import com.philkes.notallyx.feature.media.audio.PlayAudioScreen
import com.philkes.notallyx.test.CommonComposeUiTestBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopEditorParityUiTest : CommonComposeUiTestBase() {

    @Test
    fun addNoteActions_whenRecordAudioDisabledAndAttachAudioEnabled_omitsRecordAndIncludesAttach() {
        val actions =
            createAddNoteActions(
                actionHandler = object : NoteActionHandler {},
                allowRecordAudio = false,
                allowAttachAudio = true,
            )
        // Add images, Attach file, Attach audio, Link note (no Record audio)
        assertEquals(4, actions.size)
        var attachAudioInvoked = false
        val withCallback =
            createAddNoteActions(
                actionHandler =
                    object : NoteActionHandler {
                        override fun attachAudio() {
                            attachAudioInvoked = true
                        }
                    },
                allowRecordAudio = false,
                allowAttachAudio = true,
            )
        withCallback[2].onClick()
        assertTrue(attachAudioInvoked)
    }

    @Test
    fun editNoteScreen_inReadOnlyMode_blocksBodyTypingAndRendersAttachments() = runUiTest {
        var bodyChanged = false
        var clickedFile: FileAttachment? = null
        var clickedAudio: Audio? = null
        val file = FileAttachment("doc-1.pdf", "spec.pdf", "application/pdf")
        val audio = Audio("memo.m4a", 8_000L, 1_700_000_000_000L)

        setContent {
            NotallyXTheme {
                EditNoteScreen(
                    state =
                        EditNoteUiState(
                            title = "Read Only Note",
                            bodyValue = TextFieldValue("Locked text"),
                            files = listOf(file),
                            audios = listOf(audio),
                            viewMode = NoteViewMode.READ_ONLY,
                            preferences =
                                EditNotePreferences(
                                    textSizeSp = 22f,
                                    allowRecordAudio = false,
                                    allowAttachAudio = true,
                                ),
                        ),
                    onAction = { action ->
                        when (action) {
                            is EditNoteAction.BodyChanged -> bodyChanged = true
                            is EditNoteAction.FileClicked -> clickedFile = action.file
                            is EditNoteAction.AudioClicked -> clickedAudio = action.audio
                            else -> {}
                        }
                    },
                )
            }
        }

        onNodeWithTag(TestTags.NOTE_BODY_INPUT)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.IsEditable, false))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetText))
        assertFalse("Read-only mode must not emit body changes", bodyChanged)

        onNodeWithText("spec.pdf").assertIsDisplayed().performClick()
        assertEquals(file, clickedFile)

        onNodeWithText("memo.m4a").assertIsDisplayed().performClick()
        assertEquals(audio, clickedAudio)
    }

    @Test
    fun editListScreen_inReadOnlyMode_hidesAddItemButtonButAllowsCheckboxToggle() = runUiTest {
        var toggledChecked: Boolean? = null
        val item = ListItem("Buy coffee", false, false, 0, mutableListOf(), 1)

        setContent {
            NotallyXTheme {
                EditListScreen(
                    state =
                        EditListUiState(
                            title = "Groceries",
                            items = listOf(item),
                            viewMode = NoteViewMode.READ_ONLY,
                            preferences = EditNotePreferences(textSizeSp = 18f),
                        ),
                    onAction = { action ->
                        if (action is EditListAction.ItemChecked) {
                            toggledChecked = action.checked
                        }
                    },
                )
            }
        }

        onNodeWithTag(TestTags.CHECKLIST_ADD_BUTTON).assertDoesNotExist()
        onNodeWithTag(TestTags.CHECKLIST_ITEM_DELETE).assertDoesNotExist()
        onNodeWithTag(TestTags.CHECKLIST_ITEM_CHECKBOX).assertIsDisplayed().performClick()
        assertEquals(true, toggledChecked)
    }

    @Test
    fun playAudioScreen_onPlaybackError_showsOpenExternallyFallbackButton() = runUiTest {
        var openedExternally = false
        setContent {
            NotallyXTheme {
                PlayAudioScreen(
                    currentPosition = 0L,
                    duration = null,
                    errorMessage = "Unsupported codec",
                    actions = PlayAudioActions(onOpenExternalClick = { openedExternally = true }),
                )
            }
        }

        onNodeWithTag(TestTags.PLAY_AUDIO_SCREEN).assertIsDisplayed()
        onNodeWithTag(TestTags.PLAY_AUDIO_OPEN_EXTERNAL_BUTTON).assertIsDisplayed().performClick()
        assertTrue(openedExternally)
    }
}
