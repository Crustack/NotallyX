package com.philkes.notallyx.feature.editor.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.philkes.notallyx.feature.editor.formatting.TextFormattingState

@Composable
internal expect fun EditScreenScaffold(
    noteState: EditNoteState,
    preferences: EditNotePreferences,
    searchState: SearchState,
    scrollState: ScrollState,
    backgroundColor: Color,
    contentColor: Color,
    canUndo: Boolean,
    canRedo: Boolean,
    isFormattingMenuVisible: Boolean,
    formattingState: TextFormattingState,
    changeHandlers: EditChangeHandlers,
    clickHandlers: EditClickHandlers,
    bottomLeftActions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    bodyContent: @Composable ColumnScope.() -> Unit,
)
