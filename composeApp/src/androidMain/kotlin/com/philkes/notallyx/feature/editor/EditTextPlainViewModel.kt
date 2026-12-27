package com.philkes.notallyx.feature.editor

import android.app.Application
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.viewModelScope
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.extensions.findAllOccurrences
import com.philkes.notallyx.core.platform.AndroidFileStorage
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.platform.FileStorage
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.security.TextEncryption
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.editor.history.ChangeHistory
import com.philkes.notallyx.feature.editor.history.changes.NoteBodyDeltaChange
import com.philkes.notallyx.feature.editor.history.computeBodyDelta
import com.philkes.notallyx.feature.editor.screens.SearchState
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditTextPlainViewModel(
    app: Application,
    preferences: NotallyXPreferences,
    private val fileStorage: FileStorage = AndroidFileStorage(app),
) : NoteModel(app, preferences) {

    private val changeHistory = ChangeHistory()

    /** Content of an encrypted file which has not been decrypted yet */
    private var encryptedContent: String? = null

    /** Set after decrypting, so that saving encrypts the file again */
    private var filePassword: String? = null

    /** Writing is only allowed after the file has been read (and decrypted) successfully */
    private var isReady = false

    /** The file this editor was opened with, unlike [_fileUri] not changed by "Save as" */
    private var openedUriString: String? = null

    private var loadJob: Job? = null

    private val _title = MutableStateFlow("")
    private val _bodyValue = MutableStateFlow(TextFieldValue())
    private val _fileUri = MutableStateFlow<PlatformUri?>(null)
    private val _isLoading = MutableStateFlow(false)
    private val _searchState = MutableStateFlow(SearchState())
    private val _dialogState = MutableStateFlow<EditTextPlainDialogState?>(null)

    private val _sideEffects = Channel<EditTextPlainSideEffect>(Channel.BUFFERED)
    val sideEffects: Flow<EditTextPlainSideEffect> = _sideEffects.receiveAsFlow()

    private data class FileData(
        val title: String,
        val body: TextFieldValue,
        val uri: PlatformUri?,
        val loading: Boolean,
    )

    val uiState: StateFlow<EditTextPlainUiState> =
        combine(
                combine(_title, _bodyValue, _fileUri, _isLoading) { title, body, uri, loading ->
                    FileData(title, body, uri, loading)
                },
                _searchState,
                _dialogState,
                changeHistory.canUndo,
                changeHistory.canRedo,
            ) { fileData, search, dialog, canUndo, canRedo ->
                EditTextPlainUiState(
                    title = fileData.title,
                    bodyValue = fileData.body,
                    fileUri = fileData.uri,
                    isLoading = fileData.loading,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    color = color,
                    searchState = search,
                    activeDialog = dialog,
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = EditTextPlainUiState(isLoading = true),
            )

    fun onAction(action: EditTextPlainAction) {
        when (action) {
            is EditTextPlainAction.Init -> init(action.fileUriString)
            is EditTextPlainAction.TitleChanged -> {
                _title.value = action.title
                title = action.title
            }
            is EditTextPlainAction.BodyChanged -> applyBodyChange(action.bodyValue)
            is EditTextPlainAction.SearchQueryChanged -> onSearchQueryChange(action.query)
            is EditTextPlainAction.NextSearchResult -> onNextSearchResult()
            is EditTextPlainAction.PrevSearchResult -> onPrevSearchResult()
            is EditTextPlainAction.CloseSearch -> endSearch()
            is EditTextPlainAction.StartSearch -> {
                _searchState.update { it.copy(isActive = true) }
            }
            is EditTextPlainAction.Undo -> changeHistory.undo()
            is EditTextPlainAction.Redo -> changeHistory.redo()
            is EditTextPlainAction.Save -> {
                // A failed or interrupted overwrite would destroy the only copy of an encrypted
                // file, therefore it is always saved as a new one
                if (filePassword != null) {
                    viewModelScope.launch {
                        _sideEffects.send(
                            EditTextPlainSideEffect.ShowToast(R.string.save_encrypted_as_copy)
                        )
                    }
                    onAction(EditTextPlainAction.RequestSaveAs)
                } else {
                    _fileUri.value?.let { saveToUri(it) }
                }
            }
            is EditTextPlainAction.SaveToUri -> saveToUri(action.uri)
            is EditTextPlainAction.RequestSaveAs -> {
                if (!isReady) return
                val name = _title.value.ifEmpty { "note.txt" }
                viewModelScope.launch {
                    _sideEffects.send(EditTextPlainSideEffect.LaunchSaveAs(name))
                }
            }
            is EditTextPlainAction.ConvertToNote -> convertToTextNote()
            is EditTextPlainAction.Decrypt -> decrypt(action.password)
            is EditTextPlainAction.DismissDialog -> {
                _dialogState.value = null
                if (encryptedContent != null) {
                    onAction(EditTextPlainAction.BackClicked)
                }
            }
            is EditTextPlainAction.BackClicked -> {
                viewModelScope.launch { _sideEffects.send(EditTextPlainSideEffect.NavigateBack) }
            }
        }
    }

    private fun init(fileUriString: String?) {
        // Keep the decrypted text (and unsaved edits) e.g. after a configuration change
        if (filePassword != null && openedUriString == fileUriString) return
        loadJob?.cancel()
        openedUriString = fileUriString
        isReady = false
        encryptedContent = null
        filePassword = null
        loadJob = viewModelScope.launch {
            type = Type.NOTE
            changeHistory.reset()
            setState(0L, createInDb = false)

            val uri = fileUriString?.let { PlatformUri(it) }
            _fileUri.value = uri

            if (uri != null) {
                val fileName = fileStorage.getFileName(uri) ?: ""
                _title.value = fileName
                title = fileName

                _isLoading.value = true
                val text =
                    withContext(Dispatchers.IO) {
                        try {
                            fileStorage.openInputStream(uri)?.use { stream ->
                                stream.bufferedReader().readText()
                            }
                        } catch (e: Exception) {
                            AppLogger.e("EditTextPlainViewModel", "Failed to read file", e)
                            null
                        }
                    }
                if (text == null) {
                    _dialogState.value =
                        EditTextPlainDialogState.Error(
                            titleResId = R.string.something_went_wrong,
                            message = null,
                        )
                } else if (TextEncryption.isEncrypted(text)) {
                    encryptedContent = text
                    _bodyValue.value = TextFieldValue()
                    _dialogState.value = EditTextPlainDialogState.DecryptPassword()
                } else {
                    showText(text)
                    isReady = true
                }
                _isLoading.value = false
            } else {
                isReady = true
                _isLoading.value = false
            }
        }
    }

    private fun showText(text: String) {
        val newBody = TextFieldValue(AnnotatedString(text), TextRange(text.length))
        _bodyValue.value = newBody
        body = newBody
    }

    private fun decrypt(password: String) {
        val content = encryptedContent ?: return
        _dialogState.value = null
        _isLoading.value = true
        loadJob = viewModelScope.launch {
            val result =
                withContext(Dispatchers.Default) {
                    runCatching { TextEncryption.decrypt(content, password) }
                }
            result
                .onSuccess { text ->
                    encryptedContent = null
                    filePassword = password
                    showText(text)
                    isReady = true
                }
                .onFailure { e ->
                    AppLogger.e("EditTextPlainViewModel", "Failed to decrypt file", e)
                    _dialogState.value =
                        EditTextPlainDialogState.DecryptPassword(wrongPassword = true)
                }
            _isLoading.value = false
        }
    }

    private fun applyBodyChange(newBody: TextFieldValue) {
        val oldBody = _bodyValue.value
        if (newBody.annotatedString != oldBody.annotatedString) {
            val delta =
                computeBodyDelta(
                    oldValue = oldBody,
                    newValue = newBody,
                    notallyModel = this,
                    onBodyUpdated = { restored ->
                        _bodyValue.value = restored
                        body = restored
                        if (_searchState.value.isActive) {
                            updateSearchResults(_searchState.value.query)
                        }
                    },
                )
            if (delta != null) {
                pushBodyChange(delta)
            }
        }
        _bodyValue.value = newBody
        body = newBody
        if (_searchState.value.isActive) {
            updateSearchResults(_searchState.value.query)
        }
    }

    private fun pushBodyChange(change: NoteBodyDeltaChange) {
        val top = changeHistory.peek()
        if (
            !changeHistory.canRedo.value && (top is NoteBodyDeltaChange) && top.tryMergeWith(change)
        ) {
            // Merged
        } else {
            changeHistory.push(change)
        }
    }

    private fun updateSearchResults(query: String) {
        if (query.isEmpty()) {
            _searchState.update { it.copy(resultsCount = 0, resultPos = 0) }
            return
        }
        val text = _bodyValue.value.text
        val occurrences = text.findAllOccurrences(query)
        val count = occurrences.size
        _searchState.update { current ->
            val pos =
                if (count > 0) {
                    if (current.resultPos >= count) count - 1 else current.resultPos
                } else 0
            current.copy(resultsCount = count, resultPos = pos)
        }
    }

    private fun onSearchQueryChange(query: String) {
        _searchState.update { it.copy(query = query) }
        updateSearchResults(query)
    }

    private fun onNextSearchResult() {
        _searchState.update { current ->
            if (current.resultsCount > 0) {
                current.copy(resultPos = (current.resultPos + 1) % current.resultsCount)
            } else current
        }
    }

    private fun onPrevSearchResult() {
        _searchState.update { current ->
            if (current.resultsCount > 0) {
                val newPos =
                    if (current.resultPos > 0) current.resultPos - 1 else current.resultsCount - 1
                current.copy(resultPos = newPos)
            } else current
        }
    }

    private fun endSearch() {
        _searchState.value = SearchState()
    }

    private fun saveToUri(uri: PlatformUri) {
        if (!isReady) return
        val password = filePassword
        if (password != null && uri.uriString == openedUriString) {
            viewModelScope.launch {
                _sideEffects.send(
                    EditTextPlainSideEffect.ShowToast(R.string.save_encrypted_as_copy)
                )
            }
            return
        }
        val textToSave = _bodyValue.value.text
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val content = password?.let { TextEncryption.encrypt(textToSave, it) } ?: textToSave
                val outputStream =
                    fileStorage.openOutputStream(uri)
                        ?: throw IOException("Failed to open output stream for URI: $uri")
                outputStream.use { it.write(content.toByteArray()) }

                _fileUri.value = uri
                val fileName = fileStorage.getFileName(uri)
                if (!fileName.isNullOrEmpty()) {
                    _title.value = fileName
                    title = fileName
                }
                _sideEffects.send(EditTextPlainSideEffect.ShowToast(R.string.saved_to_device))
            } catch (e: Exception) {
                _dialogState.value =
                    EditTextPlainDialogState.Error(
                        titleResId = R.string.something_went_wrong,
                        message = e.message,
                    )
            }
        }
    }

    private fun convertToTextNote() {
        if (!isReady) return
        viewModelScope.launch {
            title = _title.value
            body = _bodyValue.value
            type = Type.NOTE
            val noteId = saveNote(checkBackupOnSave = false)
            _sideEffects.send(EditTextPlainSideEffect.NavigateToEditNote(noteId))
        }
    }
}
