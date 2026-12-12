# Data Model: SMB (NAS / Network Share) Synchronization Support

**Feature**: `010-smb-sync-support`  
**Date**: 2026-12-12

No Room database schema changes (`DATABASE_VERSION` stays at `12`). All existing sync tables (`NoteSyncState`, `LabelSyncState`, `SyncMetadata`) and remote per-note JSON/attachment formats are reused unchanged.

## 1. Sync Backend Enum (`SyncBackendType`)

```kotlin
@Serializable
enum class SyncBackendType {
    WEBDAV,
    SMB,
    LOCAL_FOLDER,
}
```

## 2. Extended Sync Configuration (`SyncConfig` in `notallyx_sync_config.json`)

Additive, backward-compatible `@Serializable` fields with defaults (preserving existing WebDAV and Local Folder configs):

| Field | Type | Default | Usage for `SMB` | Validation / Sanitization |
| ----- | ---- | ------- | --------------- | ------------------------- |
| `backendType` | `SyncBackendType` | `WEBDAV` | `SyncBackendType.SMB` | Enum |
| `serverUrl` | `String` | `""` | SMB host or `host:port` (e.g., `fritz.box`, `192.168.178.1:4445`) | Trimmed; strips trailing slashes |
| `smbShareName` | `String` | `""` | SMB share name (e.g., `FRITZ.NAS`) | Trimmed; strips leading/trailing `/` and `\` |
| `smbDomain` | `String` | `""` | Optional Windows Domain / Workgroup | Trimmed |
| `remoteBasePath` | `String` | `"/NotallyX"` | Subfolder inside the share (e.g., `/NotallyX` or `/USB-Stick/NotallyX`) | Normalized with `/`, rejects `..` |
| `username` | `String` | `""` | SMB username (empty = Guest/anonymous) | Trimmed |

### Secret Storage (`SecurePreferences` — unchanged!)
- `syncPassword`: Reused for the SMB password (encrypted via Google Tink AEAD on Android and AES-256-GCM on Desktop; wiped on `disconnect()`).

## 3. Transport Credentials (`WebDavCredentials`)

Extended with backward-compatible defaults:
- `smbShareName: String = ""`
- `smbDomain: String = ""`

## 4. Parsed SMB Endpoint (`SmbTarget`)

Value object produced by `SmbTargetParser.parse(credentials)`:
- `host: String` (non-blank hostname or IPv4/IPv6 address)
- `port: Int` (`1..65535`, default `445`)
- `shareName: String` (non-blank share name without path separators)
- `baseSegments: List<String>` (sanitized folder path segments under the share)
- `username: String` (empty triggers guest/anonymous authentication)
- `password: String`
- `domain: String`

## 5. Sync Settings UI State (`SyncSettingsUiState`)

Additive fields for the **SMB / NAS** form:
- `smbShareName: String = ""`
- `smbDomain: String = ""`
- `canTestOrSave`:
  - `WEBDAV`: `serverUrl.isNotBlank()`
  - `SMB`: `serverUrl.isNotBlank() && smbShareName.isNotBlank()` (or `serverUrl` parses into both host & share via UNC/smb://)
  - `LOCAL_FOLDER`: `localFolderUri.isNotBlank()`
- `isConfigured`:
  - `SMB`: `serverUrl.isNotBlank() && smbShareName.isNotBlank()` (username/password optional to allow guest LAN shares)
- `Disconnect` button visibility: also shown when `backendType == SyncBackendType.SMB && serverUrl.isNotBlank()` or `hasStoredPassword`.

## 6. Remote Directory Layout on SMB Share (Identical to WebDAV & Local Folder)

```text
\\<host>\<shareName>\<remoteBasePath>\
├── manifest.json
├── labels.json
├── notes\
│   └── <syncId>.json
└── attachments\
    ├── Images\<localName>
    ├── Files\<localName>
    └── Audios\<name>
```
