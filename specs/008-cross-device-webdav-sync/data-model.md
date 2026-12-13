# Data Model: Cross-Device Synchronization (Android & Desktop via WebDAV)

**Feature**: `008-cross-device-webdav-sync`
**Date**: 2026-12-10
**Spec**: [spec.md](./spec.md)

---

## 1. Local Persistence Schema (Room 3 — Database Version 11 → 12)

Existing tables `BaseNote` and `Label` remain **unchanged** (no breaking constructor or column changes). Three new local sync metadata tables are added via `NotallyDatabaseMigrations.Migration12`.

### 1.1 `NoteSyncState` (`@Entity`)

Tracks the mapping and last-synced state of every local `BaseNote` and any permanently deleted notes (tombstones).

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `syncId` | `String` | `@PrimaryKey` | Stable cross-device UUID v4 (e.g., `"550e8400-e29b-41d4-a716-446655440000"`). |
| `noteId` | `Long?` | `Index(unique = true)` | Local `BaseNote.id`; `NULL` once permanently deleted locally (tombstoned). |
| `lastSyncedHash` | `String` | `NOT NULL DEFAULT ''` | Hex SHA-256 of canonical synced note payload at last successful sync. Empty for never-uploaded notes. |
| `lastSyncedEtag` | `String?` | Nullable | WebDAV `ETag` returned by server on last upload/download. |
| `lastSyncedRevision` | `Long` | `NOT NULL DEFAULT 0` | Monotonic per-note revision counter last exchanged with server. |
| `lastSyncedModifiedAt` | `Long` | `NOT NULL DEFAULT 0` | `BaseNote.modifiedTimestamp` at last sync (used for conflict winner tie-breaking). |
| `isDeleted` | `Boolean` | `NOT NULL DEFAULT 0` | `true` once permanently deleted locally or remotely tombstoned. |
| `deletedAt` | `Long?` | Nullable | Epoch millis when permanent deletion was recorded. |
| `pendingTombstoneUpload` | `Boolean` | `NOT NULL DEFAULT 0` | `true` when local permanent deletion has not yet been uploaded as a remote tombstone. |

**Validation & Invariants**:
- Every active local `BaseNote` gets at most one `NoteSyncState` row (`UNIQUE(noteId)` when `noteId IS NOT NULL`).
- If `isDeleted == true`, `noteId` MUST be `NULL`.
- Dirty check for an existing active note: `sha256(canonicalPayload(note)) != state.lastSyncedHash`.
- Deletion check during sync pre-pass: any `NoteSyncState` with `isDeleted == false` whose `noteId` no longer exists in `BaseNote` is transitioned to `isDeleted = true, noteId = null, deletedAt = now, pendingTombstoneUpload = true`.

### 1.2 `LabelSyncState` (`@Entity`)

Tracks synchronized state and permanent deletions/renames of `Label` rows.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `syncId` | `String` | `@PrimaryKey` | Stable cross-device UUID v4 for the label. |
| `labelValue` | `String?` | `Index(unique = true)` | Local `Label.value`; `NULL` if permanently deleted. |
| `lastSyncedValue` | `String` | `NOT NULL` | Label text at last sync (enables rename detection if value changed). |
| `lastSyncedOrder` | `Int` | `NOT NULL DEFAULT 0` | Display order at last sync. |
| `isDeleted` | `Boolean` | `NOT NULL DEFAULT 0` | `true` if label was deleted. |
| `deletedAt` | `Long?` | Nullable | Epoch millis when label was deleted. |

### 1.3 `SyncMetadata` (`@Entity`)

Single-row / key-value store inside Room for atomic catalog state.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `key` | `String` | `@PrimaryKey` | Constant keys: `"device_id"`, `"labels_etag"`, `"labels_revision"`, `"labels_hash"`, `"remote_folder_id"`. |
| `value` | `String` | `NOT NULL` | String-encoded metadata value. |

---

## 2. Local Configuration & Secret Storage (DataStore)

### 2.1 `SyncConfig` (Non-Secret — `notallyx_sync_config.json`)

Stored in `PathProvider.getPreferencesDirectory()` via `SyncConfigStore`. Never included in user preference JSON exports.

