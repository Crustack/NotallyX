package com.philkes.notallyx.feature.sync.engine

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.feature.sync.SyncError
import com.philkes.notallyx.feature.sync.SyncException
import com.philkes.notallyx.feature.sync.crypto.SyncCrypto
import com.philkes.notallyx.feature.sync.webdav.WebDavClient
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import java.io.File
import java.util.UUID

data class AttachmentSyncStats(
    val uploaded: Int = 0,
    val downloaded: Int = 0,
)

/**
 * Synchronizes binary note attachments (`Images`, `Files`, `Audios`) referenced by active notes
 * between local storage ([PathProvider]) and the remote sync target ([WebDavClient] — WebDAV or
 * Local Folder). Supports transparent AES-256-GCM encryption when E2EE is enabled.
 */
class AttachmentSyncManager(
    private val database: NotallyDatabase,
    private val webDavClient: WebDavClient,
    private val crypto: SyncCrypto,
    private val pathProvider: PathProvider,
) {

    suspend fun syncAttachments(
        credentials: WebDavCredentials,
        encryptionKey: ByteArray?,
    ): AttachmentSyncStats {
        val allNotes = database.getBaseNoteDao().getAll()
        val referencedByFolder =
            mapOf(
                SUBFOLDER_IMAGES to
                    allNotes
                        .flatMap { it.images }
                        .map { it.localName }
                        .filter { it.isNotBlank() }
                        .toSet(),
                SUBFOLDER_FILES to
                    allNotes
                        .flatMap { it.files }
                        .map { it.localName }
                        .filter { it.isNotBlank() }
                        .toSet(),
                SUBFOLDER_AUDIOS to
                    allNotes
                        .flatMap { it.audios }
                        .map { it.name }
                        .filter { it.isNotBlank() }
                        .toSet(),
            )

        val nonEmptyFolders = referencedByFolder.filterValues { it.isNotEmpty() }
        if (nonEmptyFolders.isEmpty()) return AttachmentSyncStats()

        webDavClient.ensureCollection(credentials, ATTACHMENTS_DIR).getOrThrow()

        var uploaded = 0
        var downloaded = 0

        for ((subFolder, referencedNames) in nonEmptyFolders) {
            val remoteFolderPath = "$ATTACHMENTS_DIR/$subFolder"
            webDavClient.ensureCollection(credentials, remoteFolderPath).getOrThrow()
            val remoteNames =
                webDavClient
                    .listResources(credentials, remoteFolderPath)
                    .getOrThrow()
                    .filter { !it.isCollection }
                    .map { it.name }
                    .toSet()

            val localMediaDir =
                pathProvider.getMediaDirectory(subFolder, dataInPublicFolder = false)
            if (!localMediaDir.exists()) localMediaDir.mkdirs()

            for (fileName in referencedNames) {
                if (fileName.contains('/') || fileName.contains('\\') || fileName == "..") {
                    continue
                }
                val remotePath = "$remoteFolderPath/$fileName"
                val existingLocal =
                    pathProvider
                        .resolveAttachmentFile(subFolder, fileName, dataInPublicFolder = false)
                        ?.takeIf { it.exists() && it.length() > 0L }
                val hasRemote = fileName in remoteNames

                if (existingLocal != null && !hasRemote) {
                    val plainBytes = existingLocal.readBytes()
                    val uploadBytes =
                        if (encryptionKey != null) {
                            crypto.encryptBinary(plainBytes, encryptionKey, aad = remotePath)
                        } else {
                            plainBytes
                        }
                    webDavClient
                        .put(
                            credentials = credentials,
                            relativePath = remotePath,
                            bytes = uploadBytes,
                            ifNoneMatchStar = true,
                        )
                        .getOrThrow()
                    uploaded++
                } else if (existingLocal == null && hasRemote) {
                    val fetched = webDavClient.get(credentials, remotePath).getOrThrow() ?: continue
                    val plainBytes =
                        if (encryptionKey != null) {
                            runCatching {
                                crypto.decryptBinary(fetched.bytes, encryptionKey, aad = remotePath)
                            }
                                .getOrElse { e ->
                                    throw SyncException(
                                        SyncError.InvalidPassphrase,
                                        "Failed to decrypt attachment $remotePath",
                                        e,
                                    )
                                }
                        } else {
                            fetched.bytes
                        }
                    val targetFile = File(localMediaDir, fileName)
                    writeAtomically(targetFile, plainBytes)
                    downloaded++
                }
            }
        }

        if (uploaded > 0 || downloaded > 0) {
            AppLogger.i(
                TAG,
                "Attachment sync complete: uploaded=$uploaded, downloaded=$downloaded",
            )
        }
        return AttachmentSyncStats(uploaded = uploaded, downloaded = downloaded)
    }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, ".${target.name}.${UUID.randomUUID()}.tmp")
        try {
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to write synced attachment '${target.name}': ${e.message}", e)
            throw e
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    companion object {
        private const val TAG = "AttachmentSyncManager"
        const val ATTACHMENTS_DIR = "attachments"
        const val SUBFOLDER_IMAGES = "Images"
        const val SUBFOLDER_FILES = "Files"
        const val SUBFOLDER_AUDIOS = "Audios"
    }
}
