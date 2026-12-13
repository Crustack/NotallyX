package com.philkes.notallyx.feature.sync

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

    data class Error(val error: SyncError, val lastSyncTimestamp: Long?) : SyncStatus
}

data class SyncSummary(
    val uploadedNotes: Int = 0,
    val downloadedNotes: Int = 0,
    val deletedNotes: Int = 0,
    val uploadedAttachments: Int = 0,
    val downloadedAttachments: Int = 0,
    val conflictsCreated: Int = 0,
    val labelsUpdated: Boolean = false,
    val syncedAt: Long = System.currentTimeMillis(),
)
