package com.philkes.notallyx.feature.editor

import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.platform.JvmFileStorage
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AttachmentStorageHelperTest {

    private lateinit var tempDir: File
    private lateinit var sourceDir: File
    private lateinit var pathProvider: DesktopPathProvider
    private lateinit var database: NotallyDatabase
    private lateinit var helper: AttachmentStorageHelper

    @Before
    fun setUp() {
        val stamp = System.nanoTime()
        tempDir =
            File(System.getProperty("java.io.tmpdir"), "notallyx-att-$stamp").apply { mkdirs() }
        sourceDir =
            File(System.getProperty("java.io.tmpdir"), "notallyx-src-$stamp").apply { mkdirs() }
        pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        database =
            NotallyDatabase.createDatabase(
                DesktopDatabaseDriverFactory(pathProvider),
                inMemory = false,
            )
        helper =
            AttachmentStorageHelper(
                pathProvider = pathProvider,
                fileStorage = JvmFileStorage(),
                database = database,
                validateImage = { f -> f.readBytes().take(4) == listOf<Byte>(-119, 80, 78, 71) },
                probeAudioDurationMs = { 4_200L },
                clock = { 1_700_000_000_000L },
            )
    }

    @After
    fun tearDown() {
        database.close()
        tempDir.deleteRecursively()
        sourceDir.deleteRecursively()
    }

    private fun noteWith(
        title: String,
        images: List<FileAttachment> = emptyList(),
        files: List<FileAttachment> = emptyList(),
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
            labels = emptyList(),
            body = "",
            spans = emptyList(),
            items = emptyList(),
            images = images,
            files = files,
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun importFiles_withSameOriginalFilename_usesCollisionSafeInternalNames() = runTest {
        val folderA = File(sourceDir, "a").apply { mkdirs() }
        val folderB = File(sourceDir, "b").apply { mkdirs() }
        val fileA = File(folderA, "receipt.pdf").apply { writeText("PDF-A") }
        val fileB = File(folderB, "receipt.pdf").apply { writeText("PDF-B") }

        val results =
            helper.importFiles(listOf(PlatformUri.fromFile(fileA), PlatformUri.fromFile(fileB)))
        assertEquals(2, results.size)
        val attA = (results[0] as AttachmentImportResult.Success).attachment
        val attB = (results[1] as AttachmentImportResult.Success).attachment

        assertEquals("receipt.pdf", attA.originalName)
        assertEquals("receipt.pdf", attB.originalName)
        assertNotEquals(attA.localName, attB.localName)
        assertEquals(
            "PDF-A",
            File(pathProvider.getMediaDirectory("Files"), attA.localName).readText(),
        )
        assertEquals(
            "PDF-B",
            File(pathProvider.getMediaDirectory("Files"), attB.localName).readText(),
        )
    }

    @Test
    fun importImages_rejectsCorruptedImageAndCleansUpTempFile() = runTest {
        val badImage = File(sourceDir, "broken.png").apply { writeText("not a png") }
        val results = helper.importImages(listOf(PlatformUri.fromFile(badImage)))
        assertEquals(1, results.size)
        assertTrue(results[0] is AttachmentImportResult.Failure)
        assertTrue(pathProvider.getMediaDirectory("Images").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun deleteFileIfUnreferenced_preservesFileStillReferencedByDuplicateNote() = runTest {
        val src = File(sourceDir, "doc.txt").apply { writeText("hello") }
        val att =
            (helper.importFiles(listOf(PlatformUri.fromFile(src))).single()
                    as AttachmentImportResult.Success)
                .attachment
        val storedFile = File(pathProvider.getMediaDirectory("Files"), att.localName)
        assertTrue(storedFile.exists())

        val id1 = database.getBaseNoteDao().insert(noteWith("Original", files = listOf(att)))
        val id2 = database.getBaseNoteDao().insert(noteWith("Duplicate", files = listOf(att)))

        // Remove from Original only -> Duplicate still references it
        database
            .getBaseNoteDao()
            .insertSafe(database.getBaseNoteDao().get(id1)!!.copy(files = emptyList()))
        assertFalse(
            helper.deleteFileIfUnreferenced(AttachmentStorageHelper.SUBFOLDER_FILES, att.localName)
        )
        assertTrue(storedFile.exists())

        // Remove from Duplicate too -> now safe to delete from disk
        database
            .getBaseNoteDao()
            .insertSafe(database.getBaseNoteDao().get(id2)!!.copy(files = emptyList()))
        assertTrue(
            helper.deleteFileIfUnreferenced(AttachmentStorageHelper.SUBFOLDER_FILES, att.localName)
        )
        assertFalse(storedFile.exists())
    }

    @Test
    fun importAudios_copiesFileAndProbesDuration() = runTest {
        val src = File(sourceDir, "voice.m4a").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val audio =
            (helper.importAudios(listOf(PlatformUri.fromFile(src))).single()
                    as AttachmentImportResult.Success)
                .attachment
        assertEquals(4_200L, audio.duration)
        assertTrue(File(pathProvider.getMediaDirectory("Audios"), audio.name).exists())
    }
}
