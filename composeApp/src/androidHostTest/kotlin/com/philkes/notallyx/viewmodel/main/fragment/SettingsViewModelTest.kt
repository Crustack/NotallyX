package com.philkes.notallyx.viewmodel.main.fragment

import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.common.extensions.getDefaultSharedPreferences
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.preference.NotallyXPreferences.Companion.EMPTY_PATH
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.data.ShadowContextImplMedia
import com.philkes.notallyx.feature.settings.SettingsAction
import com.philkes.notallyx.feature.settings.SettingsDialogState
import com.philkes.notallyx.feature.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35], shadows = [ShadowContextImplMedia::class])
class SettingsViewModelTest {

    private lateinit var application: Application
    private lateinit var preferences: NotallyXPreferences
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        application = ApplicationProvider.getApplicationContext()
        application.getDefaultSharedPreferences().edit().clear().commit()
        NotallyXPreferences.clearInstance()
        preferences =
            GlobalContext.getOrNull()?.get<NotallyXPreferences>()
                ?: NotallyXPreferences.getInstance(application)
        preferences.reset()
        viewModel = SettingsViewModel(application, preferences)
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
    }

    @After
    fun tearDown() {
        NotallyXPreferences.clearInstance()
        Dispatchers.resetMain()
    }

    private suspend fun <T> Flow<T>.awaitFirst(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    @Test
    fun cancelFolderSelection_restoresPreviousValidFolder() = runTest {
        val initialFolder = preferences.backupsFolder.value
        val importedFolder =
            "content://com.android.externalstorage.documents/tree/primary%3AImported"

        preferences.backupsFolder.update(importedFolder)

        var requestedUri: Uri? = null
        viewModel.refreshBackupsFolder(
            backupFolder = importedFolder,
            oldBackupsFolder = initialFolder,
            askForUriPermissions = { requestedUri = it },
        )
        assertThat(requestedUri?.toString()).isEqualTo(importedFolder)

        viewModel.onAction(SettingsAction.CancelBackupsFolderSelection)
        val restoredFolder = preferences.backupsFolder.flow.awaitFirst { it == initialFolder }
        val uiState = viewModel.uiState.awaitFirst { it.preferences.backupsFolder == initialFolder }

        assertThat(restoredFolder).isEqualTo(initialFolder)
        assertThat(uiState.preferences.backupsFolder).isEqualTo(initialFolder)

        // Subsequent cancel without a pending folder refresh must be a no-op
        preferences.backupsFolder.update(importedFolder)
        preferences.backupsFolder.flow.awaitFirst { it == importedFolder }
        viewModel.onAction(SettingsAction.CancelBackupsFolderSelection)
        assertThat(preferences.backupsFolder.value).isEqualTo(importedFolder)
    }

    @Test
    fun cancelFolderSelection_disablesBackupsWhenNoValidPreviousFolder() = runTest {
        val importedFolder =
            "content://com.android.externalstorage.documents/tree/primary%3AImported"
        val unauthorizedPreviousFolder = "content://unauthorized/tree/folder"

        preferences.backupsFolder.update(importedFolder)
        preferences.periodicBackups.update(preferences.periodicBackups.value.copy(periodInDays = 7))

        var requestedUri: Uri? = null
        viewModel.refreshBackupsFolder(
            backupFolder = importedFolder,
            oldBackupsFolder = unauthorizedPreviousFolder,
            askForUriPermissions = { requestedUri = it },
        )
        assertThat(requestedUri?.toString()).isEqualTo(importedFolder)

        viewModel.onAction(SettingsAction.CancelBackupsFolderSelection)
        val uiState =
            viewModel.uiState.awaitFirst {
                it.preferences.backupsFolder == EMPTY_PATH &&
                    it.preferences.periodicBackups.periodInDays == 0
            }

        assertThat(uiState.preferences.backupsFolder).isEqualTo(EMPTY_PATH)
        assertThat(uiState.preferences.periodicBackups.periodInDays).isEqualTo(0)
        assertThat(preferences.backupsFolder.value).isEqualTo(EMPTY_PATH)
        assertThat(preferences.periodicBackups.value.periodInDays).isEqualTo(0)
    }

    @Test
    fun onAction_setTheme_updatesThemeAndDynamicColorsInUiState() = runTest {
        viewModel.onAction(SettingsAction.SetTheme(Theme.DARK, true))
        val uiState =
            viewModel.uiState.awaitFirst {
                it.preferences.theme == Theme.DARK && it.preferences.useDynamicColors
            }

        assertThat(uiState.preferences.theme).isEqualTo(Theme.DARK)
        assertThat(uiState.preferences.useDynamicColors).isTrue()
    }

    @Test
    fun onAction_dialogWorkflow_setsAndDismissesActiveDialog() = runTest {
        assertThat(viewModel.uiState.value.activeDialog).isNull()

        viewModel.onAction(SettingsAction.ShowNotesViewDialog)
        val openedState = viewModel.uiState.awaitFirst { it.activeDialog != null }
        assertThat(openedState.activeDialog)
            .isInstanceOf(SettingsDialogState.SingleSelection::class.java)

        viewModel.onAction(SettingsAction.DismissDialog)
        val dismissedState = viewModel.uiState.awaitFirst { it.activeDialog == null }
        assertThat(dismissedState.activeDialog).isNull()
    }

    @Test
    fun onAction_updateAutoRemoveDays_updatesPreference() = runTest {
        viewModel.onAction(SettingsAction.UpdateAutoRemoveDays(7))
        val updatedDays = preferences.autoRemoveDeletedNotesAfterDays.flow.awaitFirst { it == 7 }

        assertThat(updatedDays).isEqualTo(7)
    }
}
