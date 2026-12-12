---

description: "Ordered implementation tasks for SMB (NAS / Network Share) Synchronization Support"
---

# Tasks: SMB (NAS / Network Share) Synchronization Support

**Input**: Design documents from `/specs/010-smb-sync-support/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/smb-sync-contracts.md`, `quickstart.md`

**Tests**: Included per Constitution Principle VI (Comprehensive Multi-Layer Testing across `:shared`, `:composeApp`, `:desktopApp`, and `:app`).

**Organization**: Tasks are grouped by user story (`US1`..`US3`) in priority order so each story is an independently testable increment.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story label (`[US1]`..`[US3]`) — omitted in Setup, Foundational, and Polish phases
- Every task includes exact repository-relative file paths and verbatim constraints from `data-model.md` / `contracts/`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Add pure-JVM SMBv2/SMBv3 dependency, Android R8 keep rules, localized strings, and Compose test tags.

- [ ] T001 Add `smbj = "0.15.0"` (`com.hierynomus:smbj`) to `gradle/libs.versions.toml` and wire `api(libs.smbj)` into `commonMain.dependencies` in `shared/build.gradle.kts`
- [ ] T002 [P] Add ProGuard/R8 keep rules for `com.hierynomus.**` (and transitive BouncyCastle SMBJ provider classes) in `app/proguard-rules.pro`
- [ ] T003 [P] Add localized SMB strings (`sync_backend_smb`, `sync_smb_hint`, `sync_smb_host`, `sync_smb_host_hint`, `sync_smb_share`, `sync_smb_share_hint`, `sync_smb_domain`, `sync_smb_domain_hint`, `sync_smb_username_hint`) to `composeApp/src/commonMain/composeResources/values/strings.xml` and `shared/src/androidMain/res/values/strings.xml`
- [ ] T004 [P] Add SMB test tags (`SYNC_BACKEND_SMB`, `SYNC_SMB_HOST_INPUT`, `SYNC_SMB_SHARE_INPUT`, `SYNC_SMB_DOMAIN_INPUT`) to `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/views/TestTags.kt`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Extend shared sync configuration, credentials, routing, and engine plumbing for `SyncBackendType.SMB`.

**⚠️ CRITICAL**: Complete before starting User Stories 1–3.