| Field | Type | Default | Validation Rules |
| :--- | :--- | :--- | :--- |
| `enabled` | `Boolean` | `false` | When `false`, zero network calls are permitted. |
| `serverUrl` | `String` | `""` | Must be valid `https://` URL (or `http://` only when `allowInsecureHttp == true`). Trailing slash normalized. |
| `remoteBasePath` | `String` | `"/NotallyX"` | Normalized POSIX path without `..` traversal segments. |
| `username` | `String` | `""` | Non-blank when `enabled == true`. |
| `allowInsecureHttp` | `Boolean` | `false` | Requires explicit user confirmation dialog before enabling for `http://` URLs. |
| `encryptionEnabled` | `Boolean` | `false` | `true` when user opts into client-side E2EE (Option A). |
| `autoSyncEnabled` | `Boolean` | `true` | Controls launch/resume/edit-debounce/periodic sync triggers. |
| `syncIntervalMinutes` | `Int` | `30` | Allowed values: `15`, `30`, `60`, `360`, or `0` (manual/event-only). |
| `lastSyncTimestamp` | `Long?` | `null` | Epoch millis of last successful sync completion. |
| `lastSyncError` | `String?` | `null` | Last human-readable error key/detail (cleared on next success). |
| `lastConflictCount` | `Int` | `0` | Count of conflict copies created during most recent sync (dismissible). |

### 2.2 `SecurePreferences` Additions (Encrypted — `notallyx_secure_preferences.bin`)

Added to existing `@Serializable data class SecurePreferences` (encrypted with Tink AEAD on Android, AES-256-GCM on Desktop):

| Field | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `syncPassword` | `String` | `""` | WebDAV password / app-specific password. Cleared on disconnect. |
| `syncPassphrase` | `String` | `""` | Optional E2EE sync passphrase. Never sent to server; cleared on disconnect. |

---

## 3. Remote WebDAV Serialization Models (`kotlinx.serialization`)

### 3.1 `RemoteManifest` (`<remoteBasePath>/manifest.json`)

Always stored in plaintext JSON so any connecting device can validate protocol compatibility and encryption mode before decrypting records.

```json
{
  "formatVersion": 1,
  "remoteFolderId": "8f2a9c4b-3e1d-4c88-b4a1-91d2e3f4a5b6",
  "createdAt": 1733846400000,
  "encryptionMode": "NONE | E2EE_AES256_GCM_PBKDF2_SHA256",
  "kdfSalt": "<base64-32-bytes-or-null>",
  "kdfIterations": 210000,
  "keyVerifier": "<base64-iv-plus-ciphertext-tag-or-null>"
}
```

### 3.2 `EncryptedEnvelope` (Used when `encryptionMode != NONE`)

Wraps the UTF-8 JSON bytes of `RemoteNoteRecord` or `RemoteLabelCatalog`:

```json
{
  "v": 1,
  "alg": "AES-256-GCM",
  "iv": "<base64-12-bytes>",
  "ct": "<base64-ciphertext-plus-16-byte-tag>"
}
```
- AAD (Associated Authenticated Data): UTF-8 bytes of the canonical remote relative path (e.g., `"notes/<syncId>.json"` or `"labels.json"`).

### 3.3 `RemoteNoteRecord` (`<remoteBasePath>/notes/<syncId>.json`)

Represents either an active note or a deletion tombstone.

| Field | Type | Description |
| :--- | :--- | :--- |
| `schemaVersion` | `Int` | Currently `1`. Unknown future fields ignored (`ignoreUnknownKeys = true`). |
| `syncId` | `String` | Stable UUID v4 matching filename `<syncId>.json`. |
| `revision` | `Long` | Monotonic integer incremented on every write/delete. |
| `updatedByDeviceId` | `String` | Random per-installation device UUID (diagnostic / echo prevention). |
| `deleted` | `Boolean` | `false` for active note; `true` for permanent deletion tombstone. |
| `deletedAt` | `Long?` | Epoch millis when permanently deleted (present when `deleted == true`). |
| `note` | `SyncedNotePayload?` | Full note content and metadata (present when `deleted == false`). |

#### `SyncedNotePayload` Fields

