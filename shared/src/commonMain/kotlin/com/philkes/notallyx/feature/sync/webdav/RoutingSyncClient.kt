package com.philkes.notallyx.feature.sync.webdav

import com.philkes.notallyx.feature.sync.SyncBackendType

/**
 * Dispatches sync storage operations to the WebDAV HTTP client, SMB / NAS client, or Local Folder
 * sync client depending on [WebDavCredentials.backendType].
 */
class RoutingSyncClient(
    private val webDavClient: WebDavClient,
    private val localFolderClient: WebDavClient,
    private val smbClient: WebDavClient = SmbSyncClient(),
) : WebDavClient {

    private fun delegateFor(credentials: WebDavCredentials): WebDavClient =
        when (credentials.backendType) {
            SyncBackendType.WEBDAV -> webDavClient
            SyncBackendType.SMB -> smbClient
            SyncBackendType.LOCAL_FOLDER -> localFolderClient
        }

    override suspend fun testConnection(credentials: WebDavCredentials): Result<Unit> =
        delegateFor(credentials).testConnection(credentials)

    override suspend fun ensureCollection(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> = delegateFor(credentials).ensureCollection(credentials, relativePath)

    override suspend fun listResources(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<List<RemoteResource>> =
        delegateFor(credentials).listResources(credentials, relativePath)

    override suspend fun get(
        credentials: WebDavCredentials,
        relativePath: String,
        ifNoneMatch: String?,
    ): Result<RemoteBytes?> = delegateFor(credentials).get(credentials, relativePath, ifNoneMatch)

    override suspend fun put(
        credentials: WebDavCredentials,
        relativePath: String,
        bytes: ByteArray,
        ifMatch: String?,
        ifNoneMatchStar: Boolean,
    ): Result<PutResult> =
        delegateFor(credentials).put(credentials, relativePath, bytes, ifMatch, ifNoneMatchStar)

    override suspend fun headEtag(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<String?> = delegateFor(credentials).headEtag(credentials, relativePath)

    override suspend fun delete(
        credentials: WebDavCredentials,
        relativePath: String,
    ): Result<Unit> = delegateFor(credentials).delete(credentials, relativePath)
}
