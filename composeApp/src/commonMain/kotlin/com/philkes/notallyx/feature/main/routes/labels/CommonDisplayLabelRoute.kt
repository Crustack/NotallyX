package com.philkes.notallyx.feature.main.routes.labels

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SelectAll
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
import androidx.compose.ui.platform.testTag
import com.philkes.notallyx.Res
import com.philkes.notallyx.archive
import com.philkes.notallyx.back
import com.philkes.notallyx.cancel
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.delete
import com.philkes.notallyx.feature.main.routes.DesktopSelectionState
import com.philkes.notallyx.feature.main.routes.LocalOverviewCommandBus
import com.philkes.notallyx.feature.main.routes.NotesGridScreen
import com.philkes.notallyx.feature.main.routes.OverviewCommand
import com.philkes.notallyx.feature.main.routes.buildNoteContextMenuItems
import com.philkes.notallyx.feature.main.routes.buildPinnedAndOthersItems
import com.philkes.notallyx.feature.main.routes.duplicateNoteToDb
import com.philkes.notallyx.feature.main.routes.overviewKeyboardShortcuts
import com.philkes.notallyx.feature.main.routes.rememberNoteContextMenuStrings
import com.philkes.notallyx.grid
import com.philkes.notallyx.label
import com.philkes.notallyx.list
import com.philkes.notallyx.no_notes_yet
import com.philkes.notallyx.others
import com.philkes.notallyx.pin
import com.philkes.notallyx.pinned
import com.philkes.notallyx.select_all
import com.philkes.notallyx.unpin
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplayLabelRoute(
    label: String,
    noteDao: BaseNoteDao,
    onOpenNote: (Long) -> Unit,
    onOpenList: (Long) -> Unit,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    isGrid: Boolean = true,
    onToggleGrid: ((Boolean) -> Unit)? = null,
    imageRoot: File? = null,
    onBack: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val notes by
        remember(noteDao, label) { noteDao.getByLabel(label) }.collectAsState(initial = emptyList())
    var localIsGrid by remember(isGrid) { mutableStateOf(isGrid) }
    var selection by remember(label) { mutableStateOf(DesktopSelectionState()) }

    val orderedIds = remember(notes) { notes.map { it.id } }
    LaunchedEffect(orderedIds) { selection = selection.prune(orderedIds.toSet()) }

    val pinnedHeader = stringResource(Res.string.pinned)
    val othersHeader = stringResource(Res.string.others)
    val displayItems =
        remember(notes, pinnedHeader, othersHeader) {
            buildPinnedAndOthersItems(notes, pinnedHeader, othersHeader)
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
                OverviewCommand.SELECT_ALL -> selection = selection.selectAll(orderedIds)
                OverviewCommand.DELETE_SELECTED -> deleteSelected()
                OverviewCommand.FOCUS_SEARCH -> Unit
            }
        }
    }

    val allSelectedPinned =
        remember(selection.selectedIds, notes) {
            selection.isActive && notes.filter { it.id in selection.selectedIds }.all { it.pinned }
        }

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(TestTags.NAV_DISPLAY_LABEL)
                .overviewKeyboardShortcuts(
                    hasSelection = selection.isActive,
                    onSelectAll = { selection = selection.selectAll(orderedIds) },
                    onDeleteSelected = { deleteSelected() },
                    onClearSelection = { selection = selection.clear() },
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
                                Icon(Icons.Default.PushPin, contentDescription = pinDesc)
                            }
                        }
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
                        PlatformTooltip(text = stringResource(Res.string.delete)) {
                            IconButton(
                                onClick = { deleteSelected() },
                                modifier =
                                    Modifier.testTag(TestTags.DELETE_NOTE_BUTTON)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    Icons.Default.Delete,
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
                    title = { Text(text = label, style = MaterialTheme.typography.titleMedium) },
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
                items = displayItems,
                isGrid = localIsGrid,
                imageRoot = imageRoot,
                selectedNoteIds = selection.selectedIds,
                displayConfig = displayConfig,
                backgroundDrawable = Res.drawable.label,
                emptyStateText = stringResource(Res.string.no_notes_yet),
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
                        onUnarchive = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.move(longArrayOf(note.id), Folder.NOTES)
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
        }
    }
}
