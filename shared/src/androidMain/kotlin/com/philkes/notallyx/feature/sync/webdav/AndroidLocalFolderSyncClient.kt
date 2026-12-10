package com.philkes.notallyx.feature.sync.webdav

import android.content.Context
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.philkes.notallyx.feature.sync.SyncError
import com.philkes.notallyx.feature.sync.SyncException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Android [LocalFolderSyncClient] that supports both Android Storage Access Framework (SAF)
 * `content://` tree URIs (e.g., Syncthing / FolderSync / Nextcloud / SD card folders selected via
 * `ACTION_OPEN_DOCUMENT_TREE`) and standard filesystem paths.
 */
class AndroidLocalFolderSyncClient(private val context: Context) : LocalFolderSyncClient() {

    private fun isSafUri(credentials: WebDavCredentials): Boolean =
        credentials.localFolderUri.trim().startsWith("content://", ignoreCase = true)

    private fun rootDocument(credentials: WebDavCredentials): DocumentFile {
        val uriStr = credentials.localFolderUri.trim()
        if (uriStr.isBlank()) {
            throw SyncException(SyncError.RemoteFolderNotFound, "Sync folder is not configured")
        }
        val doc =
            DocumentFile.fromTreeUri(context, uriStr.toUri())
                ?: throw SyncException(SyncError.RemoteFolderNotFound, "Cannot open SAF folder")
        if (!doc.exists() || !doc.isDirectory) {
            throw SyncException(SyncError.RemoteFolderNotFound, "Sync folder no longer exists")
        }
        return doc
    }

    private fun cleanSegments(relativePath: String): List<String> {
        val parts =
            relativePath.trim().replace('\\', '/').split('/').filter {
                it.isNotEmpty() && it != "."
            }
        if (parts.any { it == ".." }) {
            throw SyncException(SyncError.InvalidUrl, "Path traversal is not allowed")
        }
        return parts
    }

    private fun findDocument(root: DocumentFile, segments: List<String>): DocumentFile? {
        var current: DocumentFile = root
        for (segment in segments) {
            current = current.findFile(segment) ?: return null
        }
        return current
    }

    private fun ensureDirectory(root: DocumentFile, segments: List<String>): DocumentFile {
        var current: DocumentFile = root
        for (segment in segments) {
            val existing = current.findFile(segment)
            current =
                if (existing != null) {
                    if (!existing.isDirectory) {
                        throw SyncException(
                            SyncError.PermissionDenied,
                            "Expected directory for '$segment'",
                        )
                    }
                    existing
                } else {
                    current.createDirectory(segment)
                        ?: throw SyncException(
                            SyncError.PermissionDenied,
                            "Cannot create directory '$segment'",
                        )
                }
        }
        return current
    }

    private fun docEtag(doc: DocumentFile): String = "\"${doc.length()}-${doc.lastModified()}\""

    override suspend fun testConnection(credentials: WebDavCredentials): Result<Unit> {
        if (!isSafUri(credentials)) return super.testConnection(credentials)
        return withContext(Dispatchers.IO) {
            runFolderCatching {
                val root = rootDocument(credentials)
                val probeName = ".notallyx-probe-${UUID.randomUUID()}.tmp"
                val created =
                    root.createFile("application/octet-stream", probeName)
                        ?: throw SyncException(
                            SyncError.PermissionDenied,
                            "Selected folder is not writable",
                        )
                try {
                    context.contentResolver.openOutputStream(created.uri, "wt")?.use { out ->
                        out.write("{\"probe\":true}".encodeToByteArray())
                    }
                        ?: throw SyncException(
                            SyncError.PermissionDenied,
                            "Cannot open output stream in folder",
                        )
                } finally {
                    created.delete()
                }
                ensureDirectory(root, listOf("notes"))
                Unit
            }
        }
    }

