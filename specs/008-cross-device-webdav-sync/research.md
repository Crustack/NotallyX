# Research & Technical Decisions: Cross-Device Synchronization (Android & Desktop via WebDAV)

**Feature**: `008-cross-device-webdav-sync`
**Date**: 2026-12-10
**Spec**: [spec.md](./spec.md)

This document resolves all technical unknowns for implementing per-note two-way WebDAV synchronization across NotallyX Android (`:app`) and Desktop (`:desktopApp`) sharing core logic in `:shared` and UI in `:composeApp`.

---

## 1. WebDAV HTTP Transport & XML Parsing in KMP (`:shared`)

- **Decision**: Use **OkHttp 5.x** (`com.squareup.okhttp3:okhttp:5.5.1`) wrapped behind a `WebDavClient` interface in `:shared/commonMain`, and parse WebDAV `207 Multi-Status` XML responses using **Jsoup's XML parser** (`org.jsoup.parser.Parser.xmlParser()`), which is already a dependency of `:shared/commonMain`.
- **Rationale**:
  - `:shared` targets Android JVM (minSdk 24, JVM 17) and Desktop JVM (`jvm("desktop")`, JVM 17). OkHttp 5.x ships Gradle Module Metadata supporting both Android and JVM targets seamlessly with zero Kotlin 2.4.20 ABI coupling issues.
  - Android's built-in `HttpURLConnection` rejects non-standard WebDAV HTTP verbs (`PROPFIND`, `MKCOL`, `MOVE`) with `ProtocolException` on older APIs. OkHttp natively supports arbitrary HTTP methods (`PROPFIND`, `MKCOL`, `MOVE`, `PUT`, `GET`, `DELETE`, `HEAD`, `OPTIONS`), Basic and Digest authentication (via `Authenticator`), `ETag` / `If-Match` / `If-None-Match` conditional headers, fixed `Content-Length` uploads (preventing silent truncated writes), and TLS 1.2/1.3.
  - Jsoup (`1.23.2`) is already in `shared/commonMain`; `Parser.xmlParser()` handles real-world WebDAV XML namespace variations (`D:response`, `d:response`, default `xmlns="DAV:"`, Nextcloud/ownCloud/SabreDAV/Apache `mod_dav`/Nginx/Synology quirks) without pulling an additional XML library.
  - Abstracting behind `WebDavClient` enables fast, deterministic pure-Kotlin `FakeWebDavClient` unit tests in `:shared/commonTest` plus real HTTP protocol tests with `mockwebserver3` in JVM/host tests.
- **Alternatives Considered**:
  - **Ktor Client (`ktor-client-core` + `ktor-client-okhttp`)**: Higher dependency footprint and stricter Kotlin/coroutines version coupling for a module that only targets Android + Desktop JVM.
  - **Sardine / sardine-android**: Unmaintained / forks diverge between JVM and Android (depends on legacy Apache HttpClient or Android-only wrappers).
  - **JDK `java.net.http.HttpClient`**: Unavailable on Android (minSdk 24).

---

## 2. Remote WebDAV File Layout & Incremental Concurrency Protocol

- **Decision**: Store one file per note (or deletion tombstone) keyed by a stable UUID `syncId`, plus a `manifest.json` and `labels.json` inside a user-selected WebDAV folder:
  ```text
  <remoteBasePath>/
  ├── manifest.json            # Plaintext metadata: formatVersion, encryptionMode, kdfSalt, kdfIterations, keyVerifier
  ├── labels.json              # Label catalog (encrypted envelope if E2EE enabled)
  └── notes/
      └── <syncId>.json        # Single synced note OR tombstone (encrypted envelope if E2EE enabled)
  ```
