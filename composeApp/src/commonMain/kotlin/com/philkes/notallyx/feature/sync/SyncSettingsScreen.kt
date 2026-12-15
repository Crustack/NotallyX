package com.philkes.notallyx.feature.sync

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.back
import com.philkes.notallyx.cancel
import com.philkes.notallyx.copied_to_clipboard
import com.philkes.notallyx.copy
import com.philkes.notallyx.core.ui.components.DocsHelpButton
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformVerticalScrollContainer
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.save
import com.philkes.notallyx.sync
import com.philkes.notallyx.sync_auto_sync
import com.philkes.notallyx.sync_backend_local_folder
import com.philkes.notallyx.sync_backend_smb
import com.philkes.notallyx.sync_backend_webdav
import com.philkes.notallyx.sync_browse_folders
import com.philkes.notallyx.sync_browse_folders_title
import com.philkes.notallyx.sync_choose_folder
import com.philkes.notallyx.sync_confirm
import com.philkes.notallyx.sync_conflict_notice
import com.philkes.notallyx.sync_create
import com.philkes.notallyx.sync_delete_corrupt_files
import com.philkes.notallyx.sync_delete_corrupt_files_confirm_message
import com.philkes.notallyx.sync_delete_corrupt_files_confirm_title
import com.philkes.notallyx.sync_disconnect
import com.philkes.notallyx.sync_disconnect_confirm_message
import com.philkes.notallyx.sync_disconnect_confirm_title
import com.philkes.notallyx.sync_dismiss
import com.philkes.notallyx.sync_enabled
import com.philkes.notallyx.sync_encryption
import com.philkes.notallyx.sync_encryption_hint
import com.philkes.notallyx.sync_encryption_passphrase
import com.philkes.notallyx.sync_encryption_passphrase_hint
import com.philkes.notallyx.sync_error_auth
import com.philkes.notallyx.sync_error_corrupt_files
import com.philkes.notallyx.sync_error_encryption_mismatch
import com.philkes.notallyx.sync_error_insecure_http
import com.philkes.notallyx.sync_error_invalid_passphrase
import com.philkes.notallyx.sync_error_invalid_url
import com.philkes.notallyx.sync_error_network
import com.philkes.notallyx.sync_error_not_found
import com.philkes.notallyx.sync_error_passphrase_required
import com.philkes.notallyx.sync_error_permission
import com.philkes.notallyx.sync_error_quota
import com.philkes.notallyx.sync_error_rate_limited
import com.philkes.notallyx.sync_error_server
import com.philkes.notallyx.sync_error_tls
import com.philkes.notallyx.sync_error_unsupported_format
import com.philkes.notallyx.sync_folder_empty
import com.philkes.notallyx.sync_folder_up
import com.philkes.notallyx.sync_http_warning_message
import com.philkes.notallyx.sync_http_warning_title
import com.philkes.notallyx.sync_interval
import com.philkes.notallyx.sync_interval_15m
import com.philkes.notallyx.sync_interval_1h
import com.philkes.notallyx.sync_interval_30m
import com.philkes.notallyx.sync_interval_6h
import com.philkes.notallyx.sync_interval_manual
import com.philkes.notallyx.sync_last_synced
import com.philkes.notallyx.sync_local_folder
import com.philkes.notallyx.sync_local_folder_hint
import com.philkes.notallyx.sync_never_synced
import com.philkes.notallyx.sync_new_folder
import com.philkes.notallyx.sync_new_folder_name
import com.philkes.notallyx.sync_now
import com.philkes.notallyx.sync_password
import com.philkes.notallyx.sync_password_saved_hint
import com.philkes.notallyx.sync_remote_path
import com.philkes.notallyx.sync_retry
import com.philkes.notallyx.sync_save_and_enable
import com.philkes.notallyx.sync_select_folder
import com.philkes.notallyx.sync_server_url
import com.philkes.notallyx.sync_server_url_hint
import com.philkes.notallyx.sync_smb_domain
import com.philkes.notallyx.sync_smb_domain_hint
import com.philkes.notallyx.sync_smb_hint
import com.philkes.notallyx.sync_smb_host
import com.philkes.notallyx.sync_smb_host_hint
import com.philkes.notallyx.sync_smb_share
import com.philkes.notallyx.sync_smb_share_hint
import com.philkes.notallyx.sync_smb_username_hint
import com.philkes.notallyx.sync_status_disabled
import com.philkes.notallyx.sync_status_error
import com.philkes.notallyx.sync_status_idle
import com.philkes.notallyx.sync_status_offline
import com.philkes.notallyx.sync_status_syncing
import com.philkes.notallyx.sync_test_before_save_hint
import com.philkes.notallyx.sync_test_connection
import com.philkes.notallyx.sync_test_success
import com.philkes.notallyx.sync_username
import com.philkes.notallyx.sync_webdav_hint
import com.philkes.notallyx.unknown_error
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SyncSettingsScreen(
    state: SyncSettingsUiState,
    onAction: (SyncSettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var passwordVisible by remember { mutableStateOf(false) }
    var passphraseVisible by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val isDesktop = PlatformLayoutConfig.useCompactDesktopControls
    val maxSettingsWidth = PlatformLayoutConfig.maxSettingsContentWidth

    Scaffold(
        modifier = modifier.fillMaxSize().testTag(TestTags.SYNC_SETTINGS_SCREEN),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.sync)) },
                navigationIcon = {
                    IconButton(
                        onClick = { onAction(SyncSettingsAction.BackClicked) },
                        modifier = Modifier.clickableHoverIcon(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.back),
                        )
                    }
                },
                actions = { DocsHelpButton(onClick = { onAction(SyncSettingsAction.OpenDocs) }) },
            )
        },
    ) { innerPadding ->
        PlatformVerticalScrollContainer(
            scrollState = scrollState,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().verticalScroll(scrollState),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier =
                        (if (maxSettingsWidth != Dp.Unspecified) {
                                Modifier.widthIn(max = maxSettingsWidth)
                            } else {
                                Modifier
                            })
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SyncStatusCard(
                        status = state.syncStatus,
                        enabled = state.enabled,
                        isDeletingCorruptFiles = state.isDeletingCorruptFiles,
                        onSyncNow = { onAction(SyncSettingsAction.SyncNowClicked) },
                        onDismissConflict = { onAction(SyncSettingsAction.DismissConflictNotice) },
                        onDeleteCorruptFiles = { files ->
                            onAction(SyncSettingsAction.DeleteCorruptFilesClicked(files))
                        },
                    )

                    if (state.isConfigured) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.sync_enabled),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Switch(
                                checked = state.enabled,
                                onCheckedChange = {
                                    onAction(SyncSettingsAction.ToggleEnabled(it))
                                },
                            )
                        }
                    }

                    HorizontalDivider()
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = state.backendType == SyncBackendType.WEBDAV,
                            onClick = {
                                onAction(
                                    SyncSettingsAction.BackendTypeSelected(SyncBackendType.WEBDAV)
                                )
                            },
                            label = { Text(stringResource(Res.string.sync_backend_webdav)) },
                            modifier = Modifier.testTag(TestTags.SYNC_BACKEND_WEBDAV),
                        )
                        FilterChip(
                            selected = state.backendType == SyncBackendType.SMB,
                            onClick = {
                                onAction(
                                    SyncSettingsAction.BackendTypeSelected(SyncBackendType.SMB)
                                )
                            },
                            label = { Text(stringResource(Res.string.sync_backend_smb)) },
                            modifier = Modifier.testTag(TestTags.SYNC_BACKEND_SMB),
                        )
                        FilterChip(
                            selected = state.backendType == SyncBackendType.LOCAL_FOLDER,
                            onClick = {
                                onAction(
                                    SyncSettingsAction.BackendTypeSelected(
                                        SyncBackendType.LOCAL_FOLDER
                                    )
                                )
                            },
                            label = { Text(stringResource(Res.string.sync_backend_local_folder)) },
                            modifier = Modifier.testTag(TestTags.SYNC_BACKEND_LOCAL_FOLDER),
                        )
                    }

                    when (state.backendType) {
                        SyncBackendType.WEBDAV -> {
                            Text(
                                text = stringResource(Res.string.sync_webdav_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            OutlinedTextField(
                                value = state.serverUrl,
                                onValueChange = {
                                    onAction(SyncSettingsAction.ServerUrlChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_server_url)) },
                                placeholder = {
                                    Text(stringResource(Res.string.sync_server_url_hint))
                                },
                                singleLine = true,
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_SERVER_URL_INPUT),
                            )

                            OutlinedTextField(
                                value = state.remoteBasePath,
                                onValueChange = {
                                    onAction(SyncSettingsAction.RemoteBasePathChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_remote_path)) },
                                singleLine = true,
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .testTag(TestTags.SYNC_REMOTE_PATH_INPUT),
                            )

                            OutlinedTextField(
                                value = state.username,
                                onValueChange = {
                                    onAction(SyncSettingsAction.UsernameChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_username)) },
                                singleLine = true,
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_USERNAME_INPUT),
                            )

                            OutlinedTextField(
                                value = state.password,
                                onValueChange = {
                                    onAction(SyncSettingsAction.PasswordChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_password)) },
                                placeholder =
                                    if (state.hasStoredPassword) {
                                        {
                                            Text(
                                                stringResource(Res.string.sync_password_saved_hint)
                                            )
                                        }
                                    } else null,
                                singleLine = true,
                                visualTransformation =
                                    if (passwordVisible) VisualTransformation.None
                                    else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector =
                                                if (passwordVisible) Icons.Default.VisibilityOff
                                                else Icons.Default.Visibility,
                                            contentDescription = null,
                                        )
                                    }
                                },
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_PASSWORD_INPUT),
                            )
                        }
                        SyncBackendType.SMB -> {
                            Text(
                                text = stringResource(Res.string.sync_smb_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            OutlinedTextField(
                                value = state.serverUrl,
                                onValueChange = {
                                    onAction(SyncSettingsAction.ServerUrlChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_smb_host)) },
                                placeholder = {
                                    Text(stringResource(Res.string.sync_smb_host_hint))
                                },
                                singleLine = true,
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_SMB_HOST_INPUT),
                            )

                            OutlinedTextField(
                                value = state.smbShareName,
                                onValueChange = {
                                    onAction(SyncSettingsAction.SmbShareNameChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_smb_share)) },
                                placeholder = {
                                    Text(stringResource(Res.string.sync_smb_share_hint))
                                },
                                singleLine = true,
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_SMB_SHARE_INPUT),
                            )

                            OutlinedTextField(
                                value = state.username,
                                onValueChange = {
                                    onAction(SyncSettingsAction.UsernameChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_username)) },
                                placeholder = {
                                    Text(stringResource(Res.string.sync_smb_username_hint))
                                },
                                singleLine = true,
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_USERNAME_INPUT),
                            )

                            OutlinedTextField(
                                value = state.password,
                                onValueChange = {
                                    onAction(SyncSettingsAction.PasswordChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_password)) },
                                placeholder =
                                    if (state.hasStoredPassword) {
                                        {
                                            Text(
                                                stringResource(Res.string.sync_password_saved_hint)
                                            )
                                        }
                                    } else null,
                                singleLine = true,
                                visualTransformation =
                                    if (passwordVisible) VisualTransformation.None
                                    else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector =
                                                if (passwordVisible) Icons.Default.VisibilityOff
                                                else Icons.Default.Visibility,
                                            contentDescription = null,
                                        )
                                    }
                                },
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_PASSWORD_INPUT),
                            )

                            OutlinedTextField(
                                value = state.smbDomain,
                                onValueChange = {
                                    onAction(SyncSettingsAction.SmbDomainChanged(it))
                                },
                                label = { Text(stringResource(Res.string.sync_smb_domain)) },
                                placeholder = {
                                    Text(stringResource(Res.string.sync_smb_domain_hint))
                                },
                                singleLine = true,
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_SMB_DOMAIN_INPUT),
                            )

                            if (isDesktop) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = state.remoteBasePath,
                                        onValueChange = {
                                            onAction(SyncSettingsAction.RemoteBasePathChanged(it))
                                        },
                                        label = {
                                            Text(stringResource(Res.string.sync_remote_path))
                                        },
                                        singleLine = true,
                                        modifier =
                                            Modifier.weight(1f)
                                                .testTag(TestTags.SYNC_REMOTE_PATH_INPUT),
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            onAction(SyncSettingsAction.BrowseRemoteFoldersClicked)
                                        },
                                        enabled = state.canBrowseRemoteFolders && !state.isSaving,
                                        modifier =
                                            Modifier.testTag(TestTags.SYNC_BROWSE_FOLDERS_BUTTON)
                                                .clickableHoverIcon(
                                                    state.canBrowseRemoteFolders && !state.isSaving
                                                ),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(Res.string.sync_browse_folders))
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = state.remoteBasePath,
                                    onValueChange = {
                                        onAction(SyncSettingsAction.RemoteBasePathChanged(it))
                                    },
                                    label = { Text(stringResource(Res.string.sync_remote_path)) },
                                    singleLine = true,
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .testTag(TestTags.SYNC_REMOTE_PATH_INPUT),
                                )

                                OutlinedButton(
                                    onClick = {
                                        onAction(SyncSettingsAction.BrowseRemoteFoldersClicked)
                                    },
                                    enabled = state.canBrowseRemoteFolders && !state.isSaving,
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .testTag(TestTags.SYNC_BROWSE_FOLDERS_BUTTON),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(Res.string.sync_browse_folders))
                                }
                            }
                        }
                        SyncBackendType.LOCAL_FOLDER -> {
                            Text(
                                text = stringResource(Res.string.sync_local_folder_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (isDesktop) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value =
                                            state.localFolderDisplayName.ifEmpty {
                                                state.localFolderUri
                                            },
                                        onValueChange = {
                                            onAction(SyncSettingsAction.LocalFolderPathChanged(it))
                                        },
                                        label = {
                                            Text(stringResource(Res.string.sync_local_folder))
                                        },
                                        singleLine = true,
                                        modifier =
                                            Modifier.weight(1f)
                                                .testTag(TestTags.SYNC_LOCAL_FOLDER_INPUT),
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            onAction(SyncSettingsAction.ChooseLocalFolderClicked)
                                        },
                                        modifier =
                                            Modifier.testTag(TestTags.SYNC_CHOOSE_FOLDER_BUTTON)
                                                .clickableHoverIcon(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(Res.string.sync_choose_folder))
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value =
                                        state.localFolderDisplayName.ifEmpty {
                                            state.localFolderUri
                                        },
                                    onValueChange = {
                                        onAction(SyncSettingsAction.LocalFolderPathChanged(it))
                                    },
                                    label = { Text(stringResource(Res.string.sync_local_folder)) },
                                    singleLine = true,
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .testTag(TestTags.SYNC_LOCAL_FOLDER_INPUT),
                                )
                                OutlinedButton(
                                    onClick = {
                                        onAction(SyncSettingsAction.ChooseLocalFolderClicked)
                                    },
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .testTag(TestTags.SYNC_CHOOSE_FOLDER_BUTTON),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(Res.string.sync_choose_folder))
                                }
                            }
                        }
                    }

                    if (state.isEncryptionFeatureEnabled) {
                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(Res.string.sync_encryption),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.sync_encryption_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.encryptionEnabled,
                                onCheckedChange = {
                                    onAction(SyncSettingsAction.ToggleEncryption(it))
                                },
                                modifier = Modifier.testTag(TestTags.SYNC_ENCRYPTION_SWITCH),
                            )
                        }

                        if (state.encryptionEnabled) {
                            OutlinedTextField(
                                value = state.encryptionPassphrase,
                                onValueChange = {
                                    onAction(SyncSettingsAction.PassphraseChanged(it))
                                },
                                label = {
                                    Text(stringResource(Res.string.sync_encryption_passphrase))
                                },
                                placeholder = {
                                    Text(
                                        if (state.hasStoredPassphrase)
                                            stringResource(Res.string.sync_password_saved_hint)
                                        else
                                            stringResource(
                                                Res.string.sync_encryption_passphrase_hint
                                            )
                                    )
                                },
                                singleLine = true,
                                visualTransformation =
                                    if (passphraseVisible) VisualTransformation.None
                                    else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { passphraseVisible = !passphraseVisible }
                                    ) {
                                        Icon(
                                            imageVector =
                                                if (passphraseVisible) Icons.Default.VisibilityOff
                                                else Icons.Default.Visibility,
                                            contentDescription = null,
                                        )
                                    }
                                },
                                modifier =
                                    Modifier.fillMaxWidth().testTag(TestTags.SYNC_PASSPHRASE_INPUT),
                            )
                        }
                    }

                    when (val test = state.connectionTest) {
                        is ConnectionTestState.Success -> {
                            Text(
                                text = stringResource(Res.string.sync_test_success),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        is ConnectionTestState.Failure -> {
                            CopyableSyncError(
                                message = syncErrorMessage(test.error),
                                details = test.details,
                                contentColor = MaterialTheme.colorScheme.error,
                                copyButtonTestTag = TestTags.SYNC_CONNECTION_ERROR_COPY_BUTTON,
                            )
                        }
                        is ConnectionTestState.Idle -> {
                            if (state.canTestOrSave && !state.enabled) {
                                Text(
                                    text = stringResource(Res.string.sync_test_before_save_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        is ConnectionTestState.Testing -> Unit
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onAction(SyncSettingsAction.TestConnectionClicked) },
                            enabled =
                                state.canTestOrSave &&
                                    state.connectionTest !is ConnectionTestState.Testing &&
                                    !state.isSaving,
                            modifier =
                                Modifier.weight(1f).testTag(TestTags.SYNC_TEST_CONNECTION_BUTTON),
                        ) {
                            if (
                                state.connectionTest is ConnectionTestState.Testing &&
                                    !state.isSaving
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(stringResource(Res.string.sync_test_connection))
                        }

                        Button(
                            onClick = { onAction(SyncSettingsAction.SaveAndEnableClicked) },
                            enabled = state.canSave,
                            modifier = Modifier.weight(1f).testTag(TestTags.SYNC_SAVE_BUTTON),
                        ) {
                            if (state.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(stringResource(Res.string.sync_save_and_enable))
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(Res.string.sync_auto_sync),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Switch(
                            checked = state.autoSyncEnabled,
                            onCheckedChange = { onAction(SyncSettingsAction.ToggleAutoSync(it)) },
                        )
                    }

                    if (isDesktop) {
                        val intervalOptions = listOf(0, 15, 30, 60, 360)
                        var intervalExpanded by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.sync_interval),
                                style = MaterialTheme.typography.bodyLarge,
                                color =
                                    if (state.autoSyncEnabled) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ExposedDropdownMenuBox(
                                expanded = intervalExpanded,
                                onExpandedChange = {
                                    if (state.autoSyncEnabled) intervalExpanded = it
                                },
                                modifier = Modifier.width(200.dp),
                            ) {
                                OutlinedTextField(
                                    value = syncIntervalLabel(state.syncIntervalMinutes),
                                    onValueChange = {},
                                    readOnly = true,
                                    enabled = state.autoSyncEnabled,
                                    singleLine = true,
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(
                                            expanded = intervalExpanded
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    modifier =
                                        Modifier.menuAnchor(
                                                ExposedDropdownMenuAnchorType.PrimaryNotEditable
                                            )
                                            .fillMaxWidth()
                                            .clickableHoverIcon(state.autoSyncEnabled),
                                )
                                ExposedDropdownMenu(
                                    expanded = intervalExpanded,
                                    onDismissRequest = { intervalExpanded = false },
                                ) {
                                    intervalOptions.forEach { minutes ->
                                        DropdownMenuItem(
                                            text = { Text(syncIntervalLabel(minutes)) },
                                            onClick = {
                                                intervalExpanded = false
                                                onAction(
                                                    SyncSettingsAction.IntervalSelected(minutes)
                                                )
                                            },
                                            modifier = Modifier.clickableHoverIcon(),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable(enabled = state.autoSyncEnabled) {
                                        onAction(SyncSettingsAction.SelectIntervalClicked)
                                    }
                                    .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.sync_interval),
                                style = MaterialTheme.typography.bodyLarge,
                                color =
                                    if (state.autoSyncEnabled) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = syncIntervalLabel(state.syncIntervalMinutes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (
                        state.enabled ||
                            state.hasStoredPassword ||
                            state.syncStatus !is SyncStatus.Disabled
                    ) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onAction(SyncSettingsAction.DisconnectClicked) },
                            modifier =
                                Modifier.fillMaxWidth().testTag(TestTags.SYNC_DISCONNECT_BUTTON),
                        ) {
                            Text(
                                text = stringResource(Res.string.sync_disconnect),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    when (val dialog = state.activeDialog) {
        is SyncSettingsDialogState.ConfirmInsecureHttp -> {
            AlertDialog(
                onDismissRequest = { onAction(SyncSettingsAction.DismissDialog) },
                title = { Text(stringResource(Res.string.sync_http_warning_title)) },
                text = { Text(stringResource(Res.string.sync_http_warning_message, dialog.url)) },
                confirmButton = {
                    TextButton(
                        onClick = { onAction(SyncSettingsAction.ConfirmInsecureHttp) },
                        modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CONFIRM),
                    ) {
                        Text(stringResource(Res.string.sync_confirm))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { onAction(SyncSettingsAction.DismissDialog) },
                        modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CANCEL),
                    ) {
                        Text(stringResource(Res.string.cancel))
                    }
                },
            )
        }
        is SyncSettingsDialogState.ConfirmDisconnect -> {
            AlertDialog(
                onDismissRequest = { onAction(SyncSettingsAction.DismissDialog) },
                title = { Text(stringResource(Res.string.sync_disconnect_confirm_title)) },
                text = { Text(stringResource(Res.string.sync_disconnect_confirm_message)) },
                confirmButton = {
                    TextButton(
                        onClick = { onAction(SyncSettingsAction.ConfirmDisconnect) },
                        modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CONFIRM),
                    ) {
                        Text(
                            text = stringResource(Res.string.sync_disconnect),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { onAction(SyncSettingsAction.DismissDialog) },
                        modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CANCEL),
                    ) {
                        Text(stringResource(Res.string.cancel))
                    }
                },
            )
        }
        is SyncSettingsDialogState.EnterPassphrase -> {
            if (!state.isEncryptionFeatureEnabled) return
            var input by remember(dialog) { mutableStateOf("") }
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(dialog) { runCatching { focusRequester.requestFocus() } }
            AlertDialog(
                onDismissRequest = { onAction(SyncSettingsAction.DismissDialog) },
                title = { Text(stringResource(Res.string.sync_encryption_passphrase)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text =
                                if (dialog.isRetry)
                                    stringResource(Res.string.sync_error_invalid_passphrase)
                                else stringResource(Res.string.sync_error_passphrase_required)
                        )
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            label = { Text(stringResource(Res.string.sync_encryption_passphrase)) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions =
                                KeyboardActions(
                                    onDone = {
                                        if (input.isNotBlank()) {
                                            onAction(SyncSettingsAction.SubmitPassphrase(input))
                                        }
                                    }
                                ),
                            modifier =
                                Modifier.fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onPreviewKeyEvent { event ->
                                        if (
                                            event.type == KeyEventType.KeyDown &&
                                                event.key == Key.Enter &&
                                                input.isNotBlank()
                                        ) {
                                            onAction(SyncSettingsAction.SubmitPassphrase(input))
                                            true
                                        } else false
                                    },
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = input.isNotBlank(),
                        onClick = { onAction(SyncSettingsAction.SubmitPassphrase(input)) },
                    ) {
                        Text(stringResource(Res.string.save))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onAction(SyncSettingsAction.DismissDialog) }) {
                        Text(stringResource(Res.string.cancel))
                    }
                },
            )
        }
        is SyncSettingsDialogState.SelectInterval -> {
            val options = listOf(0, 15, 30, 60, 360)
            AlertDialog(
                onDismissRequest = { onAction(SyncSettingsAction.DismissDialog) },
                title = { Text(stringResource(Res.string.sync_interval)) },
                text = {
                    Column {
                        options.forEach { minutes ->
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            onAction(SyncSettingsAction.IntervalSelected(minutes))
                                        }
                                        .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = minutes == dialog.currentMinutes,
                                    onClick = {
                                        onAction(SyncSettingsAction.IntervalSelected(minutes))
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(syncIntervalLabel(minutes))
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onAction(SyncSettingsAction.DismissDialog) }) {
                        Text(stringResource(Res.string.cancel))
                    }
                },
            )
        }
        is SyncSettingsDialogState.BrowseRemoteFolders -> {
            BrowseRemoteFoldersDialog(
                shareLabel =
                    if (state.backendType == SyncBackendType.SMB) state.smbShareName.trim()
                    else state.serverUrl.trim(),
                dialog = dialog,
                onAction = onAction,
            )
        }
        is SyncSettingsDialogState.ConfirmDeleteCorruptFiles -> {
            val fileListText =
                remember(dialog.files) {
                    dialog.files.joinToString("\n") { "• ${it.relativePath}" }
                }
            AlertDialog(
                onDismissRequest = { onAction(SyncSettingsAction.DismissDialog) },
                title = {
                    Text(stringResource(Res.string.sync_delete_corrupt_files_confirm_title))
                },
                text = {
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState())
                    ) {
                        SelectionContainer {
                            Text(
                                text =
                                    stringResource(
                                        Res.string.sync_delete_corrupt_files_confirm_message,
                                        dialog.files.size,
                                        fileListText,
                                    )
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { onAction(SyncSettingsAction.ConfirmDeleteCorruptFiles) },
                        modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CONFIRM),
                    ) {
                        Text(
                            text = stringResource(Res.string.sync_delete_corrupt_files),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { onAction(SyncSettingsAction.DismissDialog) },
                        modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CANCEL),
                    ) {
                        Text(stringResource(Res.string.cancel))
                    }
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun BrowseRemoteFoldersDialog(
    shareLabel: String,
    dialog: SyncSettingsDialogState.BrowseRemoteFolders,
    onAction: (SyncSettingsAction) -> Unit,
) {
    val displayPath = buildString {
        if (shareLabel.isNotBlank()) append(shareLabel)
        append(dialog.currentPath.ifEmpty { "/" })
    }

    AlertDialog(
        onDismissRequest = { onAction(SyncSettingsAction.DismissDialog) },
        modifier = Modifier.testTag(TestTags.SYNC_FOLDER_BROWSER_DIALOG),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(Res.string.sync_browse_folders_title))
                Text(
                    text = displayPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dialog.currentPath.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onAction(SyncSettingsAction.NavigateRemoteFolderUp) },
                            enabled = !dialog.isLoading && !dialog.isCreatingFolder,
                            modifier = Modifier.testTag(TestTags.SYNC_FOLDER_BROWSER_UP),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(Res.string.sync_folder_up))
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onAction(
                                SyncSettingsAction.ToggleNewRemoteFolderInput(
                                    !dialog.showNewFolderInput
                                )
                            )
                        },
                        enabled =
                            !dialog.isLoading && !dialog.isCreatingFolder && dialog.error == null,
                        modifier = Modifier.testTag(TestTags.SYNC_FOLDER_BROWSER_NEW_BUTTON),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(Res.string.sync_new_folder))
                    }
                }

                if (dialog.showNewFolderInput) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = dialog.newFolderName,
                            onValueChange = {
                                onAction(SyncSettingsAction.NewRemoteFolderNameChanged(it))
                            },
                            label = { Text(stringResource(Res.string.sync_new_folder_name)) },
                            placeholder = { Text("NotallyX") },
                            singleLine = true,
                            modifier =
                                Modifier.weight(1f).testTag(TestTags.SYNC_FOLDER_BROWSER_NEW_INPUT),
                        )
                        Button(
                            onClick = { onAction(SyncSettingsAction.CreateRemoteFolderConfirmed) },
                            enabled = dialog.newFolderName.isNotBlank() && !dialog.isCreatingFolder,
                            modifier =
                                Modifier.testTag(TestTags.SYNC_FOLDER_BROWSER_CREATE_CONFIRM),
                        ) {
                            if (dialog.isCreatingFolder) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(stringResource(Res.string.sync_create))
                            }
                        }
                    }
                    if (dialog.newFolderError != null) {
                        CopyableSyncError(
                            message = syncErrorMessage(dialog.newFolderError),
                            details = dialog.newFolderErrorDetails,
                            contentColor = MaterialTheme.colorScheme.error,
                            textStyle = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                HorizontalDivider()

                when {
                    dialog.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    dialog.error != null -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CopyableSyncError(
                                message = syncErrorMessage(dialog.error),
                                details = dialog.errorDetails,
                                contentColor = MaterialTheme.colorScheme.error,
                            )
                            OutlinedButton(
                                onClick = { onAction(SyncSettingsAction.RefreshRemoteFolders) }
                            ) {
                                Text(stringResource(Res.string.sync_retry))
                            }
                        }
                    }
                    dialog.folders.isEmpty() -> {
                        Text(
                            text = stringResource(Res.string.sync_folder_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                    else -> {
                        val foldersListState = rememberLazyListState()
                        PlatformVerticalScrollContainer(
                            listState = foldersListState,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                        ) {
                            LazyColumn(
                                state = foldersListState,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(dialog.folders) { folderName ->
                                    val childPath =
                                        if (dialog.currentPath.isEmpty()) "/$folderName"
                                        else "${dialog.currentPath}/$folderName"
                                    Row(
                                        modifier =
                                            Modifier.fillMaxWidth()
                                                .clickableHoverIcon()
                                                .clickable {
                                                    onAction(
                                                        SyncSettingsAction.NavigateRemoteFolder(
                                                            childPath
                                                        )
                                                    )
                                                }
                                                .padding(vertical = 10.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = folderName,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !dialog.isLoading && !dialog.isCreatingFolder && dialog.error == null,
                onClick = { onAction(SyncSettingsAction.SelectCurrentRemoteFolder) },
                modifier = Modifier.testTag(TestTags.SYNC_FOLDER_BROWSER_SELECT),
            ) {
                Text(stringResource(Res.string.sync_select_folder))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(SyncSettingsAction.DismissDialog) }) {
                Text(stringResource(Res.string.cancel))
            }
        },
    )
}

@Composable
private fun SyncStatusCard(
    status: SyncStatus,
    enabled: Boolean,
    onSyncNow: () -> Unit,
    onDismissConflict: () -> Unit,
    modifier: Modifier = Modifier,
    isDeletingCorruptFiles: Boolean = false,
    onDeleteCorruptFiles: (List<CorruptRemoteFile>) -> Unit = {},
) {
    val isError = status is SyncStatus.Error
    val statusContentColor =
        if (isError) MaterialTheme.colorScheme.onErrorContainer
        else MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        modifier = modifier.fillMaxWidth().testTag(TestTags.SYNC_STATUS_CARD),
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (isError) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = statusContentColor,
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    val icon =
                        when (status) {
                            is SyncStatus.Disabled -> Icons.Default.CloudOff
                            is SyncStatus.Idle -> Icons.Default.CloudDone
                            is SyncStatus.Syncing -> Icons.Default.CloudSync
                            is SyncStatus.Offline -> Icons.Default.CloudOff
                            is SyncStatus.Error -> Icons.Default.ErrorOutline
                        }
                    Icon(imageVector = icon, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = syncStatusTitle(status),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val lastSynced =
                            when (status) {
                                is SyncStatus.Idle -> status.lastSyncTimestamp
                                is SyncStatus.Offline -> status.lastSyncTimestamp
                                is SyncStatus.Error -> status.lastSyncTimestamp
                                else -> null
                            }
                        if (status !is SyncStatus.Disabled && status !is SyncStatus.Syncing) {
                            Text(
                                text =
                                    if (lastSynced != null) {
                                        stringResource(
                                            Res.string.sync_last_synced,
                                            formatSyncTimestamp(lastSynced),
                                        )
                                    } else {
                                        stringResource(Res.string.sync_never_synced)
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = statusContentColor,
                            )
                        }
                    }
                }
                if (enabled && status !is SyncStatus.Syncing) {
                    OutlinedButton(
                        onClick = onSyncNow,
                        colors =
                            if (isError) {
                                ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            },
                        border =
                            if (isError) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.onErrorContainer)
                            } else {
                                ButtonDefaults.outlinedButtonBorder(enabled = true)
                            },
                        modifier = Modifier.testTag(TestTags.SYNC_NOW_BUTTON),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.sync_now))
                    }
                }
            }

            if (status is SyncStatus.Syncing) {
                if (status.total > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (status.completed.toFloat() / status.total.toFloat()).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            if (status is SyncStatus.Error) {
                CopyableSyncError(
                    message = syncErrorMessage(status.error),
                    details = status.details,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    copyButtonTestTag = TestTags.SYNC_ERROR_COPY_BUTTON,
                )
                val corruptError = status.error as? SyncError.CorruptRemoteFiles
                if (corruptError != null && corruptError.files.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onDeleteCorruptFiles(corruptError.files) },
                        enabled = !isDeletingCorruptFiles,
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onErrorContainer),
                        modifier =
                            Modifier.testTag(TestTags.SYNC_DELETE_CORRUPT_FILES_BUTTON)
                                .clickableHoverIcon(!isDeletingCorruptFiles),
                    ) {
                        if (isDeletingCorruptFiles) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.sync_delete_corrupt_files))
                    }
                }
            }

            if (status is SyncStatus.Idle && status.lastConflictCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text =
                            stringResource(
                                Res.string.sync_conflict_notice,
                                status.lastConflictCount,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismissConflict) {
                        Text(stringResource(Res.string.sync_dismiss))
                    }
                }
            }
        }
    }
}

