package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.feature.sync.SyncConfig.Companion.DEFAULT_INTERVAL_MINUTES
import com.philkes.notallyx.feature.sync.webdav.SmbTargetParser

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState

    data object Testing : ConnectionTestState

    data object Success : ConnectionTestState

    data class Failure(val error: SyncError, val details: String? = null) : ConnectionTestState
}

sealed interface SyncSettingsDialogState {
    data class ConfirmInsecureHttp(val url: String, val isSaveAction: Boolean) :
        SyncSettingsDialogState

    data object ConfirmDisconnect : SyncSettingsDialogState

    data class EnterPassphrase(val isRetry: Boolean) : SyncSettingsDialogState

    data class SelectInterval(val currentMinutes: Int) : SyncSettingsDialogState

    data class ConfirmDeleteCorruptFiles(val files: List<CorruptRemoteFile>) :
        SyncSettingsDialogState

    data class BrowseRemoteFolders(
        val currentPath: String = "",
        val folders: List<String> = emptyList(),
        val isLoading: Boolean = true,
        val error: SyncError? = null,
        val errorDetails: String? = null,
        val isCreatingFolder: Boolean = false,
        val showNewFolderInput: Boolean = false,
        val newFolderName: String = "",
        val newFolderError: SyncError? = null,
        val newFolderErrorDetails: String? = null,
    ) : SyncSettingsDialogState
}

data class SyncSettingsUiState(
    val backendType: SyncBackendType = SyncBackendType.WEBDAV,
    val serverUrl: String = "",
    val smbShareName: String = "",
    val smbDomain: String = "",
    val remoteBasePath: String = "/NotallyX",
    val localFolderUri: String = "",
    val localFolderDisplayName: String = "",
    val username: String = "",
    val password: String = "",
    val hasStoredPassword: Boolean = false,
    val isEncryptionFeatureEnabled: Boolean = SyncConfig.FEATURE_FLAG_SYNC_ENCRYPTION,
    val encryptionEnabled: Boolean = false,
    val encryptionPassphrase: String = "",
    val hasStoredPassphrase: Boolean = false,
    val allowInsecureHttp: Boolean = false,
    val enabled: Boolean = false,
    val autoSyncEnabled: Boolean = true,
    val syncIntervalMinutes: Int = DEFAULT_INTERVAL_MINUTES,
    val syncStatus: SyncStatus = SyncStatus.Disabled,
    val connectionTest: ConnectionTestState = ConnectionTestState.Idle,
    val isSaving: Boolean = false,
    val isDeletingCorruptFiles: Boolean = false,
    val activeDialog: SyncSettingsDialogState? = null,
) {
    val isConfigured: Boolean
        get() =
            when (backendType) {
                SyncBackendType.WEBDAV ->
                    serverUrl.isNotBlank() &&
                        username.isNotBlank() &&
                        (password.isNotEmpty() || hasStoredPassword)
                SyncBackendType.SMB -> serverUrl.isNotBlank() && smbShareName.isNotBlank()
                SyncBackendType.LOCAL_FOLDER -> localFolderUri.isNotBlank()
            }

    val canTestOrSave: Boolean
        get() =
            when (backendType) {
                SyncBackendType.WEBDAV -> serverUrl.isNotBlank()
                SyncBackendType.SMB ->
                    serverUrl.isNotBlank() &&
                        (smbShareName.isNotBlank() ||
                            SmbTargetParser.trySplitUncOrSmbUrl(serverUrl) != null)
                SyncBackendType.LOCAL_FOLDER -> localFolderUri.isNotBlank()
            }

    val canSave: Boolean
        get() = canTestOrSave && connectionTest is ConnectionTestState.Success && !isSaving

    val canBrowseRemoteFolders: Boolean
        get() =
            when (backendType) {
                SyncBackendType.SMB -> canTestOrSave
                SyncBackendType.WEBDAV -> serverUrl.isNotBlank()
                SyncBackendType.LOCAL_FOLDER -> false
            }
}

sealed interface SyncSettingsAction {
    data class BackendTypeSelected(val backendType: SyncBackendType) : SyncSettingsAction

    data class ServerUrlChanged(val value: String) : SyncSettingsAction

    data class SmbShareNameChanged(val value: String) : SyncSettingsAction

    data class SmbDomainChanged(val value: String) : SyncSettingsAction

    data class RemoteBasePathChanged(val value: String) : SyncSettingsAction

    data class LocalFolderPathChanged(val path: String) : SyncSettingsAction

    data object ChooseLocalFolderClicked : SyncSettingsAction

    data class LocalFolderPicked(val uri: String, val displayName: String) : SyncSettingsAction

    data class UsernameChanged(val value: String) : SyncSettingsAction

    data class PasswordChanged(val value: String) : SyncSettingsAction

    data class ToggleEncryption(val enabled: Boolean) : SyncSettingsAction

    data class PassphraseChanged(val value: String) : SyncSettingsAction

    data class ToggleEnabled(val enabled: Boolean) : SyncSettingsAction

    data class ToggleAutoSync(val enabled: Boolean) : SyncSettingsAction

    data object SelectIntervalClicked : SyncSettingsAction

    data class IntervalSelected(val minutes: Int) : SyncSettingsAction

    data object TestConnectionClicked : SyncSettingsAction

    data object BrowseRemoteFoldersClicked : SyncSettingsAction

    data class NavigateRemoteFolder(val path: String) : SyncSettingsAction

    data object NavigateRemoteFolderUp : SyncSettingsAction

    data object RefreshRemoteFolders : SyncSettingsAction

    data class ToggleNewRemoteFolderInput(val visible: Boolean) : SyncSettingsAction

    data class NewRemoteFolderNameChanged(val name: String) : SyncSettingsAction

    data object CreateRemoteFolderConfirmed : SyncSettingsAction

    data object SelectCurrentRemoteFolder : SyncSettingsAction

    data object SaveAndEnableClicked : SyncSettingsAction

    data object ConfirmInsecureHttp : SyncSettingsAction

    data object SyncNowClicked : SyncSettingsAction

    data object DisconnectClicked : SyncSettingsAction

    data object ConfirmDisconnect : SyncSettingsAction

    data class SubmitPassphrase(val passphrase: String) : SyncSettingsAction

    data object DismissConflictNotice : SyncSettingsAction

    data class DeleteCorruptFilesClicked(val files: List<CorruptRemoteFile>) : SyncSettingsAction

    data object ConfirmDeleteCorruptFiles : SyncSettingsAction

    data object DismissDialog : SyncSettingsAction

    data object BackClicked : SyncSettingsAction

    data object OpenDocs : SyncSettingsAction
}

sealed interface SyncSettingsSideEffect {
    data object NavigateBack : SyncSettingsSideEffect

    data object LaunchFolderPicker : SyncSettingsSideEffect

    data class ShowSyncError(val error: SyncError) : SyncSettingsSideEffect

    data object ShowTestConnectionSuccess : SyncSettingsSideEffect

    data class OpenBrowser(val url: String) : SyncSettingsSideEffect
}
