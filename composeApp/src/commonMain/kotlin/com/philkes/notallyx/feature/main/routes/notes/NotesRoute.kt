package com.philkes.notallyx.feature.main.routes.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.app_name
import com.philkes.notallyx.archive
import com.philkes.notallyx.cancel
import com.philkes.notallyx.change_color
import com.philkes.notallyx.checkbox
import com.philkes.notallyx.core.preference.NotesSort
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.SortDirection
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.BaseNoteOverview
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Item
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.delete
import com.philkes.notallyx.duplicate
import com.philkes.notallyx.edit
import com.philkes.notallyx.feature.editor.EditorDialogState
import com.philkes.notallyx.feature.editor.EditorRouteHelpers
import com.philkes.notallyx.feature.editor.screens.EditorDialogs
import com.philkes.notallyx.feature.main.routes.DesktopSelectionState
import com.philkes.notallyx.feature.main.routes.LocalOverviewCommandBus
import com.philkes.notallyx.feature.main.routes.NotesGridScreen
import com.philkes.notallyx.feature.main.routes.OverviewCommand
import com.philkes.notallyx.feature.main.routes.buildNoteContextMenuItems
import com.philkes.notallyx.feature.main.routes.buildPinnedAndOthersItems
import com.philkes.notallyx.feature.main.routes.buildPinnedAndOthersOverviewItems
import com.philkes.notallyx.feature.main.routes.duplicateNoteToDb
import com.philkes.notallyx.feature.main.routes.overviewKeyboardShortcuts
import com.philkes.notallyx.feature.main.routes.rememberNoteContextMenuStrings
import com.philkes.notallyx.feature.settings.PreferencesUiModel
import com.philkes.notallyx.feature.settings.dialogs.NotesSortDialog
import com.philkes.notallyx.grid
import com.philkes.notallyx.list
import com.philkes.notallyx.make_list
import com.philkes.notallyx.menu
import com.philkes.notallyx.no_notes_yet
import com.philkes.notallyx.notes_sorted_by
import com.philkes.notallyx.others
import com.philkes.notallyx.pin
import com.philkes.notallyx.pinned
import com.philkes.notallyx.select_all
import com.philkes.notallyx.take_note
import com.philkes.notallyx.unpin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesRoute(
    noteDao: BaseNoteDao,
    onOpenNote: (Long) -> Unit,
    onOpenList: (Long) -> Unit,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    isGrid: Boolean = true,
    notesSort: NotesSort = NotesSort(NotesSortBy.CREATION_DATE, SortDirection.DESC),
    onNotesSortChanged: ((NotesSort) -> Unit)? = null,
    onToggleGrid: ((Boolean) -> Unit)? = null,
    onOpenDrawer: () -> Unit = {},
    onCreateNote: () -> Unit = { onOpenNote(0L) },
    onCreateList: () -> Unit = { onOpenList(0L) },
    imageRoot: java.io.File? = null,
    userPreferences: PreferencesUiModel = PreferencesUiModel(),
    onUpdatePreferences: (((PreferencesUiModel) -> PreferencesUiModel) -> Unit)? = null,
    showNavigationIcon: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    var searchQuery by remember { mutableStateOf("") }
    val overviewNotes by
        remember(noteDao) { noteDao.getOverviewByFolder(Folder.NOTES) }
            .collectAsState(initial = emptyList())
    val searchMatchedNotes by
        remember(noteDao, searchQuery) {
                if (searchQuery.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
                else noteDao.getByKeyword(searchQuery, Folder.NOTES, "")
            }
            .collectAsState(initial = emptyList())
    var localIsGrid by remember(isGrid) { mutableStateOf(isGrid) }
    var localNotesSort by remember(notesSort) { mutableStateOf(notesSort) }
    var showSortDialog by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf(DesktopSelectionState()) }
    var activeDialog by remember { mutableStateOf<EditorDialogState?>(null) }

    val sortedOverviewNotes =
        remember(overviewNotes, localNotesSort) {
            val baseComparator: Comparator<BaseNoteOverview> =
                when (localNotesSort.sortedBy) {
                    NotesSortBy.CREATION_DATE -> compareBy { it.timestamp }
                    NotesSortBy.MODIFIED_DATE -> compareBy { it.modifiedTimestamp }
                    NotesSortBy.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                    NotesSortBy.COLOR -> compareBy { it.color }
                }
            val directionalComparator =
                if (localNotesSort.sortDirection == SortDirection.DESC) {
                    baseComparator.reversed()
                } else {
                    baseComparator
                }
            val pinnedFirstComparator =
                compareByDescending<BaseNoteOverview> { it.pinned }.then(directionalComparator)
            overviewNotes.sortedWith(pinnedFirstComparator)
        }

    val sortedSearchNotes =
        remember(searchMatchedNotes, localNotesSort) {
            if (searchMatchedNotes.isEmpty()) emptyList()
            else {
                val baseComparator: Comparator<BaseNote> =
                    when (localNotesSort.sortedBy) {
                        NotesSortBy.CREATION_DATE -> compareBy { it.timestamp }
                        NotesSortBy.MODIFIED_DATE -> compareBy { it.modifiedTimestamp }
                        NotesSortBy.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                        NotesSortBy.COLOR -> compareBy { it.color }
                    }
                val directionalComparator =
                    if (localNotesSort.sortDirection == SortDirection.DESC) {
                        baseComparator.reversed()
                    } else {
                        baseComparator
                    }
                val pinnedFirstComparator =
                    compareByDescending<BaseNote> { it.pinned }.then(directionalComparator)
                searchMatchedNotes.sortedWith(pinnedFirstComparator)
            }
        }

    val isSearching = searchQuery.isNotBlank()
    val orderedIds =
        remember(isSearching, sortedOverviewNotes, sortedSearchNotes) {
            if (isSearching) sortedSearchNotes.map { it.id } else sortedOverviewNotes.map { it.id }
        }
    LaunchedEffect(orderedIds) { selection = selection.prune(orderedIds.toSet()) }

    val pinnedHeader = stringResource(Res.string.pinned)
    val othersHeader = stringResource(Res.string.others)
    val displayItems: List<Item> =
        remember(isSearching, sortedOverviewNotes, sortedSearchNotes, pinnedHeader, othersHeader) {
            if (isSearching) {
                buildPinnedAndOthersItems(sortedSearchNotes, pinnedHeader, othersHeader)
            } else {
                buildPinnedAndOthersOverviewItems(sortedOverviewNotes, pinnedHeader, othersHeader)
            }
        }
    val menuStrings = rememberNoteContextMenuStrings()

    fun deleteSelected() {
        val ids = selection.selectedIds.toLongArray()
        if (ids.isEmpty()) return
        selection = selection.clear()
        scope.launch(Dispatchers.IO) { noteDao.move(ids, Folder.DELETED) }
    }

    val overviewBus = LocalOverviewCommandBus.current
    LaunchedEffect(overviewBus, orderedIds) {
        overviewBus?.commands?.collect { command ->
            when (command) {
                OverviewCommand.FOCUS_SEARCH -> runCatching { searchFocusRequester.requestFocus() }
                OverviewCommand.SELECT_ALL -> selection = selection.selectAll(orderedIds)
                OverviewCommand.DELETE_SELECTED -> deleteSelected()
            }
        }
    }

    val allSelectedPinned =
        remember(selection.selectedIds, isSearching, sortedOverviewNotes, sortedSearchNotes) {
            if (!selection.isActive) {
                false
            } else if (isSearching) {
                sortedSearchNotes.filter { it.id in selection.selectedIds }.all { it.pinned }
            } else {
                sortedOverviewNotes.filter { it.id in selection.selectedIds }.all { it.pinned }
            }
        }

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(TestTags.NAV_NOTES)
                .overviewKeyboardShortcuts(
                    hasSelection = selection.isActive,
                    onSelectAll = { selection = selection.selectAll(orderedIds) },
                    onDeleteSelected = { deleteSelected() },
                    onClearSelection = { selection = selection.clear() },
                    onFocusSearch = { runCatching { searchFocusRequester.requestFocus() } },
                ),
        topBar = {
            if (selection.isActive) {
                TopAppBar(
                    title = { Text(text = "${selection.count}") },
                    navigationIcon = {
                        PlatformTooltip(text = stringResource(Res.string.cancel)) {
                            IconButton(
                                onClick = { selection = selection.clear() },
                                modifier = Modifier.testTag("CloseSelection").clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(Res.string.cancel),
                                )
                            }
                        }
                    },
                    actions = {
                        PlatformTooltip(text = stringResource(Res.string.select_all)) {
                            IconButton(
                                onClick = { selection = selection.selectAll(orderedIds) },
                                modifier = Modifier.clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SelectAll,
                                    contentDescription = stringResource(Res.string.select_all),
                                )
                            }
                        }
                        val pinDesc =
                            stringResource(
                                if (allSelectedPinned) Res.string.unpin else Res.string.pin
                            )
                        PlatformTooltip(text = pinDesc) {
                            IconButton(
                                onClick = {
                                    val ids = selection.selectedIds.toLongArray()
                                    val targetPin = !allSelectedPinned
                                    selection = selection.clear()
                                    scope.launch(Dispatchers.IO) {
                                        noteDao.updatePinned(ids, targetPin)
                                    }
                                },
                                modifier = Modifier.clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = pinDesc,
                                )
                            }
                        }
                        PlatformTooltip(text = stringResource(Res.string.duplicate)) {
                            IconButton(
                                onClick = {
                                    val idsToDuplicate = selection.selectedIds.toLongArray()
                                    selection = selection.clear()
                                    scope.launch(Dispatchers.IO) {
                                        val fullNotes = noteDao.getByIds(idsToDuplicate)
                                        fullNotes.forEach { duplicateNoteToDb(it, noteDao) }
                                    }
                                },
                                modifier = Modifier.clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = stringResource(Res.string.duplicate),
                                )
                            }
                        }
                        PlatformTooltip(text = stringResource(Res.string.change_color)) {
                            IconButton(
                                onClick = {
                                    activeDialog =
                                        EditorDialogState.ColorPicker(
                                            currentColor = BaseNote.COLOR_DEFAULT,
                                            colors =
                                                EditorRouteHelpers.buildColorPalette(
                                                    userPreferences,
                                                    BaseNote.COLOR_DEFAULT,
                                                ),
                                            defaultColor = userPreferences.defaultNoteColor,
                                            onColorSelected = { selectedColor ->
                                                val idsToColor = selection.selectedIds.toLongArray()
                                                selection = selection.clear()
                                                activeDialog = null
                                                scope.launch(Dispatchers.IO) {
                                                    noteDao.updateColor(idsToColor, selectedColor)
                                                }
                                            },
                                            onColorChanged = { oldColor, newColor ->
                                                onUpdatePreferences?.invoke { prefs ->
                                                    EditorRouteHelpers.updateCustomColorsOnChange(
                                                        prefs,
                                                        oldColor,
                                                        newColor,
                                                    )
                                                }
                                                scope.launch(Dispatchers.IO) {
                                                    noteDao.updateColor(oldColor, newColor)
                                                }
                                            },
                                            onColorDeleted = { colorToDelete, replacement ->
                                                onUpdatePreferences?.invoke { prefs ->
                                                    EditorRouteHelpers.updateCustomColorsOnDelete(
                                                        prefs,
                                                        colorToDelete,
                                                        replacement,
                                                    )
                                                }
                                                scope.launch(Dispatchers.IO) {
                                                    noteDao.updateColor(colorToDelete, replacement)
                                                }
                                            },
                                            onSetDefaultColor = { newDefault ->
                                                onUpdatePreferences?.invoke { prefs ->
                                                    prefs.copy(defaultNoteColor = newDefault)
                                                }
                                            },
                                        )
                                },
                                modifier =
                                    Modifier.testTag(TestTags.COLOR_PICKER_BUTTON)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ColorLens,
                                    contentDescription = stringResource(Res.string.change_color),
                                )
                            }
                        }
                        PlatformTooltip(text = stringResource(Res.string.archive)) {
                            IconButton(
                                onClick = {
                                    val idsToArchive = selection.selectedIds.toLongArray()
                                    selection = selection.clear()
                                    scope.launch(Dispatchers.IO) {
                                        noteDao.move(idsToArchive, Folder.ARCHIVED)
                                    }
                                },
                                modifier =
                                    Modifier.testTag(TestTags.NAV_ARCHIVED).clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Archive,
                                    contentDescription = stringResource(Res.string.archive),
                                )
                            }
                        }
                        PlatformTooltip(text = stringResource(Res.string.delete)) {
                            IconButton(
                                onClick = { deleteSelected() },
                                modifier =
                                    Modifier.testTag(TestTags.DELETE_NOTE_BUTTON)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(Res.string.delete),
                                )
                            }
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                )
            } else {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 16.dp),
                        ) {
                            if (showNavigationIcon) {
                                PlatformTooltip(text = stringResource(Res.string.menu)) {
                                    IconButton(
                                        onClick = onOpenDrawer,
                                        modifier =
                                            Modifier.testTag(TestTags.NAVIGATION)
                                                .clickableHoverIcon(),
                                    ) {
                                        Icon(
                                            Icons.Default.Menu,
                                            contentDescription = stringResource(Res.string.menu),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = stringResource(Res.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    actions = {
                        val viewDesc =
                            stringResource(if (localIsGrid) Res.string.list else Res.string.grid)
                        PlatformTooltip(text = viewDesc) {
                            IconButton(
                                onClick = {
                                    val next = !localIsGrid
                                    localIsGrid = next
                                    onToggleGrid?.invoke(next)
                                },
                                modifier =
                                    Modifier.testTag(TestTags.SETTINGS_NOTES_VIEW)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector =
                                        if (localIsGrid) Icons.AutoMirrored.Filled.ViewList
                                        else Icons.Default.GridView,
                                    contentDescription = viewDesc,
                                )
                            }
                        }
                        PlatformTooltip(text = stringResource(Res.string.notes_sorted_by)) {
                            IconButton(
                                onClick = { showSortDialog = true },
                                modifier =
                                    Modifier.testTag(TestTags.SETTINGS_SORTING)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = stringResource(Res.string.notes_sorted_by),
                                )
                            }
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                )
            }
        },
        floatingActionButton = {
            if (!selection.isActive && !PlatformLayoutConfig.useCompactDesktopControls) {
                Column(horizontalAlignment = Alignment.End) {
                    FloatingActionButton(
                        onClick = onCreateList,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(bottom = 16.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.checkbox),
                            contentDescription = stringResource(Res.string.make_list),
                        )
                    }
                    FloatingActionButton(
                        onClick = onCreateNote,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.edit),
                            contentDescription = stringResource(Res.string.take_note),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NotesGridScreen(
                items = displayItems,
                isGrid = localIsGrid,
                imageRoot = imageRoot,
                displayConfig = displayConfig,
                emptyStateText = stringResource(Res.string.no_notes_yet),
                showSearchBar = true,
                searchKeyword = searchQuery,
                onSearchKeywordChange = { searchQuery = it },
                searchFocusRequester = searchFocusRequester,
                onSearchEscape = { focusManager.clearFocus() },
                onSearchSubmit = {
                    val firstIdAndType =
                        if (isSearching) {
                            sortedSearchNotes.firstOrNull()?.let { it.id to it.type }
                        } else {
                            sortedOverviewNotes.firstOrNull()?.let { it.id to it.type }
                        }
                    if (firstIdAndType != null) {
                        val (id, type) = firstIdAndType
                        if (type == Type.LIST) onOpenList(id) else onOpenNote(id)
                    }
                },
                selectedNoteIds = selection.selectedIds,
                onNoteClick = { note, _ ->
                    if (selection.isActive) {
                        selection = selection.toggle(note.id)
                    } else if (note.type == Type.LIST) {
                        onOpenList(note.id)
                    } else {
                        onOpenNote(note.id)
                    }
                },
                onNoteLongClick = { note, _, _ -> selection = selection.toggle(note.id) },
                onNoteToggleSelect = { note -> selection = selection.toggle(note.id) },
                onNoteCtrlClick = { note -> selection = selection.toggle(note.id) },
                onNoteShiftClick = { note ->
                    selection = selection.selectRange(note.id, orderedIds)
                },
                noteContextMenuItems = { note ->
                    buildNoteContextMenuItems(
                        note = note,
                        strings = menuStrings,
                        onOpen = {
                            if (note.type == Type.LIST) onOpenList(note.id) else onOpenNote(note.id)
                        },
                        onTogglePin = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.updatePinned(longArrayOf(note.id), !note.pinned)
                            }
                        },
                        onDuplicate = {
                            scope.launch(Dispatchers.IO) { duplicateNoteToDb(note, noteDao) }
                        },
                        onArchive = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.move(longArrayOf(note.id), Folder.ARCHIVED)
                            }
                        },
                        onDelete = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.move(longArrayOf(note.id), Folder.DELETED)
                            }
                        },
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )

            if (showSortDialog) {
                NotesSortDialog(
                    currentSort = localNotesSort,
                    onConfirm = { sort ->
                        localNotesSort = sort
                        onNotesSortChanged?.invoke(sort)
                        showSortDialog = false
                    },
                    onDismissRequest = { showSortDialog = false },
                )
            }

            EditorDialogs(
                activeDialog = activeDialog,
                onDismissRequest = { activeDialog = null },
            )
        }
    }
}
