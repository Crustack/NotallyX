package com.philkes.notallyx.feature.sync

data class CorruptRemoteFile(
    val relativePath: String,
    val reason: String,
    val details: String? = null,
)

sealed interface SyncError {
    data object InvalidUrl : SyncError

    data object InsecureHttpNotAllowed : SyncError

    data object AuthenticationFailed : SyncError

    data object PermissionDenied : SyncError

    data object RemoteFolderNotFound : SyncError

    data object StorageQuotaExceeded : SyncError

    data class RateLimited(val retryAfterSeconds: Long? = null) : SyncError

    data class ServerError(val statusCode: Int, val message: String? = null) : SyncError

    data object NetworkUnavailable : SyncError

    data class TlsError(val detail: String? = null) : SyncError

    data object PassphraseRequired : SyncError

    data object InvalidPassphrase : SyncError

    data class EncryptionModeMismatch(val remoteEncrypted: Boolean) : SyncError

    data class UnsupportedRemoteFormat(val remoteVersion: Int) : SyncError

    data class CorruptRemoteFiles(val files: List<CorruptRemoteFile>) : SyncError

    data class Unexpected(val message: String) : SyncError
}

class SyncException(val error: SyncError, message: String? = null, cause: Throwable? = null) :
    Exception(message ?: error.toString(), cause)

enum class SyncPhase {
    CONNECTING,
    CHECKING_MANIFEST,
    SYNCING_LABELS,
    LISTING_NOTES,
    TRANSFERRING_NOTES,
    FINALIZING,
}

sealed interface SyncStatus {
    data object Disabled : SyncStatus

    data class Idle(val lastSyncTimestamp: Long?, val lastConflictCount: Int = 0) : SyncStatus

    data class Syncing(
        val phase: SyncPhase,
        val completed: Int = 0,
        val total: Int = 0,
    ) : SyncStatus

    data class Offline(val lastSyncTimestamp: Long?, val pendingCount: Int = 0) : SyncStatus

    data class Error(
        val error: SyncError,
        val lastSyncTimestamp: Long?,
        val details: String? = null,
    ) : SyncStatus
}

object SyncDiagnostics {
    const val REDACTED = "<REDACTED>"

    fun redactSecrets(text: String, secrets: Iterable<String>): String {
        var result = text
        for (secret in secrets) {
            if (secret.isNotEmpty()) {
                result = result.replace(secret, REDACTED)
            }
        }
        return result
    }

    fun formatThrowableDetails(
        throwable: Throwable,
        secrets: Iterable<String> = emptyList(),
    ): String {
        val raw = throwable.stackTraceToString().trim()
        return redactSecrets(raw, secrets)
    }

    fun describeTarget(config: SyncConfig): String =
        when (config.backendType) {
            SyncBackendType.WEBDAV ->
                "WEBDAV(url=${config.serverUrl}, path=${config.remoteBasePath})"
            SyncBackendType.SMB ->
                "SMB(host=${config.serverUrl}, share=${config.smbShareName}, path=${config.remoteBasePath})"
            SyncBackendType.LOCAL_FOLDER -> "LOCAL_FOLDER(uri=${config.localFolderUri})"
        }
}

data class SyncSummary(
    val uploadedNotes: Int = 0,
    val downloadedNotes: Int = 0,
    val deletedNotes: Int = 0,
    val uploadedAttachments: Int = 0,
    val downloadedAttachments: Int = 0,
    val conflictsCreated: Int = 0,
    val labelsUpdated: Boolean = false,
    val corruptFiles: List<CorruptRemoteFile> = emptyList(),
    val syncedAt: Long = System.currentTimeMillis(),
)