- **Rationale**:
  - **Zero monolithic DB corruption**: Each device keeps its own private Room 3 SQLite database locally; the SQLite file is never shared over WebDAV (satisfies FR-004).
  - **Fast incremental sync (SC-006)**: A single `PROPFIND Depth: 1` on `notes/` returns all `<syncId>.json` entries with their server `ETag`s. Comparing remote `ETag` against locally recorded `lastSyncedEtag` identifies *only* notes modified remotely without downloading unchanged notes. For a 500-note library with 1 edit, only 1 `PROPFIND` + 1 `PUT` (or `GET`) is needed (<5s).
  - **Clock-skew-resistant optimistic concurrency**: Updates use HTTP `PUT` with `If-Match: <lastSyncedEtag>` (and `If-None-Match: *` for brand-new notes). If another device updated the note concurrently, the server responds with `412 Precondition Failed`, triggering immediate re-fetch and conflict resolution regardless of device clock skew. For WebDAV servers that ignore `If-Match`, the sync engine also compares the `ETag` observed during `PROPFIND` before pushing.
  - **Unified tombstone discovery**: Storing a permanent deletion as a small JSON tombstone document at `notes/<syncId>.json` (`"deleted": true`) means `PROPFIND notes/` discovers updates and deletions in the same request, and offline devices syncing later accurately delete the note locally without resurrecting it (FR-009).
  - **Atomic writes (FR-018)**: Payloads are serialized to an exact in-memory byte array and uploaded with a known `Content-Length` (non-chunked). Standard WebDAV servers reject truncated uploads before replacing the target file. Local DB updates for each downloaded note + its `NoteSyncState` execute inside a single Room `@Transaction`.
- **Alternatives Considered**:
  - **Syncing raw SQLite database file**: Unsafe over WebDAV, mandatory locking conflicts on Windows, single-file binary conflicts lose entire sessions of edits.
  - **Syncing ZIP backups**: Re-uploads entire library on every edit, append-only import duplicates edited notes, deletions never propagate.
  - **Append-only operation log / CRDT**: Significantly higher complexity for single-user notes without improving user-visible behavior over per-note files + conflict copies.

---

## 3. Local Change Tracking & Room 3 Schema Migration (v11 → v12)

- **Decision**: Keep `BaseNote` and `Label` entity constructors unchanged; add two dedicated Room 3 metadata tables in `Migration12` (`NotallyDatabase.DATABASE_VERSION = 12`):
  1. `NoteSyncState` (`syncId`, `noteId`, `lastSyncedHash`, `lastSyncedEtag`, `lastSyncedRevision`, `lastSyncedModifiedAt`, `isDeletedLocally`, `deletedAt`)
  2. `LabelSyncState` (`syncId`, `labelValue`, `lastSyncedHash`, `lastSyncedOrder`, `isDeletedLocally`, `deletedAt`)
  Plus a lightweight `SyncMetadata` table (or key-value row) for `labelsEtag`, `labelsRevision`, and `deviceId`.
  Local dirty detection uses **canonical SHA-256 content hashing** of each `BaseNote`'s synced fields compared against `NoteSyncState.lastSyncedHash`.
- **Rationale**:
  - Auditing `BaseNoteDao.kt` revealed that several existing mutation methods (`move(ids, folder)`, `updateColor`, `updatePinned`, `updateLabels`, `updateItems`, `updateReminders`, widget `updateChecked`) do **not** update `modifiedTimestamp`. Relying on `modifiedTimestamp` or manually setting a dirty flag in every UI/DAO callsite would miss edits from widgets, bulk actions, or Desktop routes.
  - Comparing `sha256(canonicalNotePayload(note))` against `lastSyncedHash` guarantees **100% detection of every local change** across Android UI, Desktop UI, Glance widgets, and background workers, while keeping `BaseNote` untouched (zero breaking changes to existing tests, importers, or DAOs).
  - Permanent local deletions are automatically detected when a `NoteSyncState` row references a `noteId` that no longer exists in `BaseNote` (whether deleted via UI, "Empty Bin", or `AutoRemoveDeletedNotesWorker`).
  - A Room `InvalidationTracker.Observer` on `["BaseNote", "Label"]` (suppressed during remote-apply transactions via an internal guard flag) triggers debounced auto-sync automatically whenever any local write occurs.
  - `Migration(11, 12)` only creates new tables (`CREATE TABLE IF NOT EXISTS ...`) and indices — 100% non-destructive per Constitution Principle III, with KSP schema export to `shared/schemas/com.philkes.notallyx.core.database.NotallyDatabase/12.json`.
