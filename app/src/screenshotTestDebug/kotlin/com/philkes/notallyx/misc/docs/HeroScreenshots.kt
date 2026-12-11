package com.philkes.notallyx.misc.docs

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.philkes.notallyx.R
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.ui.components.DeviceFrame
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.extensions.extractColor
import com.philkes.notallyx.core.ui.extensions.toAnnotatedString
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.theme.contentColorFor
import com.philkes.notallyx.data.model.Color as NoteColor
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.feature.editor.formatting.TextFormattingState
import com.philkes.notallyx.feature.editor.screens.EditNotePreferences
import com.philkes.notallyx.feature.editor.screens.EditNoteScreen
import com.philkes.notallyx.feature.editor.screens.EditNoteState
import com.philkes.notallyx.feature.main.MainScreen
import com.philkes.notallyx.feature.main.routes.NotesGridScreen
import com.philkes.notallyx.misc.appstore.AppStoreSampleData

private val HeroPhoneModifier =
    Modifier.padding(start = 6.dp, top = 6.dp, end = 10.dp, bottom = 6.dp)
        .width(450.dp)
        .height(820.dp)

/** Docs Hero 1 (Light): Notes overview in grid view inside hardware DeviceFrame. */
@Preview(name = "en-US", locale = "en", showBackground = false)
@PreviewTest
@Composable
fun Hero_01_GridOverviewLight() {
    NotallyXTheme(theme = Theme.LIGHT) {
        DeviceFrame(
            modifier = HeroPhoneModifier,
            shadowElevation = 0.dp,
            screenContent = {
                MainScreen(
                    title = stringResource(R.string.notes),
                    showFabs = true,
                    showSearchOption = true,
                    content = {
                        NotesGridScreen(
                            items = AppStoreSampleData.mainNotes(),
                            isGrid = true,
                            displayConfig = NoteCardDisplayConfig(maxLines = 7),
                        )
                    },
                )
            },
        )
    }
}

/** Docs Hero 1 (Dark): Notes overview in grid view inside hardware DeviceFrame. */
@Preview(name = "en-US", locale = "en", showBackground = false)
@PreviewTest
@Composable
fun Hero_01_GridOverviewDark() {
    NotallyXTheme(theme = Theme.SUPER_DARK) {
        DeviceFrame(
            modifier = HeroPhoneModifier,
            statusBarColor = Color.Black,
            statusBarContentColor = Color.White,
            shadowElevation = 0.dp,
            screenContent = {
                MainScreen(
                    title = stringResource(R.string.notes),
                    showFabs = true,
                    showSearchOption = true,
                    content = {
                        NotesGridScreen(
                            items = AppStoreSampleData.mainNotes(),
                            isGrid = true,
                            displayConfig = NoteCardDisplayConfig(maxLines = 7),
                        )
                    },
                )
            },
        )
    }
}

/** Docs Hero 2 (Light): Rich-text note editor inside hardware DeviceFrame. */
@Preview(name = "en-US", locale = "en", showBackground = false)
@PreviewTest
@Composable
fun Hero_02_RichTextLight() {
    val noteColor = Color(LocalContext.current.extractColor(NoteColor.CLAY.toColorString()))
    val contentColor = contentColorFor(noteColor)
    val formattingNote = AppStoreSampleData.formattingNote()
    val annotated = formattingNote.body.toAnnotatedString(formattingNote.spans)

    NotallyXTheme(theme = Theme.LIGHT) {
        DeviceFrame(
            modifier = HeroPhoneModifier,
            statusBarColor = noteColor,
            statusBarContentColor = contentColor,
            shadowElevation = 0.dp,
            screenContent = {
                EditNoteScreen(
                    noteState =
                        EditNoteState(
                            title = formattingNote.title,
                            bodyValue = TextFieldValue(annotated),
                            createdTimestamp = formattingNote.timestamp,
                            modifiedTimestamp = formattingNote.modifiedTimestamp,
                            type = Type.NOTE,
                        ),
                    preferences =
                        EditNotePreferences(
                            notesSortBy = NotesSortBy.MODIFIED_DATE,
                            dateFormat = DateFormat.DD_MM_YY_GER,
                            timeFormat = TimeFormat.TWENTY_FOUR_H,
                            topActions =
                                listOf(
                                    EditAction.SEARCH,
                                    EditAction.REMINDERS,
                                    EditAction.PIN,
                                ),
                            bottomAction = EditAction.TOGGLE_VIEW_MODE,
                        ),
                    backgroundColor = noteColor,
                    canUndo = true,
                    isFormattingMenuVisible = true,
                    formattingState = TextFormattingState(isBold = true),
                )
            },
        )
    }
}

/** Docs Hero 2 (Dark): Rich-text note editor inside hardware DeviceFrame. */
@Preview(name = "en-US", locale = "en", showBackground = false)
@PreviewTest
@Composable
fun Hero_02_RichTextDark() {
    val formattingNote = AppStoreSampleData.formattingNote()
    val annotated = formattingNote.body.toAnnotatedString(formattingNote.spans)

    NotallyXTheme(theme = Theme.SUPER_DARK) {
        DeviceFrame(
            modifier = HeroPhoneModifier,
            statusBarColor = Color.Black,
            statusBarContentColor = Color.White,
            shadowElevation = 0.dp,
            screenContent = {
                EditNoteScreen(
                    noteState =
                        EditNoteState(
                            title = formattingNote.title,
                            bodyValue = TextFieldValue(annotated),
                            createdTimestamp = formattingNote.timestamp,
                            modifiedTimestamp = formattingNote.modifiedTimestamp,
                            type = Type.NOTE,
                        ),
                    preferences =
                        EditNotePreferences(
                            notesSortBy = NotesSortBy.MODIFIED_DATE,
                            dateFormat = DateFormat.DD_MM_YY_GER,
                            timeFormat = TimeFormat.TWENTY_FOUR_H,
                            topActions =
                                listOf(
                                    EditAction.SEARCH,
                                    EditAction.REMINDERS,
                                    EditAction.PIN,
                                ),
                            bottomAction = EditAction.TOGGLE_VIEW_MODE,
                        ),
                    backgroundColor = Color.Black,
                    canUndo = true,
                    isFormattingMenuVisible = true,
                    formattingState = TextFormattingState(isBold = true),
                )
            },
        )
    }
}