| Field | Type | Notes |
| :--- | :--- | :--- |
| `type` | `Type` | `NOTE` or `LIST` |
| `folder` | `Folder` | `NOTES`, `ARCHIVED`, or `DELETED` |
| `color` | `String` | Hex color string or `"DEFAULT"` |
| `title` | `String` | Note title |
| `pinned` | `Boolean` | Pinned to top of list |
| `timestamp` | `Long` | Original creation timestamp |
| `modifiedTimestamp` | `Long` | Last modified timestamp |
| `labels` | `List<String>` | Assigned label values |
| `body` | `String` | Plain text body (for `NOTE`) |
| `spans` | `List<SpanRepresentation>` | Formatting spans; note links encoded as `notallyx-sync://<targetSyncId>/<type>` |
| `items` | `List<ListItem>` | Checklist items with `body`, `checked`, `isChild`, `order`, `id` |
| `images` | `List<FileAttachment>` | Preserved attachment metadata (FR-006; binaries not synced in v1) |
| `files` | `List<FileAttachment>` | Preserved attachment metadata (FR-006) |
| `audios` | `List<Audio>` | Preserved attachment metadata (FR-006) |
| `reminders` | `List<Reminder>` | Reminder timestamps and repetition rules |
| `viewMode` | `NoteViewMode` | `EDIT` or `READ_ONLY` |
| `isPinnedToStatus` | `Boolean` | Android status-bar pin state (preserved across Desktop edits) |

### 3.4 `RemoteLabelCatalog` (`<remoteBasePath>/labels.json`)

| Field | Type | Description |
| :--- | :--- | :--- |
| `schemaVersion` | `Int` | Currently `1`. |
| `revision` | `Long` | Monotonic revision counter for label catalog. |
| `updatedAt` | `Long` | Epoch millis of last catalog update. |
| `labels` | `List<SyncedLabelEntry>` | All active labels (`syncId`, `value`, `order`, `updatedAt`). |
| `deletedLabels` | `List<DeletedLabelEntry>` | Tombstoned labels (`syncId`, `value`, `deletedAt`). |

---

## 4. State Transitions

### 4.1 `SyncStatus` State Machine

```text
[Disabled] ──(configure & enable)──► [Idle(lastSync)]
                                        │
            ┌───────────────────────────┼───────────────────────────┐
            ▼                           ▼                           ▼
       (manual / auto trigger)    (no network)                (disable/disconnect)
            │                           │                           │
            ▼                           ▼                           ▼
     [Syncing(phase,              [Offline(lastSync,           [Disabled]
       completed, total)]           pendingCount)]
            │
      ┌─────┴──────────┐
      ▼                ▼
  (success)        (failure)
      │                │
      ▼                ▼
[Idle(now,       [Error(SyncError,
  conflicts)]      lastSync)]
```

### 4.2 Per-Note Three-Way Sync Decision Matrix

| Local State | Remote State (vs `lastSyncedEtag`) | Action |
| :--- | :--- | :--- |
| Unmapped (new local) | Not on server | Assign `syncId`, `PUT` with `If-None-Match: *`, insert `NoteSyncState`. |
| Unmapped (new local) | Exists on server (unmapped locally) | If exact canonical content match -> bind local note to remote `syncId`; otherwise keep both (download remote as new local note + upload local under new `syncId`). |
| Unchanged (`hash == lastSyncedHash`) | Unchanged (`etag == lastSyncedEtag`) | No-op (0 network transfer). |
| Dirty (`hash != lastSyncedHash`) | Unchanged (`etag == lastSyncedEtag`) | `PUT` with `If-Match: lastSyncedEtag`, `revision + 1`; update `NoteSyncState`. |
| Unchanged (`hash == lastSyncedHash`) | Updated (`etag != lastSyncedEtag`, `deleted=false`) | `GET` remote note, update local `BaseNote` + `NoteSyncState` in transaction. |
| Unchanged (`hash == lastSyncedHash`) | Tombstoned (`deleted=true`) | Permanently delete local `BaseNote`; mark `NoteSyncState.isDeleted = true`. |
| Permanently deleted locally | Unchanged (`etag == lastSyncedEtag`) | `PUT` tombstone (`deleted=true, revision + 1`) with `If-Match`; mark `pendingTombstoneUpload = false`. |
| Permanently deleted locally | Updated remotely (`etag != lastSyncedEtag`, `deleted=false`) | Preserve remote newer edit (FR-011): re-insert local `BaseNote` from remote and clear deletion state. |
| Dirty (`hash != lastSyncedHash`) | Tombstoned (`deleted=true`) | Preserve local unsynced edit (FR-011): `PUT` local note with `deleted=false, revision = remote.revision + 1`. |
| Dirty (`hash != lastSyncedHash`) | Updated remotely (`etag != lastSyncedEtag`, `deleted=false`) | **Conflict (FR-010)**: If canonical hashes equal -> converge without copy. Else keep newer `modifiedTimestamp` under `syncId` (`revision = max + 1`) and create new local note + new `syncId` for competing version titled `"<Title> (Conflict <timestamp>)"`. |