- **Alternatives Considered**:
  - **Adding `syncId`, `dirty`, `revision` columns directly to `BaseNote`**: Requires updating every `BaseNote(...)` constructor call across the entire codebase and tests, and still risks missed `dirty = 1` flags in partial `@Query("UPDATE ...")` DAO methods.
  - **SQLite AFTER INSERT/UPDATE/DELETE triggers**: Harder to test/maintain across Room 3 migrations and still fires during remote-apply writes unless suppressed with temp session state.

---

## 4. Note-to-Note Link Remapping & Attachment Reference Preservation

- **Decision**:
  - **Note links (FR-008)**: Before uploading a batch of notes, ensure every local `BaseNote` referenced by a `note://<localId>/<type>` span has a `NoteSyncState.syncId` assigned. In the remote payload, rewrite `note://<localId>/<type>` to `notallyx-sync://<targetSyncId>/<type>`. On download, perform a two-pass apply: (1) upsert all remote notes and record `syncId -> localNoteId`, then (2) rewrite `notallyx-sync://<targetSyncId>/<type>` back to `note://<localTargetId>/<type>` in spans.
  - **Attachment references (FR-006)**: Include `images: List<FileAttachment>`, `files: List<FileAttachment>`, and `audios: List<Audio>` metadata in the synced note JSON payload, while deferring binary file upload/download to a future feature. Because `EditNoteRoute` and `EditListRoute` on Desktop use `existingNote?.copy(...)`, editing text/checklists on Desktop preserves all Android attachment references intact on round-trip.
  - **Initial sync deduplication**: When an unmapped local note (no `NoteSyncState`) matches an incoming remote note's canonical content hash (`title`, `type`, `body`, `spans`, `items`, `folder`, `labels`), bind the existing local note to the remote `syncId` instead of inserting a duplicate.
- **Rationale**: Local Room `BaseNote.id` auto-increment values differ between Android and Desktop; remapping via `syncId` guarantees cross-device note links stay valid without requiring synchronized integer IDs.

---

## 5. Optional Client-Side End-to-End Encryption (FR-007 — Option A)

- **Decision**: Implement `SyncCrypto` in `:shared/commonMain` using standard JVM `javax.crypto` primitives available identically on Android API 24+ and Desktop JVM 17:
  - **KDF**: RFC 2898 **PBKDF2-HMAC-SHA256** implemented directly over `Mac.getInstance("HmacSHA256")` (210,000 iterations, random 32-byte salt stored in `manifest.json`).
  - **Cipher**: **AES-256-GCM** (`Cipher.getInstance("AES/GCM/NoPadding")`), 256-bit derived key, random 12-byte IV per encryption, 128-bit authentication tag, with AAD bound to the record's logical path (e.g., `"notes/<syncId>.json"` or `"labels.json"`) to prevent ciphertext substitution attacks.
  - **Passphrase Verification**: `manifest.json` stores `encryptionMode` (`NONE` | `E2EE_AES256_GCM_PBKDF2_SHA256`), `kdfSalt`, `kdfIterations`, and `keyVerifier` (AES-256-GCM ciphertext of `"notallyx-sync-v1-ok"` with AAD `"manifest-verifier"`).
  - **Execution Dispatcher**: Key derivation and encryption/decryption run strictly on `Dispatchers.Default` (CPU-bound), with the derived 32-byte key cached in memory for the session (cleared on disconnect/passphrase change) so incremental syncs don't re-run 210,000 KDF iterations on every edit.
