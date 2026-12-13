package com.philkes.notallyx.feature.editor.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.add
import com.philkes.notallyx.add_item
import com.philkes.notallyx.arrow_back
import com.philkes.notallyx.back
import com.philkes.notallyx.bold
import com.philkes.notallyx.clear_formatting
import com.philkes.notallyx.close
import com.philkes.notallyx.code
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformShortcutFormatter
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.PlatformVerticalScrollContainer
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.edit
import com.philkes.notallyx.feature.editor.formatting.TextFormattingState
import com.philkes.notallyx.format_bold
import com.philkes.notallyx.format_clear
import com.philkes.notallyx.format_italic
import com.philkes.notallyx.format_strikethrough
import com.philkes.notallyx.italic
import com.philkes.notallyx.link
import com.philkes.notallyx.monospace
import com.philkes.notallyx.more_vert
import com.philkes.notallyx.navigation.LocalBackButtonVisibility
import com.philkes.notallyx.redo
import com.philkes.notallyx.save_and_close
import com.philkes.notallyx.strikethrough
import com.philkes.notallyx.tap_for_more_options
import com.philkes.notallyx.text_format
import com.philkes.notallyx.undo
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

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
    val isReadOnly = noteState.viewMode == NoteViewMode.READ_ONLY

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = backgroundColor,
        contentColor = contentColor,
        topBar = {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Column(modifier = Modifier.fillMaxWidth().background(backgroundColor)) {
                    // Unified Desktop Top Toolbar (no mobile bottom bar)
                    Row(
                        modifier =
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val closeLabel =
                            if (LocalBackButtonVisibility.current) stringResource(Res.string.back)
                            else stringResource(Res.string.save_and_close)
                        PlatformTooltip(text = closeLabel, shortcutHint = "Esc") {
                            IconButton(
                                onClick = { clickHandlers.onBackClick() },
                                modifier =
                                    Modifier.size(34.dp)
                                        .testTag(TestTags.SAVE_AND_CLOSE_BUTTON)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    painter =
                                        if (LocalBackButtonVisibility.current)
                                            painterResource(Res.drawable.arrow_back)
                                        else painterResource(Res.drawable.close),
                                    contentDescription = closeLabel,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        // Undo / Redo always accessible at top-left
                        PlatformTooltip(
                            text = stringResource(Res.string.undo),
                            shortcutHint = PlatformShortcutFormatter.formatPrimary("Z"),
                        ) {
                            IconButton(
                                onClick = { clickHandlers.onUndoClick() },
                                enabled = canUndo,
                                modifier = Modifier.size(34.dp).clickableHoverIcon(canUndo),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.undo),
                                    contentDescription = stringResource(Res.string.undo),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        PlatformTooltip(
                            text = stringResource(Res.string.redo),
                            shortcutHint = PlatformShortcutFormatter.formatPrimaryShift("Z"),
                        ) {
                            IconButton(
                                onClick = { clickHandlers.onRedoClick() },
                                enabled = canRedo,
                                modifier = Modifier.size(34.dp).clickableHoverIcon(canRedo),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.redo),
                                    contentDescription = stringResource(Res.string.redo),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        VerticalDivider(
                            modifier = Modifier.height(20.dp).padding(horizontal = 3.dp),
                            color = contentColor.copy(alpha = 0.2f),
                        )

                        // Add attachments / link
                        PlatformTooltip(text = stringResource(Res.string.add_item)) {
                            IconButton(
                                onClick = { clickHandlers.onOpenAddSheetClick() },
                                modifier = Modifier.size(34.dp).clickableHoverIcon(),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.add),
                                    contentDescription = stringResource(Res.string.add_item),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        // Formatting bar toggle for text notes
                        if (noteState.type == Type.NOTE && !isReadOnly) {
                            val formatActiveBg =
                                if (isFormattingMenuVisible)
                                    MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            PlatformTooltip(text = stringResource(Res.string.edit)) {
                                IconButton(
                                    onClick = { clickHandlers.onFormatClick() },
                                    modifier =
                                        Modifier.size(34.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(formatActiveBg)
                                            .clickableHoverIcon(),
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.text_format),
                                        contentDescription = stringResource(Res.string.edit),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Configured top actions + bottomAction (e.g. View Mode) + More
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
                                        Modifier.size(34.dp).testTag(TestTags.DELETE_NOTE_BUTTON)
                                    EditAction.CHANGE_COLOR ->
                                        Modifier.size(34.dp).testTag(TestTags.COLOR_PICKER_BUTTON)
                                    else -> Modifier.size(34.dp)
                                }
                            val shortcutHint =
                                when (action) {
                                    EditAction.SEARCH ->
                                        PlatformShortcutFormatter.formatPrimary("F")
                                    else -> null
                                }
                            PlatformTooltip(
                                text = stringResource(titleRes),
                                shortcutHint = shortcutHint,
                            ) {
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
                        }

                        if (preferences.bottomAction !in preferences.topActions) {
                            val (bottomTitleRes, bottomIconRes) =
                                preferences.bottomAction.getTitleAndIcon(
                                    noteState.pinned,
                                    noteState.viewMode,
                                    noteState.folder,
                                    noteState.type,
                                    noteState.isPinnedToStatus,
                                )
                            PlatformTooltip(text = stringResource(bottomTitleRes)) {
                                ActionIconButton(
                                    icon = bottomIconRes,
                                    contentDescription = stringResource(bottomTitleRes),
                                    onClick = {
                                        if (!noteState.isLoading) {
                                            clickHandlers.onActionClick(preferences.bottomAction)
                                        }
                                    },
                                    onLongClick = {
                                        if (!noteState.isLoading) {
                                            clickHandlers.onActionLongClick(
                                                preferences.bottomAction
                                            )
                                        }
                                    },
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }

                        PlatformTooltip(text = stringResource(Res.string.tap_for_more_options)) {
                            IconButton(
                                onClick = { clickHandlers.onMoreOptionsClick() },
                                modifier = Modifier.size(34.dp).clickableHoverIcon(),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.more_vert),
                                    contentDescription =
                                        stringResource(Res.string.tap_for_more_options),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    // Docked Desktop Formatting Row (never hides Undo/Redo)
                    if (noteState.type == Type.NOTE && !isReadOnly && isFormattingMenuVisible) {
                        HorizontalDivider(color = contentColor.copy(alpha = 0.12f))
                        DesktopFormattingToolbarRow(
                            formattingState = formattingState,
                            contentColor = contentColor,
                            clickHandlers = clickHandlers,
                        )
                    }

                    // Docked In-Note Find Bar (does not hide main toolbar)
                    if (searchState.isActive) {
                        HorizontalDivider(color = contentColor.copy(alpha = 0.12f))
                        SearchTopAppBar(
                            searchState = searchState,
                            onQueryChange = { changeHandlers.onSearchQueryChange(it) },
                            onNextResult = { clickHandlers.onNextSearchResult() },
                            onPrevResult = { clickHandlers.onPrevSearchResult() },
                            onCloseSearch = { clickHandlers.onCloseSearch() },
                            backgroundColor = backgroundColor,
                        )
                    }

                    HorizontalDivider(color = contentColor.copy(alpha = 0.12f))
                }
            }
        },
    ) { innerPadding ->
        val maxWidth = PlatformLayoutConfig.maxEditorContentWidth
        if (noteState.type != Type.LIST) {
            PlatformVerticalScrollContainer(
                scrollState = scrollState,
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(end = 12.dp, bottom = 24.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth(),
                        content = bodyContent,
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(bottom = 12.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = maxWidth).fillMaxSize(),
                    content = bodyContent,
                )
            }
        }
    }
}

@Composable
private fun DesktopFormattingToolbarRow(
    formattingState: TextFormattingState,
    contentColor: Color,
    clickHandlers: EditClickHandlers,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .testTag(TestTags.EDITOR_TOP_FORMATTING_BAR)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DesktopFormatButton(
            icon = Res.drawable.format_bold,
            label = stringResource(Res.string.bold),
            shortcut = PlatformShortcutFormatter.formatPrimary("B"),
            active = formattingState.isBold,
            contentColor = contentColor,
            onClick = { clickHandlers.onBoldClick() },
        )
        DesktopFormatButton(
            icon = Res.drawable.format_italic,
            label = stringResource(Res.string.italic),
            shortcut = PlatformShortcutFormatter.formatPrimary("I"),
            active = formattingState.isItalic,
            contentColor = contentColor,
            onClick = { clickHandlers.onItalicClick() },
        )
        DesktopFormatButton(
            icon = Res.drawable.format_strikethrough,
            label = stringResource(Res.string.strikethrough),
            shortcut = PlatformShortcutFormatter.formatPrimaryShift("X"),
            active = formattingState.isStrikethrough,
            contentColor = contentColor,
            onClick = { clickHandlers.onStrikethroughClick() },
        )
        DesktopFormatButton(
            icon = Res.drawable.code,
            label = stringResource(Res.string.monospace),
            shortcut = PlatformShortcutFormatter.formatPrimary("E"),
            active = formattingState.isMonospace,
            contentColor = contentColor,
            onClick = { clickHandlers.onMonospaceClick() },
        )
        Spacer(Modifier.width(4.dp))
        DesktopFormatButton(
            icon = Res.drawable.link,
            label = stringResource(Res.string.link),
            shortcut = PlatformShortcutFormatter.formatPrimary("K"),
            active = formattingState.isLink,
            contentColor = contentColor,
            onClick = { clickHandlers.onLinkClick() },
        )
        DesktopFormatButton(
            icon = Res.drawable.format_clear,
            label = stringResource(Res.string.clear_formatting),
            shortcut = null,
            active = false,
            contentColor = contentColor,
            onClick = { clickHandlers.onClearFormattingClick() },
        )
    }
}

@Composable
private fun DesktopFormatButton(
    icon: DrawableResource,
    label: String,
    shortcut: String?,
    active: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val bg = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else contentColor
    PlatformTooltip(text = label, shortcutHint = shortcut) {
        IconButton(
            onClick = onClick,
            modifier =
                Modifier.size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .clickableHoverIcon(),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