- [ ] T005 [P] Add `SyncBackendType.SMB` and backward-compatible fields (`smbShareName: String = ""`, `smbDomain: String = ""`) with sanitization (trimming and stripping leading/trailing `/` and `\` on `smbShareName`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncConfig.kt`
- [ ] T006 [P] Add `smbShareName: String = ""` and `smbDomain: String = ""` to `WebDavCredentials` in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/webdav/WebDavClient.kt`
- [ ] T007 Forward `smbShareName` and `smbDomain` when constructing `WebDavCredentials` in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/engine/SyncEngine.kt`

**Checkpoint**: Foundation ready — SMB target parser, client, UI, and offline coordination can now be built.

---

## Phase 3: User Story 1 - Connect Android & Desktop Directly to an SMB Network Share (Priority: P1) 🎯 MVP

**Goal**: Implement `SmbTargetParser`, pure-JVM `SmbSyncClient` (`com.hierynomus:smbj` behind `SmbShareGateway`), wire it into `RoutingSyncClient` + Android/Desktop DI, and deliver the **SMB / NAS** configuration UI with UNC auto-parsing and encrypted password storage.

**Independent Test**: Select **SMB / NAS** in Synchronization Settings, enter host/share/folder/username/password (or paste `\\fritz.box\FRITZ.NAS\NotallyX`), tap **Test connection** and **Save & enable**, verify connection validation, typed error reporting, and encrypted password storage.

### Core SMB Parser & Client for User Story 1

- [ ] T008 [P] [US1] Implement `SmbTargetParser` (`parse`, `trySplitUncOrSmbUrl` supporting `host`, `host:port` with default `445` and range `1..65535`, `[ipv6]:port`, UNC `\\host\share\path`, `smb://host[:port]/share/path`, backslash normalization, and `..` path-traversal rejection) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/webdav/SmbTargetParser.kt`
- [ ] T009 [US1] Implement `SmbShareGateway`, `SmbjShareGateway` (using `com.hierynomus:smbj` with SMBv2/SMBv3 dialects, `BCSecurityProvider`, bounded 15s/20s timeouts, NTLMv2 + guest/anonymous auth, atomic temp-file writes, and `*.tmp` filtering), and `SmbSyncClient : WebDavClient` with typed `SyncError` mapping (auth failure, missing share/path, permission denied, disk full, unreachable host → `NetworkUnavailable`, SMBv1 rejection) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/webdav/SmbSyncClient.kt`
- [ ] T010 [US1] Register `SmbSyncClient` as the `SyncBackendType.SMB` delegate in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/webdav/RoutingSyncClient.kt`, `app/src/main/java/com/philkes/notallyx/di/AppModule.kt`, and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt`

### Sync Settings MVI UI for User Story 1

- [ ] T011 [P] [US1] Add `smbShareName` and `smbDomain` state fields, `SmbShareNameChanged` and `SmbDomainChanged` actions, and SMB `isConfigured`/`canTestOrSave` rules (allowing guest shares with empty username/password) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsModel.kt`
- [ ] T012 [US1] Handle `SmbShareNameChanged`, `SmbDomainChanged`, automatic UNC/`smb://` splitting inside `ServerUrlChanged`, and SMB credential persistence in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsViewModel.kt`
- [ ] T013 [US1] Add **SMB / NAS** `FilterChip` (`TestTags.SYNC_BACKEND_SMB`), FRITZ!NAS/NAS helper text, and Server host, Share name, Folder path, Username, Password, and optional Domain/Workgroup inputs in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreen.kt`

### Tests for User Story 1

- [ ] T014 [P] [US1] Add unit tests for `SmbTargetParser` (host/port defaults, custom port, IPv6, UNC `\\fritz.box\FRITZ.NAS\NotallyX`, `smb://` shorthand, invalid port, missing share, path traversal rejection) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SmbTargetParserTest.kt`
- [ ] T015 [P] [US1] Add Compose UI tests verifying **SMB / NAS** chip selection, host/share/domain inputs, and `TestConnectionClicked` dispatch in `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreenTest.kt`

**Checkpoint**: User Story 1 complete — users can configure, test, and securely store SMB / NAS connections on Android, Windows 11, and Linux (MVP!).

---

## Phase 4: User Story 2 - Two-Way Synchronization of Notes, Checklists, Labels & Attachments Over SMB (Priority: P1)

**Goal**: Ensure two-way sync of notes, checklists, labels, reminders, binary attachments (`Images`, `Files`, `Audios`), conflict copies, and cross-backend layout compatibility work reliably over SMB.

**Independent Test**: Run two-device `SyncEngine` sync over `SmbSyncClient` (backed by in-memory `FakeSmbShareGateway`), verifying initial merge, concurrent edit conflict copies, edit-wins-over-delete, binary attachment upload/download, and exact file layout parity with Local Folder.

### Implementation & Verification for User Story 2

- [ ] T016 [US2] Add comprehensive SMB client and two-device `SyncEngine` tests (using `FakeSmbShareGateway` covering `testConnection`, nested `ensureCollection`, `listResources` `.tmp` filtering, conditional `ifMatch`/`ifNoneMatchStar` conflict detection, atomic temp-file writes, guest auth, error mapping for auth/missing-share/permission/disk-full/SMBv1, binary attachment sync, and cross-backend layout parity) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SmbSyncClientAndEngineTest.kt`

**Checkpoint**: User Stories 1 and 2 complete — full two-way sync of notes, checklists, labels, and attachments works cleanly over SMB.

---

## Phase 5: User Story 3 - Offline-First Roaming, Automatic Sync & Safe Disconnect (Priority: P2)

**Goal**: Ensure SMB checks network availability cleanly, transitions to `SyncStatus.Offline` without sticky errors when away from the home LAN/VPN, resumes automatically when back online, and wipes stored SMB credentials safely on Disconnect without touching local notes.

**Independent Test**: Configure SMB via `DefaultSyncCoordinator`, simulate offline/unreachable host (assert `SyncStatus.Offline` and zero local note loss), reconnect and verify automatic catch-up, pause sync (zero SMB traffic), and disconnect (credentials wiped, local notes intact).

### Implementation & Verification for User Story 3

- [ ] T017 [US3] Update `DefaultSyncCoordinator` (`saveConfiguration` persisting `smbShareName`/`smbDomain` and preserving password for `SyncBackendType.SMB`, and `syncNow` checking `backgroundScheduler.isNetworkAvailable()` for both `WEBDAV` and `SMB`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncCoordinator.kt`
- [ ] T018 [US3] Add SMB coordinator lifecycle tests (offline network check, unreachable host → `SyncStatus.Offline`, reconnect catch-up, pause with zero requests, disconnect wiping SMB password/config while preserving local notes) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/sync/SmbSyncClientAndEngineTest.kt`

**Checkpoint**: All 3 user stories complete and independently verified.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: User documentation, Roborazzi visual verification, formatting, and full multi-module regression build.

- [ ] T019 [P] Update `documentation/docs/features/sync.mdx` with **SMB / NAS** setup instructions (FRITZ!Box FRITZ!NAS, Synology, QNAP, Windows/Linux shares, and WireGuard VPN remote access tip)
- [ ] T020 [P] Add an SMB screenshot test case in `app/src/test/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreenshotTest.kt`, re-record & visually inspect Roborazzi screenshots
- [ ] T021 Run full verification suite (`./gradlew ktfmtFormat :shared:desktopTest :shared:testAndroidHostTest --tests "com.philkes.notallyx.feature.sync.*" :composeApp:desktopTest --tests "com.philkes.notallyx.feature.sync.*" :composeApp:testAndroidHostTest --tests "com.philkes.notallyx.feature.sync.*" :desktopApp:verifyDesktopBuild :app:testDebugUnitTest --tests "com.philkes.notallyx.feature.sync.*" :app:verifyRoborazziDebug --tests "com.philkes.notallyx.feature.sync.SyncSettingsScreenshotTest"`)

---

## Dependencies & Execution Order

### Phase Dependencies
- **Phase 1 (Setup)**: No dependencies — start immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 (`T001`–`T004`).
- **Phase 3 (US1 — Connect & Configure SMB, P1 🎯 MVP)**: Depends on Phase 2 (`T005`–`T007`).
- **Phase 4 (US2 — Two-Way Sync & Attachments, P1)**: Depends on Phase 3 (`T008`–`T010`).
- **Phase 5 (US3 — Offline Roaming & Disconnect, P2)**: Depends on Phase 3 (`T008`–`T010`).
- **Phase 6 (Polish)**: Depends on Phases 3–5.

### Parallel Opportunities
- **Phase 1**: `T002`, `T003`, `T004` run in parallel with `T001`.
- **Phase 2**: `T005` and `T006` run in parallel before `T007`.
- **US1**: `T008` and `T011` run in parallel; `T014` and `T015` run in parallel after implementation.
- **Polish**: `T019` and `T020` run in parallel before `T021`.

## Implementation Strategy

### MVP First (User Story 1 Only)
1. Complete Phase 1 (Setup) + Phase 2 (Foundational).
2. Complete Phase 3 (User Story 1 — `SmbTargetParser`, `SmbSyncClient`, `RoutingSyncClient`, DI, and SMB Settings UI).
3. Validate independently via `SmbTargetParserTest` and `SyncSettingsScreenTest`.

### Incremental Delivery
1. Setup + Foundational → Config & credentials plumbing ready.
2. **US1 (P1)** → Connect Android & Desktop directly to SMB / FRITZ!NAS (MVP!).
3. **US2 (P1)** → Verified two-way notes, checklists, conflict copies, and binary attachments over SMB.
4. **US3 (P2)** → Verified offline roaming, VPN reconnect catch-up, pause, and safe disconnect.
5. **Polish** → Docs, Roborazzi SMB screenshot verification, `ktfmtFormat`, and full cross-platform test & build validation.
