# Contracts: SMB (NAS / Network Share) Synchronization Support

**Feature**: `010-smb-sync-support`  
**Date**: 2026-12-12

## 1. SMB Target Parser Contract (`SmbTargetParser` in `:shared:commonMain`)

```kotlin
data class SmbTarget(
    val host: String,
    val port: Int,
    val shareName: String,
    val baseSegments: List<String>,
    val username: String,
    val password: String,
    val domain: String,
)

object SmbTargetParser {
    const val DEFAULT_SMB_PORT = 445

    fun parse(credentials: WebDavCredentials): SmbTarget
    fun trySplitUncOrSmbUrl(rawInput: String): ParsedSmbShorthand?
}
```

### Parsing Rules
- Strips `smb://` or leading `\\` / `//` prefixes.
- Supports `host`, `host:port`, `[ipv6]:port`, `\\host\share\path`, and `smb://host:port/share/path`.
- Explicit `credentials.smbShareName` takes precedence; if blank and `serverUrl` contains a UNC/SMB path, the extracted share name and path are used.
- Throws `SyncException(SyncError.InvalidUrl)` if host is blank, port is outside `1..65535`, share name is blank, or any path segment contains `..`.

## 2. SMB Share Gateway Contract (`SmbShareGateway` in `:shared:commonMain`)

Thin internal seam separating `SmbSyncClient` logic from `com.hierynomus:smbj` sockets for 100% deterministic unit testing:

```kotlin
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
    fun delete(smbPath: String)
}

internal interface SmbShareGateway {
    fun openShare(target: SmbTarget): SmbShareHandle
}
```

### Invariants
- SMB internal paths use backslash `\` separators relative to the share root with no leading backslash (e.g., `NotallyX\notes\uuid.json`).
- `writeBytesAtomic`: writes to `.<fileName>.<uuid>.tmp` in the parent directory, renames over `smbPath` with `replaceIfExisting = true` (falling back to direct overwrite if the server rejects rename-replace), and always cleans up the temp file in `finally`.
- `SmbSyncClient` implements `WebDavClient` and translates all SMBJ/IO exceptions to typed `SyncException(SyncError.*)`:
  - Auth failure → `SyncError.AuthenticationFailed`
  - Missing share/path → `SyncError.RemoteFolderNotFound`
  - Write access denied → `SyncError.PermissionDenied`
  - Disk full → `SyncError.StorageQuotaExceeded`
  - Unreachable host / timeout / connection reset → `SyncError.NetworkUnavailable`
  - SMBv1-only negotiation failure → `SyncError.Unexpected("Server only supports insecure SMBv1; please enable SMBv2/SMBv3.")`

## 3. Routing Contract (`RoutingSyncClient`)

```kotlin
class RoutingSyncClient(
    private val webDavClient: WebDavClient,
    private val localFolderClient: WebDavClient,
    private val smbClient: WebDavClient = SmbSyncClient(),
) : WebDavClient
```
Routes `SyncBackendType.WEBDAV` → `webDavClient`, `SyncBackendType.SMB` → `smbClient`, `SyncBackendType.LOCAL_FOLDER` → `localFolderClient`.

## 4. UI Actions & Test Tags (`SyncSettingsModel` & `SyncSettingsScreen`)

- New `SyncSettingsAction` intents:
  - `SmbShareNameChanged(val value: String)`
  - `SmbDomainChanged(val value: String)`
- When `ServerUrlChanged` receives a pasted UNC path (`\\fritz.box\FRITZ.NAS\NotallyX`) or `smb://` URI, `SyncSettingsViewModel` automatically populates host, share name, and folder path cleanly!
- New `TestTags`:
  - `SYNC_BACKEND_SMB = "SyncBackendSmb"`
  - `SYNC_SMB_HOST_INPUT = "SyncSmbHostInput"`
  - `SYNC_SMB_SHARE_INPUT = "SyncSmbShareInput"`
  - `SYNC_SMB_DOMAIN_INPUT = "SyncSmbDomainInput"`
