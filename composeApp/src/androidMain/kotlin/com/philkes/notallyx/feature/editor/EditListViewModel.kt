package com.philkes.notallyx.feature.editor

import android.Manifest
import android.app.Application
import android.net.Uri
import android.view.View
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.Cache
import com.philkes.notallyx.core.common.extensions.SUBFOLDER_FILES
import com.philkes.notallyx.core.common.extensions.getUriForFile
import com.philkes.notallyx.core.common.extensions.log
import com.philkes.notallyx.core.common.extensions.resolveAttachmentFile
import com.philkes.notallyx.core.common.extensions.toReadablePath
import com.philkes.notallyx.core.common.extensions.uniqueCurrentMillis
import com.philkes.notallyx.core.common.extensions.viewFile
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.preference.EditListAction as PrefEditListAction
import com.philkes.notallyx.core.preference.ListItemSort
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.ui.extensions.broadcastNotesModified
import com.philkes.notallyx.core.ui.extensions.getQuantityString
import com.philkes.notallyx.core.ui.extensions.showSnackbar
import com.philkes.notallyx.core.ui.extensions.showToast
import com.philkes.notallyx.core.ui.platform.AndroidPermissionChecker
import com.philkes.notallyx.core.ui.platform.AppPermission
import com.philkes.notallyx.core.ui.platform.PermissionChecker
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.ColorString
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.deepCopy
import com.philkes.notallyx.data.model.extensions.toHtml
import com.philkes.notallyx.feature.editor.history.ChangeHistory
import com.philkes.notallyx.feature.editor.history.changes.ListItemBodyDeltaChange
import com.philkes.notallyx.feature.editor.history.changes.ListItemsChange
import com.philkes.notallyx.feature.editor.history.computeListItemBodyDelta
import com.philkes.notallyx.feature.editor.listitem.checkItem
import com.philkes.notallyx.feature.editor.listitem.cloneList
import com.philkes.notallyx.feature.editor.listitem.initChildren
import com.philkes.notallyx.feature.editor.listitem.initOrders
import com.philkes.notallyx.feature.editor.listitem.moveWithChildren
import com.philkes.notallyx.feature.editor.listitem.removeWithChildren
import com.philkes.notallyx.feature.editor.listitem.splitByChecked
import com.philkes.notallyx.feature.editor.screens.EditNotePreferences
import com.philkes.notallyx.feature.editor.screens.SearchState
import com.philkes.notallyx.feature.migration.ExportMimeType
import com.philkes.notallyx.feature.migration.backup.AndroidPdfExporter
import com.philkes.notallyx.feature.migration.backup.PdfExporter
import com.philkes.notallyx.feature.migration.backup.exportEncryptedPdf
import com.philkes.notallyx.feature.migration.backup.exportPlainTextFile
import com.philkes.notallyx.feature.reminder.NoOpReminderScheduler
import com.philkes.notallyx.feature.reminder.ReminderScheduler
import com.philkes.notallyx.navigation.NotallyNavKey
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext

