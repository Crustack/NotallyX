package com.philkes.notallyx.desktop.test

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.preference.DesktopSecurePreferencesStore
import com.philkes.notallyx.core.preference.SECURE_PREFERENCES_FILE_NAME
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.sync.ConnectionTestState
import com.philkes.notallyx.feature.sync.DataStoreSyncConfigStore
import com.philkes.notallyx.feature.sync.DefaultSyncCoordinator
import com.philkes.notallyx.feature.sync.SyncBackendType
import com.philkes.notallyx.feature.sync.SyncError
import com.philkes.notallyx.feature.sync.SyncSettingsAction
import com.philkes.notallyx.feature.sync.SyncSettingsRoute
import com.philkes.notallyx.feature.sync.SyncSettingsViewModel
import com.philkes.notallyx.feature.sync.SyncStatus
import com.philkes.notallyx.feature.sync.crypto.JvmSyncCrypto
import com.philkes.notallyx.feature.sync.engine.SyncEngine
import com.philkes.notallyx.feature.sync.webdav.LocalFolderSyncClient
import com.philkes.notallyx.feature.sync.webdav.OkHttpWebDavClient
import com.philkes.notallyx.feature.sync.webdav.RoutingSyncClient
import com.philkes.notallyx.feature.sync.webdav.SmbSyncClient
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

/**
 * Full end-to-end integration test spinning up a real Samba (SMBv2/SMBv3) server in Docker
 * (`dockurr/samba:latest`) configured like a FRITZ!NAS share (`FRITZ.NAS`), then driving the real
 * Compose `SyncSettingsRoute` UI, `SyncSettingsViewModel`, `DefaultSyncCoordinator`,
 * `DataStoreSyncConfigStore`, encrypted `DesktopSecurePreferencesStore`, `NotallyDatabase` (Room
 * 3), and real `SmbSyncClient` (`com.hierynomus:smbj`) across two independent devices.
 *
 * Skips cleanly when Docker is unavailable on the host.
 */
class SmbDockerE2ETest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun userConnectsViaUiBrowsesAndCreatesFolderAndSyncsTwoDevicesOverRealSmb() {
        val server = requireNotNull(sambaServer)

        val deviceA = RealNotallyDevice("deviceA")
        val deviceB = RealNotallyDevice("deviceB")
        val viewModelB =
            SyncSettingsViewModel(
                syncCoordinator = deviceB.coordinator,
                securePreferencesStore = deviceB.secureStore,
                dispatcher = Dispatchers.IO,
            )

        try {
            // 1. Pre-seed Device A with a rich note + image/file/audio attachments + label + list
            val imgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 42, 43, 44)
            val pdfBytes = "%PDF-1.7 Real Docker SMB Attachment".encodeToByteArray()
            val audioBytes = "M4A_REAL_SMB_VOICE_NOTE".encodeToByteArray()
            File(deviceA.pathProvider.getMediaDirectory("Images"), "nas_photo.jpg")
                .writeBytes(imgBytes)
            File(deviceA.pathProvider.getMediaDirectory("Files"), "nas_doc.pdf")
                .writeBytes(pdfBytes)
            File(deviceA.pathProvider.getMediaDirectory("Audios"), "nas_audio.m4a")
                .writeBytes(audioBytes)

