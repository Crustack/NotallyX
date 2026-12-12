# Research & Technical Decisions: SMB (NAS / Network Share) Synchronization Support

**Feature**: `010-smb-sync-support`  
**Date**: 2026-12-12

## 1. Cross-Platform Pure-JVM SMBv2/SMBv3 Client Library

- **Decision**: Use **`com.hierynomus:smbj:0.15.0`** in `:shared:commonMain` (works identically on Android minSdk 24+ and Desktop JVM 17 on Windows, Linux, and macOS).
- **Rationale**:
  - `smbj` is pure Java (zero JNI / native library bundles per OS/CPU), actively maintained, Apache 2.0 licensed, and implements **SMBv2.0.2, SMBv2.1, SMBv3.0, SMBv3.0.2, and SMBv3.1.1** (all modern dialects used by FRITZ!OS 7.x/8.x, Windows 11, Linux Samba, Synology, QNAP, and TrueNAS) while intentionally not supporting insecure SMBv1.
  - Because `shared/commonMain` targets JVM + Android, a single `SmbSyncClient : WebDavClient` implementation serves Android, Windows 11, Linux, and macOS simultaneously with zero platform-specific code duplication.
  - Supports NTLMv2 username/password authentication, optional Domain/Workgroup, and Guest/anonymous authentication (`AuthenticationContext.guest()` / `AuthenticationContext.anonymous()`).
  - Supports SMB3 encryption negotiation (`SmbConfig.builder().withEncryptData(false)` letting SMB3 servers negotiate encryption when required, or configurable dialect negotiation with `SMB2Dialect.SMB_2_0_2`..`SMB_3_1_1` + `withDfsEnabled(true)`).
- **Android minSdk 24 & R8 Notes**:
  - `smbj` uses `BCSecurityProvider` (via transitive `bcprov-jdk18on`) for NTLMv2 / HMAC / SMB3 ciphers, avoiding Android's stripped built-in BC provider.
  - All `smbj` socket I/O runs strictly inside `withContext(Dispatchers.IO)` so Android's `NetworkOnMainThreadException` is never triggered.
  - Add targeted R8 keep rules for `com.hierynomus.**` in `app/proguard-rules.pro` so release builds do not strip reflective dialect/packet handlers.
- **Alternatives Considered**:
  - *jcifs-ng*: Older SMB1-first architecture retrofitted for SMB2, heavier LGPL license implications for static linking/bundling, less clean SMB3 support than `smbj`.
  - *Platform-native mounts (Windows UNC / Linux GVFS / Android SAF)*: Android SAF does not natively mount SMB shares without third-party document providers or FolderSync; violates SC-001 (zero third-party apps or OS drive mounts).

## 2. Seamless Integration with Existing Sync Architecture

- **Decision**: Add `SyncBackendType.SMB` to `SyncConfig.kt`, extend `WebDavCredentials` with `smbShareName: String = ""` and `smbDomain: String = ""` (reusing `serverUrl` as SMB host[:port], `remoteBasePath` as folder path, `username`, and encrypted `password`), and register `SmbSyncClient` as the 3rd delegate in `RoutingSyncClient`.
- **Rationale**:
  - Zero changes needed to `SyncEngine`, `AttachmentSyncManager`, `LabelSyncMerger`, `NoteSyncSerializer`, `SyncDao`, or Room schema (`DATABASE_VERSION` remains `12`).
  - Produces the **exact same** on-disk layout (`manifest.json`, `labels.json`, `notes/<syncId>.json`, `attachments/{Images,Files,Audios}/<name>`) as WebDAV and Local Folder, guaranteeing 100% interoperability when one device uses Local Folder (e.g., mapped drive) and another uses SMB / NAS directly on the same FRITZ!NAS folder.
- **Alternatives Considered**:
  - *Separate `SmbSyncEngine`*: Massive code duplication and risk of diverging conflict-resolution or attachment logic.

## 3. SMB Concurrency Detection, Atomic Writes & Error Mapping

