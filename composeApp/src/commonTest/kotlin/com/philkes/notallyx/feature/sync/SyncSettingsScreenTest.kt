package com.philkes.notallyx.feature.sync

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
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

    @Test
    fun syncSettingsScreen_selectsSmbBackendAndDispatchesHostShareDomainAndTest() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            backendType = SyncBackendType.SMB,
                            serverUrl = "fritz.box",
                            smbShareName = "FRITZ.NAS",
                            remoteBasePath = "/NotallyX",
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_BACKEND_SMB).assertIsDisplayed().performClick()
        assertTrue(actions.contains(SyncSettingsAction.BackendTypeSelected(SyncBackendType.SMB)))

        onNodeWithTag(TestTags.SYNC_SMB_HOST_INPUT).performScrollTo().assertIsDisplayed()
        onNodeWithTag(TestTags.SYNC_SMB_SHARE_INPUT).performScrollTo().assertIsDisplayed()
        onNodeWithTag(TestTags.SYNC_SMB_DOMAIN_INPUT)
            .performScrollTo()
            .performTextInput("WORKGROUP")
        assertTrue(actions.contains(SyncSettingsAction.SmbDomainChanged("WORKGROUP")))

        onNodeWithTag(TestTags.SYNC_TEST_CONNECTION_BUTTON).performScrollTo().performClick()
        assertTrue(actions.contains(SyncSettingsAction.TestConnectionClicked))
    }

    @Test
    fun syncSettingsScreen_saveButtonDisabledUntilConnectionTestSucceeds() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            backendType = SyncBackendType.SMB,
                            serverUrl = "fritz.box",
                            smbShareName = "FRITZ.NAS",
                            connectionTest = ConnectionTestState.Idle,
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_SAVE_BUTTON).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun syncSettingsScreen_saveButtonEnabledAfterConnectionTestSucceeds() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            backendType = SyncBackendType.SMB,
                            serverUrl = "fritz.box",
                            smbShareName = "FRITZ.NAS",
                            connectionTest = ConnectionTestState.Success,
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_SAVE_BUTTON).performScrollTo().assertIsEnabled().performClick()
        assertTrue(actions.contains(SyncSettingsAction.SaveAndEnableClicked))
    }

    @Test
    fun syncSettingsScreen_smbFolderBrowserNavigatesCreatesAndSelectsFolder() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            backendType = SyncBackendType.SMB,
                            serverUrl = "fritz.box",
                            smbShareName = "FRITZ.NAS",
                            activeDialog =
                                SyncSettingsDialogState.BrowseRemoteFolders(
                                    currentPath = "/USB-Drive",
                                    folders = listOf("Documents", "NotallyX"),
                                    isLoading = false,
                                    showNewFolderInput = true,
                                    newFolderName = "MyNotes",
                                ),
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_DIALOG).assertIsDisplayed()
        onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_UP).performClick()
        assertTrue(actions.contains(SyncSettingsAction.NavigateRemoteFolderUp))

        onNodeWithText("NotallyX").performClick()
        assertTrue(actions.contains(SyncSettingsAction.NavigateRemoteFolder("/USB-Drive/NotallyX")))

        onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_CREATE_CONFIRM).performClick()
        assertTrue(actions.contains(SyncSettingsAction.CreateRemoteFolderConfirmed))

        onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_SELECT).performClick()
        assertTrue(actions.contains(SyncSettingsAction.SelectCurrentRemoteFolder))
    }

    @Test
    fun syncSettingsScreen_copyButtonsCopyFullErrorMessageAndStacktrace() = runUiTest {
        var copiedText: String? = null
        val fakeClipboard =
            object : ClipboardManager {
                override fun setText(annotatedString: AnnotatedString) {
                    copiedText = annotatedString.text
                }

                override fun getText(): AnnotatedString? = copiedText?.let(::AnnotatedString)
            }

        val syncStackTrace =
            "com.philkes.notallyx.feature.sync.SyncException: Failed to parse remote file 'notes/bad.json'\n\tat com.philkes.notallyx.feature.sync.engine.SyncEngine.decodeRecord(SyncEngine.kt:1291)"
        val testStackTrace =
            "com.hierynomus.mssmb2.SMBApiException: STATUS_LOGON_FAILURE\n\tat com.philkes.notallyx.feature.sync.webdav.SmbSyncClient.testConnection(SmbSyncClient.kt:82)"

        setContent {
            CompositionLocalProvider(LocalClipboardManager provides fakeClipboard) {
                NotallyXTheme {
                    SyncSettingsScreen(
                        state =
                            SyncSettingsUiState(
                                backendType = SyncBackendType.SMB,
                                serverUrl = "fritz.box",
                                smbShareName = "FRITZ.NAS",
                                enabled = true,
                                syncStatus =
                                    SyncStatus.Error(
                                        error =
                                            SyncError.Unexpected(
                                                "Failed to parse remote file 'notes/bad.json'"
                                            ),
                                        lastSyncTimestamp = 1_733_846_400_000L,
                                        details = syncStackTrace,
                                    ),
                                connectionTest =
                                    ConnectionTestState.Failure(
                                        error = SyncError.AuthenticationFailed,
                                        details = testStackTrace,
                                    ),
                            ),
                        onAction = {},
                    )
                }
            }
        }

        onNodeWithTag(TestTags.SYNC_ERROR_COPY_BUTTON).assertIsDisplayed().performClick()
        assertEquals(syncStackTrace, copiedText)

        onNodeWithTag(TestTags.SYNC_CONNECTION_ERROR_COPY_BUTTON)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(copiedText!!.contains(testStackTrace))
        assertTrue(copiedText!!.contains("Authentication failed"))
    }

    @Test
    fun syncSettingsScreen_corruptRemoteFilesShowsDeleteButtonAndConfirmDialog() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()
        val corruptFiles =
            listOf(
                CorruptRemoteFile("notes/a.json", "Unexpected JSON token"),
                CorruptRemoteFile("notes/b.json", "Unexpected JSON token"),
            )

        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            backendType = SyncBackendType.SMB,
                            serverUrl = "fritz.box",
                            smbShareName = "FRITZ.NAS",
                            enabled = true,
                            syncStatus =
                                SyncStatus.Error(
                                    error = SyncError.CorruptRemoteFiles(corruptFiles),
                                    lastSyncTimestamp = 1_733_846_400_000L,
                                    details = "notes/a.json: bad\nnotes/b.json: bad",
                                ),
                            activeDialog =
                                SyncSettingsDialogState.ConfirmDeleteCorruptFiles(corruptFiles),
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).assertIsDisplayed().performClick()
        assertTrue(actions.contains(SyncSettingsAction.ConfirmDeleteCorruptFiles))
    }

    @Test
    fun syncSettingsScreen_clickingDeleteCorruptFilesButtonDispatchesAction() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()
        val corruptFiles = listOf(CorruptRemoteFile("notes/a.json", "Unexpected JSON token"))

        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            backendType = SyncBackendType.SMB,
                            serverUrl = "fritz.box",
                            smbShareName = "FRITZ.NAS",
                            enabled = true,
                            syncStatus =
                                SyncStatus.Error(
                                    error = SyncError.CorruptRemoteFiles(corruptFiles),
                                    lastSyncTimestamp = 1_733_846_400_000L,
                                ),
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.SYNC_DELETE_CORRUPT_FILES_BUTTON).assertIsDisplayed().performClick()
        assertTrue(actions.contains(SyncSettingsAction.DeleteCorruptFilesClicked(corruptFiles)))
    }
}
