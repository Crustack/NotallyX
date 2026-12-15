package com.philkes.notallyx.feature.editor.screens

import android.app.Activity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.add
import com.philkes.notallyx.add_item
import com.philkes.notallyx.arrow_back
import com.philkes.notallyx.back
import com.philkes.notallyx.close
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.ui.extensions.setLightStatusAndNavBar
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.editor.formatting.TextFormattingBar
import com.philkes.notallyx.feature.editor.formatting.TextFormattingBarActions
import com.philkes.notallyx.feature.editor.formatting.TextFormattingState
import com.philkes.notallyx.more_vert
import com.philkes.notallyx.navigation.LocalBackButtonVisibility
import com.philkes.notallyx.redo
import com.philkes.notallyx.save_and_close
import com.philkes.notallyx.tap_for_more_options
import com.philkes.notallyx.undo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal actual fun EditScreenScaffold(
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
    modifier: Modifier,
    bodyContent: @Composable ColumnScope.() -> Unit,
) {
    val view = LocalView.current
    val isLightBackground = backgroundColor.luminance() > 0.5f
    val defaultLightSystemBars = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val isFullScreenEditor = LocalBackButtonVisibility.current
    if (!view.isInEditMode && isFullScreenEditor && isLightBackground != defaultLightSystemBars) {
        DisposableEffect(view, isLightBackground, defaultLightSystemBars) {
            val window = (view.context as? Activity)?.window
            window?.setLightStatusAndNavBar(isLightBackground, view)
            onDispose { window?.setLightStatusAndNavBar(defaultLightSystemBars, view) }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = backgroundColor,
        contentColor = contentColor,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (searchState.isActive) {
                SearchTopAppBar(
                    searchState = searchState,
                    onQueryChange = { changeHandlers.onSearchQueryChange(it) },
                    onNextResult = { clickHandlers.onNextSearchResult() },
                    onPrevResult = { clickHandlers.onPrevSearchResult() },
                    onCloseSearch = { clickHandlers.onCloseSearch() },
                    backgroundColor = backgroundColor,
                )
            } else {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        IconButton(
                            onClick = { clickHandlers.onBackClick() },
                            modifier = Modifier.testTag(TestTags.SAVE_AND_CLOSE_BUTTON),
                        ) {
                            Icon(
                                painter =
                                    if (LocalBackButtonVisibility.current)
                                        painterResource(Res.drawable.arrow_back)
                                    else painterResource(Res.drawable.close),
                                contentDescription =
                                    if (LocalBackButtonVisibility.current)
                                        stringResource(Res.string.back)
                                    else stringResource(Res.string.save_and_close),
                            )
                        }
                    },
                    actions = {
                        preferences.topActions.forEach { action ->
                            val (titleRes, iconRes) =
                                action.getTitleAndIcon(
                                    noteState.pinned,
                                    noteState.viewMode,
                                    noteState.folder,
                                    noteState.type,
                                    noteState.isPinnedToStatus,
                                )
                            val testTagModifier =
                                when (action) {
                                    EditAction.DELETE ->
                                        Modifier.testTag(TestTags.DELETE_NOTE_BUTTON)
                                    EditAction.CHANGE_COLOR ->
                                        Modifier.testTag(TestTags.COLOR_PICKER_BUTTON)
                                    else -> Modifier
                                }
                            ActionIconButton(
                                icon = iconRes,
                                contentDescription = stringResource(titleRes),
                                onClick = {
                                    if (!noteState.isLoading) {
                                        clickHandlers.onActionClick(action)
                                    }
                                },
                                onLongClick = {
                                    if (!noteState.isLoading) {
                                        clickHandlers.onActionLongClick(action)
                                    }
                                },
                                modifier = testTagModifier,
                            )
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = backgroundColor,
                            navigationIconContentColor = contentColor,
                            actionIconContentColor = contentColor,
                            titleContentColor = contentColor,
                        ),
                )
            }

            val columnModifier =
                if (noteState.type != Type.LIST) {
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(bottom = 16.dp)
                } else {
                    Modifier.weight(1f).fillMaxWidth().padding(bottom = 16.dp)
                }
            Column(modifier = columnModifier, content = bodyContent)

            if (isFormattingMenuVisible) {
                TextFormattingBar(
                    formattingState = formattingState,
                    backgroundColor = backgroundColor,
                    modifier = Modifier.padding(top = 8.dp),
                    actions =
                        TextFormattingBarActions(
                            onBoldClick = { clickHandlers.onBoldClick() },
                            onItalicClick = { clickHandlers.onItalicClick() },
                            onStrikethroughClick = { clickHandlers.onStrikethroughClick() },
                            onMonospaceClick = { clickHandlers.onMonospaceClick() },
                            onLinkClick = { clickHandlers.onLinkClick() },
                            onClearFormattingClick = { clickHandlers.onClearFormattingClick() },
                            onCloseClick = { clickHandlers.onCloseFormattingClick() },
                        ),
                )
            } else {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .background(backgroundColor)
                            .windowInsetsPadding(
                                WindowInsets.ime
                                    .union(WindowInsets.navigationBars)
                                    .only(WindowInsetsSides.Bottom)
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { clickHandlers.onOpenAddSheetClick() }) {
                            Icon(
                                painter = painterResource(Res.drawable.add),
                                contentDescription = stringResource(Res.string.add_item),
                            )
                        }
                        bottomLeftActions()
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { clickHandlers.onUndoClick() },
                            enabled = canUndo,
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.undo),
                                contentDescription = stringResource(Res.string.undo),
                            )
                        }

                        IconButton(
                            onClick = { clickHandlers.onRedoClick() },
                            enabled = canRedo,
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.redo),
                                contentDescription = stringResource(Res.string.redo),
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val (titleRes, iconRes) =
                            preferences.bottomAction.getTitleAndIcon(
                                noteState.pinned,
                                noteState.viewMode,
                                noteState.folder,
                                noteState.type,
                                noteState.isPinnedToStatus,
                            )
                        ActionIconButton(
                            icon = iconRes,
                            contentDescription = stringResource(titleRes),
                            onClick = { clickHandlers.onActionClick(preferences.bottomAction) },
                            onLongClick = {
                                clickHandlers.onActionLongClick(preferences.bottomAction)
                            },
                        )

                        IconButton(onClick = { clickHandlers.onMoreOptionsClick() }) {
                            Icon(
                                painter = painterResource(Res.drawable.more_vert),
                                contentDescription =
                                    stringResource(Res.string.tap_for_more_options),
                            )
                        }
                    }
                }
            }
        }
    }
}
