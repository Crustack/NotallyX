# Implementation Plan: Cross-Device Synchronization (Android & Desktop via WebDAV)

**Branch**: `008-cross-device-webdav-sync` | **Date**: 2026-12-10 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/008-cross-device-webdav-sync/spec.md`

## Summary

Implement offline-first, two-way per-note synchronization between NotallyX Android (`:app`) and NotallyX Desktop (`:desktopApp`) over any standard WebDAV server (RFC 4918). Instead of sharing a monolithic SQLite database file, each device retains its own private Room 3 database and synchronizes individual per-note JSON records (`notes/<syncId>.json`), deletion tombstones, a label catalog (`labels.json`), and a format/encryption manifest (`manifest.json`). Sync supports incremental `PROPFIND` ETag discovery, optimistic concurrency (`If-Match` / `If-None-Match`), zero-data-loss conflict copies (Option A), attachment reference preservation without binary transfers in v1 (Option A), optional client-side AES-256-GCM + PBKDF2-HMAC-SHA256 end-to-end encryption (Option A), secure on-device credential storage, automatic debounced/foreground/periodic syncing, and a shared Compose Material 3 MVI Sync Settings screen across both platforms.

## Technical Context

**Language/Version**: Kotlin 2.4.20 (JVM Target 17, Kotlin Multiplatform targeting Android + Desktop JVM)

**Primary Dependencies**:
- Room 3 (`3.0.3`) + KSP (`2.3.12`) + `sqlite-bundled` (`2.7.1`) for cross-platform persistence
- OkHttp 5 (`5.5.1`) for WebDAV HTTP transport (`PROPFIND`, `MKCOL`, `PUT`, `GET`, `HEAD`, `DELETE`, Basic/Digest auth, ETag conditional headers) + `mockwebserver3` (`5.5.1`) for protocol tests
- Jsoup (`1.23.2`, already in `:shared`) XML parser for WebDAV `207 Multi-Status` parsing
- `kotlinx-serialization-json` (`1.11.0`, already in `:shared`) for remote note, label catalog, manifest, and encrypted envelope serialization
- Jetpack DataStore (`1.3.0`) + Tink AEAD (`1.16.0` on Android) + JVM `javax.crypto` (`AES/GCM/NoPadding` + RFC 2898 PBKDF2-HMAC-SHA256 over `HmacSHA256`) for optional client-side E2EE and Desktop secure credential storage
- Compose Multiplatform (`1.12.2`), Material 3, Navigation 3 (`1.2.0`), Koin 4 (`4.2.2` + Koin Compiler Plugin), WorkManager (`2.12.0` on Android)

**Storage**:
- Local SQLite via Room 3 (`NotallyDatabase` v11 → v12 with non-destructive `Migration12` adding `NoteSyncState`, `LabelSyncState`, `SyncMetadata`)
- Non-secret sync config in DataStore (`notallyx_sync_config.json`) via `PathProvider.getPreferencesDirectory()`
- Secret credentials (`syncPassword`, `syncPassphrase`) in encrypted `SecurePreferencesStore` (`notallyx_secure_preferences.bin`)
- Remote user-provided WebDAV folder (`manifest.json`, `labels.json`, `notes/<syncId>.json`)

**Testing**:
- `:shared/commonTest` (runs on both Desktop JVM and Android Host JVM): `SyncEngine`, `SyncCrypto`, conflict resolution, note-link remapping, label merging, `OkHttpWebDavClient` (with `MockWebServer`), Room v11→v12 migration tests
- `:composeApp/commonTest` (Desktop JVM + Robolectric Android Host): `SyncSettingsScreen` & `SyncSettingsViewModel` UI and state tests
- `:app/src/test`: Android `SyncWorker`, `AndroidSyncBackgroundScheduler`, Roborazzi screenshot tests for `SyncSettingsScreen`
- `:desktopApp/src/desktopTest`: Desktop DI verification, `DesktopSecurePreferencesStore`, and Desktop sync lifecycle tests

**Target Platform**: Android (minSdk 24, compileSdk/targetSdk 37) and Desktop JVM 17 (Windows, macOS, Linux)

**Project Type**: Modular Kotlin Multiplatform mobile + desktop application (`:shared`, `:composeApp`, `:app`, `:desktopApp`)

**Performance Goals**:
- Incremental sync of 1 edited note in a 500-note library completes in <5 seconds on broadband/mobile (SC-006)
- Single-note edit propagates within 15 seconds on online devices (SC-002)
- Zero UI jank / zero main-thread blocking during typing, encryption, or syncing (SC-002, SC-007)

**Constraints**:
- Strictly offline-first: zero network calls when sync is disabled (SC-007); local editing never blocked by offline/server errors
- Zero `android.*` imports in `:shared/commonMain`, `:shared/desktopMain`, `:composeApp/commonMain`, `:composeApp/desktopMain`, `:desktopApp`
- Non-destructive Room migration only (zero data loss); all UI text localized via `Res.string.*` / `strings.xml`

**Scale/Scope**: Single user across personal Android + Desktop devices; libraries of hundreds to low thousands of notes; v1 syncs text/rich-text/checklists/folders/colors/pins/labels/reminders and preserves attachment references without syncing attachment binaries; import/export explicitly out of scope.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Pre-Design Status | Post-Design Status | Evidence / Compliance Notes |
| :--- | :--- | :--- | :--- |
| **I. Compose-First UI & Zero XML** | PASS | PASS | `SyncSettingsScreen` and all dialogs implemented 100% in Compose Material 3 (`:composeApp/commonMain`) with Light/Dark `@Preview` and localized `Res.string.*` strings. No XML layouts. |
| **II. Feature-First MVI & 4-File Feature Quad** | PASS | PASS | `SyncSettingsModel.kt`, `SyncSettingsViewModel.kt`, `SyncSettingsScreen.kt`, `SyncSettingsRoute.kt` follow strict UDF with single `onAction: (SyncSettingsAction) -> Unit` sink and `Channel<SyncSettingsSideEffect>`. |
| **III. Data Integrity & Non-Destructive Storage** | PASS | PASS | Room 3 `Migration12` (`11 -> 12`) only creates new sync metadata tables (`NoteSyncState`, `LabelSyncState`, `SyncMetadata`); `BaseNote` & `Label` untouched; schema JSON exported to `shared/schemas/.../12.json`; conflict copies guarantee zero silent data loss. |
| **IV. Privacy-First & Offline-First Security** | PASS (with justified manifest permission) | PASS | Zero network traffic when sync disabled; credentials stored in encrypted `SecurePreferencesStore` on Android (Tink AEAD) and Desktop (AES-256-GCM); optional client-side AES-256-GCM E2EE before upload; Android `INTERNET` + `ACCESS_NETWORK_STATE` permissions documented in Complexity Tracking below. |
| **V. Strict Thread & Concurrency Discipline** | PASS | PASS | WebDAV I/O, Room transactions, and DataStore access execute on `Dispatchers.IO`; PBKDF2-HMAC-SHA256 & AES-GCM crypto + SHA-256 hashing execute on `Dispatchers.Default`; `SyncCoordinator` serializes syncs via `Mutex`; UI state on `Dispatchers.Main`. |
| **VI. Comprehensive Multi-Layer Testing** | PASS | PASS | Multiplatform tests in `:shared/commonTest`, `:composeApp/commonTest`, `:desktopApp/desktopTest`, plus `:app/src/test` unit/Robolectric/Roborazzi tests covering all user stories and edge cases. |
| **VII. Code Health, Formatting & Idiomatic Kotlin** | PASS | PASS | Koin 4.x DI modules across `:shared`, `:composeApp`, `:app`, `:desktopApp`; sealed `SyncError` hierarchy with explicit error mapping (no silent catch-all); `ktfmtFormat` compliance enforced. |

## Project Structure

### Documentation (this feature)

```text
specs/008-cross-device-webdav-sync/
├── plan.md                        # This file (/speckit-plan output)
├── research.md                    # Phase 0 research & architectural decisions
├── data-model.md                  # Phase 1 Room v12 schema, config & remote models
├── quickstart.md                  # Phase 1 automated & manual validation guide
├── contracts/
│   ├── webdav-protocol.md         # Wire-level WebDAV RFC 4918 protocol contract
│   └── sync-engine-api.md         # Kotlin interface & MVI UI contracts
└── tasks.md                       # Phase 2 output (/speckit-tasks — not created yet)
```

### Source Code (repository root)

```text
gradle/
└── libs.versions.toml                                                 # Add okhttp & mockwebserver3 (5.5.1)

