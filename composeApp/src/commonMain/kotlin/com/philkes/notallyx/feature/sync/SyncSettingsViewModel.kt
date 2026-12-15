package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.preference.SecurePreferencesStore
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.feature.sync.webdav.SmbTargetParser
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SyncSettingsViewModel(
    private val syncCoordinator: SyncCoordinator,
    private val securePreferencesStore: SecurePreferencesStore,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val encryptionFeatureEnabled: Boolean = SyncConfig.FEATURE_FLAG_SYNC_ENCRYPTION,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val _uiState =
        MutableStateFlow(
            syncCoordinator.config.value.let { initialConfig ->
                SyncSettingsUiState(
                    backendType = initialConfig.backendType,
                    serverUrl = initialConfig.serverUrl,
                    smbShareName = initialConfig.smbShareName,
                    smbDomain = initialConfig.smbDomain,
                    remoteBasePath = initialConfig.remoteBasePath.ifEmpty { "/NotallyX" },
                    localFolderUri = initialConfig.localFolderUri,
                    localFolderDisplayName =
                        initialConfig.localFolderDisplayName.ifEmpty {
                            initialConfig.localFolderUri
                        },
                    username = initialConfig.username,
                    isEncryptionFeatureEnabled = encryptionFeatureEnabled,
                    encryptionEnabled =
                        if (encryptionFeatureEnabled) initialConfig.encryptionEnabled else false,
                    allowInsecureHttp = initialConfig.allowInsecureHttp,
                    enabled = initialConfig.enabled,
                    autoSyncEnabled = initialConfig.autoSyncEnabled,
                    syncIntervalMinutes = initialConfig.syncIntervalMinutes,
                    syncStatus = syncCoordinator.status.value,
                )
            }
        )
    val uiState: StateFlow<SyncSettingsUiState> = _uiState.asStateFlow()

    private val _sideEffects = Channel<SyncSettingsSideEffect>(Channel.BUFFERED)
    val sideEffects: Flow<SyncSettingsSideEffect> = _sideEffects.receiveAsFlow()

    init {
        scope.launch {
            val secrets = runCatching { securePreferencesStore.dataStore.data.first() }.getOrNull()
            val storedPassword = secrets?.syncPassword.orEmpty()
            _uiState.update { state ->
                state.copy(
                    password = state.password.ifEmpty { storedPassword },
                    hasStoredPassword = storedPassword.isNotEmpty(),
                    hasStoredPassphrase =
                        if (encryptionFeatureEnabled) !secrets?.syncPassphrase.isNullOrEmpty()
                        else false,
                )
            }
        }
        scope.launch {
            syncCoordinator.status.collect { status ->
                _uiState.update { current ->
                    val updatedDialog =
                        if (
                            encryptionFeatureEnabled &&
                                status is SyncStatus.Error &&
                                (status.error is SyncError.PassphraseRequired ||
                                    status.error is SyncError.InvalidPassphrase) &&
                                current.activeDialog == null
                        ) {
                            SyncSettingsDialogState.EnterPassphrase(
                                isRetry = status.error is SyncError.InvalidPassphrase
                            )
                        } else {
                            current.activeDialog
                        }
                    current.copy(syncStatus = status, activeDialog = updatedDialog)
                }
            }
        }
        scope.launch {
            syncCoordinator.config.collect { cfg ->
                _uiState.update { current ->
                    current.copy(
                        enabled = cfg.enabled,
                        autoSyncEnabled = cfg.autoSyncEnabled,
                        syncIntervalMinutes = cfg.syncIntervalMinutes,
                        allowInsecureHttp = cfg.allowInsecureHttp || current.allowInsecureHttp,
                    )
                }
            }
        }
    }

    fun onAction(action: SyncSettingsAction) {
        when (action) {
            is SyncSettingsAction.BackendTypeSelected -> {
                _uiState.update {
                    it.copy(
                        backendType = action.backendType,
                        connectionTest = ConnectionTestState.Idle,
                    )
                }
            }
            is SyncSettingsAction.ServerUrlChanged -> {
                _uiState.update { current ->
                    if (current.backendType == SyncBackendType.SMB) {
                        val parsed = SmbTargetParser.trySplitUncOrSmbUrl(action.value)
                        if (parsed != null) {
                            current.copy(
                                serverUrl = parsed.hostAndPort,
                                smbShareName = parsed.shareName,
                                remoteBasePath =
                                    parsed.remoteBasePath.ifEmpty { current.remoteBasePath },
                                allowInsecureHttp = false,
                                connectionTest = ConnectionTestState.Idle,
                            )
                        } else {
                            current.copy(
                                serverUrl = action.value,
                                allowInsecureHttp = false,
                                connectionTest = ConnectionTestState.Idle,
                            )
                        }
                    } else {
                        current.copy(
                            serverUrl = action.value,
                            allowInsecureHttp = false,
                            connectionTest = ConnectionTestState.Idle,
                        )
                    }
                }
            }
            is SyncSettingsAction.SmbShareNameChanged -> {
                _uiState.update {
                    it.copy(smbShareName = action.value, connectionTest = ConnectionTestState.Idle)
                }
            }
            is SyncSettingsAction.SmbDomainChanged -> {
                _uiState.update {
                    it.copy(smbDomain = action.value, connectionTest = ConnectionTestState.Idle)
                }
            }
            is SyncSettingsAction.RemoteBasePathChanged -> {
                _uiState.update {
                    it.copy(
                        remoteBasePath = action.value,
                        connectionTest = ConnectionTestState.Idle,
                    )
                }
            }
            is SyncSettingsAction.LocalFolderPathChanged -> {
                _uiState.update {
                    it.copy(
                        localFolderUri = action.path,
                        localFolderDisplayName = action.path,
                        connectionTest = ConnectionTestState.Idle,
                    )
                }
            }
            is SyncSettingsAction.ChooseLocalFolderClicked -> {
                scope.launch { _sideEffects.send(SyncSettingsSideEffect.LaunchFolderPicker) }
            }
            is SyncSettingsAction.LocalFolderPicked -> {
                _uiState.update {
                    it.copy(
                        localFolderUri = action.uri,
                        localFolderDisplayName = action.displayName.ifBlank { action.uri },
                        connectionTest = ConnectionTestState.Idle,
                    )
                }
            }
            is SyncSettingsAction.UsernameChanged -> {
                _uiState.update {
                    it.copy(username = action.value, connectionTest = ConnectionTestState.Idle)
                }
            }
            is SyncSettingsAction.PasswordChanged -> {
                _uiState.update {
                    it.copy(password = action.value, connectionTest = ConnectionTestState.Idle)
                }
            }
            is SyncSettingsAction.ToggleEncryption -> {
                if (encryptionFeatureEnabled) {
                    _uiState.update { it.copy(encryptionEnabled = action.enabled) }
                }
            }
            is SyncSettingsAction.PassphraseChanged -> {
                if (encryptionFeatureEnabled) {
                    _uiState.update { it.copy(encryptionPassphrase = action.value) }
                }
            }
            is SyncSettingsAction.ToggleEnabled -> {
                scope.launch { syncCoordinator.setEnabled(action.enabled) }
            }
            is SyncSettingsAction.ToggleAutoSync -> {
                val interval = _uiState.value.syncIntervalMinutes
                scope.launch { syncCoordinator.setAutoSync(action.enabled, interval) }
            }
            is SyncSettingsAction.SelectIntervalClicked -> {
                _uiState.update {
                    it.copy(
                        activeDialog =
                            SyncSettingsDialogState.SelectInterval(it.syncIntervalMinutes)
                    )
                }
            }
            is SyncSettingsAction.IntervalSelected -> {
                val autoEnabled = _uiState.value.autoSyncEnabled
                _uiState.update {
                    it.copy(syncIntervalMinutes = action.minutes, activeDialog = null)
                }
                scope.launch { syncCoordinator.setAutoSync(autoEnabled, action.minutes) }
            }
            is SyncSettingsAction.TestConnectionClicked -> {
                val state = _uiState.value
                if (needsHttpConfirmation(state)) {
                    _uiState.update {
                        it.copy(
                            activeDialog =
                                SyncSettingsDialogState.ConfirmInsecureHttp(
                                    url = state.serverUrl.trim(),
                                    isSaveAction = false,
                                )
                        )
                    }
                } else {
                    performTestConnection()
                }
            }
            is SyncSettingsAction.BrowseRemoteFoldersClicked -> {
                val state = _uiState.value
                if (!state.canBrowseRemoteFolders) return
                _uiState.update {
                    it.copy(
                        activeDialog =
                            SyncSettingsDialogState.BrowseRemoteFolders(
                                currentPath = "",
                                isLoading = true,
                            )
                    )
                }
                loadRemoteFolders("")
            }
            is SyncSettingsAction.NavigateRemoteFolder -> {
                val normalized = SyncConfig.normalizeRemotePath(action.path)
                _uiState.update { current ->
                    val dialog =
                        current.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                            ?: return@update current
                    current.copy(
                        activeDialog =
                            dialog.copy(
                                currentPath = normalized,
                                isLoading = true,
                                error = null,
                                errorDetails = null,
                                showNewFolderInput = false,
                                newFolderName = "",
                                newFolderError = null,
                                newFolderErrorDetails = null,
                            )
                    )
                }
                loadRemoteFolders(normalized)
            }
            is SyncSettingsAction.NavigateRemoteFolderUp -> {
                val dialog =
                    _uiState.value.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                        ?: return
                val parentPath = parentRemotePath(dialog.currentPath)
                onAction(SyncSettingsAction.NavigateRemoteFolder(parentPath))
            }
            is SyncSettingsAction.RefreshRemoteFolders -> {
                val dialog =
                    _uiState.value.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                        ?: return
                _uiState.update {
                    it.copy(
                        activeDialog =
                            dialog.copy(isLoading = true, error = null, errorDetails = null)
                    )
                }
                loadRemoteFolders(dialog.currentPath)
            }
            is SyncSettingsAction.ToggleNewRemoteFolderInput -> {
                _uiState.update { current ->
                    val dialog =
                        current.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                            ?: return@update current
                    current.copy(
                        activeDialog =
                            dialog.copy(
                                showNewFolderInput = action.visible,
                                newFolderName = if (action.visible) dialog.newFolderName else "",
                                newFolderError = null,
                                newFolderErrorDetails = null,
                            )
                    )
                }
            }
            is SyncSettingsAction.NewRemoteFolderNameChanged -> {
                _uiState.update { current ->
                    val dialog =
                        current.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                            ?: return@update current
                    current.copy(
                        activeDialog =
                            dialog.copy(
                                newFolderName = action.name,
                                newFolderError = null,
                                newFolderErrorDetails = null,
                            )
                    )
                }
            }
            is SyncSettingsAction.CreateRemoteFolderConfirmed -> {
                performCreateRemoteFolder()
            }
            is SyncSettingsAction.SelectCurrentRemoteFolder -> {
                val dialog =
                    _uiState.value.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                        ?: return
                val chosenPath = dialog.currentPath.ifEmpty { "/" }
                _uiState.update {
                    it.copy(
                        remoteBasePath = chosenPath,
                        connectionTest = ConnectionTestState.Idle,
                        activeDialog = null,
                    )
                }
                performTestConnection()
            }
            is SyncSettingsAction.SaveAndEnableClicked -> {
                val state = _uiState.value
                if (!state.canSave) return
                if (needsHttpConfirmation(state)) {
                    _uiState.update {
                        it.copy(
                            activeDialog =
                                SyncSettingsDialogState.ConfirmInsecureHttp(
                                    url = state.serverUrl.trim(),
                                    isSaveAction = true,
                                )
                        )
                    }
                } else {
                    performSaveAndSync()
                }
            }
            is SyncSettingsAction.ConfirmInsecureHttp -> {
                val dialog =
                    _uiState.value.activeDialog as? SyncSettingsDialogState.ConfirmInsecureHttp
                _uiState.update { it.copy(allowInsecureHttp = true, activeDialog = null) }
                if (dialog?.isSaveAction == true) {
                    performSaveAndSync()
                } else {
                    performTestConnection()
                }
            }
            is SyncSettingsAction.SyncNowClicked -> {
                scope.launch { syncCoordinator.syncNow() }
            }
            is SyncSettingsAction.DisconnectClicked -> {
                _uiState.update {
                    it.copy(activeDialog = SyncSettingsDialogState.ConfirmDisconnect)
                }
            }
            is SyncSettingsAction.ConfirmDisconnect -> {
                _uiState.update { it.copy(activeDialog = null) }
                scope.launch {
                    syncCoordinator.disconnect()
                    _uiState.update { current ->
                        current.copy(
                            password = "",
                            hasStoredPassword = false,
                            encryptionPassphrase = "",
                            hasStoredPassphrase = false,
                            enabled = false,
                            syncStatus = SyncStatus.Disabled,
                            connectionTest = ConnectionTestState.Idle,
                            isSaving = false,
                            activeDialog = null,
                        )
                    }
                }
            }
            is SyncSettingsAction.SubmitPassphrase -> {
                if (encryptionFeatureEnabled) {
                    _uiState.update {
                        it.copy(
                            encryptionEnabled = true,
                            encryptionPassphrase = action.passphrase,
                            activeDialog = null,
                        )
                    }
                    performSaveAndSync()
                }
            }
            is SyncSettingsAction.DismissConflictNotice -> {
                scope.launch { syncCoordinator.dismissConflictNotice() }
            }
            is SyncSettingsAction.DeleteCorruptFilesClicked -> {
                if (action.files.isNotEmpty() && !_uiState.value.isDeletingCorruptFiles) {
                    _uiState.update {
                        it.copy(
                            activeDialog =
                                SyncSettingsDialogState.ConfirmDeleteCorruptFiles(action.files)
                        )
                    }
                }
            }
            is SyncSettingsAction.ConfirmDeleteCorruptFiles -> {
                val dialog =
                    _uiState.value.activeDialog
                        as? SyncSettingsDialogState.ConfirmDeleteCorruptFiles ?: return
                _uiState.update { it.copy(activeDialog = null, isDeletingCorruptFiles = true) }
                performDeleteCorruptFiles(dialog.files)
            }
            is SyncSettingsAction.DismissDialog -> {
                _uiState.update { it.copy(activeDialog = null) }
            }
            is SyncSettingsAction.BackClicked -> {
                scope.launch { _sideEffects.send(SyncSettingsSideEffect.NavigateBack) }
            }
            is SyncSettingsAction.OpenDocs -> {
                scope.launch {
                    _sideEffects.send(SyncSettingsSideEffect.OpenBrowser(DocsLinks.sync))
                }
            }
        }
    }

    private fun needsHttpConfirmation(state: SyncSettingsUiState): Boolean =
        state.backendType == SyncBackendType.WEBDAV &&
            state.serverUrl.trim().startsWith("http://", ignoreCase = true) &&
            !state.allowInsecureHttp

    private fun buildCredentials(state: SyncSettingsUiState, effectivePassword: String) =
        WebDavCredentials(
            serverUrl = state.serverUrl.trim(),
            remoteBasePath = state.remoteBasePath.trim(),
            username = state.username.trim(),
            password = effectivePassword,
            allowInsecureHttp = state.allowInsecureHttp,
            backendType = state.backendType,
            localFolderUri = state.localFolderUri.trim(),
            smbShareName = state.smbShareName.trim(),
            smbDomain = state.smbDomain.trim(),
        )

    private fun parentRemotePath(path: String): String {
        val normalized = SyncConfig.normalizeRemotePath(path)
        if (normalized.isEmpty()) return ""
        val lastSlash = normalized.lastIndexOf('/')
        return if (lastSlash <= 0) "" else normalized.substring(0, lastSlash)
    }

    private suspend fun resolveEffectivePassword(state: SyncSettingsUiState): String {
        if (state.password.isNotEmpty()) return state.password
        if (state.backendType == SyncBackendType.SMB && state.username.isBlank()) return ""
        val secrets = runCatching { securePreferencesStore.dataStore.data.first() }.getOrNull()
        return secrets?.syncPassword.orEmpty()
    }

    private fun loadRemoteFolders(path: String) {
        val state = _uiState.value
        scope.launch {
            try {
                val effectivePassword = resolveEffectivePassword(state)
                val creds = buildCredentials(state, effectivePassword)
                val result = syncCoordinator.listRemoteFolders(creds, path)
                _uiState.update { current ->
                    val dialog =
                        current.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                            ?: return@update current
                    if (dialog.currentPath != path) return@update current
                    result.fold(
                        onSuccess = { folders ->
                            current.copy(
                                activeDialog =
                                    dialog.copy(
                                        folders = folders,
                                        isLoading = false,
                                        error = null,
                                        errorDetails = null,
                                    )
                            )
                        },
                        onFailure = { throwable ->
                            val err =
                                (throwable as? SyncException)?.error
                                    ?: SyncError.Unexpected(
                                        throwable.message ?: "Unable to list folders"
                                    )
                            val details =
                                SyncDiagnostics.formatThrowableDetails(
                                    throwable,
                                    listOf(effectivePassword, state.encryptionPassphrase),
                                )
                            current.copy(
                                activeDialog =
                                    dialog.copy(
                                        isLoading = false,
                                        error = err,
                                        errorDetails = details,
                                    )
                            )
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                AppLogger.e(TAG, "Unexpected error listing remote folders at '$path'", t)
                val err =
                    (t as? SyncException)?.error
                        ?: SyncError.Unexpected(t.message ?: "Unable to list folders")
                val details =
                    SyncDiagnostics.formatThrowableDetails(
                        t,
                        listOf(state.password, state.encryptionPassphrase),
                    )
                _uiState.update { current ->
                    val dialog =
                        current.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                            ?: return@update current
                    current.copy(
                        activeDialog =
                            dialog.copy(isLoading = false, error = err, errorDetails = details)
                    )
                }
            }
        }
    }

    private fun performCreateRemoteFolder() {
        val state = _uiState.value
        val dialog = state.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders ?: return
        val folderName = dialog.newFolderName.trim()
        if (folderName.isEmpty()) return

        _uiState.update {
            it.copy(
                activeDialog =
                    dialog.copy(
                        isCreatingFolder = true,
                        newFolderError = null,
                        newFolderErrorDetails = null,
                    )
            )
        }

        scope.launch {
            try {
                val effectivePassword = resolveEffectivePassword(state)
                val creds = buildCredentials(state, effectivePassword)
                val result =
                    syncCoordinator.createRemoteFolder(creds, dialog.currentPath, folderName)
                result.fold(
                    onSuccess = { createdPath ->
                        _uiState.update { current ->
                            val active =
                                current.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                                    ?: return@update current
                            current.copy(
                                activeDialog =
                                    active.copy(
                                        currentPath = createdPath,
                                        isLoading = true,
                                        isCreatingFolder = false,
                                        showNewFolderInput = false,
                                        newFolderName = "",
                                        newFolderError = null,
                                        newFolderErrorDetails = null,
                                        error = null,
                                        errorDetails = null,
                                    )
                            )
                        }
                        loadRemoteFolders(createdPath)
                    },
                    onFailure = { throwable ->
                        val err =
                            (throwable as? SyncException)?.error
                                ?: SyncError.Unexpected(
                                    throwable.message ?: "Unable to create folder"
                                )
                        val details =
                            SyncDiagnostics.formatThrowableDetails(
                                throwable,
                                listOf(effectivePassword, state.encryptionPassphrase),
                            )
                        _uiState.update { current ->
                            val active =
                                current.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                                    ?: return@update current
                            current.copy(
                                activeDialog =
                                    active.copy(
                                        isCreatingFolder = false,
                                        newFolderError = err,
                                        newFolderErrorDetails = details,
                                    )
                            )
                        }
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                AppLogger.e(TAG, "Unexpected error creating remote folder '$folderName'", t)
                val err =
                    (t as? SyncException)?.error
                        ?: SyncError.Unexpected(t.message ?: "Unable to create folder")
                val details =
                    SyncDiagnostics.formatThrowableDetails(
                        t,
                        listOf(state.password, state.encryptionPassphrase),
                    )
                _uiState.update { current ->
                    val active =
                        current.activeDialog as? SyncSettingsDialogState.BrowseRemoteFolders
                            ?: return@update current
                    current.copy(
                        activeDialog =
                            active.copy(
                                isCreatingFolder = false,
                                newFolderError = err,
                                newFolderErrorDetails = details,
                            )
                    )
                }
            }
        }
    }

    private fun performTestConnection() {
        val state = _uiState.value
        _uiState.update { it.copy(connectionTest = ConnectionTestState.Testing) }
        scope.launch {
            try {
                val effectivePassword = resolveEffectivePassword(state)
                val creds = buildCredentials(state, effectivePassword)
                val result = syncCoordinator.testConnection(creds)
                result.fold(
                    onSuccess = {
                        _uiState.update { it.copy(connectionTest = ConnectionTestState.Success) }
                        _sideEffects.send(SyncSettingsSideEffect.ShowTestConnectionSuccess)
                    },
                    onFailure = { throwable ->
                        val err =
                            (throwable as? SyncException)?.error
                                ?: SyncError.Unexpected(throwable.message ?: "Connection failed")
                        val details =
                            SyncDiagnostics.formatThrowableDetails(
                                throwable,
                                listOf(effectivePassword, state.encryptionPassphrase),
                            )
                        _uiState.update {
                            it.copy(connectionTest = ConnectionTestState.Failure(err, details))
                        }
                        _sideEffects.send(SyncSettingsSideEffect.ShowSyncError(err))
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                AppLogger.e(TAG, "Unexpected error during connection test", t)
                val err =
                    (t as? SyncException)?.error
                        ?: SyncError.Unexpected(t.message ?: "Connection failed")
                val details =
                    SyncDiagnostics.formatThrowableDetails(
                        t,
                        listOf(state.password, state.encryptionPassphrase),
                    )
                _uiState.update {
                    it.copy(connectionTest = ConnectionTestState.Failure(err, details))
                }
                _sideEffects.send(SyncSettingsSideEffect.ShowSyncError(err))
            }
        }
    }

    private fun performSaveAndSync() {
        val state = _uiState.value
        _uiState.update { it.copy(isSaving = true, connectionTest = ConnectionTestState.Testing) }
        scope.launch {
            try {
                val creds = buildCredentials(state, state.password)
                val effectiveEncryptionEnabled = state.encryptionEnabled && encryptionFeatureEnabled
                val effectivePassphrase =
                    if (effectiveEncryptionEnabled) state.encryptionPassphrase else ""
                val saveRes =
                    syncCoordinator.saveConfiguration(
                        credentials = creds,
                        encryptionEnabled = effectiveEncryptionEnabled,
                        encryptionPassphrase = effectivePassphrase,
                        autoSyncEnabled = state.autoSyncEnabled,
                        syncIntervalMinutes = state.syncIntervalMinutes,
                        enableSync = true,
                        localFolderDisplayName = state.localFolderDisplayName,
                    )
                saveRes.fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                hasStoredPassword =
                                    (state.backendType == SyncBackendType.WEBDAV ||
                                        (state.backendType == SyncBackendType.SMB &&
                                            state.username.isNotBlank())) &&
                                        (state.password.isNotEmpty() || state.hasStoredPassword),
                                encryptionPassphrase = "",
                                hasStoredPassphrase = effectiveEncryptionEnabled,
                                connectionTest = ConnectionTestState.Success,
                                enabled = true,
                            )
                        }
                        syncCoordinator.syncNow()
                    },
                    onFailure = { throwable ->
                        val err =
                            (throwable as? SyncException)?.error
                                ?: SyncError.Unexpected(throwable.message ?: "Save failed")
                        val details =
                            SyncDiagnostics.formatThrowableDetails(
                                throwable,
                                listOf(state.password, state.encryptionPassphrase),
                            )
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                connectionTest = ConnectionTestState.Failure(err, details),
                            )
                        }
                        _sideEffects.send(SyncSettingsSideEffect.ShowSyncError(err))
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                AppLogger.e(TAG, "Unexpected error saving sync configuration", t)
                val err =
                    (t as? SyncException)?.error ?: SyncError.Unexpected(t.message ?: "Save failed")
                val details =
                    SyncDiagnostics.formatThrowableDetails(
                        t,
                        listOf(state.password, state.encryptionPassphrase),
                    )
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        connectionTest = ConnectionTestState.Failure(err, details),
                    )
                }
                _sideEffects.send(SyncSettingsSideEffect.ShowSyncError(err))
            }
        }
    }

    private fun performDeleteCorruptFiles(files: List<CorruptRemoteFile>) {
        val state = _uiState.value
        scope.launch {
            try {
                val res = syncCoordinator.deleteCorruptedRemoteFiles(files.map { it.relativePath })
                res.fold(
                    onSuccess = {
                        _uiState.update { it.copy(isDeletingCorruptFiles = false) }
                        syncCoordinator.syncNow()
                    },
                    onFailure = { throwable ->
                        val err =
                            (throwable as? SyncException)?.error
                                ?: SyncError.Unexpected(
                                    throwable.message ?: "Failed to delete corrupted files"
                                )
                        val details =
                            SyncDiagnostics.formatThrowableDetails(
                                throwable,
                                listOf(state.password, state.encryptionPassphrase),
                            )
                        _uiState.update {
                            it.copy(
                                isDeletingCorruptFiles = false,
                                connectionTest = ConnectionTestState.Failure(err, details),
                            )
                        }
                        _sideEffects.send(SyncSettingsSideEffect.ShowSyncError(err))
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                AppLogger.e(TAG, "Unexpected error deleting corrupted remote files", t)
                val err =
                    (t as? SyncException)?.error
                        ?: SyncError.Unexpected(t.message ?: "Failed to delete corrupted files")
                val details =
                    SyncDiagnostics.formatThrowableDetails(
                        t,
                        listOf(state.password, state.encryptionPassphrase),
                    )
                _uiState.update {
                    it.copy(
                        isDeletingCorruptFiles = false,
                        connectionTest = ConnectionTestState.Failure(err, details),
                    )
                }
                _sideEffects.send(SyncSettingsSideEffect.ShowSyncError(err))
            }
        }
    }

    fun clear() {
        scope.cancel()
    }

    companion object {
        private const val TAG = "SyncSettingsViewModel"
    }
}
