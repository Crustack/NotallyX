package com.philkes.notallyx.feature.main.routes.deleted

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.delete_all
import com.philkes.notallyx.delete_forever
import com.philkes.notallyx.deleted
import com.philkes.notallyx.restore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeletedRoute(
    noteDao: BaseNoteDao,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    onBack: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val notes by noteDao.getByFolder(Folder.DELETED).collectAsState(initial = emptyList())
    var selectedNoteIds by remember { mutableStateOf(setOf<Long>()) }
    var activeDialog by remember { mutableStateOf<DeletedDialogState?>(null) }

    val state =
        remember(notes, selectedNoteIds, activeDialog, displayConfig) {
            DeletedUiState(
                items = notes,
                isGrid = true,
                selectedIds = selectedNoteIds,
                displayConfig = displayConfig,
                activeDialog = activeDialog,
            )
        }

    Scaffold(
        modifier = modifier.fillMaxSize().testTag(TestTags.NAV_DELETED),
        topBar = {
            if (selectedNoteIds.isNotEmpty()) {
                TopAppBar(
                    title = { Text("${selectedNoteIds.size}") },
                    navigationIcon = {
                        IconButton(onClick = { selectedNoteIds = emptySet() }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(Res.string.cancel),
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val ids = selectedNoteIds.toLongArray()
                                selectedNoteIds = emptySet()
                                scope.launch(Dispatchers.IO) { noteDao.move(ids, Folder.NOTES) }
                            },
                            modifier = Modifier.testTag(TestTags.RESTORE_SELECTED_BUTTON),
                        ) {
                            Icon(
                                Icons.Default.Restore,
                                contentDescription = stringResource(Res.string.restore),
                            )
                        }
                        IconButton(
                            onClick = {
                                val ids = selectedNoteIds.toLongArray()
                                selectedNoteIds = emptySet()
                                scope.launch(Dispatchers.IO) { noteDao.delete(ids) }
                            },
                            modifier = Modifier.testTag(TestTags.DELETE_NOTE_BUTTON),
                        ) {
                            Icon(
                                Icons.Default.DeleteForever,
                                contentDescription = stringResource(Res.string.delete_forever),
                            )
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
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.back),
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { activeDialog = DeletedDialogState.ConfirmDeleteAll },
                            modifier =
                                Modifier.padding(end = 8.dp).testTag(TestTags.DELETE_ALL_BUTTON),
                        ) {
                            Icon(
                                Icons.Default.DeleteForever,
                                contentDescription = stringResource(Res.string.delete_all),
                            )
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
            DeletedScreen(
                state = state,
                onAction = { action ->
                    when (action) {
                        is DeletedAction.DismissDialog -> activeDialog = null
                        is DeletedAction.RequestDeleteAll ->
                            activeDialog = DeletedDialogState.ConfirmDeleteAll
                        is DeletedAction.ConfirmDeleteAll -> {
                            scope.launch(Dispatchers.IO) { notes.forEach { noteDao.delete(it.id) } }
                            activeDialog = null
                        }
                        is DeletedAction.NoteClicked -> {
                            if (selectedNoteIds.isNotEmpty()) {
                                selectedNoteIds =
                                    if (selectedNoteIds.contains(action.note.id)) {
                                        selectedNoteIds - action.note.id
                                    } else {
                                        selectedNoteIds + action.note.id
                                    }
                            }
                        }
                        is DeletedAction.NoteLongClicked -> {
                            selectedNoteIds =
                                if (selectedNoteIds.contains(action.note.id)) {
                                    selectedNoteIds - action.note.id
                                } else {
                                    selectedNoteIds + action.note.id
                                }
                        }
                        is DeletedAction.ReminderClicked -> {}
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
