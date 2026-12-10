---

description: "Actionable, dependency-ordered task list for Cross-Device Synchronization (Android & Desktop via WebDAV)"
---

# Tasks: Cross-Device Synchronization (Android & Desktop via WebDAV)

**Input**: Design documents from `/specs/008-cross-device-webdav-sync/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [webdav-protocol.md](./contracts/webdav-protocol.md), [sync-engine-api.md](./contracts/sync-engine-api.md), [quickstart.md](./quickstart.md)

**Tests**: Included per NotallyX Constitution Principle VI (Comprehensive Multi-Layer Testing across `:shared/commonTest`, `:composeApp/commonTest`, `:desktopApp/desktopTest`, and `:app/src/test`).

**Organization**: Tasks are grouped by user story (in priority order P1 → P2 → P3) so each story is an independently testable increment.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story label (`[US1]`–`[US5]`) for user story phases only
- Every task includes exact repository file path(s)

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Dependency declarations, Android network permissions/config, and localized UI strings required before foundational work.

- [ ] T001 Add OkHttp 5 (`okhttp = "5.5.1"`, `com.squareup.okhttp3:okhttp`, `com.squareup.okhttp3:mockwebserver3`) to `gradle/libs.versions.toml` and wire `okhttp` into `commonMain` and `mockwebserver3` into `commonTest`/`desktopTest`/`androidHostTest` in `shared/build.gradle.kts`
- [ ] T002 [P] Add `<uses-permission android:name="android.permission.INTERNET" />`, remove `tools:node="remove"` from `ACCESS_NETWORK_STATE`, and reference `android:networkSecurityConfig="@xml/network_security_config"` in `app/src/main/AndroidManifest.xml`, creating `app/src/main/res/xml/network_security_config.xml`
- [ ] T003 [P] Add localized Synchronization UI strings (settings labels, connection test feedback, optional E2EE passphrase prompts, insecure HTTP warning, sync status labels, error messages, conflict copy suffix, disconnect confirmation) to `composeApp/src/commonMain/composeResources/values/strings.xml` and `shared/src/androidMain/res/values/strings.xml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Non-destructive Room 3 v11 → v12 sync metadata persistence, secure credential storage on Android & Desktop, sync configuration store, optional E2EE crypto primitives, WebDAV HTTP transport & XML parser, and test fakes.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [ ] T004 [P] Create Room `@Entity` `NoteSyncState` (`syncId: String` `@PrimaryKey`, `noteId: Long?` with `Index(unique = true)`, `lastSyncedHash: String = ""`, `lastSyncedEtag: String?`, `lastSyncedRevision: Long = 0`, `lastSyncedModifiedAt: Long = 0`, `isDeleted: Boolean = false`, `deletedAt: Long?`, `pendingTombstoneUpload: Boolean = false`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/data/NoteSyncState.kt`
- [ ] T005 [P] Create Room `@Entity` `LabelSyncState` (`syncId: String` `@PrimaryKey`, `labelValue: String?` with `Index(unique = true)`, `lastSyncedValue: String`, `lastSyncedOrder: Int = 0`, `isDeleted: Boolean = false`, `deletedAt: Long?`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/data/LabelSyncState.kt` and `SyncMetadata` (`key: String` `@PrimaryKey`, `value: String`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/data/SyncMetadata.kt`
- [ ] T006 Create `SyncDao` (`@Dao`) with lookup, upsert, batch mapping, deletion-tombstone transition, and `SyncMetadata` key-value queries in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/data/SyncDao.kt`
- [ ] T007 Add non-destructive `Migration12` (`11 -> 12` creating `NoteSyncState`, `LabelSyncState`, `SyncMetadata` and unique indices) in `shared/src/commonMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabaseMigrations.kt`, bump `DATABASE_VERSION = 12` and register entities + `getSyncDao()` across `shared/src/commonMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabase.kt`, `shared/src/androidMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabase.kt`, and `shared/src/desktopMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabase.kt`, and regenerate KSP schema `shared/schemas/com.philkes.notallyx.core.database.NotallyDatabase/12.json`
- [ ] T008 [P] Extend `SecurePreferences` with `syncPassword: String = ""` and `syncPassphrase: String = ""` in `shared/src/commonMain/kotlin/com/philkes/notallyx/core/preference/model/SecurePreferences.kt` and implement AES-256-GCM encrypted `DesktopSecurePreferencesStore` (owner-only keyfile permissions in `PathProvider.getPreferencesDirectory()`) in `shared/src/desktopMain/kotlin/com/philkes/notallyx/core/preference/DesktopSecurePreferencesStore.kt`
- [ ] T009 [P] Create `SyncConfig` (`enabled = false`, `serverUrl = ""`, `remoteBasePath = "/NotallyX"`, `username = ""`, `allowInsecureHttp = false`, `encryptionEnabled = false`, `autoSyncEnabled = true`, `syncIntervalMinutes = 30` constrained to `{0, 15, 30, 60, 360}`, `lastSyncTimestamp: Long? = null`, `lastSyncError: String? = null`, `lastConflictCount = 0`) and DataStore-backed `SyncConfigStore` (`notallyx_sync_config.json`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncConfig.kt`
- [ ] T010 [P] Create `SyncStatus`, `SyncPhase`, `SyncError`, and `SyncSummary` models in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncStatus.kt` and `SyncBackgroundScheduler` contract in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncBackgroundScheduler.kt`
- [ ] T011 [P] Create `@Serializable` remote WebDAV models (`RemoteManifest`, `EncryptionMode`, `EncryptedEnvelope`, `RemoteNoteRecord`, `SyncedNotePayload`, `RemoteLabelCatalog`, `SyncedLabelEntry`, `DeletedLabelEntry`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/engine/RemoteSyncModels.kt`
- [ ] T012 [P] Implement `SyncCrypto` (pure-JVM RFC 2898 PBKDF2-HMAC-SHA256 over `HmacSHA256` with `210_000` iterations and random 32-byte salt, AES-256-GCM with random 12-byte IV, 128-bit tag, and path-bound AAD, `manifest-verifier` sentinel creation/verification, executing on `Dispatchers.Default`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/crypto/SyncCrypto.kt`
- [ ] T013 [P] Create `WebDavClient` interface/models in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/webdav/WebDavClient.kt` and `WebDavXmlParser` (Jsoup XML parser handling `D:`/`d:`/default `DAV:` namespaces for `207 Multi-Status` `PROPFIND` responses) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/webdav/WebDavXmlParser.kt`
- [ ] T014 Implement `OkHttpWebDavClient` (URL/basePath normalization rejecting `..`, HTTPS-by-default rejecting `http://` unless `allowInsecureHttp == true`, Basic + Digest auth with credential redaction, `PROPFIND`, `MKCOL`, `GET`, fixed `Content-Length` `PUT` with `If-Match`/`If-None-Match`, `HEAD`, `DELETE`, and full HTTP status → `SyncError` mapping) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/webdav/OkHttpWebDavClient.kt`
- [ ] T015 [P] Create in-memory `FakeWebDavClient` (supporting collections, ETag generation, `If-Match`/`If-None-Match` `412` simulation, offline and error injection) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/FakeWebDavClient.kt`
- [ ] T016 [P] Add foundational tests: v11 → v12 migration test in `shared/src/commonTest/kotlin/com/philkes/notallyx/core/database/NotallyDatabaseMigrationsCommonTest.kt`, `SyncCryptoTest` in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SyncCryptoTest.kt`, and `OkHttpWebDavClientTest` (using `MockWebServer`) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/OkHttpWebDavClientTest.kt`

**Checkpoint**: Room v12 schema, secure credentials, E2EE crypto, and WebDAV transport are verified on both Desktop JVM and Android Host JVM. User story work can now begin.

---

## Phase 3: User Story 1 - Connect Android and Desktop to WebDAV and Perform Initial Sync (Priority: P1) 🎯 MVP

**Goal**: Enable a single user to configure the same WebDAV server (with optional E2EE passphrase) on both Android and Desktop, verify connection and write access, and complete an initial non-destructive sync merging both devices' existing notes and labels with zero data loss and zero network activity while disabled.

**Independent Test**: Configure the same WebDAV target on Android (with Notes A & B) and Desktop (with Note C), test connection (valid, invalid, insecure HTTP confirmation), complete initial sync on both devices (both plaintext and E2EE modes), and confirm both devices contain Notes A, B, and C with zero network calls before sync is enabled.

### Implementation for User Story 1

- [ ] T017 [P] [US1] Implement `NoteSyncSerializer` (converting `BaseNote` ↔ `SyncedNotePayload`, deterministic canonical SHA-256 hashing, initial-sync exact-content deduplication hash, preserving `images`/`files`/`audios` references untouched per FR-006) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/engine/NoteSyncSerializer.kt`
- [ ] T018 [US1] Implement `SyncEngine` manifest handshake (`GET`/`PUT` `manifest.json` with `If-None-Match: *`, E2EE key derivation/session caching, `PassphraseRequired`/`InvalidPassphrase`/`EncryptionModeMismatch` guards) and initial upload/download/deduplicating merge flow in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/engine/SyncEngine.kt`
- [ ] T019 [US1] Implement `SyncCoordinator` (`Mutex`-serialized execution, `testConnection`, `saveConfiguration`, `syncNow`, strict zero-network guard when `config.enabled == false`, secret storage via `SecurePreferencesStore`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncCoordinator.kt`
- [ ] T020 [P] [US1] Add `@Serializable @SerialName("SyncSettings") data object SyncSettings : NotallyNavKey` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/navigation/NotallyNavKey.kt` and add the Synchronization settings entry row and navigation action in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsModel.kt`, `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsScreen.kt`, and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsRoute.kt`
- [ ] T021 [P] [US1] Create `SyncSettingsModel.kt` (4-File Quad: `SyncSettingsUiState`, `SyncSettingsAction`, `SyncSettingsSideEffect`, `SyncSettingsDialogState` including `ConfirmInsecureHttp` and `EnterPassphrase`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsModel.kt`
- [ ] T022 [US1] Implement `SyncSettingsViewModel.kt` (4-File Quad state holder coordinating `SyncCoordinator`, `SyncConfigStore`, and `SecurePreferencesStore` for connection testing, HTTP opt-in confirmation, E2EE passphrase setup/mismatch retry, and save/sync actions) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsViewModel.kt`
- [ ] T023 [US1] Implement stateless `SyncSettingsScreen.kt` (Material 3 WebDAV URL/path/username/masked password form, optional E2EE toggle & passphrase input, Test Connection button, Save & Enable, Sync Now, HTTP confirmation & passphrase mismatch dialogs, Light/Dark `@Preview`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreen.kt` and stateful `SyncSettingsRoute.kt` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsRoute.kt`
- [ ] T024 [P] [US1] Wire Android Koin DI bindings (`OkHttpWebDavClient`, `SyncCrypto`, `SyncConfigStore`, `SyncEngine`, `SyncCoordinator`, `SyncSettingsViewModel`) and `NotallyNavKey.SyncSettings` navigation entry in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/di/ComposeFeatureModule.kt`, `app/src/main/java/com/philkes/notallyx/di/AppModule.kt`, and `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/main/NotallyApp.kt`
- [ ] T025 [P] [US1] Wire Desktop Koin DI bindings (`DesktopSecurePreferencesStore`, `OkHttpWebDavClient`, `SyncCrypto`, `SyncConfigStore`, `SyncEngine`, `SyncCoordinator`, `SyncSettingsViewModel`) and `NotallyNavKey.SyncSettings` navigation entry in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt` and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`

### Tests for User Story 1

- [ ] T026 [P] [US1] Write initial-sync unit tests in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SyncEngineInitialSyncTest.kt` (two-device merge without data loss, exact-content deduplication, E2EE manifest handshake & wrong-passphrase/mode-mismatch rejection, zero network calls when disabled) and cross-platform Compose UI tests in `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreenTest.kt`

**Checkpoint**: MVP ready — Android and Desktop can connect to WebDAV (plaintext or E2EE), test credentials, and perform initial non-destructive merge.

---

## Phase 4: User Story 2 - Ongoing Two-Way Synchronization of Note Edits, Organization, and Deletions (Priority: P1)

**Goal**: Propagate ongoing incremental creates, edits (text, rich formatting, checklists, colors, pins, folders, reminders), cross-device note-to-note links, label additions/renames/reorders/deletions, and permanent deletions (via tombstones) bidirectionally between Android and Desktop while rescheduling Android reminders after sync.

**Independent Test**: Perform edits to formatted text, checklists, colors, pins, folders, labels (create/rename/delete), note-to-note links, reminders, and permanent deletions on Device A, sync to Device B to verify exact parity and incremental-only transfers, then repeat in reverse from Device B to Device A.

### Implementation for User Story 2

- [ ] T027 [P] [US2] Add bidirectional note-to-note link remapping (`note://<localId>/<type>` ↔ `notallyx-sync://<targetSyncId>/<type>`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/engine/NoteSyncSerializer.kt`
- [ ] T028 [P] [US2] Implement `LabelSyncMerger` (merging `RemoteLabelCatalog` with local `Label` and `LabelSyncState`, handling additions, renames updating affected notes, ordering, and label deletion tombstones) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/engine/LabelSyncMerger.kt`
- [ ] T029 [US2] Extend `SyncEngine` with incremental `PROPFIND` ETag diffing (skipping unchanged notes), canonical-hash local dirty detection, permanent local deletion detection & remote tombstone upload (`deleted = true`), remote tombstone application (permanent local delete without resurrection), two-pass remote note-link remapping, and atomic per-note Room transactions in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/engine/SyncEngine.kt`
- [ ] T030 [US2] Wire post-sync `ReminderScheduler` rescheduling hook for synced notes containing reminders in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncCoordinator.kt` and `app/src/main/java/com/philkes/notallyx/di/AppModule.kt`

### Tests for User Story 2

- [ ] T031 [P] [US2] Write `NoteSyncSerializerTest` (rich-text spans, checklists, note-to-note link remapping, attachment reference preservation) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/NoteSyncSerializerTest.kt` and `SyncEngineTwoWayTest` (incremental ETag skipping, edits, archive/delete moves, permanent deletion tombstones, label renames/deletes, cross-device note links) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SyncEngineTwoWayTest.kt`

**Checkpoint**: Full two-way incremental sync of notes, links, labels, reminders, and permanent deletions works across Android and Desktop.

---

## Phase 5: User Story 3 - Automatic Synchronization & Clear Sync Status Visibility (Priority: P2)

**Goal**: Run synchronization automatically on app launch/resume/focus, 5-second debounced after local edits, and on a configurable periodic interval (WorkManager on Android, coroutine ticker on Desktop) while keeping local editing 100% offline-first and displaying clear live sync status and timestamps in UI.

**Independent Test**: Trigger local edits and app foreground/focus transitions; verify debounced auto-sync runs once without remote-apply echo loops, offline state transitions cleanly to `SyncStatus.Offline` without blocking local edits, periodic jobs schedule/cancel properly, and Sync Settings displays live phase/timestamp/error feedback.

### Implementation for User Story 3

- [ ] T032 [US3] Add Room `InvalidationTracker` observation on `["BaseNote", "Label"]` with remote-apply echo suppression, 5-second debounced auto-sync scheduling, `onAppForegrounded()`, and live `SyncPhase`/progress/offline `StateFlow<SyncStatus>` emissions in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncCoordinator.kt`
- [ ] T033 [P] [US3] Implement `SyncWorker` (`CoroutineWorker` executing `SyncCoordinator.syncNow()` with backoff) in `app/src/main/java/com/philkes/notallyx/feature/sync/SyncWorker.kt` and `AndroidSyncBackgroundScheduler` (`WorkManager` periodic sync with `NetworkType.CONNECTED` + `ConnectivityManager` check) in `app/src/main/java/com/philkes/notallyx/feature/sync/AndroidSyncBackgroundScheduler.kt`, wiring observer startup and foreground sync triggers in `app/src/main/java/com/philkes/notallyx/NotallyXApplication.kt` and `app/src/main/java/com/philkes/notallyx/di/AppModule.kt`
- [ ] T034 [P] [US3] Implement `DesktopSyncBackgroundScheduler` (cancellable coroutine periodic ticker) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/sync/DesktopSyncBackgroundScheduler.kt`, wiring launch sync, `WindowFocusListener.windowGainedFocus`, and clean cancellation on exit in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/Main.kt`, `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopAppLifecycle.kt`, and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt`
- [ ] T035 [US3] Add auto-sync toggle, interval selector dialog (`{0, 15, 30, 60, 360}` minutes), live sync status banner (Idle / Syncing with progress / Offline / Error + last synced timestamp) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreen.kt` and live status subtitle on the Synchronization row in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsScreen.kt`

### Tests for User Story 3

- [ ] T036 [P] [US3] Write `SyncCoordinatorAutoSyncTest` (debounce coalescing, echo suppression on remote apply, `Mutex` serialization, offline fallback) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SyncCoordinatorAutoSyncTest.kt` and `SyncWorkerTest` in `app/src/test/kotlin/com/philkes/notallyx/feature/sync/SyncWorkerTest.kt`

**Checkpoint**: Automatic launch/edit/periodic sync and transparent status UI operate seamlessly on both Android and Desktop.

---

## Phase 6: User Story 4 - Offline Edits & Concurrent Conflict Handling (Priority: P2)

**Goal**: Handle offline edits on both devices safely — merging non-conflicting notes cleanly, detecting same-note concurrent edits via ETag/`If-Match` `412` (immune to clock skew), preserving both versions via zero-data-loss conflict copies, preserving unsynced edits against remote deletions (FR-011), and surviving mid-sync network drops without corruption.

**Independent Test**: Take two devices offline, edit different notes on each, edit the same note differently on both, permanently delete a note on one while editing it on the other, and inject a mid-sync network drop; bring both online and verify 0 corrupted notes, 0 lost edits, clearly labeled conflict copy created, and dismissible conflict notice shown in sync status.

### Implementation for User Story 4

- [ ] T037 [US4] Implement three-way conflict detection, `412 Precondition Failed` re-fetch/retry loop (up to 3 attempts), identical-content convergence without duplicate copy, zero-data-loss conflict copy creation (keeping newer `modifiedTimestamp` under original `syncId` and creating a new local note + `syncId` titled `"<Title> (<conflict suffix> <YYYY-MM-DD HH:mm>)"`), and delete-vs-edit preservation in both directions in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/engine/SyncEngine.kt`
- [ ] T038 [US4] Persist and surface `lastConflictCount` notice and `DismissConflictNotice` action across `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncCoordinator.kt`, `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsViewModel.kt`, and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreen.kt`

### Tests for User Story 4

- [ ] T039 [P] [US4] Write `ConflictResolutionTest` (offline non-conflicting merge, concurrent same-note conflict copy, identical concurrent edits converging cleanly, clock-skew `412` recovery, delete-vs-edit both directions, mid-sync network drop resilience) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/ConflictResolutionTest.kt`

**Checkpoint**: Offline edits and concurrent conflicts resolve with zero data loss and zero corruption.

---

## Phase 7: User Story 5 - Manage Sync Settings, Credentials, and Safe Disconnection (Priority: P3)

**Goal**: Allow users to update WebDAV credentials/URL safely (validated before saving), pause/resume sync without losing local data, disconnect completely (clearing stored password, passphrase, and cached keys while preserving all local notes), and reconnect later without duplicating unchanged notes.

**Independent Test**: Update password, pause sync and verify local edits trigger zero network calls, disconnect and verify `SecurePreferences` secrets are cleared while all local notes remain intact, then reconnect to the same remote folder and verify clean reconciliation with zero duplicate notes.

### Implementation for User Story 5

- [ ] T040 [US5] Implement credential update validation, `setEnabled(Boolean)` pause/resume scheduling, and `disconnect()` (clearing `SyncConfigStore`, clearing `syncPassword`/`syncPassphrase` in `SecurePreferencesStore`, zeroing in-memory cached E2EE key, cancelling periodic sync, and preserving all local `BaseNote`/`Label` rows) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncCoordinator.kt`
- [ ] T041 [US5] Wire Pause/Enable toggle, credential update flow (preserving stored password/passphrase when fields remain unchanged), and `ConfirmDisconnect` dialog in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsViewModel.kt` and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreen.kt`

### Tests for User Story 5

- [ ] T042 [P] [US5] Write `SyncLifecycleAndDisconnectTest` (pause → zero network traffic, disconnect → secrets cleared & local notes preserved, reconnect → zero duplicates) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SyncLifecycleAndDisconnectTest.kt` and Desktop DI/credential/lifecycle integration tests in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopSyncIntegrationTest.kt`

**Checkpoint**: All 5 user stories are independently complete, tested, and verified on Android and Desktop.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Visual regression protection, security/redaction audit, user documentation, and full multi-module verification gates.

- [ ] T043 [P] Add Roborazzi screenshot tests for `SyncSettingsScreen` (unconfigured, connected/idle, syncing, error, conflict notice, light & dark modes) in `app/src/test/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreenshotTest.kt`
- [ ] T044 [P] Audit log/crash redaction and verify `DesktopPreferencesStore.exportToJson()` and Android preference exports never include `syncPassword`, `syncPassphrase`, or `notallyx_sync_config.json`, adding regression tests in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SyncSecurityRedactionTest.kt`
- [ ] T045 [P] Document cross-device WebDAV synchronization (Android + Desktop setup, optional E2EE, conflict copies, self-hosted HTTP LAN guidance) in `documentation/docs/features/sync.mdx` and update `documentation/docs/faq.md`
- [ ] T046 Run full quality gates and `specs/008-cross-device-webdav-sync/quickstart.md` verification (`./gradlew ktfmtFormat :shared:desktopTest :shared:testAndroidHostTest :composeApp:desktopTest :composeApp:testAndroidHostTest :desktopApp:verifyDesktopBuild :app:testDebugUnitTest`)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: Starts immediately (`T001`–`T003`).
- **Phase 2 (Foundational)**: Depends on Phase 1 (`T004`–`T016`) — **BLOCKS** all user stories.
- **Phase 3 (US1 — P1 MVP)**: Depends on Phase 2 (`T017`–`T026`).
- **Phase 4 (US2 — P1)**: Depends on US1 core engine (`T017`–`T019`); `T027` & `T028` can run in parallel as soon as Phase 2 finishes.
- **Phase 5 (US3 — P2)**: Depends on US1 `SyncCoordinator` (`T019`) & `SyncSettingsScreen` (`T023`).
- **Phase 6 (US4 — P2)**: Depends on US2 `SyncEngine` incremental sync (`T029`).
- **Phase 7 (US5 — P3)**: Depends on US1 `SyncCoordinator` (`T019`) & `SyncSettingsScreen` (`T023`); can run in parallel with US3/US4.
- **Phase 8 (Polish)**: Depends on completion of US1–US5.

### Parallel Execution Examples

#### Foundational (Phase 2)
```text
In parallel after T001–T003:
- T004 (NoteSyncState.kt)
- T005 (LabelSyncState.kt + SyncMetadata.kt)
- T008 (SecurePreferences.kt + DesktopSecurePreferencesStore.kt)
- T009 (SyncConfig.kt)
- T010 (SyncStatus.kt + SyncBackgroundScheduler.kt)
- T011 (RemoteSyncModels.kt)
- T012 (SyncCrypto.kt)
- T013 (WebDavClient.kt + WebDavXmlParser.kt)
- T015 (FakeWebDavClient.kt)
```

#### User Story 1 (Phase 3)
```text
In parallel:
- T017 (NoteSyncSerializer.kt)
- T020 (NotallyNavKey.kt + Settings entry)
- T021 (SyncSettingsModel.kt)
Then after T019 + T023:
- T024 (Android DI + NotallyApp wiring)
- T025 (Desktop DI + DesktopNavDisplay wiring)
- T026 (SyncEngineInitialSyncTest + SyncSettingsScreenTest)
```

#### User Story 3 (Phase 5)
```text
In parallel after T032:
- T033 (Android SyncWorker + AndroidSyncBackgroundScheduler + NotallyXApplication)
- T034 (Desktop DesktopSyncBackgroundScheduler + Main.kt + DesktopAppLifecycle)
- T035 (SyncSettingsScreen + SettingsScreen status UI)
```

---

## Implementation Strategy

### MVP First (User Story 1 + User Story 2 — Both P1)
1. Complete **Phase 1 (Setup)** and **Phase 2 (Foundational)**.
2. Complete **Phase 3 (US1)** → validate WebDAV connection test, optional E2EE handshake, and initial non-destructive merge across Android and Desktop.
3. Complete **Phase 4 (US2)** → validate incremental two-way edits, note links, labels, reminders, and permanent deletion tombstones.
4. **Stop & Validate** P1 end-to-end against a local WebDAV server (per `quickstart.md` Scenarios A & B).

### Incremental Delivery (P2 & P3)
5. Add **Phase 5 (US3)** → automatic launch/edit/periodic syncing & rich status UI.
6. Add **Phase 6 (US4)** → offline concurrent conflict copies & delete-vs-edit resilience.
7. Add **Phase 7 (US5)** → credential updates, pause/resume, and safe disconnect.
8. Finish **Phase 8 (Polish)** → Roborazzi screenshots, secret-redaction audit, docs, and full Gradle quality gates.
