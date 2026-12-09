package com.philkes.notallyx.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.philkes.notallyx.core.platform.FileStorage
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.preference.EditListAction as PrefEditListAction
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.dao.LabelDao
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.toHtml
import com.philkes.notallyx.data.model.extensions.toJson
import com.philkes.notallyx.data.model.extensions.toMarkdown
import com.philkes.notallyx.data.model.extensions.toTxt
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.feature.editor.screens.EditListScreen
import com.philkes.notallyx.feature.editor.screens.EditNotePreferences
import com.philkes.notallyx.feature.editor.screens.SearchState
import com.philkes.notallyx.feature.editor.screens.countChecklistMatches
import com.philkes.notallyx.feature.migration.ExportMimeType
import com.philkes.notallyx.feature.migration.backup.PdfExporter
import com.philkes.notallyx.navigation.NotallyNavKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EditListRoute(
    noteId: Long,
    noteDao: BaseNoteDao,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    labelDao: LabelDao? = null,
    pdfExporter: PdfExporter? = null,
    filePicker: FilePicker? = null,
    fileStorage: FileStorage? = null,
) {
    val scope = rememberCoroutineScope()
    var existingNote by remember(noteId) { mutableStateOf<BaseNote?>(null) }
    var title by remember(noteId) { mutableStateOf("") }
    val items = remember(noteId) { mutableStateListOf<ListItem>() }
    var color by remember(noteId) { mutableStateOf(BaseNote.COLOR_DEFAULT) }
    var pinned by remember(noteId) { mutableStateOf(false) }
    var labels by remember(noteId) { mutableStateOf(emptyList<String>()) }
    var activeDialog by remember(noteId) { mutableStateOf<EditorDialogState?>(null) }
    var activeBottomSheet by remember(noteId) { mutableStateOf<EditorBottomSheetState?>(null) }
    var skipAutoSaveOnDispose by remember(noteId) { mutableStateOf(false) }

    val undoStack = remember(noteId) { mutableStateListOf<List<ListItem>>() }
    val redoStack = remember(noteId) { mutableStateListOf<List<ListItem>>() }
    var searchState by remember(noteId) { mutableStateOf(SearchState()) }

    fun recordUndo() {
        undoStack.add(items.toList())
        redoStack.clear()
    }

    LaunchedEffect(noteId) {
        if (noteId > 0L) {
            val note = noteDao.get(noteId)
            if (note != null) {
                existingNote = note
                title = note.title
                color = note.color
                pinned = note.pinned
                labels = note.labels
                items.clear()
                val loadedItems =
                    note.items.mapIndexed { index, item ->
                        if (item.id < 0) item.copy(id = index) else item
                    }
                items.addAll(loadedItems)
            }
        }
    }

    fun buildListToSave(): BaseNote? {
        if (title.isBlank() && items.isEmpty()) return null
        val now = System.currentTimeMillis()
        return existingNote?.copy(
            title = title,
            items = items.toList(),
            color = color,
            pinned = pinned,
            labels = labels,
            modifiedTimestamp = now,
        )
            ?: BaseNote(
                id = if (noteId > 0L) noteId else 0L,
                type = Type.LIST,
                folder = Folder.NOTES,
                color = color,
                title = title,
                pinned = pinned,
                timestamp = now,
                modifiedTimestamp = now,
                labels = labels,
                body = "",
                spans = emptyList(),
                items = items.toList(),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )
    }

    suspend fun saveListSuspend() {
        val noteToSave = buildListToSave() ?: return
        val insertedId = withContext(Dispatchers.IO) { noteDao.insertSafe(noteToSave) }
        if (existingNote == null && insertedId > 0L) {
            existingNote = noteToSave.copy(id = insertedId)
        }
    }

    val latestBuildList by rememberUpdatedState(::buildListToSave)
    val latestSkipDispose by rememberUpdatedState(skipAutoSaveOnDispose)
    DisposableEffect(noteId) {
        onDispose {
            if (!latestSkipDispose) {
                val noteToSave = latestBuildList()
                if (noteToSave != null) {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        runCatching { noteDao.insertSafe(noteToSave) }
                    }
                }
            }
        }
    }

    val preferences =
        remember(noteId) {
            val topActions =
                if (noteId > 0L) {
                    listOf(
                        EditAction.SEARCH,
                        EditAction.CHANGE_COLOR,
                        EditAction.DELETE,
                        EditAction.PIN,
                    )
                } else {
                    listOf(
                        EditAction.SEARCH,
                        EditAction.CHANGE_COLOR,
                        EditAction.PIN,
                    )
                }
            EditNotePreferences(topActions = topActions)
        }

    val uncheckedItems = items.filter { !it.checked }
    val checkedItems = items.filter { it.checked }

    val uiState =
        EditListUiState(
            title = title,
            items = uncheckedItems,
            checkedItems = checkedItems,
            color = color,
            pinned = pinned,
            labels = labels,
            folder = existingNote?.folder ?: Folder.NOTES,
            type = Type.LIST,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            searchState = searchState,
            preferences = preferences,
            activeDialog = activeDialog,
            activeBottomSheet = activeBottomSheet,
        )

    EditListScreen(
        state = uiState,
        onAction = { action ->
            when (action) {
                is EditListAction.TitleChanged -> {
                    title = action.title
                }
                is EditListAction.AddItemClicked -> {
                    recordUndo()
                    val nextId = (items.maxOfOrNull { it.id } ?: -1) + 1
                    items.add(
                        ListItem(
                            id = nextId,
                            body = "",
                            checked = false,
                            isChild = false,
                            order = items.size,
                            children = mutableListOf(),
                        )
                    )
                }
                is EditListAction.ItemTextChanged -> {
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index != -1 && items[index].body != action.newText) {
                        recordUndo()
                        items[index] = items[index].copy(body = action.newText)
                    }
                }
                is EditListAction.ItemChecked -> {
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index != -1) {
                        recordUndo()
                        items[index] = items[index].copy(checked = action.checked)
                    }
                }
                is EditListAction.ItemDeleted -> {
                    recordUndo()
                    if (action.item.id >= 0) {
                        items.removeAll { it.id == action.item.id }
                    } else {
                        val index = items.indexOfFirst { it.body == action.item.body }
                        if (index != -1) items.removeAt(index)
                    }
                }
                is EditListAction.ItemSwipeRight -> {
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index > 0) {
                        recordUndo()
                        items[index] = items[index].copy(isChild = true)
                    }
                }
                is EditListAction.ItemSwipeLeft -> {
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index != -1) {
                        recordUndo()
                        items[index] = items[index].copy(isChild = false)
                    }
                }
                is EditListAction.ItemMove -> {
                    if (action.fromIndex in items.indices && action.toIndex in items.indices) {
                        recordUndo()
                        val moved = items.removeAt(action.fromIndex)
                        items.add(action.toIndex, moved)
                        items.forEachIndexed { idx, itm -> items[idx] = itm.copy(order = idx) }
                    }
                }
                is EditListAction.Undo -> {
                    if (undoStack.isNotEmpty()) {
                        redoStack.add(items.toList())
                        val prev = undoStack.removeAt(undoStack.lastIndex)
                        items.clear()
                        items.addAll(prev)
                    }
                }
                is EditListAction.Redo -> {
                    if (redoStack.isNotEmpty()) {
                        undoStack.add(items.toList())
                        val next = redoStack.removeAt(redoStack.lastIndex)
                        items.clear()
                        items.addAll(next)
                    }
                }
                is EditListAction.MoreOptionsClicked -> {
                    activeBottomSheet =
                        EditorBottomSheetState.MoreList(
                            topActions = preferences.topActions,
                            bottomAction = preferences.bottomAction,
                        )
                }
                is EditListAction.ListActionClicked -> {
                    when (action.action) {
                        PrefEditListAction.CHECK_ALL -> {
                            recordUndo()
                            val updated = items.map { it.copy(checked = true) }
                            items.clear()
                            items.addAll(updated)
                            activeBottomSheet = null
                        }
                        PrefEditListAction.UNCHECK_ALL -> {
                            recordUndo()
                            val updated = items.map {
                                it.copy(checked = false, checkedTimestamp = null)
                            }
                            items.clear()
                            items.addAll(updated)
                            activeBottomSheet = null
                        }
                        PrefEditListAction.DELETE_CHECKED -> {
                            recordUndo()
                            items.removeAll { it.checked }
                            activeBottomSheet = null
                        }
                    }
                }
                is EditListAction.SearchQueryChanged -> {
                    val count = countChecklistMatches(items, action.query)
                    searchState =
                        SearchState(
                            isActive = true,
                            query = action.query,
                            resultsCount = count,
                            resultPos = 0,
                            scrollTrigger = searchState.scrollTrigger + 1,
                        )
                }
                is EditListAction.NextSearchResult -> {
                    if (searchState.resultsCount > 0) {
                        val nextPos = (searchState.resultPos + 1) % searchState.resultsCount
                        searchState =
                            searchState.copy(
                                resultPos = nextPos,
                                scrollTrigger = searchState.scrollTrigger + 1,
                            )
                    }
                }
                is EditListAction.PrevSearchResult -> {
                    if (searchState.resultsCount > 0) {
                        val prevPos =
                            if (searchState.resultPos <= 0) searchState.resultsCount - 1
                            else searchState.resultPos - 1
                        searchState =
                            searchState.copy(
                                resultPos = prevPos,
                                scrollTrigger = searchState.scrollTrigger + 1,
                            )
                    }
                }
                is EditListAction.CloseSearch -> {
                    searchState = SearchState(isActive = false)
                }
                is EditListAction.ActionClicked -> {
                    activeBottomSheet = null
                    when (action.action) {
                        EditAction.SEARCH -> {
                            searchState =
                                SearchState(
                                    isActive = !searchState.isActive,
                                    query = "",
                                    resultsCount = 0,
                                    resultPos = 0,
                                    scrollTrigger = searchState.scrollTrigger + 1,
                                )
                        }
                        EditAction.EXPORT -> {
                            activeBottomSheet =
                                EditorBottomSheetState.Export(
                                    onExport = { mimeType ->
                                        activeBottomSheet = null
                                        scope.launch {
                                            val noteToExport = buildListToSave() ?: return@launch
                                            val defaultName =
                                                "${noteToExport.title.ifBlank { "list" }}.${mimeType.fileExtension}"
                                            val targetUri =
                                                filePicker?.createDocument(
                                                    defaultName,
                                                    mimeType.mimeType,
                                                ) ?: return@launch
                                            withContext(Dispatchers.IO) {
                                                when (mimeType) {
                                                    ExportMimeType.PDF -> {
                                                        pdfExporter?.exportHtmlToPdf(
                                                            noteToExport.toHtml(
                                                                showDateCreated = true,
                                                                imagesRootFolder = null,
                                                            ),
                                                            targetUri,
                                                        )
                                                    }
                                                    ExportMimeType.TXT ->
                                                        fileStorage
                                                            ?.openOutputStream(targetUri)
                                                            ?.bufferedWriter()
                                                            ?.use { it.write(noteToExport.toTxt()) }
                                                    ExportMimeType.MD ->
                                                        fileStorage
                                                            ?.openOutputStream(targetUri)
                                                            ?.bufferedWriter()
                                                            ?.use {
                                                                it.write(noteToExport.toMarkdown())
                                                            }
                                                    ExportMimeType.HTML ->
                                                        fileStorage
                                                            ?.openOutputStream(targetUri)
                                                            ?.bufferedWriter()
                                                            ?.use {
                                                                it.write(
                                                                    noteToExport.toHtml(
                                                                        showDateCreated = true,
                                                                        imagesRootFolder = null,
                                                                    )
                                                                )
                                                            }
                                                    ExportMimeType.JSON ->
                                                        fileStorage
                                                            ?.openOutputStream(targetUri)
                                                            ?.bufferedWriter()
                                                            ?.use {
                                                                it.write(noteToExport.toJson())
                                                            }
                                                }
                                            }
                                        }
                                    }
                                )
                        }
                        EditAction.PIN -> pinned = !pinned
                        EditAction.LABELS -> {
                            scope.launch {
                                val allLabels =
                                    if (labelDao != null) {
                                        withContext(Dispatchers.IO) {
                                            labelDao.getAll().first().map { it.value }
                                        }
                                    } else {
                                        labels
                                    }
                                activeDialog =
                                    EditorDialogState.SelectLabels(
                                        allLabels = allLabels,
                                        selectedLabels = labels,
                                        onConfirm = { selected -> labels = selected },
                                    )
                            }
                        }
                        EditAction.CONVERT -> {
                            val markdown =
                                items.joinToString("\n") { item ->
                                    val prefix = if (item.isChild) "    " else ""
                                    val check = if (item.checked) "x" else " "
                                    "$prefix- [$check] ${item.body}"
                                }
                            val now = System.currentTimeMillis()
                            skipAutoSaveOnDispose = true
                            scope.launch {
                                val convertedNote =
                                    existingNote?.copy(
                                        type = Type.NOTE,
                                        title = title,
                                        body = markdown,
                                        items = emptyList(),
                                        color = color,
                                        pinned = pinned,
                                        labels = labels,
                                        modifiedTimestamp = now,
                                    )
                                        ?: BaseNote(
                                            id = if (noteId > 0L) noteId else 0L,
                                            type = Type.NOTE,
                                            folder = Folder.NOTES,
                                            color = color,
                                            title = title,
                                            pinned = pinned,
                                            timestamp = now,
                                            modifiedTimestamp = now,
                                            labels = labels,
                                            body = markdown,
                                            spans = emptyList(),
                                            items = emptyList(),
                                            images = emptyList(),
                                            files = emptyList(),
                                            audios = emptyList(),
                                            reminders = emptyList(),
                                            viewMode = NoteViewMode.EDIT,
                                            isPinnedToStatus = false,
                                        )
                                withContext(Dispatchers.IO) { noteDao.insertSafe(convertedNote) }
                                onBack()
                            }
                        }
                        EditAction.CHANGE_COLOR -> {
                            activeDialog =
                                EditorDialogState.ColorPicker(
                                    currentColor = color,
                                    colors =
                                        setOf(
                                            BaseNote.COLOR_DEFAULT,
                                            com.philkes.notallyx.data.model.Color.CORAL
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.ORANGE
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.SAND
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.MINT
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.SAGE
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.FOG
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.STORM
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.DUSK
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.BLOSSOM
                                                .toColorString(),
                                            com.philkes.notallyx.data.model.Color.CLAY
                                                .toColorString(),
                                        ),
                                    onColorSelected = { selectedColor -> color = selectedColor },
                                )
                        }
                        EditAction.DELETE -> {
                            val targetId = existingNote?.id ?: noteId
                            if (existingNote?.folder == Folder.DELETED) {
                                activeDialog =
                                    EditorDialogState.DeleteForeverConfirm(
                                        onConfirm = {
                                            skipAutoSaveOnDispose = true
                                            scope.launch {
                                                if (targetId > 0L) {
                                                    withContext(Dispatchers.IO) {
                                                        noteDao.delete(targetId)
                                                    }
                                                }
                                                onBack()
                                            }
                                        }
                                    )
                            } else {
                                skipAutoSaveOnDispose = true
                                scope.launch {
                                    if (targetId > 0L) {
                                        withContext(Dispatchers.IO) {
                                            noteDao.move(longArrayOf(targetId), Folder.DELETED)
                                        }
                                    }
                                    onBack()
                                }
                            }
                        }
                        EditAction.DELETE_FOREVER -> {
                            val targetId = existingNote?.id ?: noteId
                            activeDialog =
                                EditorDialogState.DeleteForeverConfirm(
                                    onConfirm = {
                                        skipAutoSaveOnDispose = true
                                        scope.launch {
                                            if (targetId > 0L) {
                                                withContext(Dispatchers.IO) {
                                                    noteDao.delete(targetId)
                                                }
                                            }
                                            onBack()
                                        }
                                    }
                                )
                        }
                        else -> {}
                    }
                }
                is EditListAction.DismissDialog -> {
                    activeDialog = null
                }
                is EditListAction.DismissBottomSheet -> {
                    activeBottomSheet = null
                }
                is EditListAction.BackClicked -> {
                    skipAutoSaveOnDispose = true
                    scope.launch {
                        saveListSuspend()
                        onBack()
                    }
                }
                else -> {}
            }
        },
        modifier = modifier,
    )
}

@Composable
fun EditListRoute(
    key: NotallyNavKey.EditList,
    noteDao: BaseNoteDao,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    labelDao: LabelDao? = null,
    pdfExporter: PdfExporter? = null,
    filePicker: FilePicker? = null,
    fileStorage: FileStorage? = null,
) =
    EditListRoute(
        noteId = key.noteId ?: 0L,
        noteDao = noteDao,
        onBack = onBack,
        modifier = modifier,
        labelDao = labelDao,
        pdfExporter = pdfExporter,
        filePicker = filePicker,
        fileStorage = fileStorage,
    )
