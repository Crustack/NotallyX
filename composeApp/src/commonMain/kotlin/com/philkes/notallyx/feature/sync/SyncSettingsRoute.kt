package com.philkes.notallyx.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.philkes.notallyx.core.preference.SecurePreferencesStore

@Composable
fun SyncSettingsRoute(
    syncCoordinator: SyncCoordinator,
    securePreferencesStore: SecurePreferencesStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPickLocalFolder: ((onPicked: (uri: String, displayName: String) -> Unit) -> Unit)? = null,
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val viewModel =
        remember(syncCoordinator, securePreferencesStore) {
            SyncSettingsViewModel(
                syncCoordinator = syncCoordinator,
                securePreferencesStore = securePreferencesStore,
            )
        }

    DisposableEffect(viewModel) { onDispose { viewModel.clear() } }

    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.sideEffects.collect { effect ->
            when (effect) {
                is SyncSettingsSideEffect.NavigateBack -> onBack()
                is SyncSettingsSideEffect.LaunchFolderPicker -> {
                    onPickLocalFolder?.invoke { uri, displayName ->
                        viewModel.onAction(SyncSettingsAction.LocalFolderPicked(uri, displayName))
                    }
                }
                is SyncSettingsSideEffect.ShowSyncError -> Unit
                is SyncSettingsSideEffect.ShowTestConnectionSuccess -> Unit
                is SyncSettingsSideEffect.OpenBrowser -> onOpenUrl?.invoke(effect.url)
            }
        }
    }

    SyncSettingsScreen(
        state = uiState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}
