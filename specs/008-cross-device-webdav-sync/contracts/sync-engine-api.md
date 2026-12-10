# Contract: Sync Engine, Coordinator & UI Interfaces

**Feature**: `008-cross-device-webdav-sync`
**Date**: 2026-12-10

This contract defines the module boundaries and Kotlin interfaces across `:shared`, `:composeApp`, `:app`, and `:desktopApp`.

---

## 1. `:shared` (`commonMain`) Domain & Transport Contracts

### 1.1 `WebDavClient`
Package: `com.philkes.notallyx.feature.sync.webdav`

```kotlin
data class WebDavCredentials(
    val serverUrl: String,
    val remoteBasePath: String,
    val username: String,
    val password: String,
    val allowInsecureHttp: Boolean,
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
)

sealed interface PutResult {
    data class Success(val etag: String?) : PutResult
    data object PreconditionFailed : PutResult
}

interface WebDavClient {
    suspend fun testConnection(credentials: WebDavCredentials): Result<Unit>
    suspend fun ensureCollection(credentials: WebDavCredentials, relativePath: String): Result<Unit>
    suspend fun listResources(credentials: WebDavCredentials, relativePath: String): Result<List<RemoteResource>>
    suspend fun get(credentials: WebDavCredentials, relativePath: String, ifNoneMatch: String? = null): Result<RemoteBytes?>
    suspend fun put(
        credentials: WebDavCredentials,
        relativePath: String,
        bytes: ByteArray,
        ifMatch: String? = null,
        ifNoneMatchStar: Boolean = false,
    ): Result<PutResult>
    suspend fun headEtag(credentials: WebDavCredentials, relativePath: String): Result<String?>
    suspend fun delete(credentials: WebDavCredentials, relativePath: String): Result<Unit>
}
```

### 1.2 `SyncCrypto`
Package: `com.philkes.notallyx.feature.sync.crypto`

```kotlin
interface SyncCrypto {
    fun generateSalt(): ByteArray
    suspend fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int = 210_000): ByteArray
    suspend fun encrypt(plaintext: ByteArray, key: ByteArray, aad: String): EncryptedEnvelope
    suspend fun decrypt(envelope: EncryptedEnvelope, key: ByteArray, aad: String): ByteArray
    suspend fun createVerifier(key: ByteArray): EncryptedEnvelope
    suspend fun verifyKey(verifier: EncryptedEnvelope, key: ByteArray): Boolean
}
```

### 1.3 `SyncConfigStore` & `SyncError`
Package: `com.philkes.notallyx.feature.sync`

```kotlin
interface SyncConfigStore {
    val config: StateFlow<SyncConfig>
    suspend fun update(transform: (SyncConfig) -> SyncConfig)
    suspend fun clear()
}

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
    data class TlsError(val detail: String?) : SyncError
    data object PassphraseRequired : SyncError
    data object InvalidPassphrase : SyncError
    data class EncryptionModeMismatch(val remoteEncrypted: Boolean) : SyncError
    data class UnsupportedRemoteFormat(val remoteVersion: Int) : SyncError
    data class Unexpected(val message: String) : SyncError
}
```

### 1.4 `SyncCoordinator` & `SyncStatus`
Package: `com.philkes.notallyx.feature.sync`

