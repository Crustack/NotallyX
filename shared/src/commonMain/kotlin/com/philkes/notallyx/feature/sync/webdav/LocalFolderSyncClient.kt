package com.philkes.notallyx.feature.sync.webdav

import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.feature.sync.SyncError
import com.philkes.notallyx.feature.sync.SyncException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure-JVM [WebDavClient] implementation backed by a local directory (e.g., a Syncthing,
 * FolderSync, Nextcloud Desktop, Dropbox, SMB, or USB folder). Uses atomic temp-file writes and
 * deterministic size/mtime ETags so all [com.philkes.notallyx.feature.sync.engine.SyncEngine]
 * protocols (manifest, E2EE, conflict detection, tombstones, attachments) operate identically to
 * WebDAV.
 */
open class LocalFolderSyncClient : WebDavClient {

    override suspend fun testConnection(credentials: WebDavCredentials): Result<Unit> =
        withContext(Dispatchers.IO) {
            runFolderCatching {
                val root = resolveRootDirectory(credentials)
                if (!root.exists() && !root.mkdirs()) {
                    throw SyncException(
                        SyncError.PermissionDenied,
                        "Cannot create folder: ${root.path}",
                    )
                }
                if (!root.isDirectory) {
                    throw SyncException(SyncError.RemoteFolderNotFound, "Path is not a directory")
                }
                val probe = File(root, ".notallyx-probe-${UUID.randomUUID()}.tmp")
                probe.writeText("{\"probe\":true}")
                if (!probe.exists()) {
                    throw SyncException(SyncError.PermissionDenied, "Folder is not writable")
                }
                probe.delete()
                File(root, "notes").mkdirs()
                Unit
            }
        }

    override suspend fun ensureCollection(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runFolderCatching {
                val target = resolveChild(credentials, relativePath)
                if (!target.exists() && !target.mkdirs()) {
                    throw SyncException(
                        SyncError.PermissionDenied,
                        "Cannot create directory: ${target.path}",
                    )
                }
                if (!target.isDirectory) {
                    throw SyncException(
                        SyncError.PermissionDenied,
                        "Expected directory at ${target.path}",
                    )
                }
            }
        }

