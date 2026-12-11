package com.philkes.notallyx.feature.main.routes.picknote

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.back
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.feature.main.routes.NotesGridScreen
import com.philkes.notallyx.search
import com.philkes.notallyx.select_note
import java.io.File
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickNoteScreen(
    notes: List<BaseNote>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onNoteClicked: (BaseNote) -> Unit,
    onBackClicked: () -> Unit,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    imageRoot: File? = null,
) {
    Scaffold(
        modifier = modifier.fillMaxSize().testTag(TestTags.PICK_NOTE_SCREEN),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.select_note)) },
                navigationIcon = {
                    IconButton(onClick = onBackClicked) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(stringResource(Res.string.search)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon =
                    if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = null)
                            }
                        }
                    } else null,
                singleLine = true,
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag(TestTags.PICK_NOTE_SEARCH_INPUT),
            )
            Box(modifier = Modifier.fillMaxSize().weight(1f)) {
                NotesGridScreen(
                    items = notes,
                    isGrid = false,
                    imageRoot = imageRoot,
                    displayConfig = displayConfig,
                    showSearchBar = false,
                    onNoteClick = { note, _ -> onNoteClicked(note) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
fun CommonPickNoteRoute(
    excludeNoteId: Long?,
    noteDao: BaseNoteDao,
    onNotePicked: (BaseNote) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    imageRoot: File? = null,
) {
    val activeNotes by noteDao.getByFolder(Folder.NOTES).collectAsState(initial = emptyList())
    val archivedNotes by noteDao.getByFolder(Folder.ARCHIVED).collectAsState(initial = emptyList())
    var searchQuery by remember { mutableStateOf("") }

    val filteredNotes =
        remember(activeNotes, archivedNotes, excludeNoteId, searchQuery) {
            (activeNotes + archivedNotes)
                .filter { note -> excludeNoteId == null || note.id != excludeNoteId }
                .filter { note ->
                    if (searchQuery.isBlank()) true
                    else {
                        note.title.contains(searchQuery, ignoreCase = true) ||
                            note.body.contains(searchQuery, ignoreCase = true) ||
                            note.items.any { it.body.contains(searchQuery, ignoreCase = true) }
                    }
                }
        }

    PickNoteScreen(
        notes = filteredNotes,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        onNoteClicked = onNotePicked,
        onBackClicked = onBackClick,
        displayConfig = displayConfig,
        imageRoot = imageRoot,
        modifier = modifier,
    )
}
