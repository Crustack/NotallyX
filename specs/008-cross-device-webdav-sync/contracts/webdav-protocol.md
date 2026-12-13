# Contract: WebDAV Remote Synchronization Protocol (v1)

**Feature**: `008-cross-device-webdav-sync`
**Date**: 2026-12-10

This contract specifies the wire-level WebDAV (RFC 4918) operations, directory layout, headers, and error handling required for any WebDAV server (Nextcloud, ownCloud, Synology, Koofr, Hetzner Storage Box, Apache `mod_dav`, SabreDAV, Nginx, `wsgidav`, etc.) to interoperate seamlessly between NotallyX Android and Desktop clients.

---

## 1. Base URL & Path Normalization

Given `serverUrl` (e.g., `https://cloud.example.com/remote.php/dav/files/alice`) and `remoteBasePath` (e.g., `/NotallyX` or `NotallyX/sync`):
- Normalize `serverUrl` by stripping trailing `/`.
- Normalize `remoteBasePath` by collapsing duplicate `/`, stripping leading/trailing `/`, and rejecting any `..` path segments.
- Effective sync root URL: `rootUrl = "$serverUrl/$normalizedBasePath"` (or `serverUrl` if `normalizedBasePath` is empty).
- Scheme policy:
  - `https://`: Allowed by default.
  - `http://`: **Rejected locally** with `SyncError.InsecureHttpNotAllowed` unless `config.allowInsecureHttp == true`.
  - Any other scheme: Rejected with `SyncError.InvalidUrl`.

---

## 2. Remote Directory Layout

```text
<rootUrl>/
├── manifest.json            # Plaintext RemoteManifest (formatVersion, encryptionMode, KDF params, keyVerifier)
├── labels.json              # RemoteLabelCatalog (plaintext JSON or EncryptedEnvelope JSON)
└── notes/
    └── <syncId>.json        # RemoteNoteRecord or tombstone (plaintext JSON or EncryptedEnvelope JSON)
```

- All filenames use lowercase ASCII UUIDs (`<syncId>.json`) to ensure case-insensitive filesystem safety on Windows/macOS and full compatibility across WebDAV servers.
- All uploads use `Content-Type: application/json; charset=utf-8` with an explicit fixed `Content-Length` header (never chunked transfer encoding).

---

## 3. WebDAV Operations

### 3.1 Connection Test & Directory Initialization

1. **Ensure root collection exists**:
   - `PROPFIND <rootUrl>/` (`Depth: 0`, body requesting `<D:resourcetype/>`).
   - If `404 Not Found`: create missing parent segments sequentially via `MKCOL <segment>/` (accept `201 Created`, `405 Method Not Allowed` if already exists).
2. **Verify write permission** (during explicit "Test Connection"):
   - `PUT <rootUrl>/.notallyx-probe-<random>.tmp` (tiny payload) -> expect `200`/`201`/`204`.
   - `DELETE <rootUrl>/.notallyx-probe-<random>.tmp` -> best-effort cleanup (ignore `404`).
3. **Ensure `notes/` collection exists**:
   - `PROPFIND <rootUrl>/notes/` (`Depth: 0`); if `404`, `MKCOL <rootUrl>/notes/`.

### 3.2 Manifest Handshake (Every Sync Cycle)

1. `GET <rootUrl>/manifest.json`:
   - **If `404 Not Found`** (fresh remote folder):
     - Build `RemoteManifest` matching local `encryptionEnabled` setting (generating random 32-byte `kdfSalt` and `keyVerifier` if E2EE is enabled).
     - `PUT <rootUrl>/manifest.json` with `If-None-Match: *`.
     - If `412 Precondition Failed` (another device initialized simultaneously): re-`GET` `manifest.json` and proceed to validation.
   - **If `200 OK`**:
     - Parse `RemoteManifest`.
     - If `formatVersion > SUPPORTED_FORMAT_VERSION (1)` -> abort with `SyncError.UnsupportedRemoteFormat`.
     - If `encryptionMode == E2EE_AES256_GCM_PBKDF2_SHA256`:
       - If local passphrase is empty -> abort with `SyncError.PassphraseRequired` (do NOT modify remote).
       - Derive AES-256 key via PBKDF2-HMAC-SHA256 (`kdfSalt`, `kdfIterations`) and decrypt `keyVerifier` with AAD `"manifest-verifier"`.
       - If authentication tag fails or plaintext != `"notallyx-sync-v1-ok"` -> abort with `SyncError.InvalidPassphrase`.
     - If `encryptionMode == NONE` and local `encryptionEnabled == true`:
       - Abort with `SyncError.EncryptionModeMismatch(remoteEncrypted = false)` (never mix encrypted and unencrypted records silently).