- **Decision**:
  - **Change-Detection Fingerprint (ETag)**: Compute a deterministic ETag from SMB `FileAllInformation` / `FileIdBothDirectoryInformation` as `"\"${size}-${lastWriteTimeMillis}\""` — identical in spirit to `LocalFolderSyncClient`, so `SyncEngine`'s `ifMatch` / `ifNoneMatch` / `ifNoneMatchStar` preconditions detect concurrent edits from peer devices and trigger zero-data-loss conflict copies!
  - **Atomic Replace Writes**: Write bytes to a sibling temporary file `.<name>.<uuid>.tmp` on the share, then call SMB `File.rename(targetPath, replaceIfExisting = true)` (with fallback to direct overwrite + temp cleanup if a router NAS denies rename-over-existing). Always filter out `*.tmp` and `.notallyx-probe-*` during `listResources`.
  - **Connection Reuse / Per-Operation Safety**: Keep short-lived, bounded timeouts (`withTimeout(15, TimeUnit.SECONDS)`, `withSoTimeout(20, TimeUnit.SECONDS)`) and close `DiskShare` / `Session` / `Connection` cleanly on errors or idle completion (or pool briefly per sync run with safe retry on stale socket), ensuring Wi-Fi/VPN drops mid-sync never leave hung sockets or locked files.
  - **Error Classification**:
    - `STATUS_LOGON_FAILURE` / `STATUS_ACCESS_DENIED` on auth → `SyncError.AuthenticationFailed`
    - `STATUS_BAD_NETWORK_NAME` / `STATUS_OBJECT_NAME_NOT_FOUND` / `STATUS_OBJECT_PATH_NOT_FOUND` → `SyncError.RemoteFolderNotFound`
    - `STATUS_ACCESS_DENIED` on file/dir write → `SyncError.PermissionDenied`
    - `STATUS_DISK_FULL` → `SyncError.StorageQuotaExceeded`
    - `UnknownHostException` / `ConnectException` / `SocketTimeoutException` / `TransportException` → `SyncError.NetworkUnavailable` (triggers clean `SyncStatus.Offline`!)
    - SMBv1-only negotiation failure → `SyncError.UnsupportedSmbDialect` (or clear `SyncError.Unexpected` message advising enabling SMBv2/v3).
- **Rationale**: Maps every common FRITZ!NAS / Samba failure mode to actionable UI messages and clean offline roaming without crashing.

## 4. UNC Path Normalization & Host/Port Parsing

- **Decision**: Provide a pure-Kotlin `SmbTargetParser` utility in `shared/commonMain`:
  - Accepts `host` (e.g. `fritz.box`, `192.168.178.1`, `myserver.local:4445`, or even `smb://fritz.box/FRITZ.NAS/NotallyX` or `\\fritz.box\FRITZ.NAS\NotallyX`).
  - If the user pastes a full UNC (`\\host\share\sub\dir`) or `smb://host[:port]/share/sub/dir` into the host field, automatically extracts `(host, port, shareName, remoteBasePath)` (filling empty share/path fields cleanly).
  - Normalizes backslashes `\` → `/` in `remoteBasePath` and rejects path traversal (`..`).
  - Validates port range `1..65535` (default `445`).
- **Rationale**: Eliminates the #1 user setup mistake on Windows 11 (pasting `\\fritz.box\FRITZ.NAS\NotallyX` directly from File Explorer).

## 5. Offline Roaming & Background Network Check

- **Decision**: In `DefaultSyncCoordinator.syncNow()`, treat `SyncBackendType.SMB` like `SyncBackendType.WEBDAV` for checking `backgroundScheduler.isNetworkAvailable()` before syncing (whereas `LOCAL_FOLDER` skips network check). When a device is on mobile data outside the home LAN (no VPN) and SMB connect fails with `NetworkUnavailable` (host unreachable / timeout), `DefaultSyncCoordinator` already transitions cleanly to `SyncStatus.Offline` without storing a sticky error!
- **Rationale**: Provides completely silent, non-disruptive offline roaming when leaving home Wi-Fi, and automatic catch-up upon returning to Wi-Fi or activating FRITZ!Box WireGuard VPN.

## 6. Testability Without a Live SMB Server

- **Decision**: Define an internal `SmbShareGateway` / `SmbShareHandle` abstraction inside `SmbSyncClient.kt` (backed by `SmbjShareGateway` using `com.hierynomus:smbj` in production, and an in-memory `FakeSmbShareGateway` in tests).
- **Rationale**: Allows fast, deterministic JUnit tests covering UNC parsing, nested directory creation, conditional `ifMatch` / `ifNoneMatchStar` conflict detection, atomic temp-file writes, guest auth, error-code mapping (auth failure, missing share, permission denied, disk full, unreachable host → Offline), and full two-device `SyncEngine` sync (notes + labels + conflict copies + binary attachments) on both Desktop and Android host tests without requiring a Docker Samba container.
