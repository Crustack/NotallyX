package com.philkes.notallyx.feature.sync.webdav

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mserref.NtStatus
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.protocol.transport.TransportException
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.auth.NtlmAuthenticator
import com.hierynomus.smbj.common.SMBRuntimeException
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.feature.sync.SyncError
import com.philkes.notallyx.feature.sync.SyncException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.EnumSet
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class SmbEntryInfo(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModifiedMillis: Long,
)

internal interface SmbShareHandle : AutoCloseable {
    fun fileExists(smbPath: String): Boolean

    fun folderExists(smbPath: String): Boolean

    fun mkdirs(smbPath: String)

    fun list(smbDirPath: String): List<SmbEntryInfo>

    fun stat(smbPath: String): SmbEntryInfo?

    fun readBytes(smbPath: String): ByteArray

    fun writeBytesAtomic(smbPath: String, bytes: ByteArray)

    fun writeBytesDirect(smbPath: String, bytes: ByteArray) = writeBytesAtomic(smbPath, bytes)

    fun delete(smbPath: String)
}

internal interface SmbShareGateway {
    fun openShare(target: SmbTarget): SmbShareHandle
}

/**
 * Pure-JVM [WebDavClient] implementation for SMBv2/SMBv3 network shares (FRITZ!NAS, Synology, QNAP,
 * Windows, Linux Samba) powered by `com.hierynomus:smbj`.
 *
 * Uses the exact same per-note JSON and attachment directory layout as [OkHttpWebDavClient] and
 * [LocalFolderSyncClient], atomic temp-file writes, deterministic size+mtime ETags for conditional
 * conflict detection, and typed [SyncError] mapping.
 */
class SmbSyncClient internal constructor(private val gateway: SmbShareGateway) : WebDavClient {

    constructor() : this(SmbjShareGateway())

    override suspend fun testConnection(credentials: WebDavCredentials): Result<Unit> =
        withContext(Dispatchers.IO) {
            runSmbCatching {
                val target = SmbTargetParser.parse(credentials)
                gateway.openShare(target).use { share ->
                    val rootPath = joinSmbPath(target.baseSegments)
                    if (rootPath.isNotEmpty() && !share.folderExists(rootPath)) {
                        share.mkdirs(rootPath)
                    }
                    val probeName = ".notallyx-probe-${UUID.randomUUID()}.tmp"
                    val probePath = if (rootPath.isEmpty()) probeName else "$rootPath\\$probeName"
                    try {
                        share.writeBytesAtomic(probePath, "{\"probe\":true}".encodeToByteArray())
                        if (!share.fileExists(probePath)) {
                            throw SyncException(
                                SyncError.PermissionDenied,
                                "SMB folder is not writable",
                            )
                        }
                    } finally {
                        runCatching { share.delete(probePath) }
                    }
                    val notesDir = joinSmbPath(target.baseSegments + "notes")
                    if (!share.folderExists(notesDir)) {
                        share.mkdirs(notesDir)
                    }
                }
            }
        }

    override suspend fun ensureCollection(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runSmbCatching {
                val target = SmbTargetParser.parse(credentials)
                val fullPath = resolveRelativeSmbPath(target, relativePath)
                gateway.openShare(target).use { share ->
                    if (fullPath.isNotEmpty() && !share.folderExists(fullPath)) {
                        share.mkdirs(fullPath)
                    }
                }
            }
        }

