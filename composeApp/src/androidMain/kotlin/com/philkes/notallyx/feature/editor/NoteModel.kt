package com.philkes.notallyx.feature.editor

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.Cache
import com.philkes.notallyx.core.common.extensions.deleteAttachments
import com.philkes.notallyx.core.common.extensions.getCurrentFilesDirectory
import com.philkes.notallyx.core.common.extensions.getCurrentImagesDirectory
import com.philkes.notallyx.core.common.extensions.getTempAudioFile
import com.philkes.notallyx.core.common.result.Event
import com.philkes.notallyx.core.common.result.FileError
import com.philkes.notallyx.core.common.result.Progress
import com.philkes.notallyx.core.database.DatabaseNotConnectedException
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AndroidPathProvider
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.ui.extensions.broadcastNotesModified
import com.philkes.notallyx.core.ui.extensions.showToast
import com.philkes.notallyx.core.ui.extensions.toAnnotatedString
import com.philkes.notallyx.core.ui.extensions.toSpanRepresentations
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.FileType
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.deepCopy
import com.philkes.notallyx.data.model.extensions.attachmentsDifferFrom
import com.philkes.notallyx.feature.editor.listitem.init
import com.philkes.notallyx.feature.migration.backup.checkBackupOnSave
import com.philkes.notallyx.feature.migration.backup.importAudio
import com.philkes.notallyx.feature.migration.backup.importFile
import com.philkes.notallyx.feature.migration.imports.txt.extractListItems
import com.philkes.notallyx.feature.migration.imports.txt.findListSyntaxRegex
import com.philkes.notallyx.feature.migration.progress.AddFilesProgress
import com.philkes.notallyx.feature.reminder.NEW_REMINDER_ID
import com.philkes.notallyx.feature.reminder.NoOpReminderScheduler
import com.philkes.notallyx.feature.reminder.ReminderScheduler
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext

data class BackupFile(val targetPath: String, val file: File)