### 3.3 Incremental Note Listing

- Request:
  ```http
  PROPFIND <rootUrl>/notes/ HTTP/1.1
  Depth: 1
  Content-Type: application/xml; charset=utf-8

  <?xml version="1.0" encoding="utf-8"?>
  <D:propfind xmlns:D="DAV:">
    <D:prop>
      <D:getetag/>
      <D:getlastmodified/>
      <D:resourcetype/>
    </D:prop>
  </D:propfind>
  ```
- Response: `207 Multi-Status`.
- Parser extracts non-collection children matching `<syncId>.json` -> `Map<String /* syncId */, RemoteResourceInfo(etag, lastModified)>`.
- ETags are normalized by trimming surrounding quotes and optional `W/` weak prefix when comparing, while preserving the raw server ETag for `If-Match`.

### 3.4 Reading & Writing Notes

- **Download changed note**:
  - `GET <rootUrl>/notes/<syncId>.json` -> returns payload + response `ETag` header.
- **Upload brand-new note**:
  - `PUT <rootUrl>/notes/<syncId>.json`
  - Header: `If-None-Match: *`
  - Response `200`/`201`/`204`: extract returned `ETag` (if server omits `ETag` on `PUT`, issue `HEAD <rootUrl>/notes/<syncId>.json` to obtain canonical `ETag`).
  - Response `412 Precondition Failed`: treat as concurrent conflict -> `GET` remote and run conflict resolution.
- **Upload updated note or tombstone**:
  - `PUT <rootUrl>/notes/<syncId>.json`
  - Header: `If-Match: <lastSyncedEtag>` (when `lastSyncedEtag != null`)
  - Response `412 Precondition Failed`: `GET` remote and run conflict resolution.

### 3.5 Label Catalog Sync

- `GET <rootUrl>/labels.json` (with `If-None-Match: <lastLabelsEtag>` when available):
  - `304 Not Modified`: remote labels unchanged; push only if local labels changed.
  - `404 Not Found`: initial upload of local labels via `PUT` (`If-None-Match: *`).
  - `200 OK`: decrypt if E2EE, merge active labels & deleted label tombstones with local `LabelSyncState`, apply local changes, and if merged result differs from remote, `PUT <rootUrl>/labels.json` with `If-Match: <remoteLabelsEtag>`.

---

## 4. Authentication & HTTP Error Mapping

- **Authentication**:
  - Preemptive HTTP Basic Auth over HTTPS (or user-confirmed HTTP) + OkHttp `Authenticator` supporting HTTP Digest Auth (`WWW-Authenticate: Digest ...`) for WebDAV servers requiring Digest.
  - Credentials MUST be redacted from all logs and crash reports.
- **HTTP Status → `SyncError` Mapping**:

| HTTP Status / Failure | Mapped `SyncError` | Retry Policy |
| :--- | :--- | :--- |
| `401 Unauthorized` | `SyncError.AuthenticationFailed` | Stop auto-retry until credentials updated |
| `403 Forbidden` | `SyncError.PermissionDenied` | Stop auto-retry until config/permissions fixed |
| `404 Not Found` (on root after `MKCOL`) | `SyncError.RemoteFolderNotFound` | Surface in Sync Status |
| `412 Precondition Failed` | Handled internally as conflict trigger | Immediate re-fetch + merge (up to 3 attempts) |
| `429 Too Many Requests` | `SyncError.RateLimited(retryAfterSeconds)` | Exponential backoff respecting `Retry-After` |
| `507 Insufficient Storage` | `SyncError.StorageQuotaExceeded` | Pause auto-retry, surface clear error |
| `5xx` | `SyncError.ServerError(statusCode)` | Backoff retry on next cycle |
| DNS / Socket / Timeout / No Network | `SyncError.NetworkUnavailable` | Transition to `SyncStatus.Offline`, retry when online |
| TLS / Certificate Failure | `SyncError.TlsError(detail)` | Surface clearly (never bypass certificate verification) |