```kotlin
sealed interface SyncStatus {
    data object Disabled : SyncStatus
    data class Idle(val lastSyncTimestamp: Long?, val lastConflictCount: Int = 0) : SyncStatus
    data class Syncing(val phase: SyncPhase, val completed: Int = 0, val total: Int = 0) : SyncStatus
    data class Offline(val lastSyncTimestamp: Long?, val pendingCount: Int = 0) : SyncStatus
    data class Error(val error: SyncError, val lastSyncTimestamp: Long?) : SyncStatus
}

enum class SyncPhase { CONNECTING, CHECKING_MANIFEST, SYNCING_LABELS, LISTING_NOTES, TRANSFERRING_NOTES, FINALIZING }

data class SyncSummary(
    val uploadedNotes: Int,
    val downloadedNotes: Int,
    val deletedNotes: Int,
    val conflictsCreated: Int,
    val labelsUpdated: Boolean,
    val syncedAt: Long,
)

interface SyncCoordinator {
    val status: StateFlow<SyncStatus>
    val config: StateFlow<SyncConfig>

    fun startObservingDatabase()
    fun stopObservingDatabase()
    suspend fun testConnection(credentials: WebDavCredentials): Result<Unit>
    suspend fun saveConfiguration(
        credentials: WebDavCredentials,
        encryptionEnabled: Boolean,
        encryptionPassphrase: String,
        autoSyncEnabled: Boolean,
        syncIntervalMinutes: Int,
    ): Result<Unit>
    suspend fun syncNow(): Result<SyncSummary>
    fun onAppForegrounded()
    suspend fun setEnabled(enabled: Boolean)
    suspend fun disconnect()
    suspend fun dismissConflictNotice()
}
```

### 1.5 Platform Hook: `SyncBackgroundScheduler`
Package: `com.philkes.notallyx.feature.sync`

```kotlin
interface SyncBackgroundScheduler {
    fun schedulePeriodicSync(intervalMinutes: Int)
    fun cancelPeriodicSync()
    fun isNetworkAvailable(): Boolean
}
```
- **Android (`:app`)**: `AndroidSyncBackgroundScheduler` using `WorkManager` (`SyncWorker`, `NetworkType.CONNECTED`) + `ConnectivityManager`.
- **Desktop (`:desktopApp`)**: `DesktopSyncBackgroundScheduler` using a cancellable coroutine ticker scoped to Desktop app lifecycle; `isNetworkAvailable()` returns `true` (network errors handled gracefully by `WebDavClient`).

---

## 2. `:composeApp` (`commonMain`) MVI UI Contract (4-File Feature Quad)

Package: `com.philkes.notallyx.feature.sync`

- **`SyncSettingsModel.kt`**:
  - `SyncSettingsUiState`: form fields (`serverUrl`, `remoteBasePath`, `username`, `password`, `hasStoredPassword`, `encryptionEnabled`, `encryptionPassphrase`, `hasStoredPassphrase`, `autoSyncEnabled`, `syncIntervalMinutes`, `allowInsecureHttp`, `enabled`), live `syncStatus: SyncStatus`, `isTestingConnection: Boolean`, `testResult: ConnectionTestResult?`, `activeDialog: SyncSettingsDialogState?`.
  - `SyncSettingsDialogState`:
    - `ConfirmInsecureHttp(val url: String)`
    - `ConfirmDisconnect`
    - `EnterPassphrase(val isRetry: Boolean)`
    - `SelectInterval(val currentMinutes: Int)`
  - `SyncSettingsAction`: single sealed intent hierarchy (`ServerUrlChanged`, `RemoteBasePathChanged`, `UsernameChanged`, `PasswordChanged`, `ToggleEncryption`, `PassphraseChanged`, `ToggleAutoSync`, `SelectIntervalClicked`, `IntervalSelected`, `TestConnectionClicked`, `SaveAndEnableClicked`, `ConfirmInsecureHttp`, `SyncNowClicked`, `ToggleEnabled`, `DisconnectClicked`, `ConfirmDisconnect`, `SubmitMissingPassphrase`, `DismissConflictNotice`, `DismissDialog`, `BackClicked`).
  - `SyncSettingsSideEffect`: `ShowMessage(val message: UiText)`, `NavigateBack`.
- **`SyncSettingsViewModel.kt`**: Coordinates `SyncCoordinator` + `SecurePreferencesStore`, exposes `StateFlow<SyncSettingsUiState>` and `Flow<SyncSettingsSideEffect>`, dispatches via `onAction(action)`.
- **`SyncSettingsScreen.kt`**: Stateless Compose Material 3 composable with Light/Dark `@Preview`, using `Res.string.*` localized resources exclusively.
- **`SyncSettingsRoute.kt`**: Stateful coordinator wired into both `NotallyApp.kt` (Android) and `DesktopNavDisplay.kt` (Desktop) via `NotallyNavKey.SyncSettings`.