    override suspend fun listResources(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<List<RemoteResource>> =
        withContext(Dispatchers.IO) {
            runFolderCatching {
                val dir = resolveChild(credentials, relativePath)
                if (!dir.exists() || !dir.isDirectory) return@runFolderCatching emptyList()
                dir.listFiles()
                    ?.filter {
                        !it.name.endsWith(".tmp") && !it.name.startsWith(".notallyx-probe-")
                    }
                    ?.map { file ->
                        RemoteResource(
                            name = file.name,
                            etag = if (file.isFile) computeFileEtag(file) else null,
                            lastModified = file.lastModified(),
                            isCollection = file.isDirectory,
                        )
                    } ?: emptyList()
            }
        }

    override suspend fun get(
        credentials: WebDavCredentials,
        relativePath: String,
        ifNoneMatch: String?,
    ): Result<RemoteBytes?> =
        withContext(Dispatchers.IO) {
            runFolderCatching {
                val file = resolveChild(credentials, relativePath)
                if (!file.exists() || !file.isFile) return@runFolderCatching null
                val etag = computeFileEtag(file)
                if (
                    !ifNoneMatch.isNullOrBlank() &&
                        WebDavXmlParser.normalizeEtag(ifNoneMatch) ==
                            WebDavXmlParser.normalizeEtag(etag)
                ) {
                    return@runFolderCatching null
                }
                RemoteBytes(bytes = file.readBytes(), etag = etag)
            }
        }

    override suspend fun put(
        credentials: WebDavCredentials,
        relativePath: String,
        bytes: ByteArray,
        ifMatch: String?,
        ifNoneMatchStar: Boolean,
    ): Result<PutResult> =
        withContext(Dispatchers.IO) {
            runFolderCatching {
                val target = resolveChild(credentials, relativePath)
                target.parentFile?.mkdirs()
                synchronized(lockForPath(target)) {
                    if (ifNoneMatchStar && target.exists()) {
                        return@runFolderCatching PutResult.PreconditionFailed
                    }
                    if (!ifMatch.isNullOrBlank()) {
                        if (!target.exists()) {
                            return@runFolderCatching PutResult.PreconditionFailed
                        }
                        val currentEtag = computeFileEtag(target)
                        if (
                            WebDavXmlParser.normalizeEtag(currentEtag) !=
                                WebDavXmlParser.normalizeEtag(ifMatch)
                        ) {
                            return@runFolderCatching PutResult.PreconditionFailed
                        }
                    }
                    val tmpFile =
                        File(target.parentFile, ".${target.name}.${UUID.randomUUID()}.tmp")
                    try {
                        tmpFile.writeBytes(bytes)
                        try {
                            Files.move(
                                tmpFile.toPath(),
                                target.toPath(),
                                StandardCopyOption.ATOMIC_MOVE,
                                StandardCopyOption.REPLACE_EXISTING,
                            )
                        } catch (_: Exception) {
                            Files.move(
                                tmpFile.toPath(),
                                target.toPath(),
                                StandardCopyOption.REPLACE_EXISTING,
                            )
                        }
                    } finally {
                        if (tmpFile.exists()) tmpFile.delete()
                    }
                    PutResult.Success(etag = computeFileEtag(target))
                }
            }
        }

    override suspend fun headEtag(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<String?> =
        withContext(Dispatchers.IO) {
            runFolderCatching {
                val file = resolveChild(credentials, relativePath)
                if (file.exists() && file.isFile) computeFileEtag(file) else null
            }
        }

    override suspend fun delete(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runFolderCatching {
                val target = resolveChild(credentials, relativePath)
                if (target.exists()) {
                    if (target.isDirectory) target.deleteRecursively() else target.delete()
                }
                Unit
            }
        }

    protected fun resolveRootDirectory(credentials: WebDavCredentials): File {
        val raw = credentials.localFolderUri.trim()
        if (raw.isBlank()) {
            throw SyncException(SyncError.RemoteFolderNotFound, "Sync folder is not configured")
        }
        val asFile = PlatformUri(raw).toFileOrNull() ?: File(raw)
        return asFile
    }

    protected fun resolveChild(credentials: WebDavCredentials, relativePath: String): File {
        val root = resolveRootDirectory(credentials)
        val cleanSegments =
            relativePath.trim().replace('\\', '/').split('/').filter {
                it.isNotEmpty() && it != "."
            }
        if (cleanSegments.any { it == ".." }) {
            throw SyncException(SyncError.InvalidUrl, "Path traversal is not allowed")
        }
        var current = root
        for (segment in cleanSegments) {
            current = File(current, segment)
        }
        return current
    }

    protected fun computeFileEtag(file: File): String =
        "\"${file.length()}-${file.lastModified()}\""

    protected inline fun <T> runFolderCatching(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: SyncException) {
            AppLogger.w(TAG, "Local folder sync operation failed: ${e.error} (${e.message})", e)
            Result.failure(e)
        } catch (e: SecurityException) {
            AppLogger.e(TAG, "Local folder sync permission denied: ${e.message}", e)
            Result.failure(SyncException(SyncError.PermissionDenied, e.message, e))
        } catch (e: IOException) {
            AppLogger.e(TAG, "Local folder sync I/O error: ${e.message}", e)
            Result.failure(
                SyncException(SyncError.Unexpected(e.message ?: "Folder I/O error"), e.message, e)
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "Local folder sync unexpected error: ${e.message}", e)
            Result.failure(
                SyncException(SyncError.Unexpected(e.message ?: "Unexpected error"), e.message, e)
            )
        }
    }

    companion object {
        @PublishedApi internal const val TAG = "LocalFolderSyncClient"
        private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()

        private fun lockForPath(file: File): Any =
            locks.computeIfAbsent(file.canonicalPath) { Any() }
    }
}
