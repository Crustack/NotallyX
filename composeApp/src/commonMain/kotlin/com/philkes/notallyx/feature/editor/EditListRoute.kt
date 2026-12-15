package com.philkes.notallyx.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.result.ResultEffect
import androidx.navigation3.runtime.result.ResultEventBus
import com.philkes.notallyx.Res
import com.philkes.notallyx.copied_to_clipboard
import com.philkes.notallyx.core.common.Cache
import com.philkes.notallyx.core.common.result.FileError
import com.philkes.notallyx.core.platform.FileStorage
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.preference.EditListAction as PrefEditListAction
import com.philkes.notallyx.core.preference.ListItemSort
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.core.ui.platform.ShareHandler
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.dao.LabelDao
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.FileType
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.toHtml
import com.philkes.notallyx.data.model.extensions.toJson
import com.philkes.notallyx.data.model.extensions.toMarkdown
import com.philkes.notallyx.data.model.extensions.toTxt
import com.philkes.notallyx.delete
import com.philkes.notallyx.feature.editor.bottomsheet.ActionItem
import com.philkes.notallyx.feature.editor.history.ChangeHistory
import com.philkes.notallyx.feature.editor.history.CoalescingHistoryController
import com.philkes.notallyx.feature.editor.listitem.checkItem
import com.philkes.notallyx.feature.editor.listitem.cloneList
import com.philkes.notallyx.feature.editor.listitem.initChildren
import com.philkes.notallyx.feature.editor.listitem.initOrders
import com.philkes.notallyx.feature.editor.listitem.moveWithChildren
import com.philkes.notallyx.feature.editor.listitem.removeWithChildren
import com.philkes.notallyx.feature.editor.screens.EditListScreen
import com.philkes.notallyx.feature.editor.screens.EditNotePreferences
import com.philkes.notallyx.feature.editor.screens.SearchState
import com.philkes.notallyx.feature.editor.screens.countChecklistMatches
import com.philkes.notallyx.feature.migration.ExportMimeType
import com.philkes.notallyx.feature.migration.backup.PdfExporter
import com.philkes.notallyx.feature.settings.PreferencesUiModel
import com.philkes.notallyx.missing_attachment_file
import com.philkes.notallyx.navigation.AudioDeletedResult
import com.philkes.notallyx.navigation.ImagesDeletedResult
import com.philkes.notallyx.navigation.NotallyNavKey
import com.philkes.notallyx.navigation.RemindersUpdatedResult
import com.philkes.notallyx.note_duplicated
import com.philkes.notallyx.open_externally
import com.philkes.notallyx.save
import com.philkes.notallyx.save_to_device
import com.philkes.notallyx.saved
import com.philkes.notallyx.swap_action
import com.philkes.notallyx.text_file
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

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
    pathProvider: PathProvider? = null,
    attachmentStorageHelper: AttachmentStorageHelper? = null,
    shareHandler: ShareHandler? = null,
    userPreferences: PreferencesUiModel = PreferencesUiModel(),
    onUpdatePreferences: (((PreferencesUiModel) -> PreferencesUiModel) -> Unit)? = null,
    onOpenViewImage: ((noteId: Long, initialIndex: Int) -> Unit)? = null,
    onOpenPlayAudio: ((Audio) -> Unit)? = null,
    onOpenReminders: ((noteId: Long) -> Unit)? = null,
    onRegisterFlush: ((() -> Unit) -> () -> Unit)? = null,
    decodeImageDimensions: ((File) -> Pair<Int, Int>?)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    resultEventBus: ResultEventBus? = null,
) {
    val scope = rememberCoroutineScope()
    val initialCachedNote =
        remember(noteId) { if (noteId > 0L) Cache.consumePending(noteId) else null }
    var existingNote by remember(noteId) { mutableStateOf(initialCachedNote) }
    var isLoaded by remember(noteId) { mutableStateOf(noteId <= 0L || initialCachedNote != null) }
    var title by remember(noteId) { mutableStateOf(initialCachedNote?.title ?: "") }
    val items =
        remember(noteId) {
            mutableStateListOf<ListItem>().apply {
                if (initialCachedNote != null && initialCachedNote.items.isNotEmpty()) {
                    val loadedItems =
                        initialCachedNote.items
                            .mapIndexed { index, item ->
                                if (item.id < 0) item.copy(id = index) else item
                            }
                            .cloneList()
                    initOrders(loadedItems)
                    initChildren(loadedItems)
                    addAll(loadedItems)
                }
            }
        }
    var color by
        remember(noteId) {
            mutableStateOf(initialCachedNote?.color ?: userPreferences.defaultNoteColor)
        }
    var pinned by remember(noteId) { mutableStateOf(initialCachedNote?.pinned ?: false) }
    var viewMode by
        remember(noteId) {
            mutableStateOf(
                if (initialCachedNote != null) {
                    EditorRouteHelpers.resolveInitialViewMode(
                        initialCachedNote,
                        userPreferences.defaultListNoteViewMode,
                    )
                } else {
                    NoteViewMode.EDIT
                }
            )
        }
    var labels by remember(noteId) { mutableStateOf(initialCachedNote?.labels ?: emptyList()) }
    var images by remember(noteId) { mutableStateOf(initialCachedNote?.images ?: emptyList()) }
    var files by remember(noteId) { mutableStateOf(initialCachedNote?.files ?: emptyList()) }
    var audios by remember(noteId) { mutableStateOf(initialCachedNote?.audios ?: emptyList()) }
    var reminders by
        remember(noteId) { mutableStateOf(initialCachedNote?.reminders ?: emptyList()) }
    var activeDialog by remember(noteId) { mutableStateOf<EditorDialogState?>(null) }
    var activeBottomSheet by remember(noteId) { mutableStateOf<EditorBottomSheetState?>(null) }
    var skipAutoSaveOnDispose by remember(noteId) { mutableStateOf(false) }
    var editVersion by remember(noteId) { mutableStateOf(0) }

    val savedMsg = stringResource(Res.string.saved)
    val historyController =
        remember(noteId) {
            CoalescingHistoryController<Pair<String, List<ListItem>>>(
                history = ChangeHistory(maxSize = 500),
                coalesceWindowMs = 500L,
            ) { (restoredTitle, restoredItems) ->
                title = restoredTitle
                items.clear()
                val cloned = restoredItems.cloneList()
                initOrders(cloned)
                initChildren(cloned)
                items.addAll(cloned)
                editVersion++
            }
        }
    val canUndo by historyController.canUndo.collectAsState()
    val canRedo by historyController.canRedo.collectAsState()
    var searchState by remember(noteId) { mutableStateOf(SearchState()) }

    val copiedMsg = stringResource(Res.string.copied_to_clipboard)
    val duplicatedMsg = stringResource(Res.string.note_duplicated)
    val missingAttachmentMsg = stringResource(Res.string.missing_attachment_file)
    val swapActionTitle = stringResource(Res.string.swap_action)

    val imagesRoot =
        remember(pathProvider) {
            pathProvider?.getMediaDirectory(AttachmentStorageHelper.SUBFOLDER_IMAGES)
        }
    val filesRoot =
        remember(pathProvider) {
            pathProvider?.getMediaDirectory(AttachmentStorageHelper.SUBFOLDER_FILES)
        }

    fun applyListMutation(
        coalescingKey: String? = null,
        breakBoundary: Boolean = true,
        mutate: (MutableList<ListItem>) -> Unit,
    ) {
        val before = items.cloneList()
        val working = items.cloneList()
        mutate(working)
        initOrders(working)
        initChildren(working)
        historyController.record(
            before = title to before,
            after = title to working.cloneList(),
            coalescingKey = coalescingKey,
            breakBoundary = breakBoundary,
        )
        items.clear()
        items.addAll(working)
        editVersion++
    }

    LaunchedEffect(noteId) {
        if (noteId > 0L && initialCachedNote == null) {
            val loaded =
                withContext(Dispatchers.IO) {
                    val note = Cache.awaitPending(noteId) ?: noteDao.get(noteId)
                    note?.let { n ->
                        val preparedItems =
                            n.items
                                .mapIndexed { index, item ->
                                    if (item.id < 0) item.copy(id = index) else item
                                }
                                .cloneList()
                        initOrders(preparedItems)
                        initChildren(preparedItems)
                        n to preparedItems
                    }
                }
            if (loaded != null) {
                val (note, loadedItems) = loaded
                existingNote = note
                title = note.title
                color = note.color
                pinned = note.pinned
                viewMode =
                    EditorRouteHelpers.resolveInitialViewMode(
                        note,
                        userPreferences.defaultListNoteViewMode,
                    )
                labels = note.labels
                images = note.images
                files = note.files
                audios = note.audios
                reminders = note.reminders
                items.clear()
                items.addAll(loadedItems)
            }
            isLoaded = true
        }
    }

    fun hasContent(): Boolean =
        title.isNotBlank() ||
            items.isNotEmpty() ||
            images.isNotEmpty() ||
            files.isNotEmpty() ||
            audios.isNotEmpty() ||
            reminders.isNotEmpty()

    fun buildListToSave(): BaseNote? {
        if (!hasContent()) return null
        val now = System.currentTimeMillis()
        return existingNote?.copy(
            title = title,
            items = items.toList(),
            color = color,
            pinned = pinned,
            viewMode = viewMode,
            labels = labels,
            images = images,
            files = files,
            audios = audios,
            reminders = reminders,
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
                images = images,
                files = files,
                audios = audios,
                reminders = reminders,
                viewMode = viewMode,
                isPinnedToStatus = false,
            )
    }

    suspend fun saveListSuspend(): Long {
        val noteToSave = buildListToSave() ?: return existingNote?.id ?: noteId
        val insertedId = withContext(Dispatchers.IO) { noteDao.insertSafe(noteToSave) }
        val resolvedId = if (insertedId > 0L) insertedId else noteToSave.id
        existingNote = noteToSave.copy(id = resolvedId)
        return resolvedId
    }

    // Idle auto-save without disturbing typing or undo/redo
    val idleSeconds = userPreferences.autoSaveAfterIdleTime
    LaunchedEffect(editVersion, idleSeconds, isLoaded) {
        if (!isLoaded || editVersion == 0 || idleSeconds <= 0) return@LaunchedEffect
        delay(idleSeconds * 1000L)
        if (!skipAutoSaveOnDispose) {
            saveListSuspend()
        }
    }

    val latestBuildList by rememberUpdatedState(::buildListToSave)
    val latestSkipDispose by rememberUpdatedState(skipAutoSaveOnDispose)
    DisposableEffect(noteId, onRegisterFlush) {
        val unregister = onRegisterFlush?.invoke {
            if (!latestSkipDispose) {
                val noteToSave = latestBuildList()
                if (noteToSave != null) {
                    runBlocking(Dispatchers.IO) { runCatching { noteDao.insertSafe(noteToSave) } }
                }
            }
        }
        onDispose {
            unregister?.invoke()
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

    if (resultEventBus != null) {
        ResultEffect<ImagesDeletedResult>(resultEventBus) { result ->
            if (result.deletedImages.isNotEmpty()) {
                val removedSet = result.deletedImages.toSet()
                images = images.filterNot { it.localName in removedSet }
                editVersion++
                scope.launch {
                    saveListSuspend()
                    result.deletedImages.forEach { localName ->
                        attachmentStorageHelper?.deleteFileIfUnreferenced(
                            AttachmentStorageHelper.SUBFOLDER_IMAGES,
                            localName,
                        )
                    }
                }
            }
        }

        ResultEffect<AudioDeletedResult>(resultEventBus) { result ->
            audios = audios.filterNot { it.name == result.audioName }
            editVersion++
            scope.launch {
                saveListSuspend()
                attachmentStorageHelper?.deleteFileIfUnreferenced(
                    AttachmentStorageHelper.SUBFOLDER_AUDIOS,
                    result.audioName,
                )
            }
        }

        ResultEffect<RemindersUpdatedResult>(resultEventBus) { result ->
            val targetId = existingNote?.id ?: noteId
            if (result.noteId == targetId && targetId > 0L) {
                scope.launch {
                    val refreshed = withContext(Dispatchers.IO) { noteDao.get(targetId) }
                    if (refreshed != null) {
                        reminders = refreshed.reminders
                        existingNote = existingNote?.copy(reminders = refreshed.reminders)
                    }
                }
            }
        }
    }

    val preferences =
        remember(userPreferences, noteId) {
            EditNotePreferences(
                notesSortBy = userPreferences.notesSort.sortedBy,
                dateFormat = userPreferences.dateFormatNoteView,
                timeFormat = userPreferences.timeFormatNoteView,
                textSizeSp = userPreferences.textSizeNoteEditor,
                topActions = userPreferences.listTopActions,
                bottomAction = userPreferences.listBottomAction,
                allowRecordAudio = false,
                allowAttachAudio = attachmentStorageHelper != null && filePicker != null,
                allowPinToStatus = false,
            )
        }

    val (activeItems, checkedItems) =
        when (userPreferences.listItemSorting) {
            ListItemSort.NO_AUTO_SORT -> items.toList() to emptyList()
            ListItemSort.AUTO_SORT_BY_CHECKED ->
                items.filter { !it.checked } to items.filter { it.checked }
            ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP ->
                items.filter { !it.checked } to
                    items.filter { it.checked }.sortedBy { it.checkedTimestamp ?: Long.MAX_VALUE }
        }

    val uiState =
        EditListUiState(
            noteId = existingNote?.id ?: noteId,
            title = title,
            items = activeItems,
            checkedItems = checkedItems,
            createdTimestamp = existingNote?.timestamp,
            modifiedTimestamp = existingNote?.modifiedTimestamp,
            images = images,
            mediaRoot = imagesRoot,
            files = files,
            audios = audios,
            color = color,
            pinned = pinned,
            viewMode = viewMode,
            labels = labels,
            reminders = reminders,
            folder = existingNote?.folder ?: Folder.NOTES,
            type = Type.LIST,
            canUndo = canUndo,
            canRedo = canRedo,
            searchState = searchState,
            preferences = preferences,
            activeDialog = activeDialog,
            activeBottomSheet = activeBottomSheet,
        )

    val editorCommandBus = LocalEditorCommandBus.current
    LaunchedEffect(editorCommandBus) {
        editorCommandBus?.commands?.collect { cmd ->
            when (cmd) {
                EditorCommand.SAVE -> {
                    saveListSuspend()
                    onShowMessage?.invoke(savedMsg)
                }
                EditorCommand.UNDO -> historyController.undo()
                EditorCommand.REDO -> historyController.redo()
                EditorCommand.FIND -> searchState = SearchState(isActive = true, query = "")
                EditorCommand.EXPORT -> {
                    activeBottomSheet =
                        EditorBottomSheetState.MoreList(
                            topActions = preferences.topActions,
                            bottomAction = preferences.bottomAction,
                        )
                }
            }
        }
    }

    EditListScreen(
        state = uiState,
        onAction = { action ->
            when (action) {
                is EditListAction.TitleChanged -> {
                    val before = title
                    if (before != action.title) {
                        historyController.record(
                            before = before to items.cloneList(),
                            after = action.title to items.cloneList(),
                            coalescingKey = "title",
                            breakBoundary = action.title.lastOrNull()?.isWhitespace() == true,
                        )
                        title = action.title
                        editVersion++
                    }
                }
                is EditListAction.OpenAddSheetClicked -> {
                    activeBottomSheet = EditorBottomSheetState.Add
                }
                is EditListAction.AddItemClicked -> {
                    if (viewMode == NoteViewMode.READ_ONLY) return@EditListScreen
                    applyListMutation { working ->
                        val nextId = (working.maxOfOrNull { it.id } ?: -1) + 1
                        working.add(
                            ListItem(
                                id = nextId,
                                body = "",
                                checked = false,
                                isChild = false,
                                order = working.size,
                                children = mutableListOf(),
                            )
                        )
                    }
                }
                is EditListAction.AddItemAfter -> {
                    if (viewMode == NoteViewMode.READ_ONLY) return@EditListScreen
                    applyListMutation { working ->
                        val nextId = (working.maxOfOrNull { it.id } ?: -1) + 1
                        val idx = working.indexOfFirst {
                            if (action.item.id >= 0) it.id == action.item.id
                            else it.body == action.item.body
                        }
                        val insertIndex = if (idx >= 0) idx + 1 else working.size
                        val isChild = if (idx >= 0) working[idx].isChild else false
                        working.add(
                            insertIndex,
                            ListItem(
                                id = nextId,
                                body = "",
                                checked = false,
                                isChild = isChild,
                                order = insertIndex,
                                children = mutableListOf(),
                            ),
                        )
                    }
                }
                is EditListAction.AddImages -> {
                    activeBottomSheet = null
                    val picker = filePicker ?: return@EditListScreen
                    val helper = attachmentStorageHelper ?: return@EditListScreen
                    scope.launch {
                        val picked =
                            picker.pickMultipleFiles(
                                listOf("image/png", "image/jpeg", "image/webp", "image/gif")
                            )
                        if (picked.isEmpty()) return@launch
                        val results = helper.importImages(picked)
                        val added =
                            results
                                .filterIsInstance<AttachmentImportResult.Success<FileAttachment>>()
                                .map { it.attachment }
                        val errors =
                            results.filterIsInstance<AttachmentImportResult.Failure>().map {
                                FileError(it.fileName, it.reason, FileType.ANY)
                            }
                        if (added.isNotEmpty()) {
                            images = images + added
                            editVersion++
                            saveListSuspend()
                        }
                        if (errors.isNotEmpty()) {
                            activeDialog = EditorDialogState.FileErrors(errors)
                        }
                    }
                }
                is EditListAction.AttachFiles -> {
                    activeBottomSheet = null
                    val picker = filePicker ?: return@EditListScreen
                    val helper = attachmentStorageHelper ?: return@EditListScreen
                    scope.launch {
                        val picked = picker.pickMultipleFiles(listOf("*/*"))
                        if (picked.isEmpty()) return@launch
                        val results = helper.importFiles(picked)
                        val added =
                            results
                                .filterIsInstance<AttachmentImportResult.Success<FileAttachment>>()
                                .map { it.attachment }
                        val errors =
                            results.filterIsInstance<AttachmentImportResult.Failure>().map {
                                FileError(it.fileName, it.reason, FileType.ANY)
                            }
                        if (added.isNotEmpty()) {
                            files = files + added
                            editVersion++
                            saveListSuspend()
                        }
                        if (errors.isNotEmpty()) {
                            activeDialog = EditorDialogState.FileErrors(errors)
                        }
                    }
                }
                is EditListAction.AttachAudio -> {
                    activeBottomSheet = null
                    val picker = filePicker ?: return@EditListScreen
                    val helper = attachmentStorageHelper ?: return@EditListScreen
                    scope.launch {
                        val picked =
                            picker.pickMultipleFiles(
                                listOf("audio/mp4", "audio/mpeg", "audio/wav", "audio/*")
                            )
                        if (picked.isEmpty()) return@launch
                        val results = helper.importAudios(picked)
                        val added =
                            results.filterIsInstance<AttachmentImportResult.Success<Audio>>().map {
                                it.attachment
                            }
                        val errors =
                            results.filterIsInstance<AttachmentImportResult.Failure>().map {
                                FileError(it.fileName, it.reason, FileType.ANY)
                            }
                        if (added.isNotEmpty()) {
                            audios = audios + added
                            editVersion++
                            saveListSuspend()
                        }
                        if (errors.isNotEmpty()) {
                            activeDialog = EditorDialogState.FileErrors(errors)
                        }
                    }
                }
                is EditListAction.ImageClicked -> {
                    val idx =
                        images
                            .indexOfFirst { it.localName == action.image.localName }
                            .coerceAtLeast(0)
                    scope.launch {
                        val savedId = saveListSuspend()
                        if (savedId > 0L) {
                            onOpenViewImage?.invoke(savedId, idx)
                        }
                    }
                }
                is EditListAction.FileClicked -> {
                    val attachment = action.file
                    val localFile = filesRoot?.let { File(it, attachment.localName) }
                    if (localFile == null || !localFile.exists()) {
                        activeDialog = EditorDialogState.Error(message = missingAttachmentMsg)
                    } else {
                        activeBottomSheet =
                            EditorBottomSheetState.Custom(
                                title = attachment.originalName,
                                actions =
                                    listOf(
                                        ActionItem(
                                            labelRes = Res.string.open_externally,
                                            drawableRes = Res.drawable.text_file,
                                        ) {
                                            activeBottomSheet = null
                                            shareHandler?.openFileExternally(
                                                PlatformUri.fromFile(localFile),
                                                attachment.mimeType,
                                            )
                                        },
                                        ActionItem(
                                            labelRes = Res.string.save_to_device,
                                            drawableRes = Res.drawable.save,
                                        ) {
                                            activeBottomSheet = null
                                            scope.launch {
                                                val target =
                                                    filePicker?.createDocument(
                                                        attachment.originalName,
                                                        attachment.mimeType,
                                                    ) ?: return@launch
                                                attachmentStorageHelper?.saveAttachmentCopy(
                                                    localFile,
                                                    target,
                                                )
                                            }
                                        },
                                        ActionItem(
                                            labelRes = Res.string.delete,
                                            drawableRes = Res.drawable.delete,
                                        ) {
                                            activeBottomSheet = null
                                            files = files.filterNot {
                                                it.localName == attachment.localName
                                            }
                                            editVersion++
                                            scope.launch {
                                                saveListSuspend()
                                                attachmentStorageHelper?.deleteFileIfUnreferenced(
                                                    AttachmentStorageHelper.SUBFOLDER_FILES,
                                                    attachment.localName,
                                                )
                                            }
                                        },
                                    ),
                            )
                    }
                }
                is EditListAction.FileDelete -> {
                    files = files.filterNot { it.localName == action.file.localName }
                    editVersion++
                    scope.launch {
                        saveListSuspend()
                        attachmentStorageHelper?.deleteFileIfUnreferenced(
                            AttachmentStorageHelper.SUBFOLDER_FILES,
                            action.file.localName,
                        )
                    }
                }
                is EditListAction.AudioClicked -> {
                    scope.launch {
                        saveListSuspend()
                        onOpenPlayAudio?.invoke(action.audio)
                    }
                }
                is EditListAction.ReminderClicked -> {
                    scope.launch {
                        val savedId = saveListSuspend()
                        if (savedId > 0L) {
                            onOpenReminders?.invoke(savedId)
                        }
                    }
                }
                is EditListAction.ItemTextChanged -> {
                    if (viewMode == NoteViewMode.READ_ONLY) return@EditListScreen
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index != -1 && items[index].body != action.newText) {
                        applyListMutation(
                            coalescingKey = "item_${items[index].id}",
                            breakBoundary = action.newText.lastOrNull()?.isWhitespace() == true,
                        ) { working ->
                            working[index].body = action.newText
                        }
                    }
                }
                is EditListAction.ItemChecked -> {
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index != -1) {
                        applyListMutation { working ->
                            working.checkItem(working[index], action.checked)
                        }
                    }
                }
                is EditListAction.ItemDeleted -> {
                    if (viewMode == NoteViewMode.READ_ONLY) return@EditListScreen
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index != -1) {
                        applyListMutation { working -> working.removeWithChildren(index) }
                    }
                }
                is EditListAction.ItemSwipeRight -> {
                    if (viewMode == NoteViewMode.READ_ONLY) return@EditListScreen
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index > 0 && !items[index].isChild && items[index].children.isEmpty()) {
                        applyListMutation { working -> working[index].isChild = true }
                    }
                }
                is EditListAction.ItemSwipeLeft -> {
                    if (viewMode == NoteViewMode.READ_ONLY) return@EditListScreen
                    val index = items.indexOfFirst {
                        if (action.item.id >= 0) it.id == action.item.id
                        else it.body == action.item.body
                    }
                    if (index != -1 && items[index].isChild) {
                        applyListMutation { working -> working[index].isChild = false }
                    }
                }
                is EditListAction.ItemMove -> {
                    if (viewMode == NoteViewMode.READ_ONLY) return@EditListScreen
                    if (action.fromIndex in items.indices && action.toIndex in items.indices) {
                        applyListMutation { working ->
                            working.moveWithChildren(
                                action.fromIndex,
                                action.toIndex,
                                action.originalItem,
                            )
                        }
                    }
                }
                is EditListAction.Undo -> {
                    historyController.undo()
                }
                is EditListAction.Redo -> {
                    historyController.redo()
                }
                is EditListAction.MoreOptionsClicked -> {
                    activeBottomSheet =
                        EditorBottomSheetState.MoreList(
                            topActions = preferences.topActions,
                            bottomAction = preferences.bottomAction,
                        )
                }
                is EditListAction.ActionLongClicked -> {
                    if (onUpdatePreferences != null) {
                        val isBottom = action.action == preferences.bottomAction
                        val pinnedOthers =
                            (preferences.topActions + preferences.bottomAction).toSet() -
                                action.action
                        val candidates =
                            EditorRouteHelpers.availableDesktopListActions().filterNot {
                                it in pinnedOthers
                            }
                        activeBottomSheet =
                            EditorBottomSheetState.ActionSelection(
                                actions = candidates,
                                oldAction = action.action,
                                title = swapActionTitle,
                                onReset = {
                                    onUpdatePreferences { prefs ->
                                        prefs.copy(
                                            listTopActions = PreferencesUiModel().listTopActions,
                                            listBottomAction =
                                                PreferencesUiModel().listBottomAction,
                                        )
                                    }
                                    activeBottomSheet = null
                                },
                                onHelpClick = { shareHandler?.openUrl(DocsLinks.editActions) },
                                onActionSelected = { replacement ->
                                    onUpdatePreferences { prefs ->
                                        if (isBottom) {
                                            prefs.copy(listBottomAction = replacement)
                                        } else {
                                            val updatedTop =
                                                prefs.listTopActions.map {
                                                    if (it == action.action) replacement else it
                                                }
                                            prefs.copy(listTopActions = updatedTop)
                                        }
                                    }
                                },
                            )
                    }
                }
                is EditListAction.ListActionClicked -> {
                    when (action.action) {
                        PrefEditListAction.CHECK_ALL -> {
                            val now = System.currentTimeMillis()
                            applyListMutation { working ->
                                working.forEach {
                                    it.checked = true
                                    it.checkedTimestamp = now
                                }
                            }
                            activeBottomSheet = null
                        }
                        PrefEditListAction.UNCHECK_ALL -> {
                            applyListMutation { working ->
                                working.forEach {
                                    it.checked = false
                                    it.checkedTimestamp = null
                                }
                            }
                            activeBottomSheet = null
                        }
                        PrefEditListAction.DELETE_CHECKED -> {
                            applyListMutation { working -> working.removeAll { it.checked } }
                            activeBottomSheet = null
                        }
                    }
                }
                is EditListAction.SearchQueryChanged -> {
                    val titleMatches =
                        if (action.query.isBlank()) 0
                        else {
                            var c = 0
                            var idx = title.indexOf(action.query, ignoreCase = true)
                            while (idx != -1) {
                                c++
                                idx = title.indexOf(action.query, idx + 1, ignoreCase = true)
                            }
                            c
                        }
                    val count = titleMatches + countChecklistMatches(items, action.query)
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
                        EditAction.TOGGLE_VIEW_MODE -> {
                            viewMode =
                                if (viewMode == NoteViewMode.READ_ONLY) NoteViewMode.EDIT
                                else NoteViewMode.READ_ONLY
                            editVersion++
                        }
                        EditAction.REMINDERS -> {
                            scope.launch {
                                val savedId = saveListSuspend()
                                if (savedId > 0L) {
                                    onOpenReminders?.invoke(savedId)
                                }
                            }
                        }
                        EditAction.DUPLICATE -> {
                            scope.launch {
                                val noteToCopy = buildListToSave() ?: return@launch
                                val duplicate = NoteEditorOperations.createDuplicate(noteToCopy)
                                withContext(Dispatchers.IO) { noteDao.insert(duplicate) }
                                onShowMessage?.invoke(duplicatedMsg)
                            }
                        }
                        EditAction.SHARE -> {
                            val noteToShare = buildListToSave() ?: return@EditListScreen
                            val (shareTitle, shareBody) =
                                NoteEditorOperations.formatForShare(noteToShare)
                            shareHandler?.shareText(shareTitle, shareBody)
                            onShowMessage?.invoke(copiedMsg)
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
                                                                imagesRootFolder = imagesRoot,
                                                                decodeImageDimensions =
                                                                    decodeImageDimensions,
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
                                                                        imagesRootFolder =
                                                                            imagesRoot,
                                                                        decodeImageDimensions =
                                                                            decodeImageDimensions,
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
                        EditAction.PIN -> {
                            pinned = !pinned
                            editVersion++
                        }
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
                                        onConfirm = { selected ->
                                            labels = selected
                                            editVersion++
                                        },
                                    )
                            }
                        }
                        EditAction.CONVERT -> {
                            val listToConvert = buildListToSave() ?: return@EditListScreen
                            skipAutoSaveOnDispose = true
                            scope.launch {
                                val convertedNote =
                                    NoteEditorOperations.convertListToNote(listToConvert)
                                withContext(Dispatchers.IO) { noteDao.insertSafe(convertedNote) }
                                onBack()
                            }
                        }
                        EditAction.CHANGE_COLOR -> {
                            activeDialog =
                                EditorDialogState.ColorPicker(
                                    currentColor = color,
                                    colors =
                                        EditorRouteHelpers.buildColorPalette(
                                            userPreferences,
                                            color,
                                        ),
                                    defaultColor = userPreferences.defaultNoteColor,
                                    onColorSelected = { selectedColor ->
                                        color = selectedColor
                                        editVersion++
                                    },
                                    onColorChanged = { oldColor, newColor ->
                                        if (color.equals(oldColor, ignoreCase = true)) {
                                            color = newColor
                                            editVersion++
                                        }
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
                                        if (color.equals(colorToDelete, ignoreCase = true)) {
                                            color = replacement
                                            editVersion++
                                        }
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
                        }
                        EditAction.ARCHIVE -> {
                            val targetId = existingNote?.id ?: noteId
                            if (targetId > 0L) {
                                skipAutoSaveOnDispose = true
                                scope.launch {
                                    saveListSuspend()
                                    withContext(Dispatchers.IO) {
                                        noteDao.move(longArrayOf(targetId), Folder.ARCHIVED)
                                    }
                                    onBack()
                                }
                            }
                        }
                        EditAction.RESTORE -> {
                            val targetId = existingNote?.id ?: noteId
                            if (targetId > 0L) {
                                skipAutoSaveOnDispose = true
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        noteDao.move(longArrayOf(targetId), Folder.NOTES)
                                    }
                                    onBack()
                                }
                            }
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
                is EditListAction.SaveRequested -> {
                    scope.launch {
                        saveListSuspend()
                        onShowMessage?.invoke(savedMsg)
                    }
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
    pathProvider: PathProvider? = null,
    attachmentStorageHelper: AttachmentStorageHelper? = null,
    shareHandler: ShareHandler? = null,
    userPreferences: PreferencesUiModel = PreferencesUiModel(),
    onUpdatePreferences: (((PreferencesUiModel) -> PreferencesUiModel) -> Unit)? = null,
    onOpenViewImage: ((noteId: Long, initialIndex: Int) -> Unit)? = null,
    onOpenPlayAudio: ((Audio) -> Unit)? = null,
    onOpenReminders: ((noteId: Long) -> Unit)? = null,
    onRegisterFlush: ((() -> Unit) -> () -> Unit)? = null,
    decodeImageDimensions: ((File) -> Pair<Int, Int>?)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    resultEventBus: ResultEventBus? = null,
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
        pathProvider = pathProvider,
        attachmentStorageHelper = attachmentStorageHelper,
        shareHandler = shareHandler,
        userPreferences = userPreferences,
        onUpdatePreferences = onUpdatePreferences,
        onOpenViewImage = onOpenViewImage,
        onOpenPlayAudio = onOpenPlayAudio,
        onOpenReminders = onOpenReminders,
        onRegisterFlush = onRegisterFlush,
        decodeImageDimensions = decodeImageDimensions,
        onShowMessage = onShowMessage,
        resultEventBus = resultEventBus,
    )
