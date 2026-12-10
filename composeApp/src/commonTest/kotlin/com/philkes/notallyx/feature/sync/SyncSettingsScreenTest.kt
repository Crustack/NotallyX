package com.philkes.notallyx.feature.sync

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.test.CommonComposeUiTestBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SyncSettingsScreenTest : CommonComposeUiTestBase() {

    @Test
    fun syncSettingsScreen_rendersFormAndDispatchesTestConnection() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()

        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            serverUrl = "https://cloud.example.com/dav",
                            username = "alice",
                            password = "secret",
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_SETTINGS_SCREEN).assertIsDisplayed()
        onNodeWithTag(TestTags.SYNC_STATUS_CARD).assertIsDisplayed()
        onNodeWithTag(TestTags.SYNC_TEST_CONNECTION_BUTTON).performScrollTo().performClick()
        assertTrue(actions.contains(SyncSettingsAction.TestConnectionClicked))
    }

    @Test
    fun syncSettingsScreen_hidesEncryptionControlsWhenFeatureFlagDisabled() = runUiTest {
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state = SyncSettingsUiState(encryptionEnabled = true),
                    onAction = {},
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_ENCRYPTION_SWITCH).assertDoesNotExist()
        onNodeWithTag(TestTags.SYNC_PASSPHRASE_INPUT).assertDoesNotExist()
    }

    @Test
    fun syncSettingsScreen_showsPassphraseFieldWhenEncryptionFeatureEnabled() = runUiTest {
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            isEncryptionFeatureEnabled = true,
                            encryptionEnabled = true,
                        ),
                    onAction = {},
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_ENCRYPTION_SWITCH).performScrollTo().assertIsDisplayed()
        onNodeWithTag(TestTags.SYNC_PASSPHRASE_INPUT).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun syncSettingsScreen_rendersInsecureHttpConfirmDialogAndDispatchesConfirm() = runUiTest {
        var confirmed = false

        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            serverUrl = "http://192.168.1.50:8080/dav",
                            activeDialog =
                                SyncSettingsDialogState.ConfirmInsecureHttp(
                                    url = "http://192.168.1.50:8080/dav",
                                    isSaveAction = true,
                                ),
                        ),
                    onAction = {
                        if (it is SyncSettingsAction.ConfirmInsecureHttp) confirmed = true
                    },
                )
            }
        }

        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).assertIsDisplayed().performClick()
        assertTrue(confirmed)
    }

    @Test
    fun syncSettingsScreen_showsDisconnectAndSyncNowWhenEnabled() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()

        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            serverUrl = "https://cloud.example.com/dav",
                            username = "alice",
                            hasStoredPassword = true,
                            enabled = true,
                            syncStatus = SyncStatus.Idle(lastSyncTimestamp = 1_733_846_400_000L),
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_NOW_BUTTON).assertIsDisplayed().performClick()
        assertEquals(SyncSettingsAction.SyncNowClicked, actions.first())

        onNodeWithTag(TestTags.SYNC_DISCONNECT_BUTTON).performScrollTo().performClick()
        assertTrue(actions.contains(SyncSettingsAction.DisconnectClicked))
    }

    @Test
    fun syncSettingsScreen_serverUrlInputDispatchesChangedAction() = runUiTest {
        var latestUrl = ""
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state = SyncSettingsUiState(),
                    onAction = {
                        if (it is SyncSettingsAction.ServerUrlChanged) latestUrl = it.value
                    },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_SERVER_URL_INPUT).performTextInput("https://dav.local")
        assertEquals("https://dav.local", latestUrl)
    }

    @Test
    fun syncSettingsScreen_switchesToLocalFolderBackendAndDispatchesChooseFolder() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state = SyncSettingsUiState(backendType = SyncBackendType.LOCAL_FOLDER),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_BACKEND_LOCAL_FOLDER).assertIsDisplayed()
        onNodeWithTag(TestTags.SYNC_CHOOSE_FOLDER_BUTTON).performScrollTo().performClick()
        assertTrue(actions.contains(SyncSettingsAction.ChooseLocalFolderClicked))
    }
}
