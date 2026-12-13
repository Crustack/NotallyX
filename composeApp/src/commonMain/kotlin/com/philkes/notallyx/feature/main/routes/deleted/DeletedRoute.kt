package com.philkes.notallyx.feature.main.routes.deleted

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Restore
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
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.back
import com.philkes.notallyx.cancel
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.dialog.ConfirmDialog
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.delete
import com.philkes.notallyx.delete_all
import com.philkes.notallyx.delete_all_notes
import com.philkes.notallyx.delete_forever
import com.philkes.notallyx.deleted
import com.philkes.notallyx.feature.main.routes.DesktopSelectionState
import com.philkes.notallyx.feature.main.routes.LocalOverviewCommandBus
import com.philkes.notallyx.feature.main.routes.NotesGridScreen
import com.philkes.notallyx.feature.main.routes.OverviewCommand
import com.philkes.notallyx.feature.main.routes.buildNoteContextMenuItems
import com.philkes.notallyx.feature.main.routes.deleteNoteLocalAttachments
import com.philkes.notallyx.feature.main.routes.overviewKeyboardShortcuts
import com.philkes.notallyx.feature.main.routes.rememberNoteContextMenuStrings
import com.philkes.notallyx.grid
import com.philkes.notallyx.list
import com.philkes.notallyx.no_deleted_notes
import com.philkes.notallyx.restore
import com.philkes.notallyx.select_all
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeletedRoute(
    noteDao: BaseNoteDao,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    isGrid: Boolean = true,
    onToggleGrid: ((Boolean) -> Unit)? = null,
    imageRoot: File? = null,
    pathProvider: PathProvider? = null,
    onBack: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val notes by
        remember(noteDao) { noteDao.getByFolder(Folder.DELETED) }
            .collectAsState(initial = emptyList())
    var localIsGrid by remember(isGrid) { mutableStateOf(isGrid) }
    var selection by remember { mutableStateOf(DesktopSelectionState()) }
    var activeDialog by remember { mutableStateOf<DeletedDialogState?>(null) }

    val orderedIds = remember(notes) { notes.map { it.id } }
    LaunchedEffect(orderedIds) { selection = selection.prune(orderedIds.toSet()) }
    val menuStrings = rememberNoteContextMenuStrings()

    fun permanentlyDeleteNotes(targets: List<BaseNote>) {
        if (targets.isEmpty()) return
        val ids = targets.map { it.id }.toLongArray()
        scope.launch(Dispatchers.IO) {
            targets.forEach { deleteNoteLocalAttachments(it, pathProvider) }
            noteDao.delete(ids)
        }
    }

    fun deleteSelectedForever() {
        val selected = notes.filter { it.id in selection.selectedIds }
        if (selected.isEmpty()) return
        selection = selection.clear()
        permanentlyDeleteNotes(selected)
    }

    val overviewBus = LocalOverviewCommandBus.current
    LaunchedEffect(overviewBus, orderedIds) {
        overviewBus?.commands?.collect { command ->
            when (command) {
                OverviewCommand.SELECT_ALL -> selection = selection.selectAll(orderedIds)
                OverviewCommand.DELETE_SELECTED -> deleteSelectedForever()
                OverviewCommand.FOCUS_SEARCH -> Unit
            }
        }
    }

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(TestTags.NAV_DELETED)
                .overviewKeyboardShortcuts(
                    hasSelection = selection.isActive,
                    onSelectAll = { selection = selection.selectAll(orderedIds) },
                    onDeleteSelected = { deleteSelectedForever() },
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
                        PlatformTooltip(text = stringResource(Res.string.restore)) {
                            IconButton(
                                onClick = {
                                    val ids = selection.selectedIds.toLongArray()
                                    selection = selection.clear()
                                    scope.launch(Dispatchers.IO) { noteDao.move(ids, Folder.NOTES) }
                                },
                                modifier =
                                    Modifier.testTag(TestTags.RESTORE_SELECTED_BUTTON)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    Icons.Default.Restore,
                                    contentDescription = stringResource(Res.string.restore),
                                )
                            }
                        }
                        PlatformTooltip(text = stringResource(Res.string.delete_forever)) {
                            IconButton(
                                onClick = { deleteSelectedForever() },
                                modifier =
                                    Modifier.testTag(TestTags.DELETE_NOTE_BUTTON)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    Icons.Default.DeleteForever,
                                    contentDescription = stringResource(Res.string.delete_forever),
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
                            stringResource(Res.string.deleted),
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
                        PlatformTooltip(text = stringResource(Res.string.delete_all)) {
                            IconButton(
                                onClick = { activeDialog = DeletedDialogState.ConfirmDeleteAll },
                                modifier =
                                    Modifier.padding(end = 8.dp)
                                        .testTag(TestTags.DELETE_ALL_BUTTON)
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    Icons.Default.DeleteForever,
                                    contentDescription = stringResource(Res.string.delete_all),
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
                items = notes,
                isGrid = localIsGrid,
                imageRoot = imageRoot,
                selectedNoteIds = selection.selectedIds,
                displayConfig = displayConfig,
                backgroundDrawable = Res.drawable.delete,
                emptyStateText = stringResource(Res.string.no_deleted_notes),
                onNoteClick = { note, _ ->
                    if (selection.isActive) {
                        selection = selection.toggle(note.id)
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
                        onRestore = {
                            scope.launch(Dispatchers.IO) {
                                noteDao.move(longArrayOf(note.id), Folder.NOTES)
                            }
                        },
                        onDeleteForever = { permanentlyDeleteNotes(listOf(note)) },
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )

            when (activeDialog) {
                is DeletedDialogState.ConfirmDeleteAll -> {
                    ConfirmDialog(
                        message = stringResource(Res.string.delete_all_notes),
                        positiveButtonText = stringResource(Res.string.delete),
                        onDismissRequest = { activeDialog = null },
                        onConfirm = {
                            permanentlyDeleteNotes(notes)
                            activeDialog = null
                        },
                    )
                }
                null -> Unit
            }
        }
    }
}
