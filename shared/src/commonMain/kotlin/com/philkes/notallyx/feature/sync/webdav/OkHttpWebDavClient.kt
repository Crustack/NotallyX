package com.philkes.notallyx.feature.sync.webdav

import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.feature.sync.SyncError
import com.philkes.notallyx.feature.sync.SyncException
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route

class OkHttpWebDavClient(
    baseClient: OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
) : WebDavClient {

    private val sharedClient = baseClient

    override suspend fun testConnection(credentials: WebDavCredentials): Result<Unit> =
        withContext(Dispatchers.IO) {
            runSyncCatching {
                ensureCollectionInternal(credentials, "")
                val probePath = ".notallyx-probe-${UUID.randomUUID()}.tmp"
                val putResult =
                    putInternal(
                        credentials = credentials,
                        relativePath = probePath,
                        bytes = "{\"probe\":true}".encodeToByteArray(),
                        ifMatch = null,
                        ifNoneMatchStar = false,
                    )
                if (putResult is PutResult.PreconditionFailed) {
                    throw SyncException(SyncError.PermissionDenied, "Write probe failed")
                }
                runCatching { deleteInternal(credentials, probePath) }
                ensureCollectionInternal(credentials, "notes")
            }
        }

    override suspend fun ensureCollection(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runSyncCatching { ensureCollectionInternal(credentials, relativePath) }
        }

    override suspend fun listResources(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<List<RemoteResource>> =
        withContext(Dispatchers.IO) {
            runSyncCatching {
                val url = buildTargetUrl(credentials, relativePath, trailingSlash = true)
                val request =
                    baseRequestBuilder(credentials, url)
                        .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
                        .header("Depth", "1")
                        .build()
                clientFor(credentials).newCall(request).execute().use { response ->
                    when (response.code) {
                        207,
                        200 -> {
                            val xml = response.body.string()
                            WebDavXmlParser.parsePropfind(xml, url.encodedPath)
                        }
                        404 -> emptyList()
                        else -> throw mapHttpError(response)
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
            runSyncCatching {
                val url = buildTargetUrl(credentials, relativePath, trailingSlash = false)
                val builder = baseRequestBuilder(credentials, url).get()
                if (!ifNoneMatch.isNullOrBlank()) {
                    builder.header("If-None-Match", ifNoneMatch)
                }
                clientFor(credentials).newCall(builder.build()).execute().use { response ->
                    when (response.code) {
                        200 ->
                            RemoteBytes(
                                bytes = response.body.bytes(),
                                etag = response.header("ETag"),
                            )
                        304,
                        404 -> null
                        else -> throw mapHttpError(response)
                    }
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
            runSyncCatching {
                putInternal(credentials, relativePath, bytes, ifMatch, ifNoneMatchStar)
            }
        }

    override suspend fun headEtag(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<String?> =
        withContext(Dispatchers.IO) {
            runSyncCatching {
                val url = buildTargetUrl(credentials, relativePath, trailingSlash = false)
                val request = baseRequestBuilder(credentials, url).head().build()
                clientFor(credentials).newCall(request).execute().use { response ->
                    when (response.code) {
                        in 200..299 -> response.header("ETag")
                        404 -> null
                        else -> throw mapHttpError(response)
                    }
                }
            }
        }

    override suspend fun delete(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runSyncCatching { deleteInternal(credentials, relativePath) }
        }

    private fun ensureCollectionInternal(credentials: WebDavCredentials, relativePath: String) {
        val baseUrl = validateAndParseServerUrl(credentials)
        val combinedSegments =
            splitCleanSegments(credentials.remoteBasePath) + splitCleanSegments(relativePath)
        val client = clientFor(credentials)

        // First check if final target already exists
        val targetUrl = buildUrlFromSegments(baseUrl, combinedSegments, trailingSlash = true)
        val exists = propfindExists(client, credentials, targetUrl)
        if (exists) return

        // Create missing intermediate collections sequentially via MKCOL
        val currentSegments = mutableListOf<String>()
        for (segment in combinedSegments) {
            currentSegments.add(segment)
            val segUrl = buildUrlFromSegments(baseUrl, currentSegments, trailingSlash = true)
            if (!propfindExists(client, credentials, segUrl)) {
                val mkcolReq =
                    baseRequestBuilder(credentials, segUrl).method("MKCOL", EMPTY_BODY).build()
                client.newCall(mkcolReq).execute().use { response ->
                    when (response.code) {
                        201,
                        200,
                        204,
                        405 -> Unit // Created or already exists
                        else -> throw mapHttpError(response)
                    }
                }
            }
        }
    }

    private fun propfindExists(
        client: OkHttpClient,
        credentials: WebDavCredentials,
        url: HttpUrl,
    ): Boolean {
        val req =
            baseRequestBuilder(credentials, url)
                .method("PROPFIND", PROPFIND_EXISTS_BODY.toRequestBody(XML_MEDIA_TYPE))
                .header("Depth", "0")
                .build()
        return client.newCall(req).execute().use { response ->
            when (response.code) {
                207,
                200 -> true
                404 -> false
                else -> throw mapHttpError(response)
            }
        }
    }

    private fun putInternal(
        credentials: WebDavCredentials,
        relativePath: String,
        bytes: ByteArray,
        ifMatch: String?,
        ifNoneMatchStar: Boolean,
    ): PutResult {
        val url = buildTargetUrl(credentials, relativePath, trailingSlash = false)
        val builder = baseRequestBuilder(credentials, url).put(bytes.toRequestBody(JSON_MEDIA_TYPE))
        if (!ifMatch.isNullOrBlank()) {
            builder.header("If-Match", ifMatch)
        } else if (ifNoneMatchStar) {
            builder.header("If-None-Match", "*")
        }
        return clientFor(credentials).newCall(builder.build()).execute().use { response ->
            when (response.code) {
                in 200..299 -> PutResult.Success(etag = response.header("ETag"))
                412 -> PutResult.PreconditionFailed
                else -> throw mapHttpError(response)
            }
        }
    }

    private fun deleteInternal(credentials: WebDavCredentials, relativePath: String) {
        val url = buildTargetUrl(credentials, relativePath, trailingSlash = false)
        val request = baseRequestBuilder(credentials, url).delete().build()
        clientFor(credentials).newCall(request).execute().use { response ->
            when (response.code) {
                in 200..299,
                404 -> Unit
                else -> throw mapHttpError(response)
            }
        }
    }

    private fun validateAndParseServerUrl(credentials: WebDavCredentials): HttpUrl {
        val raw = credentials.serverUrl.trim()
        val parsed = raw.toHttpUrlOrNull() ?: throw SyncException(SyncError.InvalidUrl)
        if (parsed.scheme.equals("http", ignoreCase = true) && !credentials.allowInsecureHttp) {
            throw SyncException(SyncError.InsecureHttpNotAllowed)
        }
        if (
            !parsed.scheme.equals("https", ignoreCase = true) &&
                !parsed.scheme.equals("http", ignoreCase = true)
        ) {
            throw SyncException(SyncError.InvalidUrl)
        }
        validateNoTraversal(credentials.remoteBasePath)
        return parsed
    }

    private fun buildTargetUrl(
        credentials: WebDavCredentials,
        relativePath: String,
        trailingSlash: Boolean,
    ): HttpUrl {
        val baseUrl = validateAndParseServerUrl(credentials)
        validateNoTraversal(relativePath)
        val segments =
            splitCleanSegments(credentials.remoteBasePath) + splitCleanSegments(relativePath)
        return buildUrlFromSegments(baseUrl, segments, trailingSlash)
    }

    private fun validateNoTraversal(path: String) {
        val parts = path.replace('\\', '/').split('/')
        if (parts.any { it == ".." }) {
            throw SyncException(SyncError.InvalidUrl, "Path traversal is not allowed")
        }
    }

    private fun splitCleanSegments(path: String): List<String> =
        path.trim().replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }

    private fun buildUrlFromSegments(
        baseUrl: HttpUrl,
        segments: List<String>,
        trailingSlash: Boolean,
    ): HttpUrl {
        val builder = baseUrl.newBuilder()
        // Strip empty trailing segment from baseUrl before appending
        val existing = baseUrl.pathSegments.filter { it.isNotEmpty() }
        for (i in baseUrl.pathSegments.indices.reversed()) {
            builder.removePathSegment(i)
        }
        existing.forEach { builder.addPathSegment(it) }
        segments.forEach { builder.addPathSegment(it) }
        if (trailingSlash) {
            builder.addPathSegment("")
        }
        return builder.build()
    }

    private fun clientFor(credentials: WebDavCredentials): OkHttpClient {
        if (credentials.username.isBlank() && credentials.password.isEmpty()) {
            return sharedClient
        }
        return sharedClient
            .newBuilder()
            .authenticator(DigestOrBasicAuthenticator(credentials.username, credentials.password))
            .build()
    }

    private fun baseRequestBuilder(credentials: WebDavCredentials, url: HttpUrl): Request.Builder {
        val builder = Request.Builder().url(url).header("User-Agent", "NotallyX-Sync/1.0")
        if (credentials.username.isNotBlank() || credentials.password.isNotEmpty()) {
            builder.header(
                "Authorization",
                Credentials.basic(credentials.username, credentials.password),
            )
        }
        return builder
    }

    private fun mapHttpError(response: Response): SyncException {
        return when (response.code) {
            401 -> SyncException(SyncError.AuthenticationFailed)
            403 -> SyncException(SyncError.PermissionDenied)
            404 -> SyncException(SyncError.RemoteFolderNotFound)
            429 ->
                SyncException(SyncError.RateLimited(response.header("Retry-After")?.toLongOrNull()))
            507 -> SyncException(SyncError.StorageQuotaExceeded)
            in 500..599 -> SyncException(SyncError.ServerError(response.code, response.message))
            else -> SyncException(SyncError.ServerError(response.code, response.message))
        }
    }

    private inline fun <T> runSyncCatching(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: SyncException) {
            AppLogger.w(TAG, "WebDAV operation failed: ${e.error} (${e.message})", e)
            Result.failure(e)
        } catch (e: SSLException) {
            AppLogger.e(TAG, "WebDAV TLS error: ${e.message}", e)
            Result.failure(SyncException(SyncError.TlsError(e.message), e.message, e))
        } catch (e: IOException) {
            AppLogger.w(TAG, "WebDAV I/O error: ${e.message}", e)
            Result.failure(SyncException(SyncError.NetworkUnavailable, e.message, e))
        } catch (e: Exception) {
            AppLogger.e(TAG, "WebDAV unexpected error: ${e.message}", e)
            Result.failure(
                SyncException(SyncError.Unexpected(e.message ?: "Unexpected error"), e.message, e)
            )
        }
    }

    private class DigestOrBasicAuthenticator(
        private val username: String,
        private val password: String,
    ) : Authenticator {
        private val random = SecureRandom()

        override fun authenticate(route: Route?, response: Response): Request? {
            if (responseCount(response) >= 2) return null
            val challenges = response.headers("WWW-Authenticate")
            val digestHeader = challenges.firstOrNull {
                it.startsWith("Digest ", ignoreCase = true)
            }
            if (digestHeader != null) {
                val auth = buildDigestHeader(digestHeader, response.request)
                if (auth != null) {
                    return response.request.newBuilder().header("Authorization", auth).build()
                }
            }
            val basicHeader = challenges.firstOrNull { it.startsWith("Basic", ignoreCase = true) }
            if (basicHeader != null) {
                val credential = Credentials.basic(username, password)
                if (response.request.header("Authorization") == credential) return null
                return response.request.newBuilder().header("Authorization", credential).build()
            }
            return null
        }

        private fun responseCount(response: Response): Int {
            var count = 1
            var prior = response.priorResponse
            while (prior != null) {
                count++
                prior = prior.priorResponse
            }
            return count
        }

        private fun buildDigestHeader(challenge: String, request: Request): String? {
            val params = parseDigestParams(challenge.removePrefix("Digest ").trim())
            val realm = params["realm"] ?: return null
            val nonce = params["nonce"] ?: return null
            val opaque = params["opaque"]
            val algorithm = (params["algorithm"] ?: "MD5").uppercase()
            val hashAlg =
                when {
                    algorithm.startsWith("SHA-256") -> "SHA-256"
                    else -> "MD5"
                }
            val qopOptions = params["qop"]?.split(",")?.map { it.trim() }.orEmpty()
            val qop = if ("auth" in qopOptions) "auth" else null
            val uri = request.url.encodedPath + (request.url.encodedQuery?.let { "?$it" } ?: "")
            val ha1 = hashHex(hashAlg, "$username:$realm:$password")
            val ha2 = hashHex(hashAlg, "${request.method}:$uri")

            val cnonceBytes = ByteArray(8).also { random.nextBytes(it) }
            val cnonce = cnonceBytes.joinToString("") { "%02x".format(it) }
            val nc = "00000001"
            val digestResponse =
                if (qop != null) {
                    hashHex(hashAlg, "$ha1:$nonce:$nc:$cnonce:$qop:$ha2")
                } else {
                    hashHex(hashAlg, "$ha1:$nonce:$ha2")
                }

            val parts =
                mutableListOf(
                    "username=\"$username\"",
                    "realm=\"$realm\"",
                    "nonce=\"$nonce\"",
                    "uri=\"$uri\"",
                    "algorithm=$algorithm",
                    "response=\"$digestResponse\"",
                )
            if (qop != null) {
                parts.add("qop=$qop")
                parts.add("nc=$nc")
                parts.add("cnonce=\"$cnonce\"")
            }
            if (opaque != null) {
                parts.add("opaque=\"$opaque\"")
            }
            return "Digest " + parts.joinToString(", ")
        }

        private fun parseDigestParams(raw: String): Map<String, String> {
            val regex = Regex("""(\w+)\s*=\s*(?:"([^"]*)"|([^,\s]*))""")
            return regex.findAll(raw).associate { m ->
                m.groupValues[1].lowercase() to (m.groupValues[2].ifEmpty { m.groupValues[3] })
            }
        }

        private fun hashHex(algorithm: String, input: String): String {
            val digest = MessageDigest.getInstance(algorithm).digest(input.encodeToByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    companion object {
        private const val TAG = "OkHttpWebDavClient"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val XML_MEDIA_TYPE = "application/xml; charset=utf-8".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody(null)

        private const val PROPFIND_EXISTS_BODY =
            """<?xml version="1.0" encoding="utf-8"?><D:propfind xmlns:D="DAV:"><D:prop><D:resourcetype/></D:prop></D:propfind>"""

        private const val PROPFIND_BODY =
            """<?xml version="1.0" encoding="utf-8"?><D:propfind xmlns:D="DAV:"><D:prop><D:getetag/><D:getlastmodified/><D:resourcetype/></D:prop></D:propfind>"""
    }
}