- **Rationale**:
  - `SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")` was only added in Android API 26, whereas `minSdk = 24`. Implementing PBKDF2-HMAC-SHA256 over `Mac.getInstance("HmacSHA256")` (~25 lines of audited RFC 2898 code) guarantees 100% deterministic binary parity from Android API 24 through 37 and Desktop Windows/macOS/Linux without native dependencies.
  - `manifest.json` verifier immediately catches wrong/missing passphrases or encrypted-vs-unencrypted mode mismatches *before* any note is downloaded or uploaded.
- **Alternatives Considered**:
  - **Argon2id (libsodium/lazysodium)**: Requires native `.so`/`.dll`/`.dylib` binaries across Android ABIs + Windows/macOS/Linux desktop packaging.
  - **Google Tink for remote sync files**: Tink's `tink-android` is Android-only in `shared/androidMain`, and Tink does not provide password-based key derivation (PBKDF2/scrypt) natively for cross-device passphrase recovery.

---

## 6. Secure Credential Storage on Android & Desktop (FR-003)

- **Decision**:
  - Extend `SecurePreferences` in `shared/src/commonMain/.../SecurePreferences.kt` with `syncPassword: String = ""` and `syncPassphrase: String = ""`.
  - Keep non-secret sync configuration (`SyncConfig`: `serverUrl`, `remoteBasePath`, `username`, `enabled`, `autoSyncEnabled`, `syncIntervalMinutes`, `allowInsecureHttp`, `encryptionEnabled`, `lastSyncTimestamp`, `lastSyncError`, `lastConflictCount`) in a shared `SyncConfigStore` backed by DataStore in `:shared/commonMain` (separate file `notallyx_sync_config.json` in `PathProvider.getPreferencesDirectory()`, never exported by `DesktopPreferencesStore.exportToJson()` or Android preference exports).
  - On **Android**, continue using existing `AndroidSecurePreferencesStore` (Google Tink AEAD + Android Keystore).
  - On **Desktop**, add `DesktopSecurePreferencesStore` in `shared/src/desktopMain` implementing `SecurePreferencesStore` using `DataStoreFactory` with an AES-256-GCM encrypting `Serializer<SecurePreferences>` backed by a 256-bit key stored in `PathProvider.getPreferencesDirectory()` with owner-only file permissions (`PosixFilePermission.OWNER_READ`/`OWNER_WRITE` on Linux/macOS; user-private `%APPDATA%` directory on Windows).
- **Rationale**: Reuses the existing `SecurePreferencesStore` contract in `:shared/commonMain`, keeps secrets completely isolated from plain-text preference exports and logs on both platforms, and adds zero Android dependencies to Desktop.

---

## 7. Conflict Resolution Policy (FR-010 & FR-011 — Option A)