    override suspend fun ensureCollection(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> {
        if (!isSafUri(credentials)) return super.ensureCollection(credentials, relativePath)
        return withContext(Dispatchers.IO) {
            runFolderCatching {
                val root = rootDocument(credentials)
                ensureDirectory(root, cleanSegments(relativePath))
                Unit
            }
        }
    }

    override suspend fun listResources(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<List<RemoteResource>> {
        if (!isSafUri(credentials)) return super.listResources(credentials, relativePath)
        return withContext(Dispatchers.IO) {
            runFolderCatching {
                val root = rootDocument(credentials)
                val dir =
                    findDocument(root, cleanSegments(relativePath))
                        ?: return@runFolderCatching emptyList()
                if (!dir.isDirectory) return@runFolderCatching emptyList()
                dir.listFiles().mapNotNull { doc ->
                    val name = doc.name ?: return@mapNotNull null
                    if (name.endsWith(".tmp") || name.startsWith(".notallyx-probe-")) {
                        return@mapNotNull null
                    }
                    RemoteResource(
                        name = name,
                        etag = if (doc.isFile) docEtag(doc) else null,
                        lastModified = doc.lastModified(),
                        isCollection = doc.isDirectory,
                    )
                }
            }
        }
    }

    override suspend fun get(
        credentials: WebDavCredentials,
        relativePath: String,
        ifNoneMatch: String?,
    ): Result<RemoteBytes?> {
        if (!isSafUri(credentials)) return super.get(credentials, relativePath, ifNoneMatch)
        return withContext(Dispatchers.IO) {
            runFolderCatching {
                val root = rootDocument(credentials)
                val doc =
                    findDocument(root, cleanSegments(relativePath)) ?: return@runFolderCatching null
                if (!doc.isFile) return@runFolderCatching null
                val etag = docEtag(doc)
                if (
                    !ifNoneMatch.isNullOrBlank() &&
                        WebDavXmlParser.normalizeEtag(ifNoneMatch) ==
                            WebDavXmlParser.normalizeEtag(etag)
                ) {
                    return@runFolderCatching null
                }
                val bytes =
                    context.contentResolver.openInputStream(doc.uri)?.use { it.readBytes() }
                        ?: return@runFolderCatching null
                RemoteBytes(bytes = bytes, etag = etag)
            }
        }
    }

    override suspend fun put(
        credentials: WebDavCredentials,
        relativePath: String,
        bytes: ByteArray,
        ifMatch: String?,
        ifNoneMatchStar: Boolean,
    ): Result<PutResult> {
        if (!isSafUri(credentials)) {
            return super.put(credentials, relativePath, bytes, ifMatch, ifNoneMatchStar)
        }
        return withContext(Dispatchers.IO) {
            runFolderCatching {
                val root = rootDocument(credentials)
                val segments = cleanSegments(relativePath)
                if (segments.isEmpty()) {
                    throw SyncException(SyncError.InvalidUrl, "Empty file path")
                }
                val parent = ensureDirectory(root, segments.dropLast(1))
                val fileName = segments.last()
                val existing = parent.findFile(fileName)

                if (ifNoneMatchStar && existing != null) {
                    return@runFolderCatching PutResult.PreconditionFailed
                }
                if (!ifMatch.isNullOrBlank()) {
                    if (existing == null) {
                        return@runFolderCatching PutResult.PreconditionFailed
                    }
                    val currentEtag = docEtag(existing)
                    if (
                        WebDavXmlParser.normalizeEtag(currentEtag) !=
                            WebDavXmlParser.normalizeEtag(ifMatch)
                    ) {
                        return@runFolderCatching PutResult.PreconditionFailed
                    }
                }

                val target =
                    existing
                        ?: parent.createFile("application/octet-stream", fileName)
                        ?: throw SyncException(
                            SyncError.PermissionDenied,
                            "Cannot create file '$fileName'",
                        )
                context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                    ?: throw SyncException(
                        SyncError.PermissionDenied,
                        "Cannot write file '$fileName'",
                    )
                PutResult.Success(etag = docEtag(target))
            }
        }
    }

    override suspend fun headEtag(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<String?> {
        if (!isSafUri(credentials)) return super.headEtag(credentials, relativePath)
        return withContext(Dispatchers.IO) {
            runFolderCatching {
                val root = rootDocument(credentials)
                val doc = findDocument(root, cleanSegments(relativePath))
                if (doc != null && doc.isFile) docEtag(doc) else null
            }
        }
    }

    override suspend fun delete(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> {
        if (!isSafUri(credentials)) return super.delete(credentials, relativePath)
        return withContext(Dispatchers.IO) {
            runFolderCatching {
                val root = rootDocument(credentials)
                findDocument(root, cleanSegments(relativePath))?.delete()
                Unit
            }
        }
    }
}
