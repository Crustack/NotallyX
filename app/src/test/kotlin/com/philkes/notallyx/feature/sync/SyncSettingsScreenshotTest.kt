package com.philkes.notallyx.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    manifest = Config.NONE,
    sdk = [35],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
class SyncSettingsScreenshotTest {

    @get:Rule
    val roborazziRule =
        RoborazziRule(
            options =
                RoborazziRule.Options(
                    roborazziOptions =
                        RoborazziOptions(
                            compareOptions =
                                RoborazziOptions.CompareOptions(
                                    changeThreshold = 0.08f,
                                    imageComparator = SimpleImageComparator(maxDistance = 0.007F),
                                )
                        )
                )
        )

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun syncSettings_unconfigured_light() {
        composeTestRule.setContent {
            NotallyXTheme(theme = Theme.LIGHT) {
                SyncSettingsScreen(
                    state = SyncSettingsUiState(),
                    onAction = {},
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("SyncSettings/01_unconfigured_light.png")
    }

    @Test
    fun syncSettings_connectedIdleWithConflictNotice_light() {
        composeTestRule.setContent {
            NotallyXTheme(theme = Theme.LIGHT) {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            serverUrl = "https://cloud.example.com/remote.php/dav/files/alice",
                            remoteBasePath = "/NotallyX",
                            username = "alice",
                            hasStoredPassword = true,
                            encryptionEnabled = true,
                            hasStoredPassphrase = true,
                            enabled = true,
                            syncStatus =
                                SyncStatus.Idle(
                                    lastSyncTimestamp = 1_767_355_200_000L,
                                    lastConflictCount = 1,
                                ),
                        ),
                    onAction = {},
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("SyncSettings/02_connected_conflict_light.png")
    }

    @Test
    fun syncSettings_syncingAndError_dark() {
        composeTestRule.setContent {
            NotallyXTheme(theme = Theme.DARK) {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            serverUrl = "https://cloud.example.com/dav",
                            username = "alice",
                            hasStoredPassword = true,
                            enabled = true,
                            syncStatus =
                                SyncStatus.Error(
                                    error = SyncError.AuthenticationFailed,
                                    lastSyncTimestamp = 1_767_355_200_000L,
                                ),
                        ),
                    onAction = {},
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("SyncSettings/03_error_dark.png")
    }

    @Test
    fun syncSettings_smbConnected_light() {
        composeTestRule.setContent {
            NotallyXTheme(theme = Theme.LIGHT) {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            backendType = SyncBackendType.SMB,
                            serverUrl = "fritz.box",
                            smbShareName = "FRITZ.NAS",
                            remoteBasePath = "/NotallyX",
                            username = "notallyx",
                            hasStoredPassword = true,
                            enabled = true,
                            syncStatus = SyncStatus.Idle(lastSyncTimestamp = 1_767_355_200_000L),
                        ),
                    onAction = {},
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("SyncSettings/04_smb_light.png")
    }

    @Test
    fun syncSettings_smbFolderBrowser_light() {
        composeTestRule.setContent {
            NotallyXTheme(theme = Theme.LIGHT) {
                SyncSettingsScreen(
                    state =
                        SyncSettingsUiState(
                            backendType = SyncBackendType.SMB,
                            serverUrl = "fritz.box",
                            smbShareName = "FRITZ.NAS",
                            remoteBasePath = "/USB-Stick/NotallyX",
                            username = "notallyx",
                            activeDialog =
                                SyncSettingsDialogState.BrowseRemoteFolders(
                                    currentPath = "/USB-Stick",
                                    folders = listOf("Backups", "Documents", "NotallyX"),
                                    isLoading = false,
                                ),
                        ),
                    onAction = {},
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("SyncSettings/05_smb_folder_browser_light.png")
    }
}