- **Decision**:
  - **Same-note concurrent edit conflict**: When both local (`currentHash != lastSyncedHash`) and remote (`remoteEtag != lastSyncedEtag`) changed since the last sync and their canonical hashes differ:
    1. Compare `localEffectiveModifiedAt` vs `remote.modifiedTimestamp` (falling back to remote win on exact tie for determinism).
    2. Keep the newer version under the original `syncId` with `revision = max(localRevision, remoteRevision) + 1`.
    3. Save the competing version as a brand-new local note (`id = 0`) with a fresh `syncId`, titled `"<Original Title> (Conflict <YYYY-MM-DD HH:mm>)"` (localized via `Res.string.sync_conflict_suffix`), preserving all body, spans, checklist items, folder, color, and labels.
    4. Upload both the updated primary note and the new conflict copy, and surface a non-blocking conflict count notice in `SyncStatus`.
  - **Delete vs. Edit conflict (FR-011)**:
    - If remote is a tombstone (`deleted = true`) and local has unsynced edits -> keep local edit, re-upload with `revision = remote.revision + 1` (resurrects note safely so unsynced user edits are never destroyed).
    - If local was permanently deleted and remote has a newer non-deleted edit -> download and restore the remote edited version locally (preserving the other device's newer unsynced edit).
- **Rationale**: Strictly enforces Constitution Principle III (zero data loss) while remaining completely non-blocking during background sync.

---

## 8. Android Permissions, Cleartext LAN Policy & Background Scheduling

- **Decision**:
  - **Android Manifest**: Add `<uses-permission android:name="android.permission.INTERNET" />` and remove `tools:node="remove"` from `android.permission.ACCESS_NETWORK_STATE` in `app/src/main/AndroidManifest.xml`.
  - **HTTPS-by-default with explicit HTTP LAN opt-in (FR-016)**:
    - `WebDavClient` strictly rejects `http://` URLs unless `config.allowInsecureHttp == true` (set only after the user explicitly confirms the security warning dialog in `SyncSettingsScreen`).
    - On Android, add `res/xml/network_security_config.xml` referenced via `android:networkSecurityConfig="@xml/network_security_config"` permitting cleartext only so user-confirmed LAN `http://` WebDAV URLs (e.g., `http://192.168.1.10:8080/dav`) can connect, while the application itself enforces HTTPS-only for all URLs unless explicitly opted in.
  - **Lifecycle & Periodic Scheduling (FR-014)**:
    - Shared `SyncCoordinator` (singleton in Koin on both Android and Desktop) owns a `Mutex`, exposes `StateFlow<SyncStatus>`, observes Room `InvalidationTracker` for 5-second debounced auto-sync after local edits, and exposes `syncNow()` and `onAppForegrounded()`.
    - **Android**: `NotallyXApplication` invokes `syncCoordinator.onAppForegrounded()` on foreground transitions and schedules periodic background sync via WorkManager (`SyncWorker` with `NetworkType.CONNECTED` constraint and user-selected interval: 15 min, 30 min, 1 hr, 6 hr, or manual-only). After applying remote notes containing reminders, Android invokes `ReminderScheduler.rescheduleAll(...)`.
    - **Desktop**: `Main.kt` invokes `syncCoordinator.onAppForegrounded()` on launch and `WindowFocusListener.windowGainedFocus`, runs a coroutine ticker while open for periodic sync, and cancels cleanly in `DesktopAppLifecycle.shutdown()`.
- **Rationale**: Keeps all sync orchestration logic shared in `:shared/commonMain` with only thin platform lifecycle/scheduler bindings in `:app` and `:desktopApp`.

---

## 9. Shared Compose MVI UI Architecture (`:composeApp`)

- **Decision**: Implement Synchronization settings using the Constitution-mandated **4-File Feature Quad** in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/`:
  - `SyncSettingsModel.kt` (`SyncSettingsUiState`, `SyncSettingsAction`, `SyncSettingsSideEffect`, `SyncSettingsDialogState`)
  - `SyncSettingsStateHolder.kt` / `SyncSettingsViewModel.kt` (KMP-compatible ViewModel/controller operating on `SyncCoordinator`, `SyncConfigStore`, and `SecurePreferencesStore`)
  - `SyncSettingsScreen.kt` (stateless Compose Material 3 UI with Light/Dark `@Preview`, using Compose Multiplatform `Res.string.*`)
  - `SyncSettingsRoute.kt` (stateful coordinator collecting `StateFlow` + `SideEffect` channel)
  Add `@Serializable @SerialName("SyncSettings") data object SyncSettings : NotallyNavKey` and wire entry points from Settings ("Synchronization") in both `NotallyApp.kt` (Android) and `DesktopNavDisplay.kt` (Desktop), plus a compact sync status indicator / quick "Sync Now" item in Settings and optionally the navigation drawer when sync is enabled.
- **Rationale**: Ensures 100% UI parity between Android and Desktop with zero duplicated screens and full compliance with Constitution Principles I and II.
