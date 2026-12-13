package com.philkes.notallyx.feature.editor

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.FileStorage
import com.philkes.notallyx.core.platform.MimeTypeUtils
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.FileAttachment
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface AttachmentImportResult<out T> {
    data class Success<T>(val attachment: T) : AttachmentImportResult<T>

    data class Failure(val fileName: String, val reason: String) : AttachmentImportResult<Nothing>
}

/**
 * Platform-agnostic helper for importing note/checklist attachments into private internal media
 * directories (`Images`, `Files`, `Audios`), exporting copies, and safely deleting orphaned media
 * files only when no remaining [com.philkes.notallyx.data.model.BaseNote] references them.
 */
class AttachmentStorageHelper(
    private val pathProvider: PathProvider,
    private val fileStorage: FileStorage,
    private val database: NotallyDatabase,
    private val validateImage: (File) -> Boolean = { file -> file.exists() && file.length() > 0L },
    private val probeAudioDurationMs: (File) -> Long? = { null },
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun importImages(
        uris: List<PlatformUri>
    ): List<AttachmentImportResult<FileAttachment>> =
        withContext(Dispatchers.IO) {
            val imagesDir = pathProvider.getMediaDirectory(SUBFOLDER_IMAGES).apply { mkdirs() }
            uris.map { uri -> importImage(uri, imagesDir) }
        }

    suspend fun importFiles(uris: List<PlatformUri>): List<AttachmentImportResult<FileAttachment>> =
        withContext(Dispatchers.IO) {
            val filesDir = pathProvider.getMediaDirectory(SUBFOLDER_FILES).apply { mkdirs() }
            uris.map { uri -> importFile(uri, filesDir) }
        }

    suspend fun importAudios(uris: List<PlatformUri>): List<AttachmentImportResult<Audio>> =
        withContext(Dispatchers.IO) {
            val audiosDir = pathProvider.getMediaDirectory(SUBFOLDER_AUDIOS).apply { mkdirs() }
            uris.map { uri -> importAudio(uri, audiosDir) }
        }

    suspend fun saveAttachmentCopy(sourceFile: File, targetUri: PlatformUri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(sourceFile.exists() && sourceFile.isFile) {
                    "Attachment file is missing: ${sourceFile.name}"
                }
                val out =
                    fileStorage.openOutputStream(targetUri)
                        ?: error("Unable to open destination for writing")
                out.use { outputStream ->
                    sourceFile.inputStream().use { inputStream -> inputStream.copyTo(outputStream) }
                }
                Unit
            }
        }

    /**
     * Deletes [localName] inside [subFolder] only if no [com.philkes.notallyx.data.model.BaseNote]
     * in the database still references it. Returns `true` if the file was deleted from disk.
     */
    suspend fun deleteFileIfUnreferenced(subFolder: String, localName: String): Boolean =
        withContext(Dispatchers.IO) {
            if (localName.isBlank()) return@withContext false
            val allNotes = database.getBaseNoteDao().getAll()
            val stillReferenced =
                when (subFolder) {
                    SUBFOLDER_IMAGES ->
                        allNotes.any { note -> note.images.any { it.localName == localName } }
                    SUBFOLDER_FILES ->
                        allNotes.any { note -> note.files.any { it.localName == localName } }
                    SUBFOLDER_AUDIOS ->
                        allNotes.any { note -> note.audios.any { it.name == localName } }
                    else -> false
                }
            if (stillReferenced) return@withContext false
            val target = File(pathProvider.getMediaDirectory(subFolder), localName)
            target.exists() && target.delete()
        }

    fun resolveAttachmentFile(subFolder: String, localName: String): File? =
        pathProvider.resolveAttachmentFile(subFolder, localName, dataInPublicFolder = false)

    private suspend fun importImage(
        uri: PlatformUri,
        imagesDir: File,
    ): AttachmentImportResult<FileAttachment> {
        val originalName = fileStorage.getFileName(uri).orEmpty().ifBlank { "image.png" }
        val mimeType =
            fileStorage.getMimeType(uri)
                ?: MimeTypeUtils.getMimeTypeFromFileName(originalName)
                ?: "image/png"
        val ext = extensionFor(originalName, defaultExt = "png")
        val localName = "${UUID.randomUUID()}.$ext"
        val target = File(imagesDir, localName)
        return try {
            val copied = copyUriToFile(uri, target)
            if (!copied || !target.exists() || target.length() == 0L) {
                target.delete()
                AttachmentImportResult.Failure(originalName, "File could not be read or is empty")
            } else if (!validateImage(target)) {
                target.delete()
                AttachmentImportResult.Failure(originalName, "Unsupported or corrupted image file")
            } else {
                AttachmentImportResult.Success(
                    FileAttachment(
                        localName = localName,
                        originalName = originalName,
                        mimeType = mimeType,
                    )
                )
            }
        } catch (e: Exception) {
            runCatching { target.delete() }
            AttachmentImportResult.Failure(originalName, e.message ?: "Failed to import image")
        }
    }

    private suspend fun importFile(
        uri: PlatformUri,
        filesDir: File,
    ): AttachmentImportResult<FileAttachment> {
        val originalName = fileStorage.getFileName(uri).orEmpty().ifBlank { "attachment" }
        val mimeType =
            fileStorage.getMimeType(uri)
                ?: MimeTypeUtils.getMimeTypeFromFileName(originalName)
                ?: "application/octet-stream"
        val ext =
            originalName.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 12 }
        val localName =
            if (ext != null) "${UUID.randomUUID()}.$ext" else UUID.randomUUID().toString()
        val target = File(filesDir, localName)
        return try {
            val copied = copyUriToFile(uri, target)
            if (!copied || !target.exists()) {
                target.delete()
                AttachmentImportResult.Failure(originalName, "File could not be read")
            } else {
                AttachmentImportResult.Success(
                    FileAttachment(
                        localName = localName,
                        originalName = originalName,
                        mimeType = mimeType,
                    )
                )
            }
        } catch (e: Exception) {
            runCatching { target.delete() }
            AttachmentImportResult.Failure(originalName, e.message ?: "Failed to import file")
        }
    }

    private suspend fun importAudio(
        uri: PlatformUri,
        audiosDir: File,
    ): AttachmentImportResult<Audio> {
        val originalName = fileStorage.getFileName(uri).orEmpty().ifBlank { "audio.m4a" }
        val ext = extensionFor(originalName, defaultExt = "m4a")
        val localName = "${UUID.randomUUID()}.$ext"
        val target = File(audiosDir, localName)
        return try {
            val copied = copyUriToFile(uri, target)
            if (!copied || !target.exists() || target.length() == 0L) {
                target.delete()
                AttachmentImportResult.Failure(
                    originalName,
                    "Audio file could not be read or is empty",
                )
            } else {
                val duration = runCatching { probeAudioDurationMs(target) }.getOrNull()
                AttachmentImportResult.Success(
                    Audio(
                        name = localName,
                        duration = duration,
                        timestamp = clock(),
                    )
                )
            }
        } catch (e: Exception) {
            runCatching { target.delete() }
            AttachmentImportResult.Failure(originalName, e.message ?: "Failed to import audio")
        }
    }

    private suspend fun copyUriToFile(uri: PlatformUri, destination: File): Boolean {
        if (fileStorage.copyToInternalFile(uri, destination)) return true
        val input = fileStorage.openInputStream(uri) ?: return false
        destination.parentFile?.mkdirs()
        input.use { src -> destination.outputStream().use { dst -> src.copyTo(dst) } }
        return true
    }

    private fun extensionFor(fileName: String, defaultExt: String): String {
        val candidate = fileName.substringAfterLast('.', "").lowercase()
        return if (
            candidate.isNotBlank() &&
                candidate.length <= 10 &&
                candidate.all { it.isLetterOrDigit() }
        ) {
            candidate
        } else {
            defaultExt
        }
    }

    companion object {
        const val SUBFOLDER_IMAGES = "Images"
        const val SUBFOLDER_FILES = "Files"
        const val SUBFOLDER_AUDIOS = "Audios"
    }
}
