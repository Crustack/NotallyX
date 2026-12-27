package com.philkes.notallyx.feature.main.routes.notes

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.view.View
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.viewModelScope
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.BaseViewModel
import com.philkes.notallyx.core.common.extensions.ActionMode
import com.philkes.notallyx.core.common.extensions.getCurrentImagesDirectory
import com.philkes.notallyx.core.common.extensions.log
import com.philkes.notallyx.core.common.extensions.toReadablePath
import com.philkes.notallyx.core.common.extensions.viewFile
import com.philkes.notallyx.core.common.result.Progress
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.ui.extensions.createItemsFromNotes
import com.philkes.notallyx.core.ui.extensions.getQuantityString
import com.philkes.notallyx.core.ui.extensions.showSnackbar
import com.philkes.notallyx.core.ui.extensions.showToast
import com.philkes.notallyx.data.dao.moveBaseNotes
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.SearchResult
import com.philkes.notallyx.data.model.deepCopy
import com.philkes.notallyx.data.model.extensions.toHtml
import com.philkes.notallyx.feature.editor.refreshStatusBarPin
import com.philkes.notallyx.feature.migration.ExportMimeType
import com.philkes.notallyx.feature.migration.backup.exportEncryptedPdf
import com.philkes.notallyx.feature.migration.backup.exportPlainTextFile
import com.philkes.notallyx.feature.migration.backup.exportPlainTextFileFolder
import com.philkes.notallyx.feature.migration.progress.ExportNotesProgress
import com.philkes.notallyx.feature.reminder.NoOpReminderScheduler
import com.philkes.notallyx.feature.reminder.ReminderScheduler
import com.philkes.notallyx.feature.reminder.cancelPinAndReminders
import com.philkes.notallyx.feature.reminder.pinAndScheduleReminders
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext

