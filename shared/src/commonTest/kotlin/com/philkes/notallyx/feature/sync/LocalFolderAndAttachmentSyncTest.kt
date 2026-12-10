package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.sync.crypto.JvmSyncCrypto
import com.philkes.notallyx.feature.sync.engine.SyncEngine
import com.philkes.notallyx.feature.sync.webdav.LocalFolderSyncClient
import com.philkes.notallyx.feature.sync.webdav.PutResult
import com.philkes.notallyx.feature.sync.webdav.RoutingSyncClient
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalFolderAndAttachmentSyncTest {

    private lateinit var tempDirA: File
    private lateinit var tempDirB: File
    private lateinit var sharedFolder: File
    private lateinit var pathA: DesktopPathProvider
    private lateinit var pathB: DesktopPathProvider
    private lateinit var dbA: NotallyDatabase
    private lateinit var dbB: NotallyDatabase
    private val crypto = JvmSyncCrypto()

    @Before
    fun setUp() {
        val stamp = System.nanoTime()
        tempDirA =
            File(System.getProperty("java.io.tmpdir"), "notallyx-lfa-$stamp").apply { mkdirs() }
        tempDirB =
            File(System.getProperty("java.io.tmpdir"), "notallyx-lfb-$stamp").apply { mkdirs() }
        sharedFolder =
            File(System.getProperty("java.io.tmpdir"), "notallyx-shared-$stamp").apply { mkdirs() }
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
        sharedFolder.deleteRecursively()
    }

    private fun folderConfig(encryptionEnabled: Boolean = false) =
        SyncConfig(
            backendType = SyncBackendType.LOCAL_FOLDER,
            enabled = true,
            localFolderUri = sharedFolder.absolutePath,
            localFolderDisplayName = sharedFolder.absolutePath,
            encryptionEnabled = encryptionEnabled,
        )

    private fun noteWithAttachments(
        title: String,
        img: FileAttachment,
        file: FileAttachment,
        audio: Audio,
    ) =
        BaseNote(
            id = 0L,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_700_000_000_000L,
            modifiedTimestamp = 1_700_000_000_000L,
            labels = listOf("Media"),
            body = "Note with image, pdf, and voice recording",
            spans = emptyList(),
            items = emptyList(),
            images = listOf(img),
            files = listOf(file),
            audios = listOf(audio),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun localFolderClient_enforcesIfNoneMatchAndIfMatchPreconditions() = runTest {
        val client = LocalFolderSyncClient()
        val creds =
            WebDavCredentials(
                serverUrl = "",
                remoteBasePath = "",
                username = "",
                password = "",
                backendType = SyncBackendType.LOCAL_FOLDER,
                localFolderUri = sharedFolder.absolutePath,
            )
        client.testConnection(creds).getOrThrow()

        val first =
            client
                .put(creds, "notes/n1.json", "v1".encodeToByteArray(), ifNoneMatchStar = true)
                .getOrThrow()
        assertTrue(first is PutResult.Success)
        val etag1 = (first as PutResult.Success).etag!!

        val dupCreate =
            client
                .put(creds, "notes/n1.json", "v2".encodeToByteArray(), ifNoneMatchStar = true)
                .getOrThrow()
        assertEquals(PutResult.PreconditionFailed, dupCreate)

        val staleUpdate =
            client
                .put(creds, "notes/n1.json", "v3".encodeToByteArray(), ifMatch = "\"wrong-etag\"")
                .getOrThrow()
        assertEquals(PutResult.PreconditionFailed, staleUpdate)

        val validUpdate =
            client
                .put(
                    creds,
                    "notes/n1.json",
                    "version-2-longer".encodeToByteArray(),
                    ifMatch = etag1,
                )
                .getOrThrow()
        assertTrue(validUpdate is PutResult.Success)
    }

    @Test
    fun localFolderSync_syncsNotesAndBinaryAttachmentsPlaintextAcrossTwoDevices() = runTest {
        val routingClient = RoutingSyncClient(FakeWebDavClient(), LocalFolderSyncClient())
        val engineA =
            SyncEngine(dbA, routingClient, crypto, pathProvider = pathA, kdfIterations = 1_000)
        val engineB =
            SyncEngine(dbB, routingClient, crypto, pathProvider = pathB, kdfIterations = 1_000)

        val imgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3, 4)
        val pdfBytes = "%PDF-1.4 sample content".encodeToByteArray()
        val audioBytes = "M4A_FAKE_AUDIO_PAYLOAD_12345".encodeToByteArray()

        File(pathA.getMediaDirectory("Images"), "photo_1.jpg").writeBytes(imgBytes)
        File(pathA.getMediaDirectory("Files"), "doc_1.pdf").writeBytes(pdfBytes)
        File(pathA.getMediaDirectory("Audios"), "voice_1.m4a").writeBytes(audioBytes)

        dbA.getBaseNoteDao()
            .insert(
                noteWithAttachments(
                    title = "Media Note",
                    img = FileAttachment("photo_1.jpg", "vacation.jpg", "image/jpeg"),
                    file = FileAttachment("doc_1.pdf", "spec.pdf", "application/pdf"),
                    audio = Audio("voice_1.m4a", 5_000L, 1_700_000_000_000L),
                )
            )

        val sumA = engineA.sync(folderConfig(), "", "").getOrThrow()
        assertEquals(1, sumA.uploadedNotes)
        assertEquals(3, sumA.uploadedAttachments)

        // Device B syncs from the same local folder -> downloads note + all 3 binary files
        val sumB = engineB.sync(folderConfig(), "", "").getOrThrow()
        assertEquals(1, sumB.downloadedNotes)
        assertEquals(3, sumB.downloadedAttachments)

        assertArrayEquals(
            imgBytes,
            File(pathB.getMediaDirectory("Images"), "photo_1.jpg").readBytes(),
        )
        assertArrayEquals(pdfBytes, File(pathB.getMediaDirectory("Files"), "doc_1.pdf").readBytes())
        assertArrayEquals(
            audioBytes,
            File(pathB.getMediaDirectory("Audios"), "voice_1.m4a").readBytes(),
        )

        // Second sync transfers 0 attachments (already present)
        val sumB2 = engineB.sync(folderConfig(), "", "").getOrThrow()
        assertEquals(0, sumB2.uploadedAttachments)
        assertEquals(0, sumB2.downloadedAttachments)
    }

    @Test
    fun localFolderSync_withE2EE_encryptsBinaryAttachmentsOnDiskAndDecryptsOnPeer() = runTest {
        val localClient = LocalFolderSyncClient()
        val engineA =
            SyncEngine(
                dbA,
                localClient,
                crypto,
                pathProvider = pathA,
                kdfIterations = 1_000,
                encryptionFeatureEnabled = true,
            )
        val engineB =
            SyncEngine(
                dbB,
                localClient,
                crypto,
                pathProvider = pathB,
                kdfIterations = 1_000,
                encryptionFeatureEnabled = true,
            )

        val secretImg = "SENSITIVE_IMAGE_BYTES_XYZ".encodeToByteArray()
        val secretPdf = "CONFIDENTIAL_TAX_DOCUMENT".encodeToByteArray()
        val secretAudio = "PRIVATE_VOICE_MEMO_BYTES".encodeToByteArray()

        File(pathA.getMediaDirectory("Images"), "sec_img.png").writeBytes(secretImg)
        File(pathA.getMediaDirectory("Files"), "sec_doc.pdf").writeBytes(secretPdf)
        File(pathA.getMediaDirectory("Audios"), "sec_aud.m4a").writeBytes(secretAudio)

        dbA.getBaseNoteDao()
            .insert(
                noteWithAttachments(
                    title = "Encrypted Media",
                    img = FileAttachment("sec_img.png", "scan.png", "image/png"),
                    file = FileAttachment("sec_doc.pdf", "tax.pdf", "application/pdf"),
                    audio = Audio("sec_aud.m4a", 9_000L, 1_700_000_000_000L),
                )
            )

        engineA.sync(folderConfig(encryptionEnabled = true), "", "strong-pass").getOrThrow()

        // Verify files stored in sharedFolder/attachments/ are ciphertext (not plaintext!)
        val remoteImgBytes = File(sharedFolder, "attachments/Images/sec_img.png").readBytes()
        assertFalse(remoteImgBytes.decodeToString().contains("SENSITIVE_IMAGE_BYTES_XYZ"))
        assertEquals("NXE1", remoteImgBytes.copyOfRange(0, 4).decodeToString())

        // Device B decrypts all 3 binary attachments identically
        val sumB =
            engineB.sync(folderConfig(encryptionEnabled = true), "", "strong-pass").getOrThrow()
        assertEquals(3, sumB.downloadedAttachments)
        assertArrayEquals(
            secretImg,
            File(pathB.getMediaDirectory("Images"), "sec_img.png").readBytes(),
        )
        assertArrayEquals(
            secretPdf,
            File(pathB.getMediaDirectory("Files"), "sec_doc.pdf").readBytes(),
        )
        assertArrayEquals(
            secretAudio,
            File(pathB.getMediaDirectory("Audios"), "sec_aud.m4a").readBytes(),
        )
    }
}
