package com.philkes.notallyx.feature.sync.webdav

import com.philkes.notallyx.feature.sync.SyncBackendType

data class WebDavCredentials(
    val serverUrl: String,
    val remoteBasePath: String,
    val username: String,
    val password: String,
    val allowInsecureHttp: Boolean = false,
    val backendType: SyncBackendType = SyncBackendType.WEBDAV,
    val localFolderUri: String = "",
    val smbShareName: String = "",
    val smbDomain: String = "",
)

data class RemoteResource(
    val name: String,
    val etag: String?,
    val lastModified: Long?,
    val isCollection: Boolean,
)

data class RemoteBytes(
    val bytes: ByteArray,
    val etag: String?,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as RemoteBytes
        return bytes.contentEquals(other.bytes) && etag == other.etag
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + (etag?.hashCode() ?: 0)
        return result
    }
}

sealed interface PutResult {
    data class Success(val etag: String?) : PutResult

    data object PreconditionFailed : PutResult
}

interface WebDavClient {
    suspend fun testConnection(credentials: WebDavCredentials): Result<Unit>

    suspend fun ensureCollection(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit>

    suspend fun listResources(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<List<RemoteResource>>

    suspend fun get(
        credentials: WebDavCredentials,
        relativePath: String,
        ifNoneMatch: String? = null,
    ): Result<RemoteBytes?>

    suspend fun put(
        credentials: WebDavCredentials,
        relativePath: String,
        bytes: ByteArray,
        ifMatch: String? = null,
        ifNoneMatchStar: Boolean = false,
    ): Result<PutResult>

    suspend fun headEtag(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<String?>

    suspend fun delete(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit>
}
