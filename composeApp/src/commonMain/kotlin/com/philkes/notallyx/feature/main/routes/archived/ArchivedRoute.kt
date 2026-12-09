package com.philkes.notallyx.feature.main.routes.archived

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.philkes.notallyx.Res
import com.philkes.notallyx.archived
import com.philkes.notallyx.back
import com.philkes.notallyx.cancel
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.delete
import com.philkes.notallyx.unarchive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedRoute(
    noteDao: BaseNoteDao,
    onOpenNote: (Long) -> Unit,
    onOpenList: (Long) -> Unit,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    onBack: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val notes by noteDao.getByFolder(Folder.ARCHIVED).collectAsState(initial = emptyList())
    var selectedNoteIds by remember { mutableStateOf(setOf<Long>()) }

    val state =
        remember(notes, selectedNoteIds, displayConfig) {
            ArchivedUiState(
                items = notes,
                isGrid = true,
                selectedIds = selectedNoteIds,
                displayConfig = displayConfig,
            )
        }

    Scaffold(
        modifier = modifier.fillMaxSize().testTag(TestTags.NAV_ARCHIVED),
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
                            modifier = Modifier.testTag(TestTags.UNARCHIVE_SELECTED_BUTTON),
                        ) {
                            Icon(
                                Icons.Default.Unarchive,
                                contentDescription = stringResource(Res.string.unarchive),
                            )
                        }
                        IconButton(
                            onClick = {
                                val ids = selectedNoteIds.toLongArray()
                                selectedNoteIds = emptySet()
                                scope.launch(Dispatchers.IO) { noteDao.move(ids, Folder.DELETED) }
                            },
                            modifier = Modifier.testTag(TestTags.DELETE_NOTE_BUTTON),
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(Res.string.delete),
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
                            stringResource(Res.string.archived),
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
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ArchivedScreen(
                state = state,
                onAction = { action ->
                    when (action) {
                        is ArchivedAction.NoteClicked -> {
                            if (selectedNoteIds.isNotEmpty()) {
                                selectedNoteIds =
                                    if (selectedNoteIds.contains(action.note.id)) {
                                        selectedNoteIds - action.note.id
                                    } else {
                                        selectedNoteIds + action.note.id
                                    }
                            } else if (action.note.type == Type.LIST) {
                                onOpenList(action.note.id)
                            } else {
                                onOpenNote(action.note.id)
                            }
                        }
                        is ArchivedAction.NoteLongClicked -> {
                            selectedNoteIds =
                                if (selectedNoteIds.contains(action.note.id)) {
                                    selectedNoteIds - action.note.id
                                } else {
                                    selectedNoteIds + action.note.id
                                }
                        }
                        is ArchivedAction.ReminderClicked -> {}
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