shared/
├── schemas/com.philkes.notallyx.core.database.NotallyDatabase/
│   └── 12.json                                                        # Generated KSP Room 3 schema export
└── src/
    ├── commonMain/kotlin/com/philkes/notallyx/
    │   ├── core/
    │   │   ├── database/
    │   │   │   ├── NotallyDatabase.kt                                 # Add SyncDao accessor, version = 12
    │   │   │   └── NotallyDatabaseMigrations.kt                       # Add Migration12 (11 -> 12)
    │   │   └── preference/model/
    │   │       └── SecurePreferences.kt                               # Add syncPassword & syncPassphrase
    │   └── feature/sync/
    │       ├── SyncConfig.kt                                          # SyncConfig model & SyncConfigStore (DataStore)
    │       ├── SyncStatus.kt                                          # SyncStatus, SyncPhase, SyncError, SyncSummary
    │       ├── SyncBackgroundScheduler.kt                             # Platform scheduler contract
    │       ├── SyncCoordinator.kt                                     # Mutex-serialized coordinator + InvalidationTracker debounce
    │       ├── crypto/
    │       │   └── SyncCrypto.kt                                      # RFC 2898 PBKDF2-HMAC-SHA256 + AES-256-GCM AEAD
    │       ├── data/
    │       │   ├── NoteSyncState.kt                                   # Room @Entity
    │       │   ├── LabelSyncState.kt                                  # Room @Entity
    │       │   ├── SyncMetadata.kt                                    # Room @Entity
    │       │   └── SyncDao.kt                                         # Room @Dao for sync state & tombstones
    │       ├── engine/
    │       │   ├── SyncEngine.kt                                      # Three-way merge, conflict copy, delete vs edit
    │       │   ├── NoteSyncSerializer.kt                              # Canonical hash, note:// <-> notallyx-sync:// link remapping
    │       │   ├── LabelSyncMerger.kt                                 # Label catalog & tombstone merging
    │       │   └── RemoteSyncModels.kt                                # RemoteManifest, EncryptedEnvelope, RemoteNoteRecord, RemoteLabelCatalog
    │       └── webdav/
    │           ├── WebDavClient.kt                                    # Interface & models
    │           ├── OkHttpWebDavClient.kt                              # OkHttp 5 + Basic/Digest auth + Jsoup XML parser
    │           └── WebDavXmlParser.kt                                 # 207 Multi-Status PROPFIND parser
    ├── androidMain/kotlin/com/philkes/notallyx/core/database/
    │   └── NotallyDatabase.kt                                         # Register new entities, version = 12, SyncDao
    ├── desktopMain/kotlin/com/philkes/notallyx/
    │   ├── core/database/NotallyDatabase.kt                           # Register new entities, version = 12, SyncDao
    │   └── core/preference/DesktopSecurePreferencesStore.kt           # AES-256-GCM encrypted DataStore for Desktop secrets
    └── commonTest/kotlin/com/philkes/notallyx/
        ├── core/database/NotallyDatabaseMigrationsCommonTest.kt       # Add v11 -> v12 migration test
        └── feature/sync/
            ├── FakeWebDavClient.kt                                    # In-memory WebDAV simulator (supports ETag/If-Match/errors)
            ├── SyncCryptoTest.kt                                      # PBKDF2 + AES-GCM + wrong-passphrase + AAD tests
            ├── NoteSyncSerializerTest.kt                              # Canonical hash, link remap, attachment preservation tests
            ├── SyncEngineTest.kt                                      # Initial merge, incremental sync, conflicts, tombstones, E2EE
            └── OkHttpWebDavClientTest.kt                              # MockWebServer PROPFIND/MKCOL/PUT/412/401/Digest tests