class EditListViewModel(
    app: Application,
    preferences: NotallyXPreferences,
    private val permissionChecker: PermissionChecker = AndroidPermissionChecker(app),
    private val reminderScheduler: ReminderScheduler =
        GlobalContext.getOrNull()?.getOrNull<ReminderScheduler>() ?: NoOpReminderScheduler(),
    private val pdfExporter: PdfExporter = AndroidPdfExporter(app),
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : NoteModel(app, preferences), NoteActionHandler {

    private val changeHistory = ChangeHistory()

    private var isInitialized = false
    private var initJob: Job? = null
    private var syncVersion = 0L
    private val _syncVersion = MutableStateFlow(0L)
    private val _noteId = MutableStateFlow(0L)
    private val _isLoading = MutableStateFlow(true)
    private val _title = MutableStateFlow("")
    private val _itemsVersion = MutableStateFlow(0)
    private val _labels = MutableStateFlow<List<String>>(emptyList())
    private val _color = MutableStateFlow(color)
    private val _pinned = MutableStateFlow(false)
    private val _isPinnedToStatus = MutableStateFlow(false)
    private val _searchState = MutableStateFlow(SearchState())
    private val _topActions = MutableStateFlow(preferences.getSafeEditNoteActivityTopActions())
    private val _bottomAction = MutableStateFlow(preferences.editNoteActivityBottomAction.value)
    private val _focusFirstItem = MutableStateFlow(false)

    var selectedExportMimeType: ExportMimeType = ExportMimeType.TXT

    /** Only has an effect if an export password is set */
    var encryptExport = false

    private var autoSaveJob: Job? = null

    private val _sideEffects = Channel<EditListSideEffect>(Channel.BUFFERED)
    val sideEffects: Flow<EditListSideEffect> = _sideEffects.receiveAsFlow()

    private data class CoreListState(
        val noteId: Long,
        val title: String,
        val itemsVersion: Int,
        val labels: List<String>,
        val color: ColorString,
        val pinned: Boolean,
        val isPinnedToStatus: Boolean,
        val searchState: SearchState,
        val focusFirstItem: Boolean,
    )

    private data class MetaState(
        val topActions: List<EditAction>,
        val bottomAction: EditAction,
        val canUndo: Boolean,
        val canRedo: Boolean,
    )

    private val _uiState = MutableStateFlow(EditListUiState(isLoading = true))
    val uiState: StateFlow<EditListUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                    combine(
                        _noteId,
                        _title,
                        _itemsVersion,
                        _labels,
                        _color,
                        _pinned,
                        _isPinnedToStatus,
                        _searchState,
                        _focusFirstItem,
                    ) { args: Array<Any> ->
                        @Suppress("UNCHECKED_CAST")
                        CoreListState(
                            noteId = args[0] as Long,
                            title = args[1] as String,
                            itemsVersion = args[2] as Int,
                            labels = args[3] as List<String>,
                            color = args[4] as ColorString,
                            pinned = args[5] as Boolean,
                            isPinnedToStatus = args[6] as Boolean,
                            searchState = args[7] as SearchState,
                            focusFirstItem = args[8] as Boolean,
                        )
                    },
                    combine(
                        _topActions,
                        _bottomAction,
                        changeHistory.canUndo,
                        changeHistory.canRedo,
                    ) { top, bottom, canUndo, canRedo ->
                        MetaState(top, bottom, canUndo, canRedo)
                    },
                    combine(images, files, audios, reminders) { imgs, fls, auds, rems ->
                        listOf(imgs, fls, auds, rems)
                    },
                    combine(viewMode, activeDialog, activeBottomSheet, _isLoading, _syncVersion) {
                        vm,
                        dlg,
                        bs,
                        loading,
                        version ->
                        listOf(vm, dlg, bs, loading, version)
                    },
                ) { core, meta, attachments, dialogAndMode ->
                    @Suppress("UNCHECKED_CAST") val imgs = attachments[0] as List<FileAttachment>
                    @Suppress("UNCHECKED_CAST") val fls = attachments[1] as List<FileAttachment>
                    @Suppress("UNCHECKED_CAST") val auds = attachments[2] as List<Audio>
                    @Suppress("UNCHECKED_CAST") val rems = attachments[3] as List<Reminder>

                    val vm = dialogAndMode[0] as NoteViewMode
                    val dlg = dialogAndMode[1] as? EditorDialogState
                    val bs = dialogAndMode[2] as? EditorBottomSheetState
                    val loading = dialogAndMode[3] as Boolean
                    val version = dialogAndMode[4] as Long

                    version to
                        buildUiState(
                            noteId = core.noteId,
                            title = core.title,
                            itemsVersion = core.itemsVersion,
                            labels = core.labels,
                            color = core.color,
                            pinned = core.pinned,
                            isPinnedToStatus = core.isPinnedToStatus,
                            searchState = core.searchState,
                            focusFirstItem = core.focusFirstItem,
                            topActions = meta.topActions,
                            bottomAction = meta.bottomAction,
                            canUndo = meta.canUndo,
                            canRedo = meta.canRedo,
                            imgs = imgs,
                            fls = fls,
                            auds = auds,
                            rems = rems,
                            vm = vm,
                            dlg = dlg,
                            bs = bs,
                            loading = loading,
                        )
                }
                .collect { (version, state) ->
                    if (version == syncVersion) {
                        _uiState.value = state
                    }
                }
        }
    }

    private var cachedSplitItemsVersion: Int = -1
    private var cachedSplitSort: ListItemSort? = null
    private var cachedSplitLists: Pair<List<ListItem>, List<ListItem>> =
        Pair(emptyList(), emptyList())

    private fun getOrComputeSplitItems(
        itemsVersion: Int,
        listItemSort: ListItemSort,
    ): Pair<List<ListItem>, List<ListItem>> {
        if (cachedSplitItemsVersion == itemsVersion && cachedSplitSort == listItemSort) {
            return cachedSplitLists
        }
        val clonedItems = items.cloneList()
        val split =
            when (listItemSort) {
                ListItemSort.NO_AUTO_SORT -> {
                    Pair(clonedItems, emptyList())
                }
                ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP -> {
                    val (checked, active) = clonedItems.splitByChecked()
                    Pair(active, checked.sortedByDescending { it.checkedTimestamp ?: 0L })
                }
                else -> {
                    val (checked, active) = clonedItems.splitByChecked()
                    Pair(active, checked)
                }
            }
        cachedSplitItemsVersion = itemsVersion
        cachedSplitSort = listItemSort
        cachedSplitLists = split
        return split
    }

    private fun buildUiState(
        noteId: Long = _noteId.value,
        title: String = _title.value,
        itemsVersion: Int = _itemsVersion.value,
        labels: List<String> = _labels.value,
        color: ColorString = _color.value,
        pinned: Boolean = _pinned.value,
        isPinnedToStatus: Boolean = _isPinnedToStatus.value,
        searchState: SearchState = _searchState.value,
        focusFirstItem: Boolean = _focusFirstItem.value,
        topActions: List<EditAction> = _topActions.value,
        bottomAction: EditAction = _bottomAction.value,
        canUndo: Boolean = changeHistory.canUndo.value,
        canRedo: Boolean = changeHistory.canRedo.value,
        imgs: List<FileAttachment> = images.value,
        fls: List<FileAttachment> = files.value,
        auds: List<Audio> = audios.value,
        rems: List<Reminder> = reminders.value,
        vm: NoteViewMode = viewMode.value,
        dlg: EditorDialogState? = activeDialog.value,
        bs: EditorBottomSheetState? = activeBottomSheet.value,
        loading: Boolean = _isLoading.value,
    ): EditListUiState {
        val listItemSort = preferences.listItemSorting.value
        val (activeItemsList, checkedItemsList) = getOrComputeSplitItems(itemsVersion, listItemSort)

        val prefs =
            EditNotePreferences(
                notesSortBy = preferences.notesSorting.value.sortedBy,
                dateFormat = preferences.dateFormatNoteView.value,
                timeFormat = preferences.timeFormatNoteView.value,
                topActions = topActions,
                bottomAction = bottomAction,
            )

        return EditListUiState(
            isLoading = loading,
            noteId = noteId,
            title = title,
            items = activeItemsList,
            checkedItems = checkedItemsList,
            createdTimestamp = timestamp,
            modifiedTimestamp = modifiedTimestamp,
            images = imgs,
            mediaRoot = if (imgs.isNotEmpty()) imageRoot else null,
            files = fls,
            audios = auds,
            labels = labels,
            reminders = rems,
            pinned = pinned,
            isPinnedToStatus = isPinnedToStatus,
            viewMode = vm,
            folder = folder,
            type = type,
            color = color,
            canUndo = canUndo,
            canRedo = canRedo,
            searchState = searchState,
            focusFirstItem = focusFirstItem,
            preferences = prefs,
            activeDialog = dlg,
            activeBottomSheet = bs,
        )
    }

    private fun publishCurrentStateAtomically(loading: Boolean = false) {
        val version = ++syncVersion
        _noteId.value = id
        _title.value = title
        _labels.value = labels.toList()
        _color.value = color
        _pinned.value = pinned
        _isPinnedToStatus.value = isPinnedToStatus
        _itemsVersion.update { it + 1 }
        _isLoading.value = loading
        _syncVersion.value = version
        _uiState.value = buildUiState(loading = loading)
    }

    fun onAction(action: EditListAction) {
        when (action) {
            is EditListAction.Init -> init(action.key)
            is EditListAction.TitleChanged -> onTitleChange(action.title)
            is EditListAction.ItemTextChanged ->
                applyListItemTextChange(action.item, action.newText)
            is EditListAction.ItemChecked -> {
                applyListChange {
                    val targetItem = items.find { it.id == action.item.id } ?: action.item
                    items.checkItem(targetItem, action.checked)
                }
            }
            is EditListAction.ItemDeleted -> {
                applyListChange {
                    val targetItem = items.find { it.id == action.item.id } ?: action.item
                    items.removeWithChildren(targetItem)
                }
            }
            is EditListAction.ItemSwipeRight -> onItemSwipeRight(action.item)
            is EditListAction.ItemSwipeLeft -> onItemSwipeLeft(action.item)
            is EditListAction.ItemMove ->
                onItemMove(action.fromIndex, action.toIndex, action.originalItem)
            is EditListAction.AddItemClicked -> onAddItem()
            is EditListAction.AddItemAfter -> onAddItemAfter(action.item)
            is EditListAction.OpenAddSheetClicked -> {
                activeBottomSheet.value = EditorBottomSheetState.Add
            }
            is EditListAction.SearchQueryChanged -> onSearchQueryChange(action.query)
            is EditListAction.NextSearchResult -> onNextSearchResult()
            is EditListAction.PrevSearchResult -> onPrevSearchResult()
            is EditListAction.CloseSearch -> endSearch()
            is EditListAction.StartSearch -> {
                _searchState.update {
                    it.copy(isActive = true, query = "", resultsCount = 0, resultPos = 0)
                }
            }
            is EditListAction.Undo -> {
                if (changeHistory.canUndo.value) changeHistory.undo()
            }
            is EditListAction.Redo -> {
                if (changeHistory.canRedo.value) changeHistory.redo()
            }
            is EditListAction.ActionClicked -> handleAction(action.action)
            is EditListAction.ActionLongClicked -> {
                emitSideEffect(EditListSideEffect.OpenActionSelection(action.action))
            }
            is EditListAction.ListActionClicked -> handleListAction(action.action)
            is EditListAction.UpdateTopActions -> {
                _topActions.value = action.topActions
            }
            is EditListAction.UpdateBottomAction -> {
                _bottomAction.value = action.bottomAction
            }
            is EditListAction.MoreOptionsClicked -> {
                activeBottomSheet.value =
                    EditorBottomSheetState.MoreList(_topActions.value, _bottomAction.value)
            }
            is EditListAction.ImageClicked -> viewImage(action.image)
            is EditListAction.FileClicked -> viewFile(action.file)
            is EditListAction.FileDelete -> deleteFiles(arrayListOf(action.file))
            is EditListAction.AudioClicked -> playAudio(action.audio)
            is EditListAction.ReminderClicked -> handleAction(EditAction.REMINDERS)
            is EditListAction.BackClicked -> handleBack()
            is EditListAction.DismissDialog -> activeDialog.value = null
            is EditListAction.DismissBottomSheet -> {
                if (action.sheet == null || activeBottomSheet.value == action.sheet) {
                    activeBottomSheet.value = null
                }
            }
            is EditListAction.PinToStatus -> pinToStatus()
            is EditListAction.RecordAudio -> recordAudio()
            is EditListAction.AddImages -> addImages()
            is EditListAction.AttachFiles -> attachFiles()
            is EditListAction.AttachAudio -> attachFiles()
            is EditListAction.AddNoteLink -> addNoteLink()

            // Results
            is EditListAction.LabelsSelected -> {
                if (action.selectedLabels != labels) {
                    setLabels(action.selectedLabels)
                    _labels.value = action.selectedLabels
                    resetIdleTimer()
                }
            }
            is EditListAction.ImagesDeleted -> {
                val toDelete =
                    ArrayList(images.value.filter { it.localName in action.deletedImages })
                if (toDelete.isNotEmpty()) deleteImages(toDelete)
            }
            is EditListAction.AudioDeleted -> {
                val audio = audios.value.find { it.name == action.audioName }
                if (audio != null) deleteAudio(audio)
            }
            is EditListAction.AudioRecorded -> {
                if (action.success) addAudio()
            }
            is EditListAction.RemindersUpdated -> {
                if (id == 0L) {
                    id = action.noteId
                    _noteId.value = action.noteId
                    if (action.noteId > 0L) {
                        savedStateHandle[KEY_NOTE_ID] = action.noteId
                    }
                }
                viewModelScope.launch { refreshOriginalNote() }
            }
            is EditListAction.ImagesPicked ->
                addImages(action.uris.map { Uri.parse(it.uriString) }.toTypedArray())
            is EditListAction.FilesPicked ->
                addFiles(action.uris.map { Uri.parse(it.uriString) }.toTypedArray())
            is EditListAction.ExportFilePicked -> {
                emitSideEffect(EditListSideEffect.ExportFile(action.uri, getBaseNote()))
            }
            is EditListAction.AudioPermissionResult -> {
                if (action.granted) {
                    if (audioRoot != null) {
                        emitSideEffect(EditListSideEffect.Navigate(NotallyNavKey.RecordAudio))
                    } else {
                        emitSideEffect(
                            EditListSideEffect.ShowToast(R.string.insert_an_sd_card_audio)
                        )
                    }
                } else {
                    activeDialog.value =
                        EditorDialogState.RejectionConfirm(
                            msgResId = R.string.to_record_audio,
                            onConfirm = {
                                val intent =
                                    android.content
                                        .Intent(
                                            android.provider.Settings
                                                .ACTION_APPLICATION_DETAILS_SETTINGS
                                        )
                                        .apply { data = "package:${app.packageName}".toUri() }
                                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                app.startActivity(intent)
                            },
                        )
                }
            }
            is EditListAction.NotificationPermissionResult -> {
                if (action.granted) {
                    isPinnedToStatus = true
                    _isPinnedToStatus.value = true
                    emitSideEffect(EditListSideEffect.RefreshStatusBarPin(getBaseNote(), true))
                } else {
                    activeDialog.value =
                        EditorDialogState.RejectionConfirm(
                            msgResId = R.string.to_pin_note_status_bar,
                            onConfirm = {
                                val intent =
                                    android.content
                                        .Intent(
                                            android.provider.Settings
                                                .ACTION_APPLICATION_DETAILS_SETTINGS
                                        )
                                        .apply { data = "package:${app.packageName}".toUri() }
                                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                app.startActivity(intent)
                            },
                        )
                }
            }
            is EditListAction.ColorSelected -> {
                color = action.color
                _color.value = action.color
                resetIdleTimer()
            }
            is EditListAction.ColorChanged -> {
                viewModelScope.launch(Dispatchers.IO) {
                    database.value?.getBaseNoteDao()?.updateColor(action.oldColor, action.newColor)
                }
                if (color == action.oldColor) {
                    color = action.newColor
                    _color.value = action.newColor
                }
                if (preferences.defaultNoteColor.value == action.oldColor) {
                    preferences.defaultNoteColor.save(action.newColor)
                }
                resetIdleTimer()
            }
            is EditListAction.ColorDeleted -> {
                viewModelScope.launch(Dispatchers.IO) {
                    database.value
                        ?.getBaseNoteDao()
                        ?.updateColor(action.colorToDelete, action.newColor)
                }
                if (color == action.colorToDelete) {
                    color = action.newColor
                    _color.value = action.newColor
                }
                if (preferences.defaultNoteColor.value == action.colorToDelete) {
                    preferences.defaultNoteColor.save(BaseNote.COLOR_DEFAULT)
                }
                resetIdleTimer()
            }
            is EditListAction.SetDefaultColor -> {
                preferences.defaultNoteColor.save(action.newDefault)
            }
            is EditListAction.ExportConfirmed -> {
                selectedExportMimeType = action.mimeType
                emitSideEffect(EditListSideEffect.ExportNote(getBaseNote(), action.mimeType))
            }
            is EditListAction.SaveRequested -> {
                viewModelScope.launch { saveNote() }
            }
            is EditListAction.DeleteForeverConfirmed -> {
                viewModelScope.launch {
                    deleteBaseNote()
                    isInitialized = false
                    id = 0L
                    _noteId.value = 0L
                    emitSideEffect(EditListSideEffect.NavigateBack)
                }
            }
        }
    }

    fun showPermissionRationale(msgResId: Int, onConfirm: () -> Unit) {
        activeDialog.value = EditorDialogState.PermissionRationale(msgResId, onConfirm)
    }

    private fun emitSideEffect(effect: EditListSideEffect) {
        viewModelScope.launch { _sideEffects.send(effect) }
    }

    fun prepareForKey(key: NotallyNavKey.EditList) {
        val restoredId =
            key.noteId?.takeIf { it > 0L } ?: savedStateHandle.get<Long>(KEY_NOTE_ID) ?: 0L
        if (isInitialized) {
            if (restoredId == 0L || restoredId == id) {
                return
            }
            init(key)
            return
        }

        if (restoredId > 0L) {
            val cachedNote = Cache.consumePending(restoredId)
            if (cachedNote != null) {
                isInitialized = true
                type = Type.LIST
                changeHistory.reset()
                val version = ++syncVersion
                applyLoadedBaseNote(cachedNote)
                savedStateHandle[KEY_NOTE_ID] = id
                _noteId.value = id
                _title.value = title
                _labels.value = labels.toList()
                _color.value = color
                _pinned.value = pinned
                _isPinnedToStatus.value = isPinnedToStatus
                _itemsVersion.update { it + 1 }
                _isLoading.value = false
                _syncVersion.value = version
                _uiState.value = buildUiState(loading = false)
                return
            }
            init(key)
            return
        }

        isInitialized = true
        isNewNote = true
        type = Type.LIST
        changeHistory.reset()
        if (key.initialFolder != null) folder = key.initialFolder
        if (key.initialLabel != null) setLabels(listOf(key.initialLabel))
        if (items.isEmpty()) {
            items.add(
                ListItem(
                    body = "",
                    checked = false,
                    isChild = false,
                    order = 0,
                    children = mutableListOf(),
                    id = 0,
                )
            )
        }
        _focusFirstItem.value = true
        val initialSnapshot = getBaseNote()
        originalNote = initialSnapshot.deepCopy()
        publishCurrentStateAtomically(loading = false)

        initJob = viewModelScope.launch {
            val persisted = insertInitialBaseNote(initialSnapshot)
            _noteId.value = persisted.id
            if (persisted.id > 0L) {
                savedStateHandle[KEY_NOTE_ID] = persisted.id
            }
        }
    }

    private fun init(key: NotallyNavKey.EditList) {
        if (!isInitialized) {
            val restoredId =
                key.noteId?.takeIf { it > 0L } ?: savedStateHandle.get<Long>(KEY_NOTE_ID) ?: 0L
            if (restoredId == 0L) {
                prepareForKey(key)
                return
            }
        }
        initJob = viewModelScope.launch {
            val restoredId =
                key.noteId?.takeIf { it > 0L } ?: savedStateHandle.get<Long>(KEY_NOTE_ID) ?: 0L
            val wasInitialized = isInitialized
            if (wasInitialized) {
                if (restoredId == 0L || restoredId == id) {
                    return@launch
                }
                title = _title.value
                if (isModified() && !isEmpty()) {
                    saveNoteAndBroadcast(checkBackupOnSave = false)
                }
            }
            isInitialized = true
            if (wasInitialized || !_isLoading.value) {
                val loadingVersion = ++syncVersion
                _isLoading.value = true
                _syncVersion.value = loadingVersion
                _uiState.value = buildUiState(loading = true)
            }
            ++syncVersion
            type = Type.LIST
            changeHistory.reset()
            val loaded = setState(restoredId)
            if (!loaded) {
                isInitialized = false
                publishCurrentStateAtomically(loading = false)
                emitSideEffect(EditListSideEffect.NavigateBack)
                return@launch
            }
            if (id > 0L) {
                savedStateHandle[KEY_NOTE_ID] = id
            }
            if (isNewNote) {
                if (key.initialFolder != null) folder = key.initialFolder
                if (key.initialLabel != null) setLabels(listOf(key.initialLabel))
                if (items.isEmpty()) {
                    items.add(
                        ListItem(
                            body = "",
                            checked = false,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                            id = 0,
                        )
                    )
                }
                _focusFirstItem.value = true
            }
            publishCurrentStateAtomically(loading = false)
        }
    }

    private fun resetIdleTimer() {
        autoSaveJob?.cancel()
        val idleTime = preferences.autoSaveAfterIdleTime.value
        if (idleTime > -1) {
            autoSaveJob = viewModelScope.launch {
                delay((idleTime.toLong() * 1000).milliseconds)
                if (isModified() && !isEmpty()) {
                    saveNoteAndBroadcast(checkBackupOnSave = false)
                }
            }
        }
    }

    private fun updateModel() {
        modifiedTimestamp = System.currentTimeMillis()
        title = _title.value
    }

    suspend fun saveNoteAndBroadcast(checkBackupOnSave: Boolean = true): Long {
        updateModel()
        val noteId = saveNote(checkBackupOnSave)
        _noteId.value = noteId
        if (noteId > 0L) {
            savedStateHandle[KEY_NOTE_ID] = noteId
        }
        app.broadcastNotesModified(noteId)
        return noteId
    }

    fun saveOnBackground() {
        if (!isInitialized) return
        viewModelScope.launch {
            initJob?.join()
            if (!isInitialized) return@launch
            updateModel()
            if (!isEmpty() && isModified()) {
                saveNoteAndBroadcast(checkBackupOnSave = false)
            }
        }
    }

    fun handleBack() {
        if (activeBottomSheet.value != null) {
            activeBottomSheet.value = null
            return
        }
        if (activeDialog.value != null) {
            activeDialog.value = null
            return
        }
        viewModelScope.launch {
            initJob?.join()
            updateModel()
            if (isEmpty()) {
                deleteBaseNote(checkAutoSave = false)
            } else if (isModified()) {
                saveNoteAndBroadcast(checkBackupOnSave = true)
            } else {
                checkBackupOnSave()
            }
            isInitialized = false
            id = 0L
            _noteId.value = 0L
            savedStateHandle.remove<Long>(KEY_NOTE_ID)
            changeHistory.reset()
            emitSideEffect(EditListSideEffect.NavigateBack)
        }
    }

    fun saveOnExitIfNeeded() {
        if (!isInitialized || _isLoading.value) return
        if (initJob?.isActive == true) {
            runBlocking { initJob?.join() }
        }
        title = _title.value
        if (isModified() && !isEmpty()) {
            updateModel()
            runBlocking(Dispatchers.IO) {
                saveNote(checkBackupOnSave = false)
                app.broadcastNotesModified(id)
            }
        }
    }

    private fun onTitleChange(newTitle: String) {
        _title.value = newTitle
        title = newTitle
        resetIdleTimer()
    }

    fun applyListChange(action: () -> Unit) {
        val oldList = items.cloneList()
        action()
        initChildren(items)
        val newList = items.cloneList()
        changeHistory.push(
            ListItemsChange(
                notallyModel = this,
                oldItems = oldList,
                newItems = newList,
                onItemsUpdated = { _itemsVersion.update { it + 1 } },
            )
        )
        _itemsVersion.update { it + 1 }
        resetIdleTimer()
    }

    fun applyListItemTextChange(
        item: ListItem,
        newText: String,
        oldText: String = item.body,
    ) {
        val newBody = AnnotatedString(newText)
        val oldBody = AnnotatedString(oldText)
        if (oldBody != newBody) {
            val delta =
                computeListItemBodyDelta(
                    oldValue = oldBody,
                    newValue = newBody,
                    itemId = item.id,
                    notallyModel = this,
                    oldSelection = TextRange.Zero,
                    newSelection = TextRange.Zero,
                    onItemUpdated = { _, _ ->
                        _itemsVersion.update { it + 1 }
                        if (_searchState.value.isActive) {
                            updateSearchResults(_searchState.value.query)
                        }
                        resetIdleTimer()
                    },
                )
            if (delta != null) {
                val top = changeHistory.peek()
                if (
                    !changeHistory.canRedo.value &&
                        (top is ListItemBodyDeltaChange) &&
                        top.tryMergeWith(delta)
                ) {
                    // Merged
                } else {
                    changeHistory.push(delta)
                }
            }
            val targetItem = items.find { it.id == item.id } ?: item
            targetItem.body = newBody.text
            _itemsVersion.update { it + 1 }
            if (_searchState.value.isActive) {
                updateSearchResults(_searchState.value.query)
            }
            resetIdleTimer()
        }
    }

    private fun onAddItem() {
        applyListChange {
            val maxId = items.maxOfOrNull { it.id } ?: -1
            val newItem =
                ListItem(
                    body = "",
                    checked = false,
                    isChild = false,
                    order = items.size,
                    children = mutableListOf(),
                    id = maxId + 1,
                )
            items.add(newItem)
        }
    }

    private fun onAddItemAfter(item: ListItem) {
        applyListChange {
            val maxId = items.maxOfOrNull { it.id } ?: -1
            val idx = items.indexOfFirst { it.id == item.id }
            val insertIndex = if (idx >= 0) idx + 1 else items.size
            val isChild = if (idx >= 0) items[idx].isChild else false
            val newItem =
                ListItem(
                    body = "",
                    checked = false,
                    isChild = isChild,
                    order = insertIndex,
                    children = mutableListOf(),
                    id = maxId + 1,
                )
            items.add(insertIndex, newItem)
        }
    }

    private fun onItemSwipeRight(item: ListItem) {
        val targetItem = items.find { it.id == item.id } ?: item
        val listItemSort = preferences.listItemSorting.value
        val (checked, active) = items.splitByChecked()
        val sectionList = if (targetItem.checked) checked else active
        val idx = sectionList.indexOf(targetItem)
        if (idx > 0) {
            applyListChange { targetItem.isChild = true }
        }
    }

    private fun onItemSwipeLeft(item: ListItem) {
        val targetItem = items.find { it.id == item.id } ?: item
        if (targetItem.isChild) {
            applyListChange { targetItem.isChild = false }
        }
    }

    private fun onItemMove(fromIndex: Int, toIndex: Int, originalItem: ListItem?) {
        if (fromIndex in items.indices && toIndex in 0..items.size) {
            applyListChange { items.moveWithChildren(fromIndex, toIndex, originalItem) }
        }
    }

    private fun orderedSearchItems(): List<ListItem> {
        val cloned = items.cloneList()
        return when (preferences.listItemSorting.value) {
            ListItemSort.NO_AUTO_SORT -> cloned
            ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP -> {
                val (checked, active) = cloned.splitByChecked()
                active + checked.sortedByDescending { it.checkedTimestamp ?: 0L }
            }
            else -> {
                val (checked, active) = cloned.splitByChecked()
                active + checked
            }
        }
    }

    private fun updateSearchResults(query: String) {
        if (query.isEmpty()) {
            _searchState.update { it.copy(resultsCount = 0, resultPos = 0) }
            return
        }
        val count =
            com.philkes.notallyx.feature.editor.screens.countChecklistMatches(
                orderedSearchItems(),
                query,
            )
        _searchState.update { current ->
            val pos =
                if (count > 0) {
                    if (current.resultPos >= count) count - 1 else current.resultPos
                } else 0
            current.copy(
                resultsCount = count,
                resultPos = pos,
                scrollTrigger = current.scrollTrigger + 1,
            )
        }
    }

    private fun onSearchQueryChange(query: String) {
        _searchState.update { it.copy(query = query) }
        updateSearchResults(query)
    }

    private fun onNextSearchResult() {
        _searchState.update { current ->
            if (current.resultsCount > 0) {
                current.copy(
                    resultPos = (current.resultPos + 1) % current.resultsCount,
                    scrollTrigger = current.scrollTrigger + 1,
                )
            } else current
        }
    }

    private fun onPrevSearchResult() {
        _searchState.update { current ->
            if (current.resultsCount > 0) {
                val newPos =
                    if (current.resultPos > 0) current.resultPos - 1 else current.resultsCount - 1
                current.copy(resultPos = newPos, scrollTrigger = current.scrollTrigger + 1)
            } else current
        }
    }

    private fun endSearch() {
        _searchState.value = SearchState()
    }

    private fun moveNote(toFolder: Folder) {
        if (toFolder != Folder.NOTES) {
            reminderScheduler.cancelAllRemindersForNote(id, reminders.value)
        }
        folder = toFolder
        viewModelScope.launch {
            saveNote(checkBackupOnSave = false)
            isInitialized = false
            id = 0L
            _noteId.value = 0L
            emitSideEffect(EditListSideEffect.NavigateBack)
        }
    }

    suspend fun duplicateNote(note: BaseNote) = duplicateNotes(listOf(note)).first()

    suspend fun duplicateNotes(notes: Collection<BaseNote>): List<Long> {
        val now = System.currentTimeMillis()
        val copies: List<BaseNote> = notes.map { original ->
            original
                .deepCopy()
                .copy(
                    id = 0L,
                    title =
                        if (original.title.isNotEmpty())
                            "${original.title} (${app.getString(R.string.copy)})"
                        else app.getString(R.string.copy),
                    timestamp = now,
                    modifiedTimestamp = now,
                )
        }
        return withContext(Dispatchers.IO) { resolveBaseNoteDao().insert(copies) }
    }

    // --- NoteActionHandler overrides ---
    override fun pinToStatus() {
        if (!_isPinnedToStatus.value) {
            emitSideEffect(EditListSideEffect.RequestNotificationPermission(showRationale = false))
        } else {
            isPinnedToStatus = false
            _isPinnedToStatus.value = false
            emitSideEffect(EditListSideEffect.RefreshStatusBarPin(getBaseNote(), false))
        }
    }

    override fun recordAudio() {
        val permission = Manifest.permission.RECORD_AUDIO
        if (!permissionChecker.isGranted(AppPermission.RECORD_AUDIO)) {
            emitSideEffect(
                EditListSideEffect.RequestAudioPermission(permission, showRationale = false)
            )
        } else {
            if (audioRoot != null) {
                emitSideEffect(EditListSideEffect.Navigate(NotallyNavKey.RecordAudio))
            } else {
                emitSideEffect(EditListSideEffect.ShowToast(R.string.insert_an_sd_card_audio))
            }
        }
    }

    override fun addImages() {
        if (imageRoot != null) {
            emitSideEffect(EditListSideEffect.LaunchAddImages(allowMultiple = true))
        } else {
            emitSideEffect(EditListSideEffect.ShowToast(R.string.insert_an_sd_card_images))
        }
    }

    override fun attachFiles() {
        if (filesRoot != null) {
            emitSideEffect(EditListSideEffect.LaunchAttachFiles(allowMultiple = true))
        } else {
            emitSideEffect(EditListSideEffect.ShowToast(R.string.insert_an_sd_card_files))
        }
    }

    override fun addNoteLink() {}

    override fun updateNoteLink(range: TextRange) {}

    override fun viewImage(image: FileAttachment) {
        val position = images.value.indexOf(image)
        emitSideEffect(
            EditListSideEffect.Navigate(
                NotallyNavKey.ViewImage(
                    noteId = id,
                    initialIndex = if (position != -1) position else 0,
                )
            )
        )
    }

    override fun viewFile(fileAttachment: FileAttachment) {
        val file = app.resolveAttachmentFile(SUBFOLDER_FILES, fileAttachment.localName)
        if (file != null && file.exists()) {
            val uri = app.getUriForFile(file)
            emitSideEffect(
                EditListSideEffect.ViewAttachmentFile(
                    PlatformUri(uri.toString()),
                    fileAttachment.mimeType,
                )
            )
        }
    }

    override fun playAudio(audio: Audio) {
        emitSideEffect(
            EditListSideEffect.Navigate(
                NotallyNavKey.PlayAudio(
                    audioName = audio.name,
                    duration = audio.duration,
                    timestamp = audio.timestamp,
                )
            )
        )
    }

    override fun handleAction(action: EditAction) {
        when (action) {
            EditAction.SEARCH -> {
                _searchState.update {
                    it.copy(isActive = true, query = "", resultsCount = 0, resultPos = 0)
                }
            }
            EditAction.PIN -> {
                pinned = !pinned
                _pinned.value = pinned
            }
            EditAction.PIN_TO_STATUS -> pinToStatus()
            EditAction.REMINDERS -> {
                viewModelScope.launch {
                    initJob?.join()
                    if (!isInitialized) return@launch
                    val noteId =
                        if (id != 0L) id else saveNoteAndBroadcast(checkBackupOnSave = false)
                    if (noteId > 0L) {
                        savedStateHandle[KEY_NOTE_ID] = noteId
                        emitSideEffect(
                            EditListSideEffect.Navigate(NotallyNavKey.NoteReminders(noteId))
                        )
                    }
                }
            }
            EditAction.LABELS -> {
                emitSideEffect(EditListSideEffect.Navigate(NotallyNavKey.SelectLabels(labels)))
            }
            EditAction.CHANGE_COLOR -> {
                viewModelScope.launch {
                    val db = database.value ?: return@launch
                    val colors: MutableSet<ColorString> =
                        withContext(Dispatchers.IO) {
                            db.getBaseNoteDao().getAllColors().toMutableSet()
                        }
                    if (colors.none { it == color }) {
                        colors.add(color)
                    }
                    activeDialog.value =
                        EditorDialogState.ColorPicker(
                            currentColor = color,
                            colors = colors,
                            defaultColor = preferences.defaultNoteColor.value,
                            onColorSelected = { onAction(EditListAction.ColorSelected(it)) },
                            onColorChanged = { oldC, newC ->
                                onAction(EditListAction.ColorChanged(oldC, newC))
                            },
                            onColorDeleted = { delC, newC ->
                                onAction(EditListAction.ColorDeleted(delC, newC))
                            },
                            onSetDefaultColor = { onAction(EditListAction.SetDefaultColor(it)) },
                        )
                }
            }
            EditAction.DUPLICATE -> {
                viewModelScope.launch {
                    saveNoteAndBroadcast()
                    val duplicateId = duplicateNote(getBaseNote())
                    emitSideEffect(EditListSideEffect.NavigateBack)
                    emitSideEffect(EditListSideEffect.Navigate(NotallyNavKey.EditList(duplicateId)))
                }
            }
            EditAction.EXPORT -> {
                activeBottomSheet.value = EditorBottomSheetState.Export { mimeType ->
                    onAction(EditListAction.ExportConfirmed(mimeType))
                }
            }
            EditAction.SHARE -> {
                emitSideEffect(EditListSideEffect.ShareNote(getBaseNote()))
            }
            EditAction.DELETE -> moveNote(Folder.DELETED)
            EditAction.ARCHIVE -> {
                if (folder == Folder.ARCHIVED) {
                    moveNote(Folder.NOTES)
                } else {
                    moveNote(Folder.ARCHIVED)
                }
            }
            EditAction.RESTORE -> moveNote(Folder.NOTES)
            EditAction.TOGGLE_VIEW_MODE -> toggleViewMode()
            EditAction.CONVERT -> {
                viewModelScope.launch {
                    updateModel()
                    convertTo(Type.NOTE)
                    isInitialized = false
                    val convertedId = id
                    id = 0L
                    _noteId.value = 0L
                    emitSideEffect(EditListSideEffect.NavigateBack)
                    emitSideEffect(EditListSideEffect.Navigate(NotallyNavKey.EditNote(convertedId)))
                }
            }
            EditAction.DELETE_FOREVER -> {
                activeDialog.value =
                    EditorDialogState.DeleteForeverConfirm(
                        onConfirm = { onAction(EditListAction.DeleteForeverConfirmed) }
                    )
            }
        }
    }

    override fun handleListAction(action: PrefEditListAction) {
        when (action) {
            PrefEditListAction.CHECK_ALL -> {
                applyListChange {
                    val now = uniqueCurrentMillis()
                    items.forEach { item ->
                        item.checked = true
                        item.checkedTimestamp = now
                    }
                }
            }
            PrefEditListAction.UNCHECK_ALL -> {
                applyListChange {
                    items.forEach { item ->
                        item.checked = false
                        item.checkedTimestamp = null
                    }
                }
            }
            PrefEditListAction.DELETE_CHECKED -> {
                applyListChange {
                    items.removeAll { it.checked }
                    initOrders(items)
                }
            }
        }
    }

    fun exportNoteToFile(fileUri: Uri, note: BaseNote, snackbarView: View) {
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            app.log("EditListViewModel", throwable = throwable)
            app.showToast(R.string.something_went_wrong)
        }
        viewModelScope.launch(exceptionHandler) {
            when (selectedExportMimeType) {
                ExportMimeType.PDF -> {
                    val html = note.toHtml(preferences.showDateCreated(), imageRoot)
                    val result =
                        if (encryptExport) {
                            exportEncryptedPdf(
                                app,
                                note,
                                DocumentFile.fromSingleUri(app, fileUri)!!,
                            )
                        } else {
                            pdfExporter.exportHtmlToPdf(html, PlatformUri(fileUri.toString()))
                        }
                    if (result.isSuccess) {
                        val message = app.getQuantityString(R.plurals.exported_notes, 1)
                        snackbarView.showSnackbar(
                            "$message to '${app.toReadablePath(fileUri)}'",
                            R.string.open_link,
                        ) {
                            app.viewFile(fileUri, ExportMimeType.PDF.mimeType)
                        }
                    } else {
                        runCatching {
                            DocumentFile.fromSingleUri(app, fileUri)?.let { doc ->
                                if (doc.length() == 0L) doc.delete()
                            }
                        }
                        app.log(
                            "EditListViewModel",
                            stackTrace = result.exceptionOrNull()?.message,
                        )
                        app.showToast(R.string.pdf_export_failed)
                    }
                }
                else -> {
                    exportPlainTextFile(
                        app,
                        note,
                        DocumentFile.fromSingleUri(app, fileUri)!!,
                        selectedExportMimeType,
                        encryptExport,
                    )
                    val message = app.getQuantityString(R.plurals.exported_notes, 1)
                    snackbarView.showSnackbar(
                        "$message to '${app.toReadablePath(fileUri)}'",
                        R.string.open_link,
                    ) {
                        app.viewFile(fileUri, selectedExportMimeType.mimeType)
                    }
                }
            }
        }
    }

    companion object {
        internal const val KEY_NOTE_ID = "editor_note_id"
    }
}
