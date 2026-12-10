package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.core.preference.SecurePreferencesStore
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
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
    dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val _uiState = MutableStateFlow(SyncSettingsUiState())
    val uiState: StateFlow<SyncSettingsUiState> = _uiState.asStateFlow()

    private val _sideEffects = Channel<SyncSettingsSideEffect>(Channel.BUFFERED)
    val sideEffects: Flow<SyncSettingsSideEffect> = _sideEffects.receiveAsFlow()

    init {
        scope.launch {
            val initialConfig = syncCoordinator.config.value
            val secrets = runCatching { securePreferencesStore.dataStore.data.first() }.getOrNull()
            _uiState.update { state ->
                state.copy(
                    serverUrl = initialConfig.serverUrl,
                    remoteBasePath = initialConfig.remoteBasePath.ifEmpty { "/NotallyX" },
                    username = initialConfig.username,
                    hasStoredPassword = !secrets?.syncPassword.isNullOrEmpty(),
                    encryptionEnabled = initialConfig.encryptionEnabled,
                    hasStoredPassphrase = !secrets?.syncPassphrase.isNullOrEmpty(),
                    allowInsecureHttp = initialConfig.allowInsecureHttp,
                    enabled = initialConfig.enabled,
                    autoSyncEnabled = initialConfig.autoSyncEnabled,
                    syncIntervalMinutes = initialConfig.syncIntervalMinutes,
                    syncStatus = syncCoordinator.status.value,
                )
            }
        }
        scope.launch {
            syncCoordinator.status.collect { status ->
                _uiState.update { current ->
                    val updatedDialog =
                        if (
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
            is SyncSettingsAction.ServerUrlChanged -> {
                _uiState.update {
                    it.copy(
                        serverUrl = action.value,
                        allowInsecureHttp = false,
                        connectionTest = ConnectionTestState.Idle,
                    )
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
                _uiState.update { it.copy(encryptionEnabled = action.enabled) }
            }
            is SyncSettingsAction.PassphraseChanged -> {
                _uiState.update { it.copy(encryptionPassphrase = action.value) }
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
            is SyncSettingsAction.SaveAndEnableClicked -> {
                val state = _uiState.value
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
                    _uiState.value = SyncSettingsUiState()
                }
            }
            is SyncSettingsAction.SubmitPassphrase -> {
                _uiState.update {
                    it.copy(
                        encryptionEnabled = true,
                        encryptionPassphrase = action.passphrase,
                        activeDialog = null,
                    )
                }
                performSaveAndSync()
            }
            is SyncSettingsAction.DismissConflictNotice -> {
                scope.launch { syncCoordinator.dismissConflictNotice() }
            }
            is SyncSettingsAction.DismissDialog -> {
                _uiState.update { it.copy(activeDialog = null) }
            }
            is SyncSettingsAction.BackClicked -> {
                scope.launch { _sideEffects.send(SyncSettingsSideEffect.NavigateBack) }
            }
        }
    }

    private fun needsHttpConfirmation(state: SyncSettingsUiState): Boolean =
        state.serverUrl.trim().startsWith("http://", ignoreCase = true) && !state.allowInsecureHttp

    private fun performTestConnection() {
        val state = _uiState.value
        _uiState.update { it.copy(connectionTest = ConnectionTestState.Testing) }
        scope.launch {
            val secrets = runCatching { securePreferencesStore.dataStore.data.first() }.getOrNull()
            val effectivePassword = state.password.ifEmpty { secrets?.syncPassword.orEmpty() }
            val creds =
                WebDavCredentials(
                    serverUrl = state.serverUrl.trim(),
                    remoteBasePath = state.remoteBasePath.trim(),
                    username = state.username.trim(),
                    password = effectivePassword,
                    allowInsecureHttp = state.allowInsecureHttp,
                )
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
                    _uiState.update { it.copy(connectionTest = ConnectionTestState.Failure(err)) }
                    _sideEffects.send(SyncSettingsSideEffect.ShowSyncError(err))
                },
            )
        }
    }

    private fun performSaveAndSync() {
        val state = _uiState.value
        _uiState.update { it.copy(isSaving = true, connectionTest = ConnectionTestState.Testing) }
        scope.launch {
            val creds =
                WebDavCredentials(
                    serverUrl = state.serverUrl.trim(),
                    remoteBasePath = state.remoteBasePath.trim(),
                    username = state.username.trim(),
                    password = state.password,
                    allowInsecureHttp = state.allowInsecureHttp,
                )
            val saveRes =
                syncCoordinator.saveConfiguration(
                    credentials = creds,
                    encryptionEnabled = state.encryptionEnabled,
                    encryptionPassphrase = state.encryptionPassphrase,
                    autoSyncEnabled = state.autoSyncEnabled,
                    syncIntervalMinutes = state.syncIntervalMinutes,
                    enableSync = true,
                )
            saveRes.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            password = "",
                            hasStoredPassword = true,
                            encryptionPassphrase = "",
                            hasStoredPassphrase = state.encryptionEnabled,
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
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            connectionTest = ConnectionTestState.Failure(err),
                        )
                    }
                    _sideEffects.send(SyncSettingsSideEffect.ShowSyncError(err))
                },
            )
        }
    }

    fun clear() {
        scope.cancel()
    }
}