composeApp/
└── src/
    ├── commonMain/
    │   ├── composeResources/values/strings.xml                        # Localized Sync UI strings
    │   └── kotlin/com/philkes/notallyx/
    │       ├── navigation/NotallyNavKey.kt                            # Add SyncSettings nav key
    │       ├── feature/settings/
    │       │   ├── SettingsModel.kt                                   # Add Synchronization navigation action
    │       │   ├── SettingsScreen.kt                                  # Add Synchronization row with live status subtitle
    │       │   └── SettingsRoute.kt                                   # Wire navigation to SyncSettings on Desktop
    │       └── feature/sync/
    │           ├── SyncSettingsModel.kt                               # 4-File Quad: UiState, Action, SideEffect, DialogState
    │           ├── SyncSettingsViewModel.kt                           # 4-File Quad: KMP state holder / ViewModel
    │           ├── SyncSettingsScreen.kt                              # 4-File Quad: Stateless Compose UI + Light/Dark Previews
    │           └── SyncSettingsRoute.kt                               # 4-File Quad: Stateful Route coordinator
    ├── androidMain/kotlin/com/philkes/notallyx/
    │   ├── di/ComposeFeatureModule.kt                                 # Register SyncSettingsViewModel & sync singletons
    │   └── feature/main/NotallyApp.kt                                 # Wire NotallyNavKey.SyncSettings entry
    └── commonTest/kotlin/com/philkes/notallyx/feature/sync/
        └── SyncSettingsScreenTest.kt                                  # Cross-platform Compose UI tests (Desktop + Robolectric)