            val noteAId = runBlocking {
                deviceA.db.getLabelDao().insert(Label("HomeNAS", 0))
                val id =
                    deviceA.db
                        .getBaseNoteDao()
                        .insert(
                            sampleNote(
                                title = "FRITZ!NAS Note",
                                body = "Created on Device A",
                                labels = listOf("HomeNAS"),
                                images =
                                    listOf(
                                        FileAttachment("nas_photo.jpg", "photo.jpg", "image/jpeg")
                                    ),
                                files =
                                    listOf(
                                        FileAttachment(
                                            "nas_doc.pdf",
                                            "doc.pdf",
                                            "application/pdf",
                                        )
                                    ),
                                audios = listOf(Audio("nas_audio.m4a", 4_000L, 1_700_000_000_000L)),
                            )
                        )
                deviceA.db
                    .getBaseNoteDao()
                    .insert(
                        sampleNote(
                            title = "Groceries",
                            body = "",
                            type = Type.LIST,
                            items =
                                listOf(
                                    ListItem(
                                        "Milk",
                                        checked = false,
                                        isChild = false,
                                        order = 0,
                                        children = mutableListOf(),
                                    ),
                                    ListItem(
                                        "Coffee",
                                        checked = true,
                                        isChild = false,
                                        order = 1,
                                        children = mutableListOf(),
                                    ),
                                ),
                        )
                    )
                id
            }

            // 2. Device A: exact user UI workflow on SyncSettingsRoute
            composeTestRule.setContent {
                NotallyXTheme {
                    SyncSettingsRoute(
                        syncCoordinator = deviceA.coordinator,
                        securePreferencesStore = deviceA.secureStore,
                        onBack = {},
                    )
                }
            }

            // Select SMB / NAS backend
            composeTestRule.onNodeWithTag(TestTags.SYNC_BACKEND_SMB).performClick()