    override suspend fun listResources(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<List<RemoteResource>> =
        withContext(Dispatchers.IO) {
            runSmbCatching {
                val target = SmbTargetParser.parse(credentials)
                val dirPath = resolveRelativeSmbPath(target, relativePath)
                gateway.openShare(target).use { share ->
                    if (dirPath.isNotEmpty() && !share.folderExists(dirPath)) {
                        return@use emptyList()
                    }
                    share
                        .list(dirPath)
                        .filter { entry ->
                            entry.name != "." &&
                                entry.name != ".." &&
                                !entry.name.endsWith(".tmp") &&
                                !entry.name.startsWith(".notallyx-probe-") &&
                                !entry.name.startsWith("._")
                        }
                        .map { entry ->
                            RemoteResource(
                                name = entry.name,
                                etag =
                                    if (!entry.isDirectory) {
                                        computeEtag(entry.size, entry.lastModifiedMillis)
                                    } else null,
                                lastModified = entry.lastModifiedMillis,
                                isCollection = entry.isDirectory,
                            )
                        }
                }
            }
        }

    override suspend fun get(
        credentials: WebDavCredentials,
        relativePath: String,
        ifNoneMatch: String?,
    ): Result<RemoteBytes?> =
        withContext(Dispatchers.IO) {
            runSmbCatching {
                val target = SmbTargetParser.parse(credentials)
                val filePath = resolveRelativeSmbPath(target, relativePath)
                if (filePath.isEmpty()) return@runSmbCatching null
                gateway.openShare(target).use { share ->
                    val info = share.stat(filePath)
                    if (info == null || info.isDirectory) return@use null
                    val etag = computeEtag(info.size, info.lastModifiedMillis)
                    if (
                        !ifNoneMatch.isNullOrBlank() &&
                            WebDavXmlParser.normalizeEtag(ifNoneMatch) ==
                                WebDavXmlParser.normalizeEtag(etag)
                    ) {
                        return@use null
                    }
                    val bytes = share.readBytes(filePath)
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
    ): Result<PutResult> =
        withContext(Dispatchers.IO) {
            runSmbCatching {
                val target = SmbTargetParser.parse(credentials)
                val filePath = resolveRelativeSmbPath(target, relativePath)
                if (filePath.isEmpty()) {
                    throw SyncException(SyncError.InvalidUrl, "Target SMB file path is empty")
                }
                val lockKey = "${target.host}:${target.port}/${target.shareName}/$filePath"
                synchronized(lockForKey(lockKey)) {
                    gateway.openShare(target).use { share ->
                        val parentDir = parentSmbPath(filePath)
                        if (parentDir.isNotEmpty() && !share.folderExists(parentDir)) {
                            share.mkdirs(parentDir)
                        }
                        val existing = share.stat(filePath)
                        if (ifNoneMatchStar && existing != null && !existing.isDirectory) {
                            return@use PutResult.PreconditionFailed
                        }
                        if (!ifMatch.isNullOrBlank()) {
                            if (existing == null || existing.isDirectory) {
                                return@use PutResult.PreconditionFailed
                            }
                            val currentEtag =
                                computeEtag(existing.size, existing.lastModifiedMillis)
                            if (
                                WebDavXmlParser.normalizeEtag(currentEtag) !=
                                    WebDavXmlParser.normalizeEtag(ifMatch)
                            ) {
                                return@use PutResult.PreconditionFailed
                            }
                        }
                        share.writeBytesAtomic(filePath, bytes)
                        if (bytes.isNotEmpty() && filePath.endsWith(".json", ignoreCase = true)) {
                            val verified = share.readBytes(filePath)
                            if (!verified.contentEquals(bytes)) {
                                val gotHex =
                                    verified.take(16).joinToString(" ") { "%02x".format(it) }
                                AppLogger.w(
                                    TAG,
                                    "SMB write verification mismatch for '$relativePath' (expected ${bytes.size} bytes, got ${verified.size} bytes, headHex=[$gotHex]); retrying direct write",
                                )
                                share.writeBytesDirect(filePath, bytes)
                                val retried = share.readBytes(filePath)
                                if (!retried.contentEquals(bytes)) {
                                    val retryHex =
                                        retried.take(16).joinToString(" ") { "%02x".format(it) }
                                    AppLogger.e(
                                        TAG,
                                        "SMB write verification failed after retry for '$relativePath' (expected ${bytes.size} bytes, got ${retried.size} bytes, headHex=[$retryHex]); removing corrupt remote file",
                                    )
                                    runCatching { share.delete(filePath) }
                                    throw SyncException(
                                        SyncError.Unexpected(
                                            "SMB server corrupted uploaded file '$relativePath' (expected ${bytes.size} bytes, read back ${retried.size} bytes)"
                                        )
                                    )
                                }
                            }
                        }
                        val updated = share.stat(filePath)
                        val finalEtag = updated?.let { computeEtag(it.size, it.lastModifiedMillis) }
                        PutResult.Success(etag = finalEtag)
                    }
                }
            }
        }

    override suspend fun headEtag(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<String?> =
        withContext(Dispatchers.IO) {
            runSmbCatching {
                val target = SmbTargetParser.parse(credentials)
                val filePath = resolveRelativeSmbPath(target, relativePath)
                if (filePath.isEmpty()) return@runSmbCatching null
                gateway.openShare(target).use { share ->
                    val info = share.stat(filePath)
                    if (info != null && !info.isDirectory) {
                        computeEtag(info.size, info.lastModifiedMillis)
                    } else null
                }
            }
        }

    override suspend fun delete(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runSmbCatching {
                val target = SmbTargetParser.parse(credentials)
                val path = resolveRelativeSmbPath(target, relativePath)
                if (path.isEmpty()) return@runSmbCatching Unit
                gateway.openShare(target).use { share -> share.delete(path) }
            }
        }

    private fun resolveRelativeSmbPath(target: SmbTarget, relativePath: String): String {
        val relSegments = SmbTargetParser.parsePathSegmentsStrict(relativePath)
        return joinSmbPath(target.baseSegments + relSegments)
    }

    private fun joinSmbPath(segments: List<String>): String = segments.joinToString("\\")

    private fun parentSmbPath(smbPath: String): String {
        val lastSep = smbPath.lastIndexOf('\\')
        return if (lastSep > 0) smbPath.substring(0, lastSep) else ""
    }

    private fun computeEtag(size: Long, lastModifiedMillis: Long): String =
        "\"${size}-${lastModifiedMillis}\""

    private inline fun <T> runSmbCatching(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: SyncException) {
            AppLogger.w(TAG, "SMB operation failed: ${e.error} (${e.message})", e)
            Result.failure(e)
        } catch (e: Throwable) {
            val mapped = mapSmbThrowable(e, duringAuth = false)
            AppLogger.e(TAG, "SMB operation threw unexpected error: ${mapped.error}", e)
            Result.failure(mapped)
        }
    }

    companion object {
        private const val TAG = "SmbSyncClient"
        private val locks = ConcurrentHashMap<String, Any>()

        private fun lockForKey(key: String): Any = locks.computeIfAbsent(key) { Any() }

        internal fun mapSmbThrowable(throwable: Throwable, duringAuth: Boolean): SyncException {
            if (throwable is SyncException) return throwable

            val apiEx = findCause<SMBApiException>(throwable)
            if (apiEx != null) {
                return when (apiEx.status) {
                    NtStatus.STATUS_LOGON_FAILURE,
                    NtStatus.STATUS_LOGON_TYPE_NOT_GRANTED,
                    NtStatus.STATUS_ACCOUNT_DISABLED,
                    NtStatus.STATUS_PASSWORD_EXPIRED,
                    NtStatus.STATUS_USER_SESSION_DELETED ->
                        SyncException(SyncError.AuthenticationFailed, apiEx.message, throwable)
                    NtStatus.STATUS_ACCESS_DENIED ->
                        if (duringAuth) {
                            SyncException(SyncError.AuthenticationFailed, apiEx.message, throwable)
                        } else {
                            SyncException(SyncError.PermissionDenied, apiEx.message, throwable)
                        }
                    NtStatus.STATUS_BAD_NETWORK_NAME,
                    NtStatus.STATUS_BAD_NETWORK_PATH,
                    NtStatus.STATUS_OBJECT_NAME_NOT_FOUND,
                    NtStatus.STATUS_OBJECT_PATH_NOT_FOUND ->
                        SyncException(SyncError.RemoteFolderNotFound, apiEx.message, throwable)
                    NtStatus.STATUS_DISK_FULL ->
                        SyncException(SyncError.StorageQuotaExceeded, apiEx.message, throwable)
                    NtStatus.STATUS_NETWORK_NAME_DELETED,
                    NtStatus.STATUS_IO_TIMEOUT,
                    NtStatus.STATUS_TIMEOUT ->
                        SyncException(SyncError.NetworkUnavailable, apiEx.message, throwable)
                    else ->
                        when (apiEx.statusCode) {
                            0xC000006AL, // STATUS_WRONG_PASSWORD
                            0xC0000234L // STATUS_ACCOUNT_LOCKED_OUT
                            ->
                                SyncException(
                                    SyncError.AuthenticationFailed,
                                    apiEx.message,
                                    throwable,
                                )
                            0xC00000A2L -> // STATUS_MEDIA_WRITE_PROTECTED
                            SyncException(SyncError.PermissionDenied, apiEx.message, throwable)
                            else ->
                                SyncException(
                                    SyncError.Unexpected(
                                        apiEx.message ?: "SMB error (${apiEx.status})"
                                    ),
                                    apiEx.message,
                                    throwable,
                                )
                        }
                }
            }

            if (isSmbV1NegotiationFailure(throwable)) {
                return SyncException(
                    SyncError.Unexpected(
                        "Server only supports insecure SMBv1; please enable SMBv2/SMBv3."
                    ),
                    throwable.message,
                    throwable,
                )
            }

            if (isNetworkError(throwable)) {
                return SyncException(SyncError.NetworkUnavailable, throwable.message, throwable)
            }

            if (throwable is SecurityException) {
                return SyncException(SyncError.PermissionDenied, throwable.message, throwable)
            }

            if (throwable is LinkageError) {
                val detail =
                    "SMB runtime error (${throwable::class.simpleName}: ${throwable.message ?: "missing class"})"
                return SyncException(SyncError.Unexpected(detail), detail, throwable)
            }

            val fallbackMessage =
                throwable.message
                    ?.takeIf { it.isNotBlank() }
                    ?.let { msg ->
                        if (msg.contains(' ')) msg else "${throwable::class.simpleName}: $msg"
                    } ?: "Unexpected SMB error (${throwable::class.simpleName})"

            return SyncException(
                SyncError.Unexpected(fallbackMessage),
                fallbackMessage,
                throwable,
            )
        }

        private fun isSmbV1NegotiationFailure(throwable: Throwable): Boolean {
            var current: Throwable? = throwable
            while (current != null) {
                val msg = current.message.orEmpty()
                if (
                    msg.contains("dialect", ignoreCase = true) ||
                        msg.contains("SMB1", ignoreCase = true) ||
                        msg.contains("SMB 1", ignoreCase = true) ||
                        msg.contains("negotiate", ignoreCase = true) &&
                            msg.contains("not supported", ignoreCase = true)
                ) {
                    return true
                }
                current = current.cause
            }
            return false
        }

        private fun isNetworkError(throwable: Throwable): Boolean {
            var current: Throwable? = throwable
            while (current != null) {
                if (
                    current is UnknownHostException ||
                        current is ConnectException ||
                        current is SocketTimeoutException ||
                        current is NoRouteToHostException ||
                        current is SocketException ||
                        current is TransportException ||
                        current is TimeoutException
                ) {
                    return true
                }
                if (current is SMBRuntimeException && current.cause is IOException) {
                    return true
                }
                current = current.cause
            }
            return false
        }

        private inline fun <reified T : Throwable> findCause(throwable: Throwable): T? {
            var current: Throwable? = throwable
            while (current != null) {
                if (current is T) return current
                current = current.cause
            }
            return null
        }
    }
}

internal class SmbjShareGateway : SmbShareGateway {

    private val client: SMBClient by lazy {
        val config =
            SmbConfig.builder()
                .withDialects(
                    SMB2Dialect.SMB_3_1_1,
                    SMB2Dialect.SMB_3_0_2,
                    SMB2Dialect.SMB_3_0,
                    SMB2Dialect.SMB_2_1,
                    SMB2Dialect.SMB_2_0_2,
                )
                .withAuthenticators(listOf(NtlmAuthenticator.Factory()))
                .withSecurityProvider(BCSecurityProvider())
                .withDfsEnabled(true)
                .withTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .withSoTimeout(SOCKET_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        SMBClient(config)
    }

    override fun openShare(target: SmbTarget): SmbShareHandle {
        var connection: Connection? = null
        var session: Session? = null
        var share: DiskShare? = null
        try {
            connection = client.connect(target.host, target.port)
            session = authenticate(connection, target)
            val connectedShare = session.connectShare(target.shareName)
            if (connectedShare !is DiskShare) {
                runCatching { connectedShare.close() }
                throw SyncException(
                    SyncError.RemoteFolderNotFound,
                    "Share '${target.shareName}' is not a disk share",
                )
            }
            share = connectedShare
            return SmbjShareHandle(connection, session, share)
        } catch (e: Throwable) {
            runCatching { share?.close() }
            runCatching { session?.close() }
            runCatching { connection?.close() }
            throw SmbSyncClient.mapSmbThrowable(e, duringAuth = true)
        }
    }

    private fun authenticate(connection: Connection, target: SmbTarget): Session {
        if (target.username.isBlank()) {
            return try {
                connection.authenticate(AuthenticationContext.guest())
            } catch (guestError: Throwable) {
                val mapped = SmbSyncClient.mapSmbThrowable(guestError, duringAuth = true)
                if (mapped.error == SyncError.AuthenticationFailed) {
                    connection.authenticate(AuthenticationContext.anonymous())
                } else {
                    throw guestError
                }
            }
        }
        val auth =
            AuthenticationContext(
                target.username,
                target.password.toCharArray(),
                target.domain.ifBlank { null },
            )
        return connection.authenticate(auth)
    }

    companion object {
        private const val CONNECT_TIMEOUT_SECONDS = 15L
        private const val SOCKET_TIMEOUT_SECONDS = 20L
    }
}

private class SmbjShareHandle(
    private val connection: Connection,
    private val session: Session,
    private val share: DiskShare,
) : SmbShareHandle {

    override fun fileExists(smbPath: String): Boolean = share.fileExists(smbPath)

    override fun folderExists(smbPath: String): Boolean =
        if (smbPath.isEmpty()) true else share.folderExists(smbPath)

    override fun mkdirs(smbPath: String) {
        if (smbPath.isEmpty()) return
        val segments = smbPath.split('\\').filter { it.isNotEmpty() }
        val builder = StringBuilder()
        for (segment in segments) {
            if (builder.isNotEmpty()) builder.append('\\')
            builder.append(segment)
            val current = builder.toString()
            if (!share.folderExists(current)) {
                try {
                    share.mkdir(current)
                } catch (e: SMBApiException) {
                    if (e.status != NtStatus.STATUS_OBJECT_NAME_COLLISION) {
                        throw e
                    }
                }
            }
        }
    }

    override fun list(smbDirPath: String): List<SmbEntryInfo> {
        val rawEntries =
            try {
                share.list(smbDirPath)
            } catch (e: SMBApiException) {
                if (e.status == NtStatus.STATUS_NO_MORE_FILES) {
                    return emptyList()
                }
                throw e
            }
        return rawEntries.map { info ->
            val isDir =
                EnumWithValue.EnumUtils.isSet(
                    info.fileAttributes,
                    FileAttributes.FILE_ATTRIBUTE_DIRECTORY,
                )
            SmbEntryInfo(
                name = info.fileName,
                isDirectory = isDir,
                size = info.endOfFile,
                lastModifiedMillis = info.lastWriteTime.toEpochMillis(),
            )
        }
    }

    override fun stat(smbPath: String): SmbEntryInfo? {
        if (smbPath.isEmpty()) return null
        return try {
            val info = share.getFileInformation(smbPath)
            val isDir =
                EnumWithValue.EnumUtils.isSet(
                    info.basicInformation.fileAttributes,
                    FileAttributes.FILE_ATTRIBUTE_DIRECTORY,
                )
            val name = smbPath.substringAfterLast('\\')
            SmbEntryInfo(
                name = name,
                isDirectory = isDir,
                size = info.standardInformation.endOfFile,
                lastModifiedMillis = info.basicInformation.lastWriteTime.toEpochMillis(),
            )
        } catch (e: SMBApiException) {
            if (
                e.status == NtStatus.STATUS_OBJECT_NAME_NOT_FOUND ||
                    e.status == NtStatus.STATUS_OBJECT_PATH_NOT_FOUND
            ) {
                null
            } else {
                throw e
            }
        }
    }

    override fun readBytes(smbPath: String): ByteArray {
        share
            .openFile(
                smbPath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null,
            )
            .use { file ->
                return file.inputStream.use { it.readBytes() }
            }
    }

    override fun writeBytesAtomic(smbPath: String, bytes: ByteArray) {
        val lastSep = smbPath.lastIndexOf('\\')
        val parentDir = if (lastSep > 0) smbPath.substring(0, lastSep) else ""
        val fileName = if (lastSep >= 0) smbPath.substring(lastSep + 1) else smbPath
        val tmpName = ".$fileName.${UUID.randomUUID()}.tmp"
        val tmpPath = if (parentDir.isEmpty()) tmpName else "$parentDir\\$tmpName"

        try {
            writeDirect(tmpPath, bytes)
            try {
                share
                    .openFile(
                        tmpPath,
                        EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_WRITE),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null,
                    )
                    .use { tmpFile -> tmpFile.rename(smbPath, true) }
            } catch (_: SMBApiException) {
                // Some router NAS implementations reject rename-over-existing; fall back safely
                writeDirect(smbPath, bytes)
            }
        } finally {
            runCatching {
                if (share.fileExists(tmpPath)) {
                    share.rm(tmpPath)
                }
            }
        }
    }

    override fun writeBytesDirect(smbPath: String, bytes: ByteArray) {
        writeDirect(smbPath, bytes)
    }

    private fun writeDirect(smbPath: String, bytes: ByteArray) {
        share
            .openFile(
                smbPath,
                EnumSet.of(AccessMask.GENERIC_WRITE),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OVERWRITE_IF,
                null,
            )
            .use { file ->
                file.outputStream.use { out ->
                    out.write(bytes)
                    out.flush()
                }
            }
    }

    override fun delete(smbPath: String) {
        val info = stat(smbPath) ?: return
        if (info.isDirectory) {
            share.rmdir(smbPath, true)
        } else {
            share.rm(smbPath)
        }
    }

    override fun close() {
        runCatching { share.close() }
        runCatching { session.close() }
        runCatching { connection.close() }
    }
}
