package com.philkes.notallyx.feature.main.routes

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.all
import com.philkes.notallyx.archived
import com.philkes.notallyx.cancel
import com.philkes.notallyx.close
import com.philkes.notallyx.core.common.Cache
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.ui.components.BaseNoteCard
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.components.SampleNotes
import com.philkes.notallyx.core.ui.components.SectionHeaderItem
import com.philkes.notallyx.core.ui.components.rememberNoteCardStrings
import com.philkes.notallyx.core.ui.platform.ContextualActionItem
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformVerticalScrollContainer
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.BaseNoteOverview
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Header
import com.philkes.notallyx.data.model.Item
import com.philkes.notallyx.data.model.extensions.formatDate
import com.philkes.notallyx.deleted
import com.philkes.notallyx.elapsed
import com.philkes.notallyx.empty_list
import com.philkes.notallyx.feature.main.routes.notes.NotesAction
import com.philkes.notallyx.feature.main.routes.notes.NotesUiState
import com.philkes.notallyx.feature.reminder.FilterOptions
import com.philkes.notallyx.feature.reminder.ReminderRow
import com.philkes.notallyx.no_matching_notes
import com.philkes.notallyx.no_notes_yet
import com.philkes.notallyx.note
import com.philkes.notallyx.notebook
import com.philkes.notallyx.notes
import com.philkes.notallyx.search
import com.philkes.notallyx.upcoming
import java.io.File
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Stateless composable for displaying notes in grid or list format. */
@Composable
fun NotesGridScreen(
    items: List<Item>,
    modifier: Modifier = Modifier,
    isGrid: Boolean = false,
    imageRoot: File? = null,
    searchKeyword: String = "",
    onSearchKeywordChange: ((String) -> Unit)? = null,
    showSearchBar: Boolean = false,
    selectedFolder: Folder? = null,
    onFolderSelected: ((Folder) -> Unit)? = null,
    selectedFilterOption: FilterOptions? = null,
    onFilterOptionSelected: ((FilterOptions) -> Unit)? = null,
    selectedNoteIds: Set<Long> = emptySet(),
    backgroundDrawable: DrawableResource = Res.drawable.notebook,
    isLoading: Boolean = false,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    emptyStateText: String? = null,
    searchFocusRequester: FocusRequester? = null,
    onSearchEscape: (() -> Unit)? = null,
    onSearchSubmit: (() -> Unit)? = null,
    onNoteClick: (BaseNote, Int) -> Unit = { _, _ -> },
    onNoteLongClick: (BaseNote, Int, List<Item>) -> Unit = { _, _, _ -> },
    onNoteToggleSelect: ((BaseNote) -> Unit)? = null,
    onNoteCtrlClick: ((BaseNote) -> Unit)? = null,
    onNoteShiftClick: ((BaseNote) -> Unit)? = null,
    noteContextMenuItems: ((BaseNote) -> List<ContextualActionItem>)? = null,
    onReminderClick: (BaseNote, Int) -> Unit = { _, _ -> },
) {
    val gridState = rememberLazyStaggeredGridState()
    val listState = rememberLazyListState()
    val isSelectionMode = selectedNoteIds.isNotEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        if (showSearchBar && onSearchKeywordChange != null) {
            SearchBar(
                searchKeyword = searchKeyword,
                onSearchKeywordChange = onSearchKeywordChange,
                focusRequester = searchFocusRequester,
                onEscape = onSearchEscape,
                onSubmit = onSearchSubmit,
            )
        }

        if (selectedFolder != null && onFolderSelected != null) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                FilterChip(
                    selected = selectedFolder == Folder.NOTES,
                    onClick = { onFolderSelected(Folder.NOTES) },
                    label = { Text(text = stringResource(Res.string.notes)) },
                    modifier = Modifier.padding(end = 8.dp),
                )
                FilterChip(
                    selected = selectedFolder == Folder.DELETED,
                    onClick = { onFolderSelected(Folder.DELETED) },
                    label = { Text(text = stringResource(Res.string.deleted)) },
                    modifier = Modifier.padding(end = 8.dp),
                )
                FilterChip(
                    selected = selectedFolder == Folder.ARCHIVED,
                    onClick = { onFolderSelected(Folder.ARCHIVED) },
                    label = { Text(text = stringResource(Res.string.archived)) },
                )
            }
        }

        if (selectedFilterOption != null && onFilterOptionSelected != null) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                FilterChip(
                    selected = selectedFilterOption == FilterOptions.UPCOMING,
                    onClick = { onFilterOptionSelected(FilterOptions.UPCOMING) },
                    label = { Text(text = stringResource(Res.string.upcoming)) },
                    modifier = Modifier.padding(end = 8.dp),
                )
                FilterChip(
                    selected = selectedFilterOption == FilterOptions.ELAPSED,
                    onClick = { onFilterOptionSelected(FilterOptions.ELAPSED) },
                    label = { Text(text = stringResource(Res.string.elapsed)) },
                    modifier = Modifier.padding(end = 8.dp),
                )
                FilterChip(
                    selected = selectedFilterOption == FilterOptions.ALL,
                    onClick = { onFilterOptionSelected(FilterOptions.ALL) },
                    label = { Text(text = stringResource(Res.string.all)) },
                )
            }
        }

        val cardStrings = rememberNoteCardStrings()

        Box(modifier = Modifier.fillMaxSize().weight(1f)) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else if (items.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).testTag(TestTags.EMPTY_NOTES),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement =
                        androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(backgroundDrawable),
                        contentDescription = stringResource(Res.string.empty_list),
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.size(96.dp),
                    )
                    Text(
                        text =
                            if (searchKeyword.isBlank()) {
                                emptyStateText ?: stringResource(Res.string.no_notes_yet)
                            } else {
                                stringResource(Res.string.no_matching_notes)
                            },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (isGrid) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns =
                        if (PlatformLayoutConfig.maxGridColumns < Int.MAX_VALUE) {
                            val calculated =
                                (maxWidth / PlatformLayoutConfig.minGridCardWidth)
                                    .toInt()
                                    .coerceIn(1, PlatformLayoutConfig.maxGridColumns)
                            StaggeredGridCells.Fixed(calculated)
                        } else {
                            StaggeredGridCells.Adaptive(
                                minSize = PlatformLayoutConfig.minGridCardWidth
                            )
                        }
                    PlatformVerticalScrollContainer(
                        staggeredGridState = gridState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyVerticalStaggeredGrid(
                            state = gridState,
                            columns = columns,
                            modifier = Modifier.fillMaxSize().testTag(TestTags.NOTES_GRID),
                            contentPadding =
                                PaddingValues(
                                    start = 4.dp,
                                    top = 4.dp,
                                    end =
                                        if (PlatformLayoutConfig.useCompactDesktopControls) 12.dp
                                        else 4.dp,
                                    bottom = 8.dp,
                                ),
                        ) {
                            itemsIndexed(
                                items = items,
                                key = { index, item ->
                                    when (item) {
                                        is Header -> "header_${item.label}_$index"
                                        is BaseNote -> item.id
                                        is BaseNoteOverview -> item.id
                                    }
                                },
                                span = { _, item ->
                                    if (item is Header) {
                                        StaggeredGridItemSpan.FullLine
                                    } else {
                                        StaggeredGridItemSpan.SingleLane
                                    }
                                },
                                contentType = { _, item ->
                                    when (item) {
                                        is Header -> "header"
                                        is BaseNote,
                                        is BaseNoteOverview -> "note"
                                    }
                                },
                            ) { index, item ->
                                when (item) {
                                    is Header -> {
                                        SectionHeaderItem(title = item.label)
                                    }
                                    is BaseNote,
                                    is BaseNoteOverview -> {
                                        val note =
                                            when (item) {
                                                is BaseNote -> item
                                                is BaseNoteOverview -> item.previewBaseNote
                                            }
                                        val isSelected = selectedNoteIds.contains(note.id)
                                        BaseNoteCard(
                                            baseNote = note,
                                            isGrid = true,
                                            config = displayConfig,
                                            imageRoot = imageRoot,
                                            isSelected = isSelected,
                                            isSelectionMode = isSelectionMode,
                                            onClick = {
                                                if (!isSelectionMode) {
                                                    val canonical =
                                                        when (item) {
                                                            is BaseNote -> item
                                                            is BaseNoteOverview ->
                                                                item.toCanonicalBaseNoteOrNull()
                                                        }
                                                    if (canonical != null) {
                                                        Cache.putPending(canonical)
                                                    }
                                                }
                                                onNoteClick(note, index)
                                            },
                                            onLongClick = { onNoteLongClick(note, index, items) },
                                            onToggleSelect =
                                                onNoteToggleSelect?.let { { it(note) } },
                                            onCtrlClick = onNoteCtrlClick?.let { { it(note) } },
                                            onShiftClick = onNoteShiftClick?.let { { it(note) } },
                                            contextMenuItems =
                                                noteContextMenuItems?.invoke(note) ?: emptyList(),
                                            cardStrings = cardStrings,
                                            onReminderClick = { onReminderClick(note, index) },
                                            modifier = Modifier.testTag(TestTags.NOTE_CARD),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val maxListWidth = PlatformLayoutConfig.maxOverviewListWidth
                PlatformVerticalScrollContainer(
                    listState = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().testTag(TestTags.NOTES_GRID),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding =
                            PaddingValues(
                                start = 4.dp,
                                top = 8.dp,
                                end =
                                    if (PlatformLayoutConfig.useCompactDesktopControls) 12.dp
                                    else 4.dp,
                                bottom = 8.dp,
                            ),
                    ) {
                        itemsIndexed(
                            items = items,
                            key = { index, item ->
                                when (item) {
                                    is Header -> "header_${item.label}_$index"
                                    is BaseNote -> item.id
                                    is BaseNoteOverview -> item.id
                                }
                            },
                            contentType = { _, item ->
                                when (item) {
                                    is Header -> "header"
                                    is BaseNote,
                                    is BaseNoteOverview -> "note"
                                }
                            },
                        ) { index, item ->
                            val itemContainerModifier =
                                if (maxListWidth != Dp.Unspecified) {
                                    Modifier.widthIn(max = maxListWidth).fillMaxWidth()
                                } else {
                                    Modifier.fillMaxWidth()
                                }
                            Box(modifier = itemContainerModifier) {
                                when (item) {
                                    is Header -> {
                                        SectionHeaderItem(title = item.label)
                                    }
                                    is BaseNote,
                                    is BaseNoteOverview -> {
                                        val note =
                                            when (item) {
                                                is BaseNote -> item
                                                is BaseNoteOverview -> item.previewBaseNote
                                            }
                                        val isSelected = selectedNoteIds.contains(note.id)
                                        if (selectedFilterOption != null) {
                                            val now = System.currentTimeMillis()
                                            val nextDate =
                                                note.reminders
                                                    .map { it.dateTime }
                                                    .filter { it.time >= now }
                                                    .minOrNull()
                                                    ?: note.reminders
                                                        .map { it.dateTime }
                                                        .maxOrNull()
                                            val nextText =
                                                nextDate?.formatDate(
                                                    displayConfig.dateFormat.takeUnless {
                                                        it == DateFormat.NONE
                                                    } ?: DateFormat.DD_MM_YY_GER,
                                                    displayConfig.timeFormat.takeUnless {
                                                        it == TimeFormat.NONE
                                                    } ?: TimeFormat.TWENTY_FOUR_H,
                                                ) ?: ""
                                            ReminderRow(
                                                title =
                                                    note.title.ifEmpty {
                                                        stringResource(Res.string.note)
                                                    },
                                                nextNotificationText = nextText,
                                                remindersCountText = note.reminders.size.toString(),
                                                onClick = { onReminderClick(note, index) },
                                                onOpenNote = {
                                                    val canonical =
                                                        when (item) {
                                                            is BaseNote -> item
                                                            is BaseNoteOverview ->
                                                                item.toCanonicalBaseNoteOrNull()
                                                        }
                                                    if (canonical != null) {
                                                        Cache.putPending(canonical)
                                                    }
                                                    onNoteClick(note, index)
                                                },
                                            )
                                        } else {
                                            BaseNoteCard(
                                                baseNote = note,
                                                isGrid = false,
                                                config = displayConfig,
                                                imageRoot = imageRoot,
                                                isSelected = isSelected,
                                                isSelectionMode = isSelectionMode,
                                                onClick = {
                                                    if (!isSelectionMode) {
                                                        val canonical =
                                                            when (item) {
                                                                is BaseNote -> item
                                                                is BaseNoteOverview ->
                                                                    item.toCanonicalBaseNoteOrNull()
                                                            }
                                                        if (canonical != null) {
                                                            Cache.putPending(canonical)
                                                        }
                                                    }
                                                    onNoteClick(note, index)
                                                },
                                                onLongClick = {
                                                    onNoteLongClick(note, index, items)
                                                },
                                                onToggleSelect =
                                                    onNoteToggleSelect?.let { { it(note) } },
                                                onCtrlClick = onNoteCtrlClick?.let { { it(note) } },
                                                onShiftClick =
                                                    onNoteShiftClick?.let { { it(note) } },
                                                contextMenuItems =
                                                    noteContextMenuItems?.invoke(note)
                                                        ?: emptyList(),
                                                cardStrings = cardStrings,
                                                onReminderClick = { onReminderClick(note, index) },
                                                modifier = Modifier.testTag(TestTags.NOTE_CARD),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** MVI overload for NotesGridScreen. */
@Composable
fun NotesGridScreen(
    state: NotesUiState,
    onAction: (NotesAction) -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") onOpenDrawer: () -> Unit = {},
) {
    NotesGridScreen(
        items = state.items,
        isGrid = state.isGrid,
        selectedNoteIds = state.selectedIds,
        displayConfig = state.displayConfig,
        backgroundDrawable = Res.drawable.notebook,
        isLoading = state.isLoading,
        onNoteClick = { note, pos -> onAction(NotesAction.NoteClicked(note, pos)) },
        onNoteLongClick = { note, pos, items ->
            onAction(NotesAction.NoteLongClicked(note, pos, items))
        },
        onReminderClick = { note, _ -> onAction(NotesAction.ReminderClicked(note)) },
        modifier = modifier,
    )
}

@Composable
private fun SearchBar(
    searchKeyword: String,
    onSearchKeywordChange: (String) -> Unit,
    focusRequester: FocusRequester? = null,
    onEscape: (() -> Unit)? = null,
    onSubmit: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val compact = PlatformLayoutConfig.useCompactDesktopControls
    val minHeight = if (compact) 36.dp else 40.dp
    val clearButtonSize = if (compact) 24.dp else 28.dp
    val clearIconSize = if (compact) 16.dp else 18.dp
    val shape = RoundedCornerShape(20.dp)
    val borderColor =
        if (isFocused) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outlineVariant
    val borderWidth = if (isFocused) 1.5.dp else 1.dp
    val textStyle =
        MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)

    BasicTextField(
        value = searchKeyword,
        onValueChange = onSearchKeywordChange,
        interactionSource = interactionSource,
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions =
            KeyboardActions(
                onSearch = {
                    if (onSubmit != null) {
                        onSubmit()
                    } else {
                        keyboardController?.hide()
                    }
                }
            ),
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .then(
                    if (focusRequester != null) Modifier.focusRequester(focusRequester)
                    else Modifier
                )
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> {
                            if (searchKeyword.isNotEmpty()) {
                                onSearchKeywordChange("")
                                true
                            } else if (onEscape != null) {
                                onEscape()
                                true
                            } else false
                        }
                        Key.Enter -> {
                            if (onSubmit != null) {
                                onSubmit()
                                true
                            } else false
                        }
                        else -> false
                    }
                }
                .testTag(TestTags.SEARCH_INPUT),
        decorationBox = { innerTextField ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = minHeight)
                        .border(width = borderWidth, color = borderColor, shape = shape)
                        .padding(
                            start = 12.dp,
                            end = if (searchKeyword.isNotEmpty()) 6.dp else 12.dp,
                            top = 4.dp,
                            bottom = 4.dp,
                        ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(Res.drawable.search),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchKeyword.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.search),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
                if (searchKeyword.isNotEmpty()) {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                        IconButton(
                            onClick = { onSearchKeywordChange("") },
                            modifier =
                                Modifier.size(clearButtonSize)
                                    .testTag(TestTags.SEARCH_CLEAR_BUTTON)
                                    .clickableHoverIcon(),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.close),
                                contentDescription = stringResource(Res.string.cancel),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(clearIconSize),
                            )
                        }
                    }
                }
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun NotesGridScreenPreview() {
    NotallyXTheme {
        NotesGridScreen(
            items = SampleNotes.ALL,
            showSearchBar = true,
            onSearchKeywordChange = {},
            selectedFolder = Folder.NOTES,
            onFolderSelected = {},
            isGrid = true,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NotesGridScreenDisplayConfigPreview() {
    NotallyXTheme {
        NotesGridScreen(
            items = SampleNotes.ALL,
            showSearchBar = false,
            onSearchKeywordChange = {},
            onFolderSelected = {},
            isGrid = true,
            displayConfig =
                NoteCardDisplayConfig(
                    dateFormat = DateFormat.NONE,
                    timeFormat = TimeFormat.NONE,
                    maxItems = 1,
                    maxLines = 1,
                    hideLabels = true,
                    hideImages = true,
                ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NotesListScreenPreview() {
    NotallyXTheme {
        NotesGridScreen(
            items = SampleNotes.ALL,
            showSearchBar = true,
            onSearchKeywordChange = {},
            selectedFolder = Folder.NOTES,
            onFolderSelected = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NotesListScreenDisplayConfigPreview() {
    NotallyXTheme {
        NotesGridScreen(
            items = SampleNotes.ALL,
            showSearchBar = false,
            onSearchKeywordChange = {},
            displayConfig =
                NoteCardDisplayConfig(
                    dateFormat = DateFormat.NONE,
                    timeFormat = TimeFormat.NONE,
                    maxItems = 1,
                    maxLines = 1,
                    hideLabels = true,
                    hideImages = true,
                ),
            onFolderSelected = {},
        )
    }
}