            // Enter host:port, share name, username, password
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_SMB_HOST_INPUT)
                .performScrollTo()
                .performTextInput("127.0.0.1:${server.port}")
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_SMB_SHARE_INPUT)
                .performScrollTo()
                .performTextInput(SHARE_NAME)
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_USERNAME_INPUT)
                .performScrollTo()
                .performTextInput(SMB_USER)
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_PASSWORD_INPUT)
                .performScrollTo()
                .performTextInput(SMB_PASS)

            // Save & enable MUST remain disabled until connection is verified
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_SAVE_BUTTON)
                .performScrollTo()
                .assertIsNotEnabled()

            // Open SMB Folder Browser, browse into USB-Stick, create NotallyX folder, select it
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_BROWSE_FOLDERS_BUTTON)
                .performScrollTo()
                .performClick()
            composeTestRule.onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_DIALOG).assertIsDisplayed()

            composeTestRule.waitUntil(timeoutMillis = 15_000L) {
                composeTestRule.onAllNodesWithText("USB-Stick").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Dokumente").assertIsDisplayed()
            composeTestRule.onNodeWithText("USB-Stick").performClick()

            // Wait for USB-Stick folder contents to finish loading before creating new folder
            composeTestRule.waitUntil(timeoutMillis = 15_000L) {
                composeTestRule
                    .onAllNodesWithText("FRITZ.NAS/USB-Stick")
                    .fetchSemanticsNodes()
                    .isNotEmpty() &&
                    composeTestRule
                        .onAllNodes(
                            hasTestTag(TestTags.SYNC_FOLDER_BROWSER_NEW_BUTTON) and isEnabled()
                        )
                        .fetchSemanticsNodes()
                        .isNotEmpty()
            }

            composeTestRule
                .onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_NEW_BUTTON)
                .assertIsEnabled()
                .performClick()
            composeTestRule.waitUntil(timeoutMillis = 10_000L) {
                composeTestRule
                    .onAllNodesWithTag(TestTags.SYNC_FOLDER_BROWSER_NEW_INPUT)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_NEW_INPUT)
                .performTextInput("NotallyX")
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_CREATE_CONFIRM)
                .assertIsEnabled()
                .performClick()

            // Creating navigates into /USB-Stick/NotallyX automatically
            composeTestRule.waitUntil(timeoutMillis = 15_000L) {
                composeTestRule
                    .onAllNodesWithText("FRITZ.NAS/USB-Stick/NotallyX")
                    .fetchSemanticsNodes()
                    .isNotEmpty() &&
                    composeTestRule
                        .onAllNodes(hasTestTag(TestTags.SYNC_FOLDER_BROWSER_SELECT) and isEnabled())
                        .fetchSemanticsNodes()
                        .isNotEmpty()
            }

            // Select this folder -> closes dialog and auto-runs Test connection
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_FOLDER_BROWSER_SELECT)
                .assertIsEnabled()
                .performClick()

            // Wait for automatic Test connection to succeed and unlock Save & enable
            composeTestRule.waitUntil(timeoutMillis = 15_000L) {
                runCatching {
                        composeTestRule
                            .onNodeWithTag(TestTags.SYNC_SAVE_BUTTON)
                            .performScrollTo()
                            .assertIsEnabled()
                        true
                    }
                    .getOrDefault(false)
            }

            // Click Save & enable -> persists encrypted credentials + runs initial sync
            composeTestRule
                .onNodeWithTag(TestTags.SYNC_SAVE_BUTTON)
                .performScrollTo()
                .performClick()

            waitUntilCondition(
                timeoutMillis = 60_000L,
                description = "Device A initial SMB sync",
                diagnostics = {
                    "status=${deviceA.coordinator.status.value}, config=${deviceA.configStore.config.value}"
                },
            ) {
                val status = deviceA.coordinator.status.value
                status is SyncStatus.Idle && status.lastSyncTimestamp != null
            }

            // Verify Device A stored credentials encrypted (never plaintext) and config persisted
            val cfgA = deviceA.configStore.config.value
            assertEquals(SyncBackendType.SMB, cfgA.backendType)
            assertEquals(SHARE_NAME, cfgA.smbShareName)
            assertEquals("/USB-Stick/NotallyX", cfgA.remoteBasePath)
            assertTrue(cfgA.enabled)

            val rawSecureBytes =
                deviceA.pathProvider.getDataStoreFile(SECURE_PREFERENCES_FILE_NAME).readBytes()
            assertFalse(rawSecureBytes.decodeToString().contains(SMB_PASS))

            // Verify actual files inside the live Docker Samba container (zero leftover .tmp files)
            val remoteFiles = server.listAllFilesUnder("/shared/USB-Stick/NotallyX")
            assertTrue(
                "Expected manifest.json in $remoteFiles",
                remoteFiles.contains("manifest.json"),
            )
            assertTrue("Expected labels.json in $remoteFiles", remoteFiles.contains("labels.json"))
            assertTrue(
                "Expected notes/*.json in $remoteFiles",
                remoteFiles.any { it.startsWith("notes/") && it.endsWith(".json") },
            )
            assertTrue(remoteFiles.contains("attachments/Images/nas_photo.jpg"))
            assertTrue(remoteFiles.contains("attachments/Files/nas_doc.pdf"))
            assertTrue(remoteFiles.contains("attachments/Audios/nas_audio.m4a"))
            assertTrue(
                "No .tmp artifacts should remain on SMB share: $remoteFiles",
                remoteFiles.none { it.endsWith(".tmp") },
            )

            // 3. Device B connects by pasting a Windows UNC path (\\host:port\share\path)
            viewModelB.onAction(SyncSettingsAction.BackendTypeSelected(SyncBackendType.SMB))
            viewModelB.onAction(
                SyncSettingsAction.ServerUrlChanged(
                    "\\\\127.0.0.1:${server.port}\\$SHARE_NAME\\USB-Stick\\NotallyX"
                )
            )
            assertEquals("127.0.0.1:${server.port}", viewModelB.uiState.value.serverUrl)
            assertEquals(SHARE_NAME, viewModelB.uiState.value.smbShareName)
            assertEquals("/USB-Stick/NotallyX", viewModelB.uiState.value.remoteBasePath)

            viewModelB.onAction(SyncSettingsAction.UsernameChanged(SMB_USER))
            viewModelB.onAction(SyncSettingsAction.PasswordChanged(SMB_PASS))
            assertFalse(viewModelB.uiState.value.canSave)

            viewModelB.onAction(SyncSettingsAction.TestConnectionClicked)
            waitUntilCondition(
                timeoutMillis = 30_000L,
                description = "Device B test connection",
                diagnostics = { "connectionTest=${viewModelB.uiState.value.connectionTest}" },
            ) {
                viewModelB.uiState.value.connectionTest is ConnectionTestState.Success
            }
            assertTrue(viewModelB.uiState.value.canSave)

            viewModelB.onAction(SyncSettingsAction.SaveAndEnableClicked)
            waitUntilCondition(
                timeoutMillis = 60_000L,
                description = "Device B initial SMB sync",
                diagnostics = {
                    "status=${deviceB.coordinator.status.value}, uiState=${viewModelB.uiState.value}"
                },
            ) {
                val status = deviceB.coordinator.status.value
                status is SyncStatus.Idle && status.lastSyncTimestamp != null
            }
            assertEquals(SMB_PASS, viewModelB.uiState.value.password)

            // 4. Verify Device B downloaded notes, checklist, label, and all 3 binary attachments
            runBlocking {
                val notesB = deviceB.db.getBaseNoteDao().getAll()
                assertEquals(2, notesB.size)
                val syncedNote = notesB.first { it.title == "FRITZ!NAS Note" }
                assertEquals("Created on Device A", syncedNote.body)
                assertEquals(listOf("HomeNAS"), syncedNote.labels)

                val syncedList = notesB.first { it.title == "Groceries" }
                assertEquals(2, syncedList.items.size)
                assertFalse(syncedList.items[0].checked)
                assertTrue(syncedList.items[1].checked)

                assertTrue(deviceB.db.getLabelDao().getAll().first().any { it.value == "HomeNAS" })
                assertArrayEquals(
                    imgBytes,
                    File(deviceB.pathProvider.getMediaDirectory("Images"), "nas_photo.jpg")
                        .readBytes(),
                )
                assertArrayEquals(
                    pdfBytes,
                    File(deviceB.pathProvider.getMediaDirectory("Files"), "nas_doc.pdf")
                        .readBytes(),
                )
                assertArrayEquals(
                    audioBytes,
                    File(deviceB.pathProvider.getMediaDirectory("Audios"), "nas_audio.m4a")
                        .readBytes(),
                )

                // 5. Two-way edit: Device B creates a new note -> syncs -> Device A receives it
                deviceB.db
                    .getBaseNoteDao()
                    .insert(sampleNote(title = "From Device B", body = "Hello back via SMB"))
                val sumB = deviceB.coordinator.syncNow().getOrThrow()
                assertEquals(1, sumB.uploadedNotes)

                val sumA = deviceA.coordinator.syncNow().getOrThrow()
                assertEquals(1, sumA.downloadedNotes)
                assertTrue(deviceA.db.getBaseNoteDao().getAll().any { it.title == "From Device B" })

                // 6. Concurrent conflicting edit -> zero data loss conflict copy over real SMB
                val noteA = deviceA.db.getBaseNoteDao().get(noteAId)!!
                val noteB =
                    deviceB.db.getBaseNoteDao().getAll().first { it.title == "FRITZ!NAS Note" }
                deviceA.db
                    .getBaseNoteDao()
                    .insert(
                        noteA.copy(
                            body = "Offline edit on Device A",
                            modifiedTimestamp = 1_700_000_010_000L,
                        )
                    )
                deviceB.db
                    .getBaseNoteDao()
                    .insert(
                        noteB.copy(
                            body = "Offline edit on Device B",
                            modifiedTimestamp = 1_700_000_020_000L,
                        )
                    )

                deviceA.coordinator.syncNow().getOrThrow()
                val conflictSum = deviceB.coordinator.syncNow().getOrThrow()
                assertEquals(1, conflictSum.conflictsCreated)

                val allBodiesB = deviceB.db.getBaseNoteDao().getAll().map { it.body }
                assertTrue(allBodiesB.contains("Offline edit on Device A"))
                assertTrue(allBodiesB.contains("Offline edit on Device B"))

                // 7. Disconnect Device B via ViewModel -> wipes password & disables sync while
                // preserving configured SMB options and local notes
                val noteCountBeforeDisconnect = deviceB.db.getBaseNoteDao().count()
                viewModelB.onAction(SyncSettingsAction.ConfirmDisconnect)
                waitUntilCondition(
                    timeoutMillis = 30_000L,
                    description = "Device B disconnect",
                    diagnostics = {
                        "enabled=${viewModelB.uiState.value.enabled}, syncStatus=${viewModelB.uiState.value.syncStatus}"
                    },
                ) {
                    !viewModelB.uiState.value.enabled &&
                        viewModelB.uiState.value.syncStatus is SyncStatus.Disabled
                }
                assertEquals("", deviceB.secureStore.dataStore.data.first().syncPassword)
                assertEquals("", viewModelB.uiState.value.password)
                assertEquals(SyncBackendType.SMB, viewModelB.uiState.value.backendType)
                assertEquals("127.0.0.1:${server.port}", viewModelB.uiState.value.serverUrl)
                assertEquals(SHARE_NAME, viewModelB.uiState.value.smbShareName)
                assertEquals("/USB-Stick/NotallyX", viewModelB.uiState.value.remoteBasePath)
                assertEquals(SMB_USER, viewModelB.uiState.value.username)
                assertFalse(deviceB.configStore.config.value.enabled)
                assertEquals(SHARE_NAME, deviceB.configStore.config.value.smbShareName)
                assertEquals(noteCountBeforeDisconnect, deviceB.db.getBaseNoteDao().count())
            }
        } finally {
            viewModelB.clear()
            deviceA.close()
            deviceB.close()
        }
    }

    @Test
    fun wrongCredentialsAndMissingShare_reportActionableErrorsAndKeepSaveDisabled() {
        val server = requireNotNull(sambaServer)
        val device = RealNotallyDevice("deviceErr")
        val viewModel =
            SyncSettingsViewModel(
                syncCoordinator = device.coordinator,
                securePreferencesStore = device.secureStore,
                dispatcher = Dispatchers.IO,
            )

        try {
            // Wrong password -> AuthenticationFailed + Save disabled
            viewModel.onAction(SyncSettingsAction.BackendTypeSelected(SyncBackendType.SMB))
            viewModel.onAction(SyncSettingsAction.ServerUrlChanged("127.0.0.1:${server.port}"))
            viewModel.onAction(SyncSettingsAction.SmbShareNameChanged(SHARE_NAME))
            viewModel.onAction(SyncSettingsAction.UsernameChanged(SMB_USER))
            viewModel.onAction(SyncSettingsAction.PasswordChanged("wrong-password"))
            viewModel.onAction(SyncSettingsAction.TestConnectionClicked)

            waitUntilCondition(timeoutMillis = 15_000L, description = "Auth failure state") {
                viewModel.uiState.value.connectionTest is ConnectionTestState.Failure
            }
            assertEquals(
                SyncError.AuthenticationFailed,
                (viewModel.uiState.value.connectionTest as ConnectionTestState.Failure).error,
            )
            assertFalse(viewModel.uiState.value.canSave)

            // Non-existent share name -> RemoteFolderNotFound + Save disabled
            viewModel.onAction(SyncSettingsAction.PasswordChanged(SMB_PASS))
            viewModel.onAction(SyncSettingsAction.SmbShareNameChanged("NON_EXISTENT_SHARE"))
            viewModel.onAction(SyncSettingsAction.TestConnectionClicked)

            waitUntilCondition(timeoutMillis = 15_000L, description = "Missing share failure") {
                viewModel.uiState.value.connectionTest is ConnectionTestState.Failure
            }
            assertEquals(
                SyncError.RemoteFolderNotFound,
                (viewModel.uiState.value.connectionTest as ConnectionTestState.Failure).error,
            )
            assertFalse(viewModel.uiState.value.canSave)
        } finally {
            viewModel.clear()
            device.close()
        }
    }

    private fun sampleNote(
        title: String,
        body: String,
        labels: List<String> = emptyList(),
        images: List<FileAttachment> = emptyList(),
        files: List<FileAttachment> = emptyList(),
        audios: List<Audio> = emptyList(),
        type: Type = Type.NOTE,
        items: List<ListItem> = emptyList(),
    ) =
        BaseNote(
            id = 0L,
            type = type,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_700_000_000_000L,
            modifiedTimestamp = 1_700_000_000_000L,
            labels = labels,
            body = body,
            spans = emptyList(),
            items = items,
            images = images,
            files = files,
            audios = audios,
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    private fun waitUntilCondition(
        timeoutMillis: Long,
        description: String,
        diagnostics: () -> String = { "" },
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(100L)
        }
        val extra = runCatching { diagnostics() }.getOrDefault("")
        val suffix = if (extra.isNotBlank()) " ($extra)" else ""
        assertTrue("Timed out waiting for: $description$suffix", predicate())
    }

    private class RealNotallyDevice(name: String) : AutoCloseable {
        val tempDir: File =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-smb-e2e-$name-${System.nanoTime()}",
                )
                .apply { mkdirs() }
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val db: NotallyDatabase =
            NotallyDatabase.createDatabase(
                DesktopDatabaseDriverFactory(pathProvider),
                inMemory = false,
            )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val configStore = DataStoreSyncConfigStore(pathProvider, scope)
        val secureStore = DesktopSecurePreferencesStore(pathProvider, scope)
        val routingClient =
            RoutingSyncClient(
                webDavClient = OkHttpWebDavClient(),
                localFolderClient = LocalFolderSyncClient(),
                smbClient = SmbSyncClient(),
            )
        val crypto = JvmSyncCrypto()
        val coordinator =
            DefaultSyncCoordinator(
                databaseProvider = { db },
                webDavClient = routingClient,
                syncEngineFactory = { database ->
                    SyncEngine(
                        database = database,
                        webDavClient = routingClient,
                        crypto = crypto,
                        pathProvider = pathProvider,
                    )
                },
                configStore = configStore,
                securePreferencesStore = secureStore,
                scope = scope,
            )

        override fun close() {
            coordinator.stopObservingDatabase()
            runBlocking { scope.coroutineContext[Job]?.cancelAndJoin() }
            runCatching { db.close() }
            tempDir.deleteRecursively()
        }
    }

    private class DockerSambaServer(val containerId: String, val port: Int) : AutoCloseable {
        fun listAllFilesUnder(containerDir: String): Set<String> {
            val out =
                execDocker(
                    "exec",
                    containerId,
                    "sh",
                    "-c",
                    "cd '$containerDir' && find . -type f | sed 's|^\\./||'",
                )
            return out.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }

        override fun close() {
            runCatching { execDocker("rm", "-f", containerId) }
        }

        companion object {
            fun isDockerAvailable(): Boolean {
                return try {
                    val process =
                        ProcessBuilder("docker", "info", "--format", "{{.ServerVersion}}")
                            .redirectErrorStream(true)
                            .start()
                    val finished = process.waitFor(10, TimeUnit.SECONDS)
                    finished && process.exitValue() == 0
                } catch (_: Exception) {
                    false
                }
            }

            private fun isImagePresent(image: String): Boolean {
                return try {
                    val process =
                        ProcessBuilder("docker", "image", "inspect", image)
                            .redirectErrorStream(true)
                            .start()
                    val finished = process.waitFor(10, TimeUnit.SECONDS)
                    finished && process.exitValue() == 0
                } catch (_: Exception) {
                    false
                }
            }

            fun start(shareName: String, username: String, password: String): DockerSambaServer {
                if (!isImagePresent(SAMBA_IMAGE)) {
                    execDocker("pull", SAMBA_IMAGE, timeoutSeconds = 180)
                }

                val containerId =
                    execDocker(
                            "run",
                            "-d",
                            "--rm",
                            "-p",
                            "127.0.0.1:0:445",
                            "-e",
                            "NAME=$shareName",
                            "-e",
                            "USER=$username",
                            "-e",
                            "PASS=$password",
                            SAMBA_IMAGE,
                        )
                        .lineSequence()
                        .map { it.trim() }
                        .lastOrNull { it.isNotEmpty() }
                        .orEmpty()
                assertTrue("Failed to start Samba container", containerId.isNotEmpty())

                try {
                    val portMapping = execDocker("port", containerId, "445/tcp").trim()
                    val port =
                        portMapping
                            .lineSequence()
                            .first()
                            .substringAfterLast(':')
                            .trim()
                            .toIntOrNull()
                    assertNotNull("Could not parse mapped SMB port from '$portMapping'", port)

                    // Seed FRITZ!NAS-like top-level folders inside the container share
                    execDocker(
                        "exec",
                        containerId,
                        "sh",
                        "-c",
                        "mkdir -p /shared/USB-Stick /shared/Dokumente && chown -R 1000:1000 /shared",
                    )

                    // Wait until SMBv2/v3 NTLMv2 login + share listing succeeds
                    val client = SmbSyncClient()
                    val probeCreds =
                        WebDavCredentials(
                            serverUrl = "127.0.0.1:$port",
                            remoteBasePath = "",
                            username = username,
                            password = password,
                            backendType = SyncBackendType.SMB,
                            smbShareName = shareName,
                        )
                    val deadline = System.currentTimeMillis() + 30_000L
                    var lastError: Throwable? = null
                    while (System.currentTimeMillis() < deadline) {
                        val res = runBlocking { client.listResources(probeCreds, "") }
                        if (res.isSuccess) {
                            return DockerSambaServer(containerId, port!!)
                        }
                        lastError = res.exceptionOrNull()
                        Thread.sleep(500L)
                    }
                    val logs = runCatching { execDocker("logs", containerId) }.getOrDefault("")
                    throw AssertionError(
                        "Samba container did not become ready in time (lastError=$lastError)\nLogs:\n$logs"
                    )
                } catch (e: Throwable) {
                    runCatching { execDocker("rm", "-f", containerId) }
                    throw e
                }
            }

            private fun execDocker(vararg args: String, timeoutSeconds: Long = 120): String {
                val cmd = listOf("docker") + args.toList()
                val process = ProcessBuilder(cmd).start()
                var stderr = ""
                val stderrThread = Thread {
                    stderr =
                        runCatching { process.errorStream.bufferedReader().readText() }
                            .getOrDefault("")
                }
                    .apply {
                        isDaemon = true
                        start()
                    }
                val stdout = process.inputStream.bufferedReader().readText()
                val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    error("Docker command timed out: ${cmd.joinToString(" ")}")
                }
                stderrThread.join(5_000)
                if (process.exitValue() != 0) {
                    val details =
                        listOf(stdout.trim(), stderr.trim())
                            .filter { it.isNotEmpty() }
                            .joinToString("\n")
                    error(
                        "Docker command failed (exit=${process.exitValue()}): ${cmd.joinToString(" ")}\n$details"
                    )
                }
                return stdout
            }
        }
    }

    companion object {
        private const val SAMBA_IMAGE = "dockurr/samba:latest"
        private const val SHARE_NAME = "FRITZ.NAS"
        private const val SMB_USER = "notallyx"
        private const val SMB_PASS = "fritz-secret-123"

        private var sambaServer: DockerSambaServer? = null

        @JvmStatic
        @BeforeClass
        fun startSambaContainer() {
            assumeTrue(
                "Docker daemon is not available; skipping real SMB Docker E2E tests",
                DockerSambaServer.isDockerAvailable(),
            )
            sambaServer = DockerSambaServer.start(SHARE_NAME, SMB_USER, SMB_PASS)
        }

        @JvmStatic
        @AfterClass
        fun stopSambaContainer() {
            sambaServer?.close()
            sambaServer = null
        }
    }
}
