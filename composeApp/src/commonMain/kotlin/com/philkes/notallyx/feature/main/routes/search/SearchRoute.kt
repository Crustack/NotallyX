package com.philkes.notallyx.feature.main.routes.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import com.philkes.notallyx.Res
import com.philkes.notallyx.archive
import com.philkes.notallyx.back
import com.philkes.notallyx.cancel
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.delete
import com.philkes.notallyx.delete_forever
import com.philkes.notallyx.feature.main.routes.DesktopSelectionState
import com.philkes.notallyx.feature.main.routes.LocalOverviewCommandBus
import com.philkes.notallyx.feature.main.routes.NotesGridScreen
import com.philkes.notallyx.feature.main.routes.OverviewCommand
import com.philkes.notallyx.feature.main.routes.buildNoteContextMenuItems
import com.philkes.notallyx.feature.main.routes.deleteNoteLocalAttachments
import com.philkes.notallyx.feature.main.routes.duplicateNoteToDb
import com.philkes.notallyx.feature.main.routes.overviewKeyboardShortcuts
import com.philkes.notallyx.feature.main.routes.rememberNoteContextMenuStrings
import com.philkes.notallyx.grid
import com.philkes.notallyx.list
import com.philkes.notallyx.no_matching_notes
import com.philkes.notallyx.restore
import com.philkes.notallyx.search
import com.philkes.notallyx.select_all
import com.philkes.notallyx.unarchive
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchRoute(
    noteDao: BaseNoteDao,
    onOpenNote: (Long) -> Unit,
    onOpenList: (Long) -> Unit,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    isGrid: Boolean = true,
    onToggleGrid: ((Boolean) -> Unit)? = null,
    imageRoot: File? = null,
    pathProvider: PathProvider? = null,
    onBack: () -> Unit = {},
    initialKeyword: String = "",
    initialFolder: Folder? = Folder.NOTES,
) {
    val scope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }
    var keyword by remember { mutableStateOf(initialKeyword) }
    var selectedFolder by remember { mutableStateOf(initialFolder ?: Folder.NOTES) }
    var localIsGrid by remember(isGrid) { mutableStateOf(isGrid) }
    var selection by remember(selectedFolder) { mutableStateOf(DesktopSelectionState()) }

    val notes by
        remember(noteDao, selectedFolder) { noteDao.getByFolder(selectedFolder) }
            .collectAsState(initial = emptyList())

    val filteredNotes =
        remember(notes, keyword) {
            if (keyword.isBlank()) {
                notes
            } else {
                notes.filter { note ->
                    note.title.contains(keyword, ignoreCase = true) ||
                        note.body.contains(keyword, ignoreCase = true) ||
                        note.items.any { it.body.contains(keyword, ignoreCase = true) } ||
                        note.labels.any { it.contains(keyword, ignoreCase = true) }
                }
            }
        }

    val orderedIds = remember(filteredNotes) { filteredNotes.map { it.id } }
    LaunchedEffect(orderedIds) { selection = selection.prune(orderedIds.toSet()) }
    LaunchedEffect(Unit) { runCatching { searchFocusRequester.requestFocus() } }

    val menuStrings = rememberNoteContextMenuStrings()

    fun deleteSelected() {
        val selected = filteredNotes.filter { it.id in selection.selectedIds }
        if (selected.isEmpty()) return
        val ids = selected.map { it.id }.toLongArray()
        selection = selection.clear()
        scope.launch(Dispatchers.IO) {
            if (selectedFolder == Folder.DELETED) {
                selected.forEach { deleteNoteLocalAttachments(it, pathProvider) }
                noteDao.delete(ids)
            } else {
                noteDao.move(ids, Folder.DELETED)
            }
        }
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

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(TestTags.NAV_SEARCH)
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
                    title = { Text("${selection.count}") },
                    navigationIcon = {
                        PlatformTooltip(text = stringResource(Res.string.cancel)) {
                            IconButton(
                                onClick = { selection = selection.clear() },
                                modifier = Modifier.clickableHoverIcon(),
                            ) {
                                Icon(
                                    Icons.Default.Close,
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
                                    Icons.Default.SelectAll,
                                    contentDescription = stringResource(Res.string.select_all),
                                )
                            }
                        }
                        when (selectedFolder) {
                            Folder.NOTES -> {
                                PlatformTooltip(text = stringResource(Res.string.archive)) {
                                    IconButton(
                                        onClick = {
                                            val ids = selection.selectedIds.toLongArray()
                                            selection = selection.clear()
                                            scope.launch(Dispatchers.IO) {
                                                noteDao.move(ids, Folder.ARCHIVED)
                                            }
                                        },
                                        modifier = Modifier.clickableHoverIcon(),
                                    ) {
                                        Icon(
                                            Icons.Default.Archive,
                                            contentDescription = stringResource(Res.string.archive),
                                        )
                                    }
                                }
                            }
                            Folder.ARCHIVED -> {
                                PlatformTooltip(text = stringResource(Res.string.unarchive)) {
                                    IconButton(
                                        onClick = {
                                            val ids = selection.selectedIds.toLongArray()
                                            selection = selection.clear()
                                            scope.launch(Dispatchers.IO) {
                                                noteDao.move(ids, Folder.NOTES)
                                            }
                                        },
                                        modifier = Modifier.clickableHoverIcon(),
                                    ) {
                                        Icon(
                                            Icons.Default.Unarchive,
                                            contentDescription =
                                                stringResource(Res.string.unarchive),
                                        )
                                    }
                                }
                            }
                            Folder.DELETED -> {
                                PlatformTooltip(text = stringResource(Res.string.restore)) {
                                    IconButton(
                                        onClick = {
                                            val ids = selection.selectedIds.toLongArray()
                                            selection = selection.clear()
                                            scope.launch(Dispatchers.IO) {
                                                noteDao.move(ids, Folder.NOTES)
                                            }
                                        },
                                        modifier = Modifier.clickableHoverIcon(),
                                    ) {
                                        Icon(
                                            Icons.Default.Restore,
                                            contentDescription = stringResource(Res.string.restore),
                                        )
                                    }
                                }
                            }
                        }
                        val deleteLabel =
                            stringResource(
                                if (selectedFolder == Folder.DELETED) Res.string.delete_forever
                                else Res.string.delete
                            )
                        PlatformTooltip(text = deleteLabel) {
                            IconButton(
                                onClick = { deleteSelected() },
                                modifier =
                                    Modifier.testTag(TestTags.DELETE_NOTE_BUTTON)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector =
                                        if (selectedFolder == Folder.DELETED)
                                            Icons.Default.DeleteForever
                                        else Icons.Default.Delete,
                                    contentDescription = deleteLabel,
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
                        Text(
                            stringResource(Res.string.search),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    navigationIcon = {
                        PlatformTooltip(text = stringResource(Res.string.back)) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.clickableHoverIcon(),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(Res.string.back),
                                )
                            }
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
                                modifier = Modifier.clickableHoverIcon(),
                            ) {
                                Icon(
                                    imageVector =
                                        if (localIsGrid) Icons.AutoMirrored.Filled.ViewList
                                        else Icons.Default.GridView,
                                    contentDescription = viewDesc,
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
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NotesGridScreen(
                items = filteredNotes,
                isGrid = localIsGrid,
                imageRoot = imageRoot,
                selectedNoteIds = selection.selectedIds,
                displayConfig = displayConfig,
                backgroundDrawable = Res.drawable.search,
                emptyStateText = stringResource(Res.string.no_matching_notes),
                showSearchBar = true,
                searchKeyword = keyword,
                onSearchKeywordChange = { keyword = it },
                searchFocusRequester = searchFocusRequester,
                onSearchEscape = onBack,
                onSearchSubmit = {
                    val first = filteredNotes.firstOrNull()
                    if (first != null && first.folder != Folder.DELETED) {
                        if (first.type == Type.LIST) onOpenList(first.id) else onOpenNote(first.id)
                    }
                },
                selectedFolder = selectedFolder,
                onFolderSelected = { selectedFolder = it },
                onNoteClick = { note, _ ->
                    if (selection.isActive) {
                        selection = selection.toggle(note.id)
                    } else if (note.folder == Folder.DELETED) {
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
                        onOpen =
                            if (note.folder == Folder.DELETED) null
                            else {
                                {
                                    if (note.type == Type.LIST) onOpenList(note.id)
                                    else onOpenNote(note.id)
                                }
                            },
                        onTogglePin =
                            if (note.folder == Folder.NOTES) {
                                {
                                    scope.launch(Dispatchers.IO) {
                                        noteDao.updatePinned(longArrayOf(note.id), !note.pinned)
                                    }
                                }
                            } else null,
                        onDuplicate =
                            if (note.folder == Folder.NOTES) {
                                {
                                    scope.launch(Dispatchers.IO) {
                                        duplicateNoteToDb(note, noteDao)
                                    }
                                }
                            } else null,
                        onArchive = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.move(longArrayOf(note.id), Folder.ARCHIVED)
                            }
                        },
                        onUnarchive = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.move(longArrayOf(note.id), Folder.NOTES)
                            }
                        },
                        onRestore = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.move(longArrayOf(note.id), Folder.NOTES)
                            }
                        },
                        onDelete = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.move(longArrayOf(note.id), Folder.DELETED)
                            }
                        },
                        onDeleteForever = {
                            scope.launch(Dispatchers.IO) {
                                deleteNoteLocalAttachments(note, pathProvider)
                                noteDao.delete(note.id)
                            }
                        },
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
