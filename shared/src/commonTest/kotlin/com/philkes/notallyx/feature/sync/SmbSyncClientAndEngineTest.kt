package com.philkes.notallyx.feature.sync

import com.hierynomus.mserref.NtStatus
import com.hierynomus.mssmb2.SMB2MessageCommandCode
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.smbj.common.SMBRuntimeException
import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.sync.crypto.JvmSyncCrypto
import com.philkes.notallyx.feature.sync.engine.SyncEngine
import com.philkes.notallyx.feature.sync.webdav.LocalFolderSyncClient
import com.philkes.notallyx.feature.sync.webdav.PutResult
import com.philkes.notallyx.feature.sync.webdav.RoutingSyncClient
import com.philkes.notallyx.feature.sync.webdav.SmbEntryInfo
import com.philkes.notallyx.feature.sync.webdav.SmbShareGateway
import com.philkes.notallyx.feature.sync.webdav.SmbShareHandle
import com.philkes.notallyx.feature.sync.webdav.SmbSyncClient
import com.philkes.notallyx.feature.sync.webdav.SmbTarget
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SmbSyncClientAndEngineTest {

    private lateinit var tempDirA: File
    private lateinit var tempDirB: File
    private lateinit var localMirrorDir: File
    private lateinit var pathA: DesktopPathProvider
    private lateinit var pathB: DesktopPathProvider
    private lateinit var dbA: NotallyDatabase
    private lateinit var dbB: NotallyDatabase
    private val crypto = JvmSyncCrypto()

    @Before
    fun setUp() {
        val stamp = System.nanoTime()
        tempDirA =
            File(System.getProperty("java.io.tmpdir"), "notallyx-smba-$stamp").apply { mkdirs() }
        tempDirB =
            File(System.getProperty("java.io.tmpdir"), "notallyx-smbb-$stamp").apply { mkdirs() }
        localMirrorDir =
            File(System.getProperty("java.io.tmpdir"), "notallyx-smblocal-$stamp").apply {
                mkdirs()
            }
        pathA = DesktopPathProvider(baseDirOverride = tempDirA)
        pathB = DesktopPathProvider(baseDirOverride = tempDirB)
        dbA = NotallyDatabase.createDatabase(DesktopDatabaseDriverFactory(pathA), inMemory = false)
        dbB = NotallyDatabase.createDatabase(DesktopDatabaseDriverFactory(pathB), inMemory = false)
    }

    @After
    fun tearDown() {
        dbA.close()
        dbB.close()
        tempDirA.deleteRecursively()
        tempDirB.deleteRecursively()
        localMirrorDir.deleteRecursively()
    }

    private fun smbConfig(
        host: String = "fritz.box",
        shareName: String = "FRITZ.NAS",
        remoteBasePath: String = "/NotallyX",
        username: String = "nasuser",
        domain: String = "",
    ) =
        SyncConfig(
            backendType = SyncBackendType.SMB,
            enabled = true,
            serverUrl = host,
            smbShareName = shareName,
            smbDomain = domain,
            remoteBasePath = remoteBasePath,
            username = username,
            encryptionEnabled = false,
        )

    private fun smbCreds(
        host: String = "fritz.box",
        shareName: String = "FRITZ.NAS",
        remoteBasePath: String = "/NotallyX",
        username: String = "nasuser",
        password: String = "nas-secret",
        domain: String = "",
    ) =
        WebDavCredentials(
            serverUrl = host,
            remoteBasePath = remoteBasePath,
            username = username,
            password = password,
            backendType = SyncBackendType.SMB,
            smbShareName = shareName,
            smbDomain = domain,
        )

    private fun sampleNote(
        title: String,
        body: String = "Hello FRITZ!NAS",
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

    @Test
    fun smbClient_testConnectionListFiltersTmpAndEnforcesConditionalPutsAndGuestAuth() = runTest {
        val gateway = FakeSmbShareGateway()
        val client = SmbSyncClient(gateway)
        val guestCreds = smbCreds(username = "", password = "")

        client.testConnection(guestCreds).getOrThrow()
        assertEquals("", gateway.openedTargets.last().username)
        assertTrue(gateway.folderExists("NotallyX\\notes"))

        // Inject a stale .tmp artifact and verify listResources ignores it
        gateway.seedFile("NotallyX\\notes\\.leftover.tmp", "tmp".encodeToByteArray())
        gateway.seedFile("NotallyX\\notes\\.notallyx-probe-123.tmp", "probe".encodeToByteArray())

        val first =
            client
                .put(guestCreds, "notes/n1.json", "v1".encodeToByteArray(), ifNoneMatchStar = true)
                .getOrThrow()
        assertTrue(first is PutResult.Success)
        val etag1 = (first as PutResult.Success).etag!!

        val listed = client.listResources(guestCreds, "notes").getOrThrow()
        assertEquals(listOf("n1.json"), listed.map { it.name })

        // Duplicate create with ifNoneMatchStar fails precondition
        val dup =
            client
                .put(guestCreds, "notes/n1.json", "v2".encodeToByteArray(), ifNoneMatchStar = true)
                .getOrThrow()
        assertEquals(PutResult.PreconditionFailed, dup)

        // Stale ETag fails precondition
        val stale =
            client
                .put(
                    guestCreds,
                    "notes/n1.json",
                    "v3".encodeToByteArray(),
                    ifMatch = "\"wrong-etag\"",
                )
                .getOrThrow()
        assertEquals(PutResult.PreconditionFailed, stale)

        // Matching ETag updates cleanly
        val updated =
            client
                .put(guestCreds, "notes/n1.json", "v2-updated".encodeToByteArray(), ifMatch = etag1)
                .getOrThrow()
        assertTrue(updated is PutResult.Success)
        assertEquals(
            "v2-updated",
            client.get(guestCreds, "notes/n1.json").getOrThrow()!!.bytes.decodeToString(),
        )
    }

    @Test
    fun smbClient_mapsAuthMissingSharePermissionDiskFullNetworkAndSmbV1Errors() = runTest {
        val gateway = FakeSmbShareGateway()
        val client = SmbSyncClient(gateway)
        val creds = smbCreds()

        fun smbApiEx(status: NtStatus) =
            SMBApiException(
                status.value,
                SMB2MessageCommandCode.SMB2_CREATE,
                "Simulated $status",
                null,
            )

        // Auth failure (logon failure)
        gateway.openFailure = smbApiEx(NtStatus.STATUS_LOGON_FAILURE)
        assertEquals(
            SyncError.AuthenticationFailed,
            (client.testConnection(creds).exceptionOrNull() as SyncException).error,
        )

        // Auth failure (access denied during connect/auth)
        gateway.openFailure =
            SmbSyncClient.mapSmbThrowable(
                smbApiEx(NtStatus.STATUS_ACCESS_DENIED),
                duringAuth = true,
            )
        assertEquals(
            SyncError.AuthenticationFailed,
            (client.testConnection(creds).exceptionOrNull() as SyncException).error,
        )

        // Missing share
        gateway.openFailure = smbApiEx(NtStatus.STATUS_BAD_NETWORK_NAME)
        assertEquals(
            SyncError.RemoteFolderNotFound,
            (client.testConnection(creds).exceptionOrNull() as SyncException).error,
        )

        // Unreachable host -> NetworkUnavailable
        gateway.openFailure = UnknownHostException("fritz.box")
        assertEquals(
            SyncError.NetworkUnavailable,
            (client.testConnection(creds).exceptionOrNull() as SyncException).error,
        )

        // SMBv1-only server -> clear error mentioning SMBv2/SMBv3
        gateway.openFailure = SMBRuntimeException("Failed to negotiate SMB2 dialect")
        val smbv1Err = (client.testConnection(creds).exceptionOrNull() as SyncException).error
        assertTrue(smbv1Err is SyncError.Unexpected)
        assertTrue((smbv1Err as SyncError.Unexpected).message.contains("SMBv2/SMBv3"))

        // Missing JVM module / LinkageError -> descriptive message including error class name
        val linkageErr =
            SmbSyncClient.mapSmbThrowable(
                    NoClassDefFoundError("org/ietf/jgss/GSSException"),
                    duringAuth = true,
                )
                .error
        assertTrue(linkageErr is SyncError.Unexpected)
        val linkageMsg = (linkageErr as SyncError.Unexpected).message
        assertTrue(linkageMsg.contains("NoClassDefFoundError"))
        assertTrue(linkageMsg.contains("org/ietf/jgss/GSSException"))

        // Write errors after share open
        gateway.openFailure = null
        gateway.writeFailure = smbApiEx(NtStatus.STATUS_ACCESS_DENIED)
        assertEquals(
            SyncError.PermissionDenied,
            (client.put(creds, "notes/a.json", "x".encodeToByteArray()).exceptionOrNull()
                    as SyncException)
                .error,
        )

        gateway.writeFailure = smbApiEx(NtStatus.STATUS_DISK_FULL)
        assertEquals(
            SyncError.StorageQuotaExceeded,
            (client.put(creds, "notes/a.json", "x".encodeToByteArray()).exceptionOrNull()
                    as SyncException)
                .error,
        )
    }

    @Test
    fun smbSyncEngine_twoWaySyncNotesChecklistsConflictCopiesEditWinsAndBinaryAttachments() =
        runTest {
            val gateway = FakeSmbShareGateway()
            val routingClient =
                RoutingSyncClient(
                    webDavClient = FakeWebDavClient(),
                    localFolderClient = LocalFolderSyncClient(),
                    smbClient = SmbSyncClient(gateway),
                )
            val engineA =
                SyncEngine(dbA, routingClient, crypto, pathProvider = pathA, kdfIterations = 1_000)
            val engineB =
                SyncEngine(dbB, routingClient, crypto, pathProvider = pathB, kdfIterations = 1_000)

            val imgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 7, 8, 9)
            val pdfBytes = "%PDF-1.7 smb attachment".encodeToByteArray()
            val audioBytes = "SMB_VOICE_NOTE_BYTES".encodeToByteArray()

            File(pathA.getMediaDirectory("Images"), "nas_photo.jpg").writeBytes(imgBytes)
            File(pathA.getMediaDirectory("Files"), "nas_doc.pdf").writeBytes(pdfBytes)
            File(pathA.getMediaDirectory("Audios"), "nas_audio.m4a").writeBytes(audioBytes)

            dbA.getLabelDao().insert(Label("HomeNAS", 0))
            val noteAId =
                dbA.getBaseNoteDao()
                    .insert(
                        sampleNote(
                            title = "FRITZ!NAS Note",
                            body = "Initial shared text",
                            labels = listOf("HomeNAS"),
                            images =
                                listOf(FileAttachment("nas_photo.jpg", "photo.jpg", "image/jpeg")),
                            files =
                                listOf(FileAttachment("nas_doc.pdf", "doc.pdf", "application/pdf")),
                            audios = listOf(Audio("nas_audio.m4a", 3_000L, 1_700_000_000_000L)),
                        )
                    )
            dbA.getBaseNoteDao()
                .insert(
                    sampleNote(
                        title = "Shopping Checklist",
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

            val cfg = smbConfig()
            val sumA = engineA.sync(cfg, "nas-secret", "").getOrThrow()
            assertEquals(2, sumA.uploadedNotes)
            assertEquals(3, sumA.uploadedAttachments)

            // Device B pulls notes, checklist, label, and all 3 binary attachments
            val sumB = engineB.sync(cfg, "nas-secret", "").getOrThrow()
            assertEquals(2, sumB.downloadedNotes)
            assertEquals(3, sumB.downloadedAttachments)
            assertTrue(dbB.getLabelDao().getAll().first().any { it.value == "HomeNAS" })
            assertArrayEquals(
                imgBytes,
                File(pathB.getMediaDirectory("Images"), "nas_photo.jpg").readBytes(),
            )
            assertArrayEquals(
                pdfBytes,
                File(pathB.getMediaDirectory("Files"), "nas_doc.pdf").readBytes(),
            )
            assertArrayEquals(
                audioBytes,
                File(pathB.getMediaDirectory("Audios"), "nas_audio.m4a").readBytes(),
            )

            // Concurrent edit conflict -> conflict copy created, zero data loss
            val noteA = dbA.getBaseNoteDao().get(noteAId)!!
            val noteB = dbB.getBaseNoteDao().getAll().first { it.title == "FRITZ!NAS Note" }
            dbA.getBaseNoteDao()
                .insert(
                    noteA.copy(body = "Edit from Android", modifiedTimestamp = 1_700_000_010_000L)
                )
            dbB.getBaseNoteDao()
                .insert(
                    noteB.copy(body = "Edit from Win11", modifiedTimestamp = 1_700_000_020_000L)
                )

            engineA.sync(cfg, "nas-secret", "").getOrThrow()
            val conflictSync = engineB.sync(cfg, "nas-secret", "").getOrThrow()
            assertEquals(1, conflictSync.conflictsCreated)
            val allBodiesB = dbB.getBaseNoteDao().getAll().map { it.body }
            assertTrue(allBodiesB.contains("Edit from Android"))
            assertTrue(allBodiesB.contains("Edit from Win11"))

            // Edit-wins-over-delete: Device B deletes Shopping Checklist while Device A edits it
            val listA = dbA.getBaseNoteDao().getAll().first { it.title == "Shopping Checklist" }
            val listB = dbB.getBaseNoteDao().getAll().first { it.title == "Shopping Checklist" }
            dbB.getBaseNoteDao().delete(listB.id)
            dbA.getBaseNoteDao()
                .insert(
                    listA.copy(
                        title = "Shopping Checklist Updated",
                        modifiedTimestamp = 1_700_000_030_000L,
                    )
                )
            engineB.sync(cfg, "nas-secret", "").getOrThrow()
            engineA.sync(cfg, "nas-secret", "").getOrThrow()
            engineB.sync(cfg, "nas-secret", "").getOrThrow()
            assertTrue(
                dbB.getBaseNoteDao().getAll().any { it.title == "Shopping Checklist Updated" }
            )
        }

    @Test
    fun smbAndLocalFolder_produceIdenticalRemoteDirectoryLayout() = runTest {
        val gateway = FakeSmbShareGateway()
        val smbClient = SmbSyncClient(gateway)
        val localClient = LocalFolderSyncClient()

        val imgBytes = "SAME_PHOTO".encodeToByteArray()
        File(pathA.getMediaDirectory("Images"), "shared.jpg").writeBytes(imgBytes)
        File(pathB.getMediaDirectory("Images"), "shared.jpg").writeBytes(imgBytes)
        val note =
            sampleNote(
                title = "Layout Parity",
                images = listOf(FileAttachment("shared.jpg", "shared.jpg", "image/jpeg")),
            )
        dbA.getBaseNoteDao().insert(note)
        dbB.getBaseNoteDao().insert(note)

        SyncEngine(dbA, smbClient, crypto, pathProvider = pathA, kdfIterations = 1_000)
            .sync(smbConfig(), "pw", "")
            .getOrThrow()
        SyncEngine(dbB, localClient, crypto, pathProvider = pathB, kdfIterations = 1_000)
            .sync(
                SyncConfig(
                    backendType = SyncBackendType.LOCAL_FOLDER,
                    enabled = true,
                    localFolderUri = localMirrorDir.absolutePath,
                ),
                "",
                "",
            )
            .getOrThrow()

        val smbRelativePaths =
            gateway
                .allFilePaths()
                .map { it.removePrefix("NotallyX\\").replace('\\', '/') }
                .map { if (it.startsWith("notes/")) "notes/<uuid>.json" else it }
                .toSet()

        val localRelativePaths =
            localMirrorDir
                .walkTopDown()
                .filter { it.isFile }
                .map { it.relativeTo(localMirrorDir).path.replace('\\', '/') }
                .map { if (it.startsWith("notes/")) "notes/<uuid>.json" else it }
                .toSet()

        assertEquals(localRelativePaths, smbRelativePaths)
        assertTrue(smbRelativePaths.contains("manifest.json"))
        assertTrue(smbRelativePaths.contains("labels.json"))
        assertTrue(smbRelativePaths.contains("notes/<uuid>.json"))
        assertTrue(smbRelativePaths.contains("attachments/Images/shared.jpg"))
    }

    @Test
    fun smbCoordinator_offlineRoamingUnreachableHostReconnectPauseAndDisconnect() = runTest {
        val gateway = FakeSmbShareGateway()
        val routingClient =
            RoutingSyncClient(
                webDavClient = FakeWebDavClient(),
                localFolderClient = LocalFolderSyncClient(),
                smbClient = SmbSyncClient(gateway),
            )
        val configStore = InMemorySyncConfigStore()
        val secretStore = InMemorySecurePreferencesStore()
        var networkAvailable = true
        var scheduledInterval: Int? = null
        val scheduler =
            object : SyncBackgroundScheduler {
                override fun schedulePeriodicSync(intervalMinutes: Int) {
                    scheduledInterval = intervalMinutes
                }

                override fun cancelPeriodicSync() {
                    scheduledInterval = null
                }

                override fun isNetworkAvailable(): Boolean = networkAvailable
            }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator =
            DefaultSyncCoordinator(
                databaseProvider = { dbA },
                webDavClient = routingClient,
                syncEngineFactory = { SyncEngine(it, routingClient, crypto, pathProvider = pathA) },
                configStore = configStore,
                securePreferencesStore = secretStore,
                backgroundScheduler = scheduler,
                scope = scope,
            )

        try {
            coordinator
                .saveConfiguration(
                    credentials =
                        smbCreds(
                            host = "fritz.box",
                            shareName = "FRITZ.NAS",
                            remoteBasePath = "/NotallyX",
                            username = "alice",
                            password = "smb-password-123",
                            domain = "WORKGROUP",
                        ),
                    encryptionEnabled = false,
                    encryptionPassphrase = "",
                    autoSyncEnabled = true,
                    syncIntervalMinutes = 30,
                )
                .getOrThrow()

            assertEquals(SyncBackendType.SMB, configStore.config.value.backendType)
            assertEquals("FRITZ.NAS", configStore.config.value.smbShareName)
            assertEquals("WORKGROUP", configStore.config.value.smbDomain)
            assertEquals("smb-password-123", secretStore.dataStore.data.first().syncPassword)
            assertEquals(30, scheduledInterval)

            // 1. Device offline -> SyncStatus.Offline with zero SMB traffic
            networkAvailable = false
            val countBeforeOffline = gateway.openCount.get()
            val offlineRes = coordinator.syncNow()
            assertTrue(offlineRes.isFailure)
            assertTrue(coordinator.status.value is SyncStatus.Offline)
            assertEquals(countBeforeOffline, gateway.openCount.get())

            // 2. Mobile data outside home LAN (network online, NAS host unreachable) -> Offline, no
            // sticky error
            networkAvailable = true
            gateway.openFailure = SocketTimeoutException("Connect timed out")
            dbA.getBaseNoteDao().insert(sampleNote("Created Away From Home"))
            val awayRes = coordinator.syncNow()
            assertTrue(awayRes.isFailure)
            assertTrue(coordinator.status.value is SyncStatus.Offline)
            assertNull(configStore.config.value.lastSyncError)

            // 3. Return to home Wi-Fi / WireGuard VPN -> automatic catch-up succeeds
            gateway.openFailure = null
            val catchUp = coordinator.syncNow().getOrThrow()
            assertEquals(1, catchUp.uploadedNotes)
            assertTrue(coordinator.status.value is SyncStatus.Idle)

            // 4. Pause sync -> zero SMB traffic
            coordinator.setEnabled(false)
            assertNull(scheduledInterval)
            val countBeforePause = gateway.openCount.get()
            coordinator.syncNow().getOrThrow()
            assertEquals(countBeforePause, gateway.openCount.get())

            // 5. Disconnect -> wipes SMB password and disables sync, keeps sync options & local
            // notes intact
            coordinator.disconnect()
            assertEquals("", secretStore.dataStore.data.first().syncPassword)
            assertEquals("fritz.box", configStore.config.value.serverUrl)
            assertEquals("FRITZ.NAS", configStore.config.value.smbShareName)
            assertEquals("WORKGROUP", configStore.config.value.smbDomain)
            assertEquals("/NotallyX", configStore.config.value.remoteBasePath)
            assertEquals("alice", configStore.config.value.username)
            assertEquals(false, configStore.config.value.enabled)
            assertEquals(1, dbA.getBaseNoteDao().count())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun smbCoordinator_browsesAndCreatesRemoteFoldersAndSafelyRejectsInvalidSave() = runTest {
        val gateway = FakeSmbShareGateway()
        gateway.seedFile("USB-Stick\\Existing\\readme.txt", "hi".encodeToByteArray())
        gateway.seedFile("Dokumente\\a.txt", "hi".encodeToByteArray())

        val routingClient =
            RoutingSyncClient(
                webDavClient = FakeWebDavClient(),
                localFolderClient = LocalFolderSyncClient(),
                smbClient = SmbSyncClient(gateway),
            )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val coordinator =
            DefaultSyncCoordinator(
                databaseProvider = { dbA },
                webDavClient = routingClient,
                syncEngineFactory = { SyncEngine(it, routingClient, crypto, pathProvider = pathA) },
                configStore = InMemorySyncConfigStore(),
                securePreferencesStore = InMemorySecurePreferencesStore(),
                scope = scope,
            )

        try {
            val creds = smbCreds(remoteBasePath = "/Invalid/Path")
            // Browse share root even when current remoteBasePath does not exist
            val rootFolders = coordinator.listRemoteFolders(creds, "").getOrThrow()
            assertEquals(listOf("Dokumente", "USB-Stick"), rootFolders)

            // Create new folder inside USB-Stick
            val createdPath =
                coordinator.createRemoteFolder(creds, "/USB-Stick", "NotallyX").getOrThrow()
            assertEquals("/USB-Stick/NotallyX", createdPath)

            val usbChildren = coordinator.listRemoteFolders(creds, "/USB-Stick").getOrThrow()
            assertEquals(listOf("Existing", "NotallyX"), usbChildren)

            // Reject invalid folder name cleanly without throwing
            val invalidFolder = coordinator.createRemoteFolder(creds, "/USB-Stick", "../bad")
            assertTrue(invalidFolder.isFailure)

            // Invalid save path returns Result.failure cleanly (never crashes)
            val invalidSave =
                coordinator.saveConfiguration(
                    credentials = smbCreds(remoteBasePath = "/NotallyX/../escape"),
                    encryptionEnabled = false,
                    encryptionPassphrase = "",
                    autoSyncEnabled = true,
                    syncIntervalMinutes = 30,
                )
            assertTrue(invalidSave.isFailure)
            assertEquals(
                SyncError.InvalidUrl,
                (invalidSave.exceptionOrNull() as SyncException).error,
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun smbSyncEngine_skipsHiddenDotFilesAndReportsFilePathAndStacktraceOnCorruptJson() = runTest {
        val gateway = FakeSmbShareGateway()
        val smbClient = SmbSyncClient(gateway)
        val routingClient =
            RoutingSyncClient(
                webDavClient = FakeWebDavClient(),
                localFolderClient = LocalFolderSyncClient(),
                smbClient = smbClient,
            )

        dbA.getBaseNoteDao().insert(sampleNote("Valid Note", "Synced cleanly"))
        val engineA = SyncEngine(dbA, routingClient, crypto, pathProvider = pathA)
        engineA.sync(smbConfig(), "smb-secret-pw", "").getOrThrow()

        // Seed macOS/NAS AppleDouble binary file ending with .json inside notes/
        val binaryGarbage =
            byteArrayOf(0x00, 0x05, 0x16, 0x07, 0x80.toByte(), 0x6F, 0xC9.toByte(), 0xBE.toByte())
        gateway.seedFile("NotallyX\\notes\\._appledouble-meta.json", binaryGarbage)
        gateway.seedFile("NotallyX\\notes\\.hidden-meta.json", binaryGarbage)

        // Device B syncs cleanly without choking on hidden dotfiles
        val engineB = SyncEngine(dbB, routingClient, crypto, pathProvider = pathB)
        val summaryB = engineB.sync(smbConfig(), "smb-secret-pw", "").getOrThrow()
        assertEquals(1, summaryB.downloadedNotes)
        assertEquals("Valid Note", dbB.getBaseNoteDao().getAll().single().title)

        // Seed a second valid note on Device A, sync, then corrupt one of Device A's notes AND an
        // orphan corrupt note file on the SMB share
        dbA.getBaseNoteDao().insert(sampleNote("Second Note", "Should be repaired by Device A"))
        engineA.sync(smbConfig(), "smb-secret-pw", "").getOrThrow()

        val allRemoteNotesBefore =
            gateway
                .allFilePaths()
                .filter {
                    it.startsWith("NotallyX\\notes\\") &&
                        it.endsWith(".json") &&
                        !it.substringAfterLast('\\').startsWith(".")
                }
                .sorted()
        assertEquals(2, allRemoteNotesBefore.size)
        val secondNoteSmbPath = allRemoteNotesBefore.first { path ->
            gateway.readRaw(path)?.decodeToString()?.contains("Second Note") == true
        }
        val secondNoteRelPath = secondNoteSmbPath.removePrefix("NotallyX\\").replace('\\', '/')

        // Corrupt the remote file for "Second Note" and add a second unrelated corrupt file
        gateway.seedFile(secondNoteSmbPath, binaryGarbage)
        gateway.seedFile("NotallyX\\notes\\corrupt-orphan.json", binaryGarbage)

        val loggedErrors = mutableListOf<Pair<String, Throwable?>>()
        val previousDelegate = com.philkes.notallyx.core.platform.AppLogger.delegate
        com.philkes.notallyx.core.platform.AppLogger.delegate =
            object : com.philkes.notallyx.core.platform.Logger {
                override fun d(tag: String, message: String) = Unit

                override fun i(tag: String, message: String) = Unit

                override fun w(tag: String, message: String, throwable: Throwable?) = Unit

                override fun e(tag: String, message: String, throwable: Throwable?) {
                    synchronized(loggedErrors) { loggedErrors.add(message to throwable) }
                }
            }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val configStoreB = InMemorySyncConfigStore(smbConfig())
        val secretStore =
            InMemorySecurePreferencesStore(
                com.philkes.notallyx.core.preference.model.SecurePreferences(
                    syncPassword = "smb-secret-pw"
                )
            )
        val coordinatorB =
            DefaultSyncCoordinator(
                databaseProvider = { dbB },
                webDavClient = routingClient,
                syncEngineFactory = { SyncEngine(it, routingClient, crypto, pathProvider = pathB) },
                configStore = configStoreB,
                securePreferencesStore = secretStore,
                scope = scope,
            )

        try {
            // Also seed a third valid note to prove Pass 1 continues syncing valid notes despite
            // corrupt files in the same folder
            dbA.getBaseNoteDao().insert(sampleNote("Third Valid Note", "Still synced"))
            engineA.sync(smbConfig(), "smb-secret-pw", "").getOrThrow()

            val result = coordinatorB.syncNow()
            assertTrue(result.isFailure)

            // Valid notes STILL synced cleanly despite the 2 corrupt remote files!
            val titlesOnB = dbB.getBaseNoteDao().getAll().map { it.title }.toSet()
            assertTrue(titlesOnB.contains("Valid Note"))
            assertTrue(titlesOnB.contains("Third Valid Note"))

            val status = coordinatorB.status.value
            assertTrue("Expected SyncStatus.Error, got $status", status is SyncStatus.Error)
            val errStatus = status as SyncStatus.Error
            val corruptErr = errStatus.error as SyncError.CorruptRemoteFiles
            val corruptPaths = corruptErr.files.map { it.relativePath }.toSet()
            assertEquals(setOf(secondNoteRelPath, "notes/corrupt-orphan.json"), corruptPaths)
            assertNotNull("Error status should include stacktrace details", errStatus.details)
            assertTrue(
                "Stacktrace details should include offending file and stacktrace",
                errStatus.details!!.contains("notes/corrupt-orphan.json") &&
                    errStatus.details!!.contains("at com.philkes.notallyx"),
            )
            assertFalse(
                "Stacktrace details must never leak secrets",
                errStatus.details!!.contains("smb-secret-pw"),
            )
            assertTrue(
                "Sync error and throwable must be logged via AppLogger",
                loggedErrors.any { (msg, thr) ->
                    msg.contains("notes/corrupt-orphan.json") && thr != null
                },
            )

            // User clicks "Delete corrupted files" on Device B -> removes corrupt remote files
            val deleted =
                coordinatorB.deleteCorruptedRemoteFiles(corruptPaths.toList()).getOrThrow()
            assertEquals(2, deleted)
            assertFalse(gateway.allFilePaths().contains(secondNoteSmbPath))
            assertFalse(gateway.allFilePaths().contains("NotallyX\\notes\\corrupt-orphan.json"))

            // Device B now syncs cleanly with zero errors
            coordinatorB.syncNow().getOrThrow()
            assertTrue(coordinatorB.status.value is SyncStatus.Idle)

            // Next time Device A syncs, it detects "Second Note" is missing remotely and
            // automatically re-uploads a clean copy!
            val repairSummaryA = engineA.sync(smbConfig(), "smb-secret-pw", "").getOrThrow()
            assertEquals(1, repairSummaryA.uploadedNotes)
            assertTrue(repairSummaryA.corruptFiles.isEmpty())

            // Device B then receives the repaired "Second Note" cleanly!
            val repairedSummaryB = coordinatorB.syncNow().getOrThrow()
            assertEquals(1, repairedSummaryB.downloadedNotes)
            assertEquals(
                setOf("Valid Note", "Second Note", "Third Valid Note"),
                dbB.getBaseNoteDao().getAll().map { it.title }.toSet(),
            )
        } finally {
            com.philkes.notallyx.core.platform.AppLogger.delegate = previousDelegate
            scope.cancel()
        }
    }

    @Test
    fun smbSyncClient_verifiesWrittenJsonAndRetriesDirectWriteOrRemovesCorruptFile() = runTest {
        val gateway = FakeSmbShareGateway()
        val client = SmbSyncClient(gateway)
        val creds = smbCreds()
        val validJson = "{\"ok\":true}".encodeToByteArray()

        // Case 1: atomic write is corrupted by server, direct write succeeds -> put recovers!
        gateway.corruptAtomicWrites = true
        gateway.corruptDirectWrites = false
        val recovered =
            client.put(creds, "notes/recover.json", validJson, ifNoneMatchStar = true).getOrThrow()
        assertTrue(recovered is PutResult.Success)
        assertArrayEquals(validJson, gateway.readRaw("NotallyX\\notes\\recover.json"))

        // Case 2: both atomic and direct writes are corrupted -> put deletes corrupt remote file
        // and fails instead of silently poisoning the share!
        gateway.corruptAtomicWrites = true
        gateway.corruptDirectWrites = true
        val failed = client.put(creds, "notes/broken.json", validJson, ifNoneMatchStar = true)
        assertTrue(failed.isFailure)
        assertNull(gateway.readRaw("NotallyX\\notes\\broken.json"))
    }
}

private class FakeSmbShareGateway : SmbShareGateway {
    private data class StoredFile(val bytes: ByteArray, val lastModifiedMillis: Long)

    private val files = ConcurrentHashMap<String, StoredFile>()
    private val dirs = ConcurrentHashMap.newKeySet<String>()
    private val clock = AtomicLong(1_700_000_000_000L)

    val openedTargets = mutableListOf<SmbTarget>()
    val openCount = AtomicInteger(0)

    @Volatile var openFailure: Throwable? = null
    @Volatile var writeFailure: Throwable? = null
    @Volatile var corruptAtomicWrites: Boolean = false
    @Volatile var corruptDirectWrites: Boolean = false

    fun folderExists(smbPath: String): Boolean = smbPath.isEmpty() || dirs.contains(smbPath)

    fun allFilePaths(): Set<String> = files.keys.toSet()

    fun readRaw(smbPath: String): ByteArray? = files[smbPath]?.bytes?.copyOf()

    fun seedFile(smbPath: String, bytes: ByteArray) {
        val parent = smbPath.substringBeforeLast('\\', "")
        if (parent.isNotEmpty()) mkdirsInternal(parent)
        files[smbPath] = StoredFile(bytes.copyOf(), clock.addAndGet(100L))
    }

    private fun mkdirsInternal(smbPath: String) {
        if (smbPath.isEmpty()) return
        val sb = StringBuilder()
        for (segment in smbPath.split('\\').filter { it.isNotEmpty() }) {
            if (sb.isNotEmpty()) sb.append('\\')
            sb.append(segment)
            dirs.add(sb.toString())
        }
    }

    override fun openShare(target: SmbTarget): SmbShareHandle {
        openCount.incrementAndGet()
        synchronized(openedTargets) { openedTargets.add(target) }
        openFailure?.let { throw it }

        return object : SmbShareHandle {
            override fun fileExists(smbPath: String): Boolean = files.containsKey(smbPath)

            override fun folderExists(smbPath: String): Boolean =
                smbPath.isEmpty() || dirs.contains(smbPath)

            override fun mkdirs(smbPath: String) = mkdirsInternal(smbPath)

            override fun list(smbDirPath: String): List<SmbEntryInfo> {
                val prefix = if (smbDirPath.isEmpty()) "" else "$smbDirPath\\"
                val entries = mutableListOf<SmbEntryInfo>()
                for ((path, stored) in files) {
                    if (path.startsWith(prefix)) {
                        val rest = path.removePrefix(prefix)
                        if (!rest.contains('\\') && rest.isNotEmpty()) {
                            entries.add(
                                SmbEntryInfo(
                                    name = rest,
                                    isDirectory = false,
                                    size = stored.bytes.size.toLong(),
                                    lastModifiedMillis = stored.lastModifiedMillis,
                                )
                            )
                        }
                    }
                }
                for (dir in dirs) {
                    if (dir.startsWith(prefix)) {
                        val rest = dir.removePrefix(prefix)
                        if (!rest.contains('\\') && rest.isNotEmpty()) {
                            entries.add(
                                SmbEntryInfo(
                                    name = rest,
                                    isDirectory = true,
                                    size = 0L,
                                    lastModifiedMillis = clock.get(),
                                )
                            )
                        }
                    }
                }
                return entries
            }

            override fun stat(smbPath: String): SmbEntryInfo? {
                files[smbPath]?.let { stored ->
                    return SmbEntryInfo(
                        name = smbPath.substringAfterLast('\\'),
                        isDirectory = false,
                        size = stored.bytes.size.toLong(),
                        lastModifiedMillis = stored.lastModifiedMillis,
                    )
                }
                if (dirs.contains(smbPath)) {
                    return SmbEntryInfo(
                        name = smbPath.substringAfterLast('\\'),
                        isDirectory = true,
                        size = 0L,
                        lastModifiedMillis = clock.get(),
                    )
                }
                return null
            }

            override fun readBytes(smbPath: String): ByteArray =
                files[smbPath]?.bytes?.copyOf() ?: error("Not found: $smbPath")

            override fun writeBytesAtomic(smbPath: String, bytes: ByteArray) {
                writeFailure?.let { throw it }
                val parent = smbPath.substringBeforeLast('\\', "")
                if (parent.isNotEmpty()) mkdirsInternal(parent)
                val stored =
                    if (corruptAtomicWrites) ByteArray(bytes.size) { 0xB2.toByte() }
                    else bytes.copyOf()
                files[smbPath] = StoredFile(stored, clock.addAndGet(100L))
            }

            override fun writeBytesDirect(smbPath: String, bytes: ByteArray) {
                writeFailure?.let { throw it }
                val parent = smbPath.substringBeforeLast('\\', "")
                if (parent.isNotEmpty()) mkdirsInternal(parent)
                val stored =
                    if (corruptDirectWrites) ByteArray(bytes.size) { 0xB2.toByte() }
                    else bytes.copyOf()
                files[smbPath] = StoredFile(stored, clock.addAndGet(100L))
            }

            override fun delete(smbPath: String) {
                files.remove(smbPath)
                if (dirs.remove(smbPath)) {
                    val prefix = "$smbPath\\"
                    files.keys.filter { it.startsWith(prefix) }.forEach { files.remove(it) }
                    dirs.filter { it.startsWith(prefix) }.forEach { dirs.remove(it) }
                }
            }

            override fun close() = Unit
        }
    }
}
