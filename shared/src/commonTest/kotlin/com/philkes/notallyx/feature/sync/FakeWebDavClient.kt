package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.feature.sync.webdav.PutResult
import com.philkes.notallyx.feature.sync.webdav.RemoteBytes
import com.philkes.notallyx.feature.sync.webdav.RemoteResource
import com.philkes.notallyx.feature.sync.webdav.WebDavClient
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Deterministic in-memory [WebDavClient] for unit and multi-device sync tests. Supports
 * collections, ETags, `If-Match` / `If-None-Match` (`412 Precondition Failed`), offline mode,
 * request counting, and mid-sync failure injection.
 */
class FakeWebDavClient : WebDavClient {

    data class StoredEntry(
        val bytes: ByteArray,
        val etag: String,
        val lastModified: Long,
    )

    private val collections = ConcurrentHashMap.newKeySet<String>()
    private val files = ConcurrentHashMap<String, StoredEntry>()
    private val etagCounter = AtomicLong(1L)

    val requestCount = AtomicInteger(0)
    val getCount = AtomicInteger(0)
    val putCount = AtomicInteger(0)
    val listCount = AtomicInteger(0)

    @Volatile var offline: Boolean = false
    @Volatile var failOnPutNumber: Int? = null
    @Volatile var injectedError: SyncError? = null
    @Volatile var expectedUsername: String? = null
    @Volatile var expectedPassword: String? = null

    fun resetCounters() {
        requestCount.set(0)
        getCount.set(0)
        putCount.set(0)
        listCount.set(0)
    }

    fun getRawFile(relativePath: String): StoredEntry? = files[normalize(relativePath)]

    fun putRawFile(relativePath: String, bytes: ByteArray): String {
        val norm = normalize(relativePath)
        val etag = "\"etag-${etagCounter.getAndIncrement()}\""
        files[norm] = StoredEntry(bytes.copyOf(), etag, System.currentTimeMillis())
        return etag
    }

    fun allFilePaths(): Set<String> = files.keys.toSet()

    private fun checkAccess(credentials: WebDavCredentials) {
        requestCount.incrementAndGet()
        val rawUrl = credentials.serverUrl.trim()
        if (
            !rawUrl.startsWith("https://", ignoreCase = true) &&
                !rawUrl.startsWith("http://", ignoreCase = true)
        ) {
            throw SyncException(SyncError.InvalidUrl)
        }
        if (rawUrl.startsWith("http://", ignoreCase = true) && !credentials.allowInsecureHttp) {
            throw SyncException(SyncError.InsecureHttpNotAllowed)
        }
        if (offline) {
            throw SyncException(SyncError.NetworkUnavailable)
        }
        injectedError?.let { throw SyncException(it) }
        if (
            expectedUsername != null &&
                (credentials.username != expectedUsername ||
                    credentials.password != expectedPassword)
        ) {
            throw SyncException(SyncError.AuthenticationFailed)
        }
    }

    private fun normalize(path: String): String =
        path.trim().replace('\\', '/').trim('/').replace(Regex("/+"), "/")

    override suspend fun testConnection(credentials: WebDavCredentials): Result<Unit> =
        runCatching {
            checkAccess(credentials)
            collections.add("")
            collections.add("notes")
        }

    override suspend fun ensureCollection(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> = runCatching {
        checkAccess(credentials)
        collections.add(normalize(relativePath))
    }

    override suspend fun listResources(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<List<RemoteResource>> = runCatching {
        checkAccess(credentials)
        listCount.incrementAndGet()
        val prefix = normalize(relativePath)
        val expectedPrefix = if (prefix.isEmpty()) "" else "$prefix/"
        files.entries
            .filter { (path, _) ->
                path.startsWith(expectedPrefix) && !path.removePrefix(expectedPrefix).contains('/')
            }
            .map { (path, entry) ->
                RemoteResource(
                    name = path.removePrefix(expectedPrefix),
                    etag = entry.etag,
                    lastModified = entry.lastModified,
                    isCollection = false,
                )
            }
    }

    override suspend fun get(
        credentials: WebDavCredentials,
        relativePath: String,
        ifNoneMatch: String?,
    ): Result<RemoteBytes?> = runCatching {
        checkAccess(credentials)
        getCount.incrementAndGet()
        val entry = files[normalize(relativePath)] ?: return@runCatching null
        if (!ifNoneMatch.isNullOrBlank() && entry.etag == ifNoneMatch) {
            return@runCatching null
        }
        RemoteBytes(entry.bytes.copyOf(), entry.etag)
    }

    override suspend fun put(
        credentials: WebDavCredentials,
        relativePath: String,
        bytes: ByteArray,
        ifMatch: String?,
        ifNoneMatchStar: Boolean,
    ): Result<PutResult> = runCatching {
        checkAccess(credentials)
        val currentPut = putCount.incrementAndGet()
        if (failOnPutNumber != null && currentPut == failOnPutNumber) {
            throw SyncException(SyncError.NetworkUnavailable, "Injected mid-sync drop")
        }
        val key = normalize(relativePath)
        synchronized(files) {
            val existing = files[key]
            if (ifNoneMatchStar && existing != null) {
                return@runCatching PutResult.PreconditionFailed
            }
            if (!ifMatch.isNullOrBlank() && (existing == null || existing.etag != ifMatch)) {
                return@runCatching PutResult.PreconditionFailed
            }
            val newEtag = "\"etag-${etagCounter.getAndIncrement()}\""
            files[key] = StoredEntry(bytes.copyOf(), newEtag, System.currentTimeMillis())
            PutResult.Success(newEtag)
        }
    }

    override suspend fun headEtag(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<String?> = runCatching {
        checkAccess(credentials)
        files[normalize(relativePath)]?.etag
    }

    override suspend fun delete(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> = runCatching {
        checkAccess(credentials)
        files.remove(normalize(relativePath))
        Unit
    }
}