/** Core ViewModel for note content editing, attachments, reminders, and auto-save logic. */
open class NoteModel(
    protected val app: Application,
    val preferences: NotallyXPreferences,
    private val reminderScheduler: ReminderScheduler =
        GlobalContext.getOrNull()?.getOrNull<ReminderScheduler>() ?: NoOpReminderScheduler(),
) : ViewModel() {

    protected val pathProvider: PathProvider = AndroidPathProvider(app)
    val activeDialog = MutableStateFlow<EditorDialogState?>(null)
    val activeBottomSheet = MutableStateFlow<EditorBottomSheetState?>(null)

    protected val database: StateFlow<NotallyDatabase?> = NotallyDatabase.getDatabase(app)
    protected var baseNoteDao: BaseNoteDao? = database.value?.getBaseNoteDao()
    private val attachmentMutex = Mutex()

    var isNewNote = true

    var type = Type.NOTE

    var id = 0L
    var folder = Folder.NOTES
    var color = preferences.defaultNoteColor.value

    var title = String()
    var pinned = false
    var isPinnedToStatus = false
    var timestamp = System.currentTimeMillis()
    var modifiedTimestamp = System.currentTimeMillis()

    val labels = ArrayList<String>()

    var body: TextFieldValue = TextFieldValue()

    val items = ArrayList<ListItem>()

    val images: StateFlow<List<FileAttachment>>
        field = MutableStateFlow<List<FileAttachment>>(emptyList())
    val files: StateFlow<List<FileAttachment>>
        field = MutableStateFlow<List<FileAttachment>>(emptyList())
    val audios: StateFlow<List<Audio>>
        field = MutableStateFlow<List<Audio>>(emptyList())
    val reminders: StateFlow<List<Reminder>>
        field = MutableStateFlow<List<Reminder>>(emptyList())
    val viewMode: StateFlow<NoteViewMode>
        field = MutableStateFlow(NoteViewMode.EDIT)
    val addingFiles: StateFlow<Progress?>
        field = MutableStateFlow<Progress?>(null)
    val eventBus: StateFlow<Event<List<FileError>>?>
        field = MutableStateFlow<Event<List<FileError>>?>(null)

    fun setViewMode(mode: NoteViewMode) {
        viewMode.value = mode
    }

    fun toggleViewMode(): NoteViewMode {
        val newMode =
            when (viewMode.value) {
                NoteViewMode.EDIT -> NoteViewMode.READ_ONLY
                NoteViewMode.READ_ONLY -> NoteViewMode.EDIT
            }
        setViewMode(newMode)
        return newMode
    }

    private var _imageRoot: File? = null
    private var imageRootResolved = false
    var imageRoot: File?
        get() {
            if (!imageRootResolved) {
                _imageRoot =
                    pathProvider.getMediaDirectory("Images", preferences.dataInPublicFolder.value)
                imageRootResolved = true
            }
            return _imageRoot
        }
        set(value) {
            _imageRoot = value
            imageRootResolved = true
        }

    private var _audioRoot: File? = null
    private var audioRootResolved = false
    var audioRoot: File?
        get() {
            if (!audioRootResolved) {
                _audioRoot =
                    pathProvider.getMediaDirectory("Audios", preferences.dataInPublicFolder.value)
                audioRootResolved = true
            }
            return _audioRoot
        }
        set(value) {
            _audioRoot = value
            audioRootResolved = true
        }

    private var _filesRoot: File? = null
    private var filesRootResolved = false
    var filesRoot: File?
        get() {
            if (!filesRootResolved) {
                _filesRoot =
                    pathProvider.getMediaDirectory("Files", preferences.dataInPublicFolder.value)
                filesRootResolved = true
            }
            return _filesRoot
        }
        set(value) {
            _filesRoot = value
            filesRootResolved = true
        }

    var originalNote: BaseNote? = null

    init {
        viewModelScope.launch {
            database.collect { db -> db?.let { baseNoteDao = it.getBaseNoteDao() } }
        }
    }

    fun addAudio() {
        viewModelScope.launch(Dispatchers.IO) {
            val audio = app.importAudio(app.getTempAudioFile(), true)
            attachmentMutex.withLock {
                val copy = ArrayList(audios.value)
                copy.add(audio)
                audios.value = copy
                updateAudios()
            }
        }
    }

    fun deleteAudio(audio: Audio) {
        viewModelScope.launch(Dispatchers.IO) {
            attachmentMutex.withLock {
                val copy = ArrayList(audios.value)
                copy.remove(audio)
                audios.value = copy
                updateAudios()
            }
            app.deleteAttachments(arrayListOf(audio))
        }
    }

    protected suspend fun resolveBaseNoteDao(): BaseNoteDao {
        baseNoteDao?.let {
            return it
        }
        val resolved =
            database.value?.getBaseNoteDao() ?: database.filterNotNull().first().getBaseNoteDao()
        baseNoteDao = resolved
        return resolved
    }

    fun addImages(uris: Array<Uri>) {
        /*
        Regenerate because the directory may have been deleted between the time of activity creation
        and image addition
         */
        imageRoot = app.getCurrentImagesDirectory()
        val targetDir = imageRoot
        if (targetDir == null) {
            app.showToast(R.string.insert_an_sd_card_images)
            return
        }
        addFiles(uris, targetDir, FileType.IMAGE)
    }

    fun addFiles(uris: Array<Uri>) {
        /*
        Regenerate because the directory may have been deleted between the time of activity creation
        and image addition
         */
        filesRoot = app.getCurrentFilesDirectory()
        val targetDir = filesRoot
        if (targetDir == null) {
            app.showToast(R.string.insert_an_sd_card_files)
            return
        }
        addFiles(uris, targetDir, FileType.ANY)
    }

    private fun addFiles(uris: Array<Uri>, directory: File, fileType: FileType) {
        val errorWhileRenaming =
            if (fileType == FileType.IMAGE) {
                R.string.error_while_renaming_image
            } else {
                R.string.error_while_renaming_file
            }
        viewModelScope.launch(Dispatchers.IO) {
            addingFiles.value = AddFilesProgress(total = uris.size)

            val successes = ArrayList<FileAttachment>()
            val errors = ArrayList<FileError>()

            uris.forEachIndexed { index, uri ->
                val (fileAttachment, error) =
                    app.importFile(uri, directory, fileType, errorWhileRenaming)
                fileAttachment?.let { successes.add(it) }
                error?.let { errors.add(it) }
                addingFiles.value = AddFilesProgress(index + 1, uris.size)
            }

            addingFiles.value = AddFilesProgress(inProgress = false)

            if (successes.isNotEmpty()) {
                attachmentMutex.withLock {
                    val copy =
                        when (fileType) {
                            FileType.IMAGE -> ArrayList(images.value)
                            FileType.ANY -> ArrayList(files.value)
                        }
                    copy.addAll(successes)
                    when (fileType) {
                        FileType.IMAGE -> {
                            images.value = copy
                            updateImages()
                        }

                        FileType.ANY -> {
                            files.value = copy
                            updateFiles()
                        }
                    }
                }
            }

            if (errors.isNotEmpty()) {
                eventBus.value = Event(errors)
            }
        }
    }

    fun deleteImages(list: ArrayList<FileAttachment>) {
        viewModelScope.launch(Dispatchers.IO) {
            attachmentMutex.withLock {
                val copy = ArrayList(images.value)
                copy.removeAll(list)
                images.value = copy
                updateImages()
            }
            app.deleteAttachments(list)
        }
    }

    fun deleteFiles(list: ArrayList<FileAttachment>) {
        viewModelScope.launch(Dispatchers.IO) {
            attachmentMutex.withLock {
                val copy = ArrayList(files.value)
                copy.removeAll(list)
                files.value = copy
                updateFiles()
            }
            app.deleteAttachments(list)
        }
    }

    fun setLabels(list: List<String>) {
        labels.clear()
        labels.addAll(list)
    }

    private class PreparedBaseNote(
        val baseNote: BaseNote,
        val originalCopy: BaseNote,
        val bodyValue: TextFieldValue,
        val initializedItems: List<ListItem>,
    )

    private fun prepareLoadedBaseNote(baseNote: BaseNote): PreparedBaseNote {
        val originalCopy = baseNote.deepCopy()
        val annotated = baseNote.body.toAnnotatedString(baseNote.spans)
        val bodyValue =
            TextFieldValue(
                annotatedString = annotated,
                selection = TextRange(annotated.text.length),
            )
        val initializedItems = if (baseNote.items.isEmpty()) emptyList() else baseNote.items.init()
        return PreparedBaseNote(
            baseNote = baseNote,
            originalCopy = originalCopy,
            bodyValue = bodyValue,
            initializedItems = initializedItems,
        )
    }

    protected fun applyLoadedBaseNote(baseNote: BaseNote) {
        applyPreparedBaseNote(prepareLoadedBaseNote(baseNote))
    }

    private fun applyPreparedBaseNote(prepared: PreparedBaseNote) {
        val baseNote = prepared.baseNote
        isNewNote = false
        originalNote = prepared.originalCopy

        this.id = baseNote.id
        folder = baseNote.folder
        color = baseNote.color

        title = baseNote.title
        pinned = baseNote.pinned
        timestamp = baseNote.timestamp
        modifiedTimestamp = baseNote.modifiedTimestamp

        setLabels(baseNote.labels)
        body = prepared.bodyValue

        items.clear()
        items.addAll(prepared.initializedItems)

        images.value = baseNote.images
        files.value = baseNote.files
        audios.value = baseNote.audios
        reminders.value = baseNote.reminders
        setViewMode(baseNote.viewMode)
        isPinnedToStatus = baseNote.isPinnedToStatus
    }

    protected suspend fun insertInitialBaseNote(initialNote: BaseNote): BaseNote {
        val insertedId =
            withContext(Dispatchers.IO) {
                resolveBaseNoteDao().insertSafe(initialNote) { truncatedLen, origLen ->
                    app.showToast(
                        app.getString(
                            R.string.note_too_big_truncating,
                            truncatedLen.toString(),
                            origLen.toString(),
                        )
                    )
                }
            }
        this.id = insertedId
        val persisted = initialNote.copy(id = insertedId)
        originalNote = persisted.deepCopy()
        return persisted
    }

    suspend fun setState(id: Long, createInDb: Boolean = true): Boolean {
        if (id != 0L) {
            isNewNote = false

            val prepared =
                withContext(Dispatchers.IO) {
                    val baseNote = Cache.awaitPending(id) ?: resolveBaseNoteDao().get(id)
                    baseNote?.let { prepareLoadedBaseNote(it) }
                }

            if (prepared != null) {
                applyPreparedBaseNote(prepared)
                return true
            } else {
                app.showToast(R.string.cant_find_note)
                return false
            }
        } else {
            originalNote = createBaseNote(createInDb)
            return true
        }
    }

    private suspend fun createBaseNote(createInDb: Boolean = true): BaseNote {
        val baseNote = getBaseNote()
        if (createInDb) {
            return insertInitialBaseNote(baseNote)
        }
        return baseNote.copy(id = id)
    }

    suspend fun deleteBaseNote(checkAutoSave: Boolean = true) {
        Cache.clearPending(id)
        reminderScheduler.unpinNoteFromNotificationBar(id)
        reminderScheduler.cancelAllRemindersForNote(id, reminders.value)
        withContext(Dispatchers.IO) {
            baseNoteDao?.delete(id) ?: throw DatabaseNotConnectedException()
        }
        app.broadcastNotesModified(id)
        val attachments = ArrayList(images.value + files.value + audios.value)
        if (attachments.isNotEmpty()) {
            withContext(Dispatchers.IO) { app.deleteAttachments(attachments) }
        }
        if (checkAutoSave) {
            app.checkBackupOnSave(preferences, forceFullBackup = true)
        }
    }

    fun setItems(items: List<ListItem>) {
        this.items.clear()
        this.items.addAll(items)
    }

    suspend fun saveNote(checkBackupOnSave: Boolean = true): Long {
        return withContext(Dispatchers.IO) {
            val note = getBaseNote()
            val id =
                baseNoteDao?.insertSafe(note) { truncatedLen, origLen ->
                    app.showToast(
                        app.getString(
                            R.string.note_too_big_truncating,
                            truncatedLen.toString(),
                            origLen.toString(),
                        )
                    )
                } ?: throw DatabaseNotConnectedException()
            if (checkBackupOnSave) {
                checkBackupOnSave(note)
            }
            if (!note.equalContents(originalNote)) {
                val intent =
                    Intent("com.philkes.notallyx.ACTION_UPDATE_NOTIFICATIONS").apply {
                        setClassName(app, "com.philkes.notallyx.feature.reminder.ReminderReceiver")
                        putExtra("notallyx.intent.extra.NOTE_ID", id)
                    }
                app.sendBroadcast(intent)
            }
            this@NoteModel.id = id
            isNewNote = false
            Cache.clearPending(id)
            originalNote = note.copy(id = id).deepCopy()
            return@withContext id
        }
    }

    suspend fun checkBackupOnSave(note: BaseNote = getBaseNote()) {
        app.checkBackupOnSave(
            preferences,
            note = note,
            forceFullBackup = originalNote?.attachmentsDifferFrom(note) == true,
        )
    }

    fun isEmpty(): Boolean {
        return title.isEmpty() &&
            body.text.isEmpty() &&
            items.none { item -> item.body.isNotEmpty() } &&
            files.value.isEmpty() &&
            images.value.isEmpty() &&
            audios.value.isEmpty()
    }

    fun isModified(): Boolean {
        return getBaseNote() != originalNote
    }

    private suspend fun updateImages() {
        withContext(Dispatchers.IO) {
            baseNoteDao?.updateImages(id, images.value) ?: throw DatabaseNotConnectedException()
        }
    }

    private suspend fun updateFiles() {
        withContext(Dispatchers.IO) {
            baseNoteDao?.updateFiles(id, files.value) ?: throw DatabaseNotConnectedException()
        }
    }

    private suspend fun updateAudios() {
        withContext(Dispatchers.IO) {
            baseNoteDao?.updateAudios(id, audios.value) ?: throw DatabaseNotConnectedException()
        }
    }

    fun getBaseNote(): BaseNote {
        val spans = body.annotatedString.toSpanRepresentations()
        val body = this.body.text
        val nonEmptyItems = this.items.filter { item -> item.body.isNotEmpty() }
        return BaseNote(
            id,
            type,
            folder,
            color,
            title,
            pinned,
            timestamp,
            modifiedTimestamp,
            labels,
            body,
            spans,
            nonEmptyItems,
            images.value,
            files.value,
            audios.value,
            reminders.value,
            viewMode.value,
            isPinnedToStatus,
        )
    }

    suspend fun removeReminder(reminder: Reminder) {
        reminderScheduler.cancelReminder(this.id, reminder.id)
        val updatedReminders = reminders.value.filter { it.id != reminder.id }
        updateReminders(updatedReminders)
    }

    suspend fun addReminder(reminder: Reminder) {
        val updatedReminders = ArrayList(reminders.value)
        val newReminder = reminder.copy(id = (updatedReminders.maxOfOrNull { it.id } ?: -1) + 1)
        updatedReminders.add(newReminder)
        updateReminders(updatedReminders)
        reminderScheduler.scheduleReminder(id, newReminder)
    }

    suspend fun updateReminder(updatedReminder: Reminder) {
        if (updatedReminder.id != NEW_REMINDER_ID) {
            reminderScheduler.cancelReminder(id, updatedReminder.id)
        }
        val updatedReminders = reminders.value.toMutableList()
        val idx = updatedReminders.indexOfFirst { it.id == updatedReminder.id }
        if (idx != -1) {
            updatedReminders[idx] = updatedReminder
            updateReminders(updatedReminders)
            reminderScheduler.scheduleReminder(id, updatedReminder)
        }
    }

    private suspend fun updateReminders(updatedReminders: List<Reminder>) {
        reminders.value = updatedReminders
        withContext(Dispatchers.IO) {
            baseNoteDao?.updateReminders(id, updatedReminders)
                ?: throw DatabaseNotConnectedException()
        }
    }

    suspend fun convertTo(noteType: Type) {
        when (noteType) {
            Type.NOTE -> {
                val anyCheckedOrChild = items.any { it.checked || it.isChild }
                val text =
                    if (anyCheckedOrChild) {
                        items.joinToString(separator = "\n") { item ->
                            val indent = if (item.isChild) "    " else ""
                            val check = if (item.checked) "[x]" else "[ ]"
                            "$indent- $check ${item.body}"
                        }
                    } else {
                        items.joinToString(separator = "\n") { it.body }
                    }
                body =
                    TextFieldValue(
                        annotatedString = AnnotatedString(text),
                        selection = TextRange(text.length),
                    )
                type = Type.NOTE
                setItems(ArrayList())
            }
            Type.LIST -> {
                val text = body.text
                val listSyntaxRegex =
                    text.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
                if (listSyntaxRegex != null) {
                    setItems(text.extractListItems(listSyntaxRegex).init())
                } else {
                    setItems(
                        text
                            .lines()
                            .mapIndexed { idx, itemText ->
                                ListItem(itemText, false, false, idx, mutableListOf())
                            }
                            .init()
                    )
                }
                type = Type.LIST
                body = TextFieldValue()
            }
        }
        Cache.list = ArrayList()
        saveNote(checkBackupOnSave = false)
    }

    suspend fun refreshOriginalNote() {
        if (id == 0L) return
        val baseNote =
            withContext(Dispatchers.IO) {
                baseNoteDao?.get(id) ?: throw DatabaseNotConnectedException()
            }
        if (baseNote == null) return
        originalNote = baseNote.deepCopy()
        reminders.value = baseNote.reminders
    }
}