app/
└── src/
    ├── main/
    │   ├── AndroidManifest.xml                                        # Add INTERNET, restore ACCESS_NETWORK_STATE, networkSecurityConfig
    │   ├── res/xml/network_security_config.xml                        # Allow cleartext only so WebDavClient can enforce opt-in LAN HTTP
    │   └── java/com/philkes/notallyx/
    │       ├── NotallyXApplication.kt                                 # Start SyncCoordinator observer + foreground sync trigger
    │       ├── di/AppModule.kt                                        # Register AndroidSyncBackgroundScheduler, SyncWorker, SyncCoordinator
    │       └── feature/sync/
    │           ├── AndroidSyncBackgroundScheduler.kt                  # WorkManager periodic sync + ConnectivityManager check
    │           └── SyncWorker.kt                                      # CoroutineWorker running SyncCoordinator.syncNow() + reminder reschedule
    └── test/kotlin/com/philkes/notallyx/feature/sync/
        ├── SyncWorkerTest.kt                                          # Android WorkManager sync worker tests
        └── SyncSettingsScreenshotTest.kt                              # Roborazzi screenshot tests

desktopApp/
└── src/
    ├── desktopMain/kotlin/com/philkes/notallyx/desktop/
    │   ├── Main.kt                                                    # Launch/focus sync trigger + clean shutdown cancellation
    │   ├── DesktopNavDisplay.kt                                       # Wire NotallyNavKey.SyncSettings + Settings navigation
    │   ├── di/DesktopModule.kt                                        # Register DesktopSecurePreferencesStore, SyncCoordinator, DesktopSyncBackgroundScheduler
    │   └── sync/DesktopSyncBackgroundScheduler.kt                     # Coroutine periodic sync scheduler for Desktop
    └── desktopTest/kotlin/com/philkes/notallyx/desktop/test/
        └── DesktopSyncIntegrationTest.kt                              # Desktop DI, credential encryption, and lifecycle sync tests
```

**Structure Decision**: Reuse the existing 4-module KMP layout (`:shared`, `:composeApp`, `:app`, `:desktopApp`). All protocol, crypto, serialization, Room v12 persistence, and merge/conflict engine code lives once in `:shared/commonMain`; all Sync Settings MVI UI lives once in `:composeApp/commonMain`; only thin OS-specific credential storage, WorkManager/coroutine scheduling, manifest permissions, and lifecycle triggers live in `:app` and `:desktopApp`.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
| :--- | :--- | :--- |
| Adding `android.permission.INTERNET` and restoring `ACCESS_NETWORK_STATE` in `app/src/main/AndroidManifest.xml` (Constitution Principle IV notes zero unrequested network communication) | Direct WebDAV synchronization requires HTTPS/HTTP network access on Android when the user explicitly configures a WebDAV server. | Relying on Android SAF / third-party WebDAV mounts cannot safely synchronize live SQLite databases or perform incremental per-note ETag/If-Match merges. Strict opt-in enforcement guarantees zero network activity when sync is disabled (verified by SC-007). |
| Enabling `cleartextTrafficPermitted="true"` in Android `network_security_config.xml` | Android's static `network_security_config.xml` cannot dynamically whitelist arbitrary user-entered local LAN IP addresses (e.g., `http://192.168.x.x:8080/dav`) required by FR-016. | Blocking all HTTP at the OS level prevents self-hosted LAN WebDAV users from syncing without custom TLS certs. Instead, `OkHttpWebDavClient` strictly rejects all `http://` URLs at runtime unless `allowInsecureHttp == true` was explicitly confirmed by the user in a warning dialog, and the app makes zero other network requests. |