class NotesRouteViewModel(
    app: Application,
    preferences: NotallyXPreferences,
    val actionMode: ActionMode = ActionMode(),
    private val reminderScheduler: ReminderScheduler =
        GlobalContext.getOrNull()?.getOrNull<ReminderScheduler>() ?: NoOpReminderScheduler(),
) : BaseViewModel(app, preferences) {

    lateinit var selectedExportMimeType: ExportMimeType

    /** Only has an effect if an export password is set */
    var encryptExport = false

    val imageRoot
        get() = app.getCurrentImagesDirectory()

    val progress: StateFlow<Progress?>
        field = MutableStateFlow<Progress?>(null)

    val folder: StateFlow<Folder>
        field = MutableStateFlow(Folder.NOTES)

    fun setFolder(folder: Folder) {
        this.folder.value = folder
    }

    var currentLabel: String? = CURRENT_LABEL_EMPTY

    val keywordFlow = MutableStateFlow("")
    var keyword: String
        get() = keywordFlow.value
        set(value) {
            if (keywordFlow.value != value || searchResults?.value?.isEmpty() == true) {
                keywordFlow.value = value
                searchResults?.fetch(value, folder.value, currentLabel)
            }
        }

    var searchResults: SearchResult? = null

    init {
        viewModelScope.launch {
            folder.collect { newFolder -> searchResults?.fetch(keyword, newFolder, currentLabel) }
        }
    }

    override fun initDatabase(database: NotallyDatabase?) {
        super.initDatabase(database)
        if (database == null) return
        val dao = baseNoteDao ?: return
        @Suppress("UNNECESSARY_SAFE_CALL") val currentFolder = folder?.value ?: Folder.NOTES
        @Suppress("UNNECESSARY_SAFE_CALL") val currentKeyword = keywordFlow?.value ?: ""
        if (searchResults == null) {
            searchResults = SearchResult(viewModelScope, dao, app::createItemsFromNotes)
            searchResults!!.fetch(currentKeyword, currentFolder, currentLabel)
        } else {
            searchResults!!.baseNoteDao = dao
            searchResults!!.fetch(currentKeyword, currentFolder, currentLabel)
        }
    }

    fun moveBaseNotes(folder: Folder, callable: (() -> Unit)? = null): LongArray {
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(false)
        moveBaseNotes(ids, folder, callable)
        return ids
    }

    fun moveBaseNotes(ids: LongArray, folder: Folder, callable: (() -> Unit)? = null) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                dao.moveBaseNotes(ids, folder) { notes, targetFolder ->
                    when (targetFolder) {
                        Folder.NOTES -> reminderScheduler.pinAndScheduleReminders(notes)
                        else -> reminderScheduler.cancelPinAndReminders(notes)
                    }
                }
            } finally {
                callable?.invoke()
            }
        }
    }

    fun pinBaseNotes(pinned: Boolean) {
        val dao = baseNoteDao ?: return
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(true)
        viewModelScope.launch(Dispatchers.IO) { dao.updatePinned(ids, pinned) }
    }

    fun pinBaseNotesToStatusBar(activity: Activity, pinnedToStatusBar: Boolean) {
        val dao = baseNoteDao ?: return
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(true)
        viewModelScope.launch {
            val updatedNotes =
                withContext(Dispatchers.IO) {
                    dao.updatePinnedToStatus(ids, pinnedToStatusBar)
                    dao.getByIds(ids)
                }
            updatedNotes.forEach { activity.refreshStatusBarPin(it) }
        }
    }

    fun colorBaseNote(color: String) {
        val dao = baseNoteDao ?: return
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(true)
        viewModelScope.launch(Dispatchers.IO) { dao.updateColor(ids, color) }
    }

    fun changeColor(oldColor: String, newColor: String) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) { dao.updateColor(oldColor, newColor) }
    }

    fun updateBaseNotesLabels(notesLabels: List<Pair<Long, List<String>>>) {
        val dao = baseNoteDao ?: return
        actionMode.close(true)
        viewModelScope.launch(Dispatchers.IO) {
            notesLabels.forEach { (id, labels) -> dao.updateLabels(id, labels) }
        }
    }

    suspend fun deleteSelectedBaseNotes(): Collection<BaseNote> {
        return deleteBaseNotes(actionMode.selectedIds.toLongArray())
    }

    private suspend fun deleteBaseNotes(ids: LongArray): Collection<BaseNote> {
        val dao = baseNoteDao ?: return emptyList()
        val notes = withContext(Dispatchers.IO) { dao.getByIds(ids) }
        actionMode.close(false)
        reminderScheduler.cancelPinAndReminders(notes)
        return withContext(Dispatchers.IO) {
            dao.delete(ids)
            return@withContext notes
        }
    }

    suspend fun duplicateNotes(notes: Collection<BaseNote>): List<Long> {
        val dao = baseNoteDao ?: return emptyList()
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
        return withContext(Dispatchers.IO) { dao.insert(copies) }
    }

    fun duplicateSelectedBaseNotes() {
        if (actionMode.isEmpty()) return
        val ids = actionMode.selectedIds.toLongArray()
        val fallback = actionMode.selectedNotes.values.toList()
        viewModelScope.launch {
            val fullNotes =
                withContext(Dispatchers.IO) { baseNoteDao?.getByIds(ids) }
                    ?.takeIf { it.isNotEmpty() } ?: fallback
            duplicateNotes(fullNotes)
            actionMode.close(true)
            app.showToast(app.getQuantityString(R.plurals.duplicates, fullNotes.size))
        }
    }

    fun shareSelectedNote(onLoaded: (BaseNote) -> Unit) {
        if (actionMode.isEmpty()) return
        val selected = actionMode.getFirstNote()
        viewModelScope.launch {
            val fullNote = withContext(Dispatchers.IO) { baseNoteDao?.get(selected.id) } ?: selected
            onLoaded(fullNote)
        }
    }

    suspend fun getAllLabels() =
        withContext(Dispatchers.IO) { labelDao?.getArrayOfAll() ?: emptyArray() }

    fun saveNotes(notes: List<BaseNote>) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) { dao.insert(notes) }
    }

    fun exportNoteToFile(fileUri: Uri, note: BaseNote, snackbarView: View) {
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            app.log(TAG, throwable = throwable)
            actionMode.close(true)
            app.showToast(R.string.something_went_wrong)
        }
        viewModelScope.launch(exceptionHandler) {
            val fullNote = withContext(Dispatchers.IO) { baseNoteDao?.get(note.id) } ?: note
            when (selectedExportMimeType) {
                ExportMimeType.PDF -> {
                    val pdfExporter =
                        com.philkes.notallyx.feature.migration.backup.AndroidPdfExporter(app)
                    val html =
                        fullNote.toHtml(
                            preferences.showDateCreated(),
                            app.getCurrentImagesDirectory(),
                        )
                    val result =
                        if (encryptExport) {
                            exportEncryptedPdf(
                                app,
                                fullNote,
                                DocumentFile.fromSingleUri(app, fileUri)!!,
                            )
                        } else {
                            pdfExporter.exportHtmlToPdf(
                                html,
                                com.philkes.notallyx.core.platform.PlatformUri(fileUri.toString()),
                            )
                        }
                    actionMode.close(true)
                    if (result.isSuccess) {
                        val message = app.getQuantityString(R.plurals.exported_notes, 1)
                        snackbarView.showFileSnackbar(
                            "$message to '${app.toReadablePath(fileUri)}'",
                            fileUri,
                            ExportMimeType.PDF,
                        )
                    } else {
                        runCatching {
                            DocumentFile.fromSingleUri(app, fileUri)?.let { doc ->
                                if (doc.length() == 0L) doc.delete()
                            }
                        }
                        app.log(TAG, throwable = result.exceptionOrNull())
                        app.showToast(R.string.pdf_export_failed)
                    }
                }
                else -> {
                    exportPlainTextFile(
                        app,
                        fullNote,
                        DocumentFile.fromSingleUri(app, fileUri)!!,
                        selectedExportMimeType,
                        encryptExport,
                    )
                    actionMode.close(true)
                    val message = app.getQuantityString(R.plurals.exported_notes, 1)
                    snackbarView.showFileSnackbar(
                        "$message to '${app.toReadablePath(fileUri)}'",
                        fileUri,
                        selectedExportMimeType,
                    )
                }
            }
        }
    }

    fun exportNotesToFolder(folderUri: Uri, notes: Collection<BaseNote>, snackbarView: View) {
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            app.log(TAG, throwable = throwable)
            actionMode.close(true)
            progress.value = ExportNotesProgress(inProgress = false)
            app.showToast(R.string.something_went_wrong)
        }
        val encrypt = encryptExport
        viewModelScope.launch(exceptionHandler) {
            val ids = notes.map { it.id }.toLongArray()
            val fullNotes =
                withContext(Dispatchers.IO) { baseNoteDao?.getByIds(ids) }
                    ?.takeIf { it.isNotEmpty() } ?: notes
            val counter = AtomicInteger(0)
            progress.value = ExportNotesProgress(total = fullNotes.size)
            when (selectedExportMimeType) {
                ExportMimeType.PDF -> {
                    val folder = DocumentFile.fromTreeUri(app, folderUri)!!
                    val pdfExporter =
                        com.philkes.notallyx.feature.migration.backup.AndroidPdfExporter(app)
                    var failedCount = 0
                    for (note in fullNotes) {
                        val res =
                            com.philkes.notallyx.feature.migration.backup
                                .exportPdfFileFolderSuspend(
                                    app,
                                    note,
                                    folder,
                                    pdfExporter,
                                    encrypt = encrypt,
                                )
                        if (res.isSuccess) {
                            progress.value =
                                ExportNotesProgress(
                                    current = counter.incrementAndGet(),
                                    total = fullNotes.size,
                                )
                        } else {
                            failedCount++
                            app.log(TAG, throwable = res.exceptionOrNull())
                        }
                    }
                    actionMode.close(true)
                    progress.value = ExportNotesProgress(inProgress = false)
                    if (counter.get() > 0) {
                        val message = app.getQuantityString(R.plurals.exported_notes, counter.get())
                        snackbarView.showSnackbar("$message to '${app.toReadablePath(folderUri)}'")
                    }
                    if (failedCount > 0) {
                        app.showToast(R.string.pdf_export_failed)
                    }
                }
                else -> {
                    for (note in fullNotes) {
                        exportPlainTextFileFolder(
                            app,
                            note,
                            selectedExportMimeType,
                            DocumentFile.fromTreeUri(app, folderUri)!!,
                            progress = progress,
                            counter = counter,
                            total = fullNotes.size,
                            encrypt = encrypt,
                        )
                    }
                    actionMode.close(true)
                    progress.value = ExportNotesProgress(inProgress = false)
                    val message = app.getQuantityString(R.plurals.exported_notes, counter.get())
                    snackbarView.showSnackbar("$message to '${app.toReadablePath(folderUri)}'")
                }
            }
        }
    }

    fun exportSelectedNotesToFolder(folderUri: Uri, snackbarView: View) {
        exportNotesToFolder(folderUri, actionMode.selectedNotes.values, snackbarView)
    }

    fun exportSelectedNoteToFile(fileUri: Uri, snackbarView: View) {
        exportNoteToFile(fileUri, actionMode.selectedNotes.values.first(), snackbarView)
    }

    fun selectAll() {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val currentNotes: List<BaseNote> =
                when {
                    keywordFlow.value.isNotEmpty() ->
                        searchResults?.results?.value?.filterIsInstance<BaseNote>() ?: emptyList()
                    currentLabel == CURRENT_LABEL_NONE -> dao.getWithoutLabel(Folder.NOTES).first()
                    !currentLabel.isNullOrEmpty() -> dao.getByLabel(currentLabel!!).first()
                    else -> dao.getByFolder(folder.value).first()
                }
            withContext(Dispatchers.Main) { actionMode.add(currentNotes) }
        }
    }

    fun togglePinSelectedNotes() {
        val baseNotes = actionMode.selectedNotes.values
        val allPinned = baseNotes.isNotEmpty() && baseNotes.all { it.pinned }
        pinBaseNotes(!allPinned)
    }

    fun onLabelsClick(
        onNavigateToLabels: () -> Unit,
        onShowDialog: (Array<String>, Collection<BaseNote>) -> Unit,
    ) {
        val baseNotes = actionMode.selectedNotes.values.toList()
        viewModelScope.launch {
            val labels = getAllLabels()
            if (labels.isNotEmpty()) {
                onShowDialog(labels, baseNotes)
            } else {
                actionMode.close(true)
                onNavigateToLabels()
            }
        }
    }

    fun onChangeColorClick(onShowDialog: (colors: Set<String>, currentColor: String?) -> Unit) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch {
            val colors = withContext(Dispatchers.IO) { dao.getAllColors().toSet() }
            val currentColor =
                actionMode.selectedNotes.values
                    .map { it.color }
                    .distinct()
                    .takeIf { it.size == 1 }
                    ?.firstOrNull()
            onShowDialog(colors, currentColor)
        }
    }

    fun onPinToStatusClick(activity: Activity, onRequestPermission: () -> Unit) {
        val baseNotes = actionMode.selectedNotes.values
        val anyNotPinned = baseNotes.any { !it.isPinnedToStatus }
        if (anyNotPinned) {
            onRequestPermission()
        } else {
            pinBaseNotesToStatusBar(activity, false)
        }
    }

    private fun View.showFileSnackbar(msg: String, fileUri: Uri, mimeType: ExportMimeType) {
        showSnackbar(msg, R.string.open_link) { app.viewFile(fileUri, mimeType.mimeType) }
    }

    companion object {
        private const val TAG = "NotallyRouteViewModel"

        const val CURRENT_LABEL_EMPTY = ""
        val CURRENT_LABEL_NONE: String? = null
    }
}
