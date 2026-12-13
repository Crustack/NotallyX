package com.philkes.notallyx.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.navigation3.runtime.result.ResultEffect
import androidx.navigation3.runtime.result.ResultEventBus
import com.philkes.notallyx.Res
import com.philkes.notallyx.cant_open_link
import com.philkes.notallyx.copied_to_clipboard
import com.philkes.notallyx.core.common.result.FileError
import com.philkes.notallyx.core.platform.FileStorage
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.ui.extensions.addOrUpdateLink
import com.philkes.notallyx.core.ui.extensions.clearFormatting
import com.philkes.notallyx.core.ui.extensions.removeLink
import com.philkes.notallyx.core.ui.extensions.toAnnotatedString
import com.philkes.notallyx.core.ui.extensions.toSpanRepresentations
import com.philkes.notallyx.core.ui.extensions.toggleBold
import com.philkes.notallyx.core.ui.extensions.toggleItalic
import com.philkes.notallyx.core.ui.extensions.toggleMonospace
import com.philkes.notallyx.core.ui.extensions.toggleStrikethrough
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.ShareHandler
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.dao.LabelDao
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.FileType
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.createNoteUrl
import com.philkes.notallyx.data.model.extensions.getNoteIdFromUrl
import com.philkes.notallyx.data.model.extensions.isNoteUrl
import com.philkes.notallyx.data.model.extensions.toHtml
import com.philkes.notallyx.data.model.extensions.toJson
import com.philkes.notallyx.data.model.extensions.toMarkdown
import com.philkes.notallyx.data.model.extensions.toTxt
import com.philkes.notallyx.delete
import com.philkes.notallyx.feature.editor.bottomsheet.ActionItem
import com.philkes.notallyx.feature.editor.formatting.getFormattingState
import com.philkes.notallyx.feature.editor.history.ChangeHistory
import com.philkes.notallyx.feature.editor.history.CoalescingHistoryController
import com.philkes.notallyx.feature.editor.screens.EditNotePreferences
import com.philkes.notallyx.feature.editor.screens.EditNoteScreen
import com.philkes.notallyx.feature.editor.screens.SearchState
import com.philkes.notallyx.feature.migration.ExportMimeType
import com.philkes.notallyx.feature.migration.backup.PdfExporter
import com.philkes.notallyx.feature.settings.PreferencesUiModel
import com.philkes.notallyx.link_note_not_found
import com.philkes.notallyx.missing_attachment_file
import com.philkes.notallyx.navigation.AudioDeletedResult
import com.philkes.notallyx.navigation.ImagesDeletedResult
import com.philkes.notallyx.navigation.NotallyNavKey
import com.philkes.notallyx.navigation.PickedNoteResult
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
fun EditNoteRoute(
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
    onPickNote: ((excludeNoteId: Long?) -> Unit)? = null,
    onOpenLinkedNote: ((noteId: Long, type: Type) -> Unit)? = null,
    onRegisterFlush: ((() -> Unit) -> () -> Unit)? = null,
    decodeImageDimensions: ((File) -> Pair<Int, Int>?)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    resultEventBus: ResultEventBus? = null,
) {
    val scope = rememberCoroutineScope()
    var existingNote by remember(noteId) { mutableStateOf<BaseNote?>(null) }
    var isLoaded by remember(noteId) { mutableStateOf(noteId <= 0L) }
    var title by remember(noteId) { mutableStateOf("") }
    var bodyValue by remember(noteId) { mutableStateOf(TextFieldValue("")) }
    var color by remember(noteId) { mutableStateOf(userPreferences.defaultNoteColor) }
    var pinned by remember(noteId) { mutableStateOf(false) }
    var viewMode by remember(noteId) { mutableStateOf(NoteViewMode.EDIT) }
    var labels by remember(noteId) { mutableStateOf(emptyList<String>()) }
    var images by remember(noteId) { mutableStateOf(emptyList<FileAttachment>()) }
    var files by remember(noteId) { mutableStateOf(emptyList<FileAttachment>()) }
    var audios by remember(noteId) { mutableStateOf(emptyList<Audio>()) }
    var reminders by remember(noteId) { mutableStateOf(emptyList<Reminder>()) }
    var isFormattingMenuVisible by
        remember(noteId) { mutableStateOf(PlatformLayoutConfig.useCompactDesktopControls) }
    var activeDialog by remember(noteId) { mutableStateOf<EditorDialogState?>(null) }
    var activeBottomSheet by remember(noteId) { mutableStateOf<EditorBottomSheetState?>(null) }
    var skipAutoSaveOnDispose by remember(noteId) { mutableStateOf(false) }
    var pendingNoteLinkRange by remember(noteId) { mutableStateOf<TextRange?>(null) }
    var editVersion by remember(noteId) { mutableStateOf(0) }

    val swapActionTitle = stringResource(Res.string.swap_action)
    val savedMsg = stringResource(Res.string.saved)
    val historyController =
        remember(noteId) {
            CoalescingHistoryController<Pair<String, TextFieldValue>>(
                history = ChangeHistory(maxSize = 500),
                coalesceWindowMs = 500L,
            ) { (restoredTitle, restoredBody) ->
                title = restoredTitle
                bodyValue = restoredBody
                editVersion++
            }
        }
    val canUndo by historyController.canUndo.collectAsState()
    val canRedo by historyController.canRedo.collectAsState()

    var lastSelection by remember(noteId) { mutableStateOf(TextRange.Zero) }
    var searchState by remember(noteId) { mutableStateOf(SearchState()) }

    val copiedMsg = stringResource(Res.string.copied_to_clipboard)
    val duplicatedMsg = stringResource(Res.string.note_duplicated)
    val missingAttachmentMsg = stringResource(Res.string.missing_attachment_file)
    val linkNoteNotFoundMsg = stringResource(Res.string.link_note_not_found)
    val cantOpenLinkMsg = stringResource(Res.string.cant_open_link)

    val imagesRoot =
        remember(pathProvider) {
            pathProvider?.getMediaDirectory(AttachmentStorageHelper.SUBFOLDER_IMAGES)
        }
    val filesRoot =
        remember(pathProvider) {
            pathProvider?.getMediaDirectory(AttachmentStorageHelper.SUBFOLDER_FILES)
        }

    fun onBodyChange(newVal: TextFieldValue, breakBoundary: Boolean = false) {
        if (newVal.selection.min < newVal.selection.max) {
            lastSelection = newVal.selection
        }
        val textChanged = bodyValue.text != newVal.text
        val spansChanged = bodyValue.annotatedString != newVal.annotatedString
        if (textChanged || spansChanged) {
            val deltaLen = kotlin.math.abs(newVal.text.length - bodyValue.text.length)
            val isWordBreak =
                breakBoundary ||
                    (!textChanged && spansChanged) ||
                    deltaLen > 1 ||
                    (newVal.text.length > bodyValue.text.length &&
                        newVal.text.lastOrNull()?.isWhitespace() == true)
            historyController.record(
                before = title to bodyValue,
                after = title to newVal,
                coalescingKey = "body",
                breakBoundary = isWordBreak,
            )
            editVersion++
        }
        bodyValue = newVal
    }

    LaunchedEffect(noteId) {
        if (noteId > 0L) {
            val note = withContext(Dispatchers.IO) { noteDao.get(noteId) }
            if (note != null) {
                existingNote = note
                title = note.title
                bodyValue = TextFieldValue(note.body.toAnnotatedString(note.spans))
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
            }
            isLoaded = true
        }
    }

    fun hasContent(): Boolean =
        title.isNotBlank() ||
            bodyValue.text.isNotBlank() ||
            images.isNotEmpty() ||
            files.isNotEmpty() ||
            audios.isNotEmpty() ||
            reminders.isNotEmpty()

    fun buildNoteToSave(): BaseNote? {
        if (!hasContent()) return null
        val now = System.currentTimeMillis()
        val spans = bodyValue.annotatedString.toSpanRepresentations()
        return existingNote?.copy(
            title = title,
            body = bodyValue.text,
            color = color,
            pinned = pinned,
            viewMode = viewMode,
            labels = labels,
            spans = spans,
            images = images,
            files = files,
            audios = audios,
            reminders = reminders,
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
                body = bodyValue.text,
                spans = spans,
                items = emptyList(),
                images = images,
                files = files,
                audios = audios,
                reminders = reminders,
                viewMode = viewMode,
                isPinnedToStatus = false,
            )
    }

    suspend fun saveNoteSuspend(): Long {
        val noteToSave = buildNoteToSave() ?: return existingNote?.id ?: noteId
        val insertedId = withContext(Dispatchers.IO) { noteDao.insertSafe(noteToSave) }
        val resolvedId = if (insertedId > 0L) insertedId else noteToSave.id
        existingNote = noteToSave.copy(id = resolvedId)
        return resolvedId
    }

    // Idle auto-save without disturbing typing, selection, or undo/redo
    val idleSeconds = userPreferences.autoSaveAfterIdleTime
    LaunchedEffect(editVersion, idleSeconds, isLoaded) {
        if (!isLoaded || editVersion == 0 || idleSeconds <= 0) return@LaunchedEffect
        delay(idleSeconds * 1000L)
        if (!skipAutoSaveOnDispose) {
            saveNoteSuspend()
        }
    }

    val latestBuildNote by rememberUpdatedState(::buildNoteToSave)
    val latestSkipDispose by rememberUpdatedState(skipAutoSaveOnDispose)
    DisposableEffect(noteId, onRegisterFlush) {
        val unregister = onRegisterFlush?.invoke {
            if (!latestSkipDispose) {
                val noteToSave = latestBuildNote()
                if (noteToSave != null) {
                    runBlocking(Dispatchers.IO) { runCatching { noteDao.insertSafe(noteToSave) } }
                }
            }
        }
        onDispose {
            unregister?.invoke()
            if (!latestSkipDispose) {
                val noteToSave = latestBuildNote()
                if (noteToSave != null) {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        runCatching { noteDao.insertSafe(noteToSave) }
                    }
                }
            }
        }
    }

    // Navigation 3 Result Effects (when ResultEventBus is provided by DesktopNavDisplay)
    if (resultEventBus != null) {
        ResultEffect<ImagesDeletedResult>(resultEventBus) { result ->
            if (result.deletedImages.isNotEmpty()) {
                val removedSet = result.deletedImages.toSet()
                images = images.filterNot { it.localName in removedSet }
                editVersion++
                scope.launch {
                    saveNoteSuspend()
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
                saveNoteSuspend()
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

        ResultEffect<PickedNoteResult>(resultEventBus) { result ->
            val targetUrl = result.noteId.createNoteUrl(result.noteType)
            val displayText = result.noteTitle.ifBlank { "Note #${result.noteId}" }
            val range = pendingNoteLinkRange
            pendingNoteLinkRange = null
            if (range != null) {
                onBodyChange(bodyValue.addOrUpdateLink(targetUrl, displayText, range))
            } else {
                val sel =
                    if (bodyValue.selection.min < bodyValue.selection.max) bodyValue.selection
                    else lastSelection
                val res = bodyValue.copy(selection = sel).addOrUpdateLink(targetUrl, displayText)
                lastSelection = res.selection
                onBodyChange(res)
            }
        }
    }

    val formattingState =
        remember(bodyValue) {
            bodyValue.annotatedString.getFormattingState(
                bodyValue.selection.min,
                bodyValue.selection.max,
            )
        }

    val preferences =
        remember(userPreferences, noteId) {
            EditNotePreferences(
                notesSortBy = userPreferences.notesSort.sortedBy,
                dateFormat = userPreferences.dateFormatNoteView,
                timeFormat = userPreferences.timeFormatNoteView,
                textSizeSp = userPreferences.textSizeNoteEditor,
                topActions = userPreferences.noteTopActions,
                bottomAction = userPreferences.noteBottomAction,
                allowRecordAudio = false,
                allowAttachAudio = attachmentStorageHelper != null && filePicker != null,
                allowPinToStatus = false,
            )
        }

    val uiState =
        EditNoteUiState(
            noteId = existingNote?.id ?: noteId,
            title = title,
            bodyValue = bodyValue,
            createdTimestamp = existingNote?.timestamp,
            modifiedTimestamp = existingNote?.modifiedTimestamp,
            images = images,
            mediaRoot = imagesRoot,
            files = files,
            audios = audios,
            labels = labels,
            reminders = reminders,
            color = color,
            pinned = pinned,
            viewMode = viewMode,
            folder = existingNote?.folder ?: Folder.NOTES,
            type = Type.NOTE,
            canUndo = canUndo,
            canRedo = canRedo,
            isFormattingMenuVisible = isFormattingMenuVisible,
            formattingState = formattingState,
            searchState = searchState,
            preferences = preferences,
            activeDialog = activeDialog,
            activeBottomSheet = activeBottomSheet,
        )

    fun openExternalOrNoteLink(url: String) {
        if (url.isNoteUrl()) {
            val targetId = runCatching { url.getNoteIdFromUrl() }.getOrNull()
            if (targetId == null) {
                activeDialog = EditorDialogState.Error(message = linkNoteNotFoundMsg)
                return
            }
            scope.launch {
                saveNoteSuspend()
                val targetNote = withContext(Dispatchers.IO) { noteDao.get(targetId) }
                if (targetNote == null) {
                    activeDialog = EditorDialogState.Error(message = linkNoteNotFoundMsg)
                } else {
                    onOpenLinkedNote?.invoke(targetNote.id, targetNote.type)
                }
            }
        } else {
            val opened = shareHandler?.openUrl(url) ?: false
            if (!opened) {
                activeDialog = EditorDialogState.Error(message = "$cantOpenLinkMsg: $url")
            }
        }
    }

    val editorCommandBus = LocalEditorCommandBus.current
    LaunchedEffect(editorCommandBus) {
        editorCommandBus?.commands?.collect { cmd ->
            when (cmd) {
                EditorCommand.SAVE -> {
                    saveNoteSuspend()
                    onShowMessage?.invoke(savedMsg)
                }
                EditorCommand.UNDO -> historyController.undo()
                EditorCommand.REDO -> historyController.redo()
                EditorCommand.FIND -> searchState = SearchState(isActive = true, query = "")
                EditorCommand.EXPORT -> {
                    activeBottomSheet =
                        EditorBottomSheetState.MoreNote(
                            topActions = preferences.topActions,
                            bottomAction = preferences.bottomAction,
                        )
                }
            }
        }
    }

    EditNoteScreen(
        state = uiState,
        onAction = { action ->
            when (action) {
                is EditNoteAction.TitleChanged -> {
                    val before = title
                    if (before != action.title) {
                        historyController.record(
                            before = before to bodyValue,
                            after = action.title to bodyValue,
                            coalescingKey = "title",
                            breakBoundary = action.title.lastOrNull()?.isWhitespace() == true,
                        )
                        title = action.title
                        editVersion++
                    }
                }
                is EditNoteAction.BodyChanged -> {
                    onBodyChange(action.bodyValue)
                }
                is EditNoteAction.AddItemClicked -> {
                    activeBottomSheet = EditorBottomSheetState.AddNote
                }
                is EditNoteAction.AddImages -> {
                    activeBottomSheet = null
                    val picker = filePicker ?: return@EditNoteScreen
                    val helper = attachmentStorageHelper ?: return@EditNoteScreen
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
                                FileError(it.fileName, it.reason, FileType.IMAGE)
                            }
                        if (added.isNotEmpty()) {
                            images = images + added
                            editVersion++
                            saveNoteSuspend()
                        }
                        if (errors.isNotEmpty()) {
                            activeDialog = EditorDialogState.FileErrors(errors)
                        }
                    }
                }
                is EditNoteAction.AttachFiles -> {
                    activeBottomSheet = null
                    val picker = filePicker ?: return@EditNoteScreen
                    val helper = attachmentStorageHelper ?: return@EditNoteScreen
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
                            saveNoteSuspend()
                        }
                        if (errors.isNotEmpty()) {
                            activeDialog = EditorDialogState.FileErrors(errors)
                        }
                    }
                }
                is EditNoteAction.AttachAudio -> {
                    activeBottomSheet = null
                    val picker = filePicker ?: return@EditNoteScreen
                    val helper = attachmentStorageHelper ?: return@EditNoteScreen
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
                            saveNoteSuspend()
                        }
                        if (errors.isNotEmpty()) {
                            activeDialog = EditorDialogState.FileErrors(errors)
                        }
                    }
                }
                is EditNoteAction.ImageClicked -> {
                    val idx =
                        images
                            .indexOfFirst { it.localName == action.image.localName }
                            .coerceAtLeast(0)
                    scope.launch {
                        val savedId = saveNoteSuspend()
                        if (savedId > 0L) {
                            onOpenViewImage?.invoke(savedId, idx)
                        }
                    }
                }
                is EditNoteAction.FileClicked -> {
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
                                                saveNoteSuspend()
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
                is EditNoteAction.FileDelete -> {
                    files = files.filterNot { it.localName == action.file.localName }
                    editVersion++
                    scope.launch {
                        saveNoteSuspend()
                        attachmentStorageHelper?.deleteFileIfUnreferenced(
                            AttachmentStorageHelper.SUBFOLDER_FILES,
                            action.file.localName,
                        )
                    }
                }
                is EditNoteAction.AudioClicked -> {
                    scope.launch {
                        saveNoteSuspend()
                        onOpenPlayAudio?.invoke(action.audio)
                    }
                }
                is EditNoteAction.AddNoteLink -> {
                    activeBottomSheet = null
                    pendingNoteLinkRange = null
                    scope.launch {
                        val savedId = saveNoteSuspend()
                        onPickNote?.invoke(savedId.takeIf { it > 0L })
                    }
                }
                is EditNoteAction.UpdateNoteLink -> {
                    pendingNoteLinkRange = action.range
                    scope.launch {
                        val savedId = saveNoteSuspend()
                        onPickNote?.invoke(savedId.takeIf { it > 0L })
                    }
                }
                is EditNoteAction.ReminderClicked -> {
                    scope.launch {
                        val savedId = saveNoteSuspend()
                        if (savedId > 0L) {
                            onOpenReminders?.invoke(savedId)
                        }
                    }
                }
                is EditNoteAction.ToggleFormattingMenu -> {
                    if (viewMode != NoteViewMode.READ_ONLY) {
                        isFormattingMenuVisible = !isFormattingMenuVisible
                    }
                }
                is EditNoteAction.CloseFormattingMenu -> {
                    isFormattingMenuVisible = false
                }
                is EditNoteAction.ToggleBold -> {
                    val sel =
                        if (bodyValue.selection.min < bodyValue.selection.max) bodyValue.selection
                        else lastSelection
                    val res = bodyValue.copy(selection = sel).toggleBold()
                    lastSelection = res.selection
                    onBodyChange(res)
                }
                is EditNoteAction.ToggleItalic -> {
                    val sel =
                        if (bodyValue.selection.min < bodyValue.selection.max) bodyValue.selection
                        else lastSelection
                    val res = bodyValue.copy(selection = sel).toggleItalic()
                    lastSelection = res.selection
                    onBodyChange(res)
                }
                is EditNoteAction.ToggleStrikethrough -> {
                    val sel =
                        if (bodyValue.selection.min < bodyValue.selection.max) bodyValue.selection
                        else lastSelection
                    val res = bodyValue.copy(selection = sel).toggleStrikethrough()
                    lastSelection = res.selection
                    onBodyChange(res)
                }
                is EditNoteAction.ToggleMonospace -> {
                    val sel =
                        if (bodyValue.selection.min < bodyValue.selection.max) bodyValue.selection
                        else lastSelection
                    val res = bodyValue.copy(selection = sel).toggleMonospace()
                    lastSelection = res.selection
                    onBodyChange(res)
                }
                is EditNoteAction.ClearFormatting -> {
                    val sel =
                        if (bodyValue.selection.min < bodyValue.selection.max) bodyValue.selection
                        else lastSelection
                    val res = bodyValue.copy(selection = sel).clearFormatting()
                    lastSelection = res.selection
                    onBodyChange(res)
                }
                is EditNoteAction.RequestLinkDialog -> {
                    val sel =
                        if (bodyValue.selection.min < bodyValue.selection.max) bodyValue.selection
                        else lastSelection
                    val selectedText =
                        if (sel.min < sel.max) {
                            bodyValue.annotatedString.text.substring(sel.min, sel.max)
                        } else ""
                    activeDialog =
                        EditorDialogState.EditLink(
                            urlBefore = "",
                            displayTextBefore = selectedText,
                            isNoteUrl = false,
                            onConfirm = { url, displayText ->
                                if (!url.isNullOrBlank()) {
                                    val target = bodyValue.copy(selection = sel)
                                    val res = target.addOrUpdateLink(url, displayText)
                                    lastSelection = res.selection
                                    onBodyChange(res)
                                }
                                activeDialog = null
                            },
                            onDismiss = { activeDialog = null },
                        )
                }
                is EditNoteAction.LinkClicked -> {
                    val isNoteLink = action.url.isNoteUrl()
                    if (viewMode == NoteViewMode.READ_ONLY) {
                        openExternalOrNoteLink(action.url)
                    } else {
                        activeDialog =
                            EditorDialogState.LinkOptions(
                                url = action.url,
                                displayText = action.displayText,
                                isNoteUrl = isNoteLink,
                                onOpen = {
                                    activeDialog = null
                                    openExternalOrNoteLink(action.url)
                                },
                                onEdit = {
                                    activeDialog =
                                        EditorDialogState.EditLink(
                                            urlBefore = action.url,
                                            displayTextBefore = action.displayText,
                                            isNoteUrl = isNoteLink,
                                            onConfirm = { url, displayText ->
                                                if (!url.isNullOrBlank()) {
                                                    onBodyChange(
                                                        bodyValue.addOrUpdateLink(
                                                            url,
                                                            displayText,
                                                            action.range,
                                                        )
                                                    )
                                                } else {
                                                    onBodyChange(bodyValue.removeLink(action.range))
                                                }
                                                activeDialog = null
                                            },
                                            onDismiss = { activeDialog = null },
                                        )
                                },
                                onRemove = {
                                    onBodyChange(bodyValue.removeLink(action.range))
                                    activeDialog = null
                                },
                            )
                    }
                }
                is EditNoteAction.Undo -> {
                    historyController.undo()
                }
                is EditNoteAction.Redo -> {
                    historyController.redo()
                }
                is EditNoteAction.StartSearch -> {
                    searchState = SearchState(isActive = true, query = "")
                }
                is EditNoteAction.SearchQueryChanged -> {
                    val count =
                        if (action.query.isBlank()) 0
                        else {
                            var c = 0
                            for (haystack in listOf(title, bodyValue.text)) {
                                var idx = haystack.indexOf(action.query, ignoreCase = true)
                                while (idx != -1) {
                                    c++
                                    idx = haystack.indexOf(action.query, idx + 1, ignoreCase = true)
                                }
                            }
                            c
                        }
                    searchState =
                        SearchState(
                            isActive = true,
                            query = action.query,
                            resultsCount = count,
                            resultPos = 0,
                            scrollTrigger = searchState.scrollTrigger + 1,
                        )
                }
                is EditNoteAction.NextSearchResult -> {
                    if (searchState.resultsCount > 0) {
                        val nextPos = (searchState.resultPos + 1) % searchState.resultsCount
                        searchState =
                            searchState.copy(
                                resultPos = nextPos,
                                scrollTrigger = searchState.scrollTrigger + 1,
                            )
                    }
                }
                is EditNoteAction.PrevSearchResult -> {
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
                is EditNoteAction.CloseSearch -> {
                    searchState = SearchState(isActive = false)
                }
                is EditNoteAction.LabelsSelected -> {
                    labels = action.selectedLabels
                    editVersion++
                }
                is EditNoteAction.MoreOptionsClicked -> {
                    activeBottomSheet =
                        EditorBottomSheetState.MoreNote(
                            topActions = preferences.topActions,
                            bottomAction = preferences.bottomAction,
                        )
                }
                is EditNoteAction.ActionLongClicked -> {
                    if (onUpdatePreferences != null) {
                        val isBottom = action.action == preferences.bottomAction
                        val pinnedOthers =
                            (preferences.topActions + preferences.bottomAction).toSet() -
                                action.action
                        val candidates =
                            EditorRouteHelpers.availableDesktopNoteActions().filterNot {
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
                                            noteTopActions = PreferencesUiModel().noteTopActions,
                                            noteBottomAction =
                                                PreferencesUiModel().noteBottomAction,
                                        )
                                    }
                                    activeBottomSheet = null
                                },
                                onHelpClick = { shareHandler?.openUrl(DocsLinks.editActions) },
                                onActionSelected = { replacement ->
                                    onUpdatePreferences { prefs ->
                                        if (isBottom) {
                                            prefs.copy(noteBottomAction = replacement)
                                        } else {
                                            val updatedTop =
                                                prefs.noteTopActions.map {
                                                    if (it == action.action) replacement else it
                                                }
                                            prefs.copy(noteTopActions = updatedTop)
                                        }
                                    }
                                },
                            )
                    }
                }
                is EditNoteAction.ActionClicked -> {
                    activeBottomSheet = null
                    when (action.action) {
                        EditAction.PIN -> {
                            pinned = !pinned
                            editVersion++
                        }
                        EditAction.TOGGLE_VIEW_MODE -> {
                            viewMode =
                                if (viewMode == NoteViewMode.READ_ONLY) NoteViewMode.EDIT
                                else NoteViewMode.READ_ONLY
                            if (viewMode == NoteViewMode.READ_ONLY) {
                                isFormattingMenuVisible = false
                            }
                            editVersion++
                        }
                        EditAction.REMINDERS -> {
                            scope.launch {
                                val savedId = saveNoteSuspend()
                                if (savedId > 0L) {
                                    onOpenReminders?.invoke(savedId)
                                }
                            }
                        }
                        EditAction.DUPLICATE -> {
                            scope.launch {
                                val noteToCopy = buildNoteToSave() ?: return@launch
                                val duplicate = NoteEditorOperations.createDuplicate(noteToCopy)
                                withContext(Dispatchers.IO) { noteDao.insert(duplicate) }
                                onShowMessage?.invoke(duplicatedMsg)
                            }
                        }
                        EditAction.SHARE -> {
                            val noteToShare = buildNoteToSave() ?: return@EditNoteScreen
                            val (shareTitle, shareBody) =
                                NoteEditorOperations.formatForShare(noteToShare)
                            shareHandler?.shareText(shareTitle, shareBody)
                            onShowMessage?.invoke(copiedMsg)
                        }
                        EditAction.CONVERT -> {
                            val noteToConvert = buildNoteToSave() ?: return@EditNoteScreen
                            skipAutoSaveOnDispose = true
                            scope.launch {
                                val converted =
                                    NoteEditorOperations.convertNoteToList(noteToConvert)
                                withContext(Dispatchers.IO) { noteDao.insertSafe(converted) }
                                onBack()
                            }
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
                        EditAction.EXPORT -> {
                            activeBottomSheet =
                                EditorBottomSheetState.Export(
                                    onExport = { mimeType ->
                                        activeBottomSheet = null
                                        scope.launch {
                                            val noteToExport = buildNoteToSave() ?: return@launch
                                            val defaultName =
                                                "${noteToExport.title.ifBlank { "note" }}.${mimeType.fileExtension}"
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
                        EditAction.SEARCH -> {
                            searchState = SearchState(isActive = !searchState.isActive, query = "")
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
                                    saveNoteSuspend()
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
                is EditNoteAction.DismissDialog -> {
                    activeDialog = null
                }
                is EditNoteAction.DismissBottomSheet -> {
                    activeBottomSheet = null
                }
                is EditNoteAction.SaveRequested -> {
                    scope.launch {
                        saveNoteSuspend()
                        onShowMessage?.invoke(savedMsg)
                    }
                }
                is EditNoteAction.BackClicked -> {
                    skipAutoSaveOnDispose = true
                    scope.launch {
                        saveNoteSuspend()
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
fun EditNoteRoute(
    key: NotallyNavKey.EditNote,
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
    onPickNote: ((excludeNoteId: Long?) -> Unit)? = null,
    onOpenLinkedNote: ((noteId: Long, type: Type) -> Unit)? = null,
    onRegisterFlush: ((() -> Unit) -> () -> Unit)? = null,
    decodeImageDimensions: ((File) -> Pair<Int, Int>?)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    resultEventBus: ResultEventBus? = null,
) =
    EditNoteRoute(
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
        onPickNote = onPickNote,
        onOpenLinkedNote = onOpenLinkedNote,
        onRegisterFlush = onRegisterFlush,
        decodeImageDimensions = decodeImageDimensions,
        onShowMessage = onShowMessage,
        resultEventBus = resultEventBus,
    )