internal fun buildCopyableSyncErrorText(message: String, details: String?): String {
    val cleanDetails = details?.trim().orEmpty()
    return when {
        cleanDetails.isEmpty() -> message
        cleanDetails.contains(message) -> cleanDetails
        else -> "$message\n\n$cleanDetails"
    }
}

@Composable
private fun CopyableSyncError(
    message: String,
    details: String?,
    contentColor: Color,
    modifier: Modifier = Modifier,
    copyButtonTestTag: String? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    val clipboardManager = LocalClipboardManager.current
    var copied by remember(message, details) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000L)
            copied = false
        }
    }
    val fullText = remember(message, details) { buildCopyableSyncErrorText(message, details) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(text = message, style = textStyle, color = contentColor)
        }
        IconButton(
            onClick = {
                clipboardManager.setText(AnnotatedString(fullText))
                copied = true
            },
            modifier =
                Modifier.size(36.dp).clickableHoverIcon().let { base ->
                    if (copyButtonTestTag != null) base.testTag(copyButtonTestTag) else base
                },
        ) {
            Icon(
                imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                contentDescription =
                    stringResource(if (copied) Res.string.copied_to_clipboard else Res.string.copy),
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun syncStatusTitle(status: SyncStatus): String =
    when (status) {
        is SyncStatus.Disabled -> stringResource(Res.string.sync_status_disabled)
        is SyncStatus.Idle -> stringResource(Res.string.sync_status_idle)
        is SyncStatus.Syncing -> stringResource(Res.string.sync_status_syncing)
        is SyncStatus.Offline -> stringResource(Res.string.sync_status_offline)
        is SyncStatus.Error -> stringResource(Res.string.sync_status_error)
    }

@Composable
fun syncIntervalLabel(minutes: Int): String =
    when (minutes) {
        0 -> stringResource(Res.string.sync_interval_manual)
        15 -> stringResource(Res.string.sync_interval_15m)
        30 -> stringResource(Res.string.sync_interval_30m)
        60 -> stringResource(Res.string.sync_interval_1h)
        360 -> stringResource(Res.string.sync_interval_6h)
        else -> stringResource(Res.string.sync_interval_30m)
    }

@Composable
fun syncErrorMessage(error: SyncError): String =
    when (error) {
        is SyncError.InvalidUrl -> stringResource(Res.string.sync_error_invalid_url)
        is SyncError.InsecureHttpNotAllowed -> stringResource(Res.string.sync_error_insecure_http)
        is SyncError.AuthenticationFailed -> stringResource(Res.string.sync_error_auth)
        is SyncError.PermissionDenied -> stringResource(Res.string.sync_error_permission)
        is SyncError.RemoteFolderNotFound -> stringResource(Res.string.sync_error_not_found)
        is SyncError.StorageQuotaExceeded -> stringResource(Res.string.sync_error_quota)
        is SyncError.RateLimited -> stringResource(Res.string.sync_error_rate_limited)
        is SyncError.ServerError -> stringResource(Res.string.sync_error_server, error.statusCode)
        is SyncError.NetworkUnavailable -> stringResource(Res.string.sync_error_network)
        is SyncError.TlsError -> stringResource(Res.string.sync_error_tls)
        is SyncError.PassphraseRequired -> stringResource(Res.string.sync_error_passphrase_required)
        is SyncError.InvalidPassphrase -> stringResource(Res.string.sync_error_invalid_passphrase)
        is SyncError.EncryptionModeMismatch ->
            stringResource(Res.string.sync_error_encryption_mismatch)
        is SyncError.UnsupportedRemoteFormat ->
            stringResource(Res.string.sync_error_unsupported_format)
        is SyncError.CorruptRemoteFiles -> {
            val previewLimit = 5
            val previewLines =
                error.files.take(previewLimit).joinToString("\n") { "• ${it.relativePath}" } +
                    if (error.files.size > previewLimit) {
                        "\n… (+${error.files.size - previewLimit})"
                    } else {
                        ""
                    }
            stringResource(Res.string.sync_error_corrupt_files, error.files.size, previewLines)
        }
        is SyncError.Unexpected ->
            error.message.ifBlank { stringResource(Res.string.unknown_error) }
    }

private fun formatSyncTimestamp(timestamp: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return fmt.format(Date(timestamp))
}

@Preview(name = "Sync Settings - Light", showBackground = true)
@Composable
private fun SyncSettingsScreenPreviewLight() {
    NotallyXTheme {
        SyncSettingsScreen(
            state =
                SyncSettingsUiState(
                    serverUrl = "https://cloud.example.com/remote.php/dav/files/alice",
                    remoteBasePath = "/NotallyX",
                    username = "alice",
                    hasStoredPassword = true,
                    enabled = true,
                    encryptionEnabled = true,
                    hasStoredPassphrase = true,
                    syncStatus = SyncStatus.Idle(lastSyncTimestamp = 1_733_846_400_000L),
                ),
            onAction = {},
        )
    }
}

@Preview(name = "Sync Settings - Error Dark", showBackground = true)
@Composable
private fun SyncSettingsScreenPreviewError() {
    NotallyXTheme {
        SyncSettingsScreen(
            state =
                SyncSettingsUiState(
                    serverUrl = "https://cloud.example.com/dav",
                    username = "alice",
                    enabled = true,
                    syncStatus =
                        SyncStatus.Error(
                            error = SyncError.AuthenticationFailed,
                            lastSyncTimestamp = 1_733_846_400_000L,
                        ),
                ),
            onAction = {},
        )
    }
}
