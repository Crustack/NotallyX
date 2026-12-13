# Implementation Plan: SMB (NAS / Network Share) Synchronization Support

**Branch**: `010-smb-sync-support` | **Date**: 2026-12-12 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/010-smb-sync-support/spec.md`

## Summary

Add native **SMB / NAS (SMBv2/SMBv3)** synchronization as a first-class 3rd sync backend alongside **WebDAV / Nextcloud** and **Local Folder** across **Android**, **Windows 11**, **Linux**, and **macOS**. Uses pure-Java `com.hierynomus:smbj:0.15.0` inside `:shared:commonMain` behind the existing `WebDavClient` + `RoutingSyncClient` architecture, reusing 100% of `SyncEngine`, `AttachmentSyncManager`, conflict copies, edit-wins-over-delete safety, encrypted secret storage, and the exact per-note remote directory layout for seamless cross-backend interoperability (e.g., FRITZ!NAS over SMB on Android/Linux + mapped drive or SMB on Windows 11).

## Technical Context

**Language/Version**: Kotlin 2.4.20 (JVM 17 target for Desktop; Android Min SDK 24 / Compile & Target SDK 37)  
**Primary Dependencies**: `com.hierynomus:smbj:0.15.0` (pure-JVM SMBv2/SMBv3 client + transitive BouncyCastle security provider), Compose Multiplatform 1.12.2 (Material 3), Room 3 (`NotallyDatabase` v12, unchanged), Koin 4.2.2, Jetpack DataStore + Google Tink AEAD (Android) / AES-256-GCM encrypted DataStore (Desktop), `kotlinx.serialization-json`  
**Storage**: Additive, backward-compatible `SyncConfig` JSON fields (`smbShareName`, `smbDomain`) in `notallyx_sync_config.json`; SMB password reused in existing encrypted `SecurePreferences.syncPassword`; zero Room schema migration needed  
**Testing**: JUnit 4 + AssertJ + `kotlinx-coroutines-test` (`:shared:desktopTest`, `:shared:testAndroidHostTest`), Compose Multiplatform UI tests (`:composeApp:desktopTest`, `:composeApp:testAndroidHostTest`), Desktop Koin DI + integration tests (`:desktopApp:verifyDesktopBuild`), Android unit + Roborazzi screenshot tests (`:app:testDebugUnitTest`, `:app:verifyRoborazziDebug`)  
**Target Platform**: Android (API 24+) and Desktop JVM 17 (Windows 11, Linux, macOS)  
**Project Type**: Multi-module KMP application (`:shared`, `:composeApp`, `:desktopApp`, `:app`)  
**Performance Goals**: All SMB socket/file operations execute on `Dispatchers.IO` with bounded connect/read timeouts (15s/20s); incremental ETag/fingerprint skip avoids re-downloading unchanged notes and attachments over LAN/VPN  
**Constraints**: Pure-JVM (zero native binary bundles); SMBv2/SMBv3 only (reject SMBv1 cleanly); atomic temp-file writes; zero plaintext password persistence or logging; graceful offline roaming outside home LAN/VPN  
**Scale/Scope**: Full SMB backend integration, UI form + UNC auto-parsing, R8 keep rules, user docs, and multi-layer test coverage

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Pre-Research Status | Post-Design Status | Notes |
| --------- | ------------------- | ------------------ | ----- |
| **I. Compose-First UI & Zero XML** | PASS | PASS | Pure Material 3 Compose `FilterChip` + `OutlinedTextField` in `SyncSettingsScreen.kt`; all UI strings added to both `composeResources/values/strings.xml` and `shared/androidMain/res/values/strings.xml`. |
| **II. Feature-First MVI & 4-File Feature Quad** | PASS | PASS | Extends existing `SyncSettingsModel` / `SyncSettingsViewModel` / `SyncSettingsScreen` / `SyncSettingsRoute` quad with typed `Action` intents (`SmbShareNameChanged`, `SmbDomainChanged`). |
| **III. Data Integrity & Non-Destructive Storage** | PASS | PASS | Zero Room schema changes; atomic temp-file SMB writes + conditional ETag concurrency checks preserve zero-data-loss conflict copies. |
| **IV. Privacy-First & Offline-First Security** | PASS | PASS | Offline-first roaming; SMB password stored strictly in encrypted `SecurePreferences` and wiped on `disconnect()`; zero plaintext secrets in config/logs. |
| **V. Strict Thread & Concurrency Discipline** | PASS | PASS | All SMB socket/share I/O runs inside `withContext(Dispatchers.IO)` and is serialized under `DefaultSyncCoordinator.syncMutex`. |
| **VI. Comprehensive Multi-Layer Testing** | PASS | PASS | Unit tests for `SmbTargetParser`, `SmbSyncClient` + error mapping + two-device sync + attachments, Compose UI tests, Desktop DI/integration tests, and updated Roborazzi screenshot tests. |
| **VII. Code Health, Formatting & Idiomatic Kotlin** | PASS | PASS | Strictly formatted with `./gradlew ktfmtFormat`; targeted SMB/IO exception mapping; Koin DI verified. |

**Gate Evaluation**: **PASS** (zero violations).

## Project Structure

### Documentation (this feature)

```text
specs/010-smb-sync-support/
├── plan.md                              # This implementation plan
├── research.md                          # Phase 0 decisions (smbj, atomic writes, error mapping, UNC parsing)
├── data-model.md                        # Phase 1 data models & preference/UI state extensions
├── quickstart.md                        # Phase 1 automated & real-world FRITZ!NAS validation guide
├── contracts/
│   └── smb-sync-contracts.md            # Phase 1 parser, gateway, routing & UI contracts
├── checklists/
│   └── requirements.md                  # Spec quality checklist (16/16 passed)
└── tasks.md                             # Phase 2 output (/speckit-tasks)
```

### Source Code (repository root)

```text
gradle/
└── libs.versions.toml                                                       # Add smbj = "0.15.0"

shared/
├── build.gradle.kts                                                         # Add api(libs.smbj) to commonMain
└── src/
    ├── commonMain/kotlin/com/philkes/notallyx/feature/sync/
    │   ├── SyncConfig.kt                                                    # Add SyncBackendType.SMB, smbShareName, smbDomain + sanitization
    │   ├── SyncCoordinator.kt                                               # Require network for SMB, persist smbShareName/smbDomain, support guest SMB auth
    │   ├── engine/SyncEngine.kt                                             # Forward smbShareName & smbDomain in WebDavCredentials
    │   └── webdav/
    │       ├── WebDavClient.kt                                              # Add smbShareName & smbDomain fields to WebDavCredentials
    │       ├── SmbTargetParser.kt                                           # Parse host[:port], UNC \\host\share\path, smb://, validate & normalize
    │       ├── SmbSyncClient.kt                                             # Pure-JVM SMBv2/SMBv3 WebDavClient via smbj + testable SmbShareGateway seam
    │       └── RoutingSyncClient.kt                                         # Route SyncBackendType.SMB -> SmbSyncClient
    └── commonTest/kotlin/com/philkes/notallyx/feature/sync/
        ├── SmbTargetParserTest.kt                                           # UNC, smb://, IPv6, custom port, path traversal unit tests
        └── SmbSyncClientAndEngineTest.kt                                    # FakeSmbShareGateway client, error mapping, conflict copies, attachments & offline tests

composeApp/
└── src/
    ├── commonMain/
    │   ├── composeResources/values/strings.xml                              # Localized SMB strings (chip, hint, host, share, domain)
    │   └── kotlin/com/philkes/notallyx/
    │       ├── core/ui/views/TestTags.kt                                    # Add SMB test tags
    │       └── feature/sync/
    │           ├── SyncSettingsModel.kt                                     # Add smbShareName, smbDomain, SMB actions & isConfigured/canTestOrSave
    │           ├── SyncSettingsViewModel.kt                                 # Handle SMB fields, auto-split pasted UNC/smb:// paths, save/test
    │           └── SyncSettingsScreen.kt                                    # Add "SMB / NAS" FilterChip + FRITZ!NAS hint + Host/Share/Path/User/Pass/Domain inputs
    └── commonTest/kotlin/com/philkes/notallyx/feature/sync/
        └── SyncSettingsScreenTest.kt                                        # Add SMB form rendering & input dispatch tests

shared/src/androidMain/res/values/strings.xml                                # Mirror localized SMB strings
app/
├── proguard-rules.pro                                                       # Keep rules for com.hierynomus.** (smbj)
├── src/main/java/com/philkes/notallyx/di/AppModule.kt                       # Wire SmbSyncClient into RoutingSyncClient
└── src/test/kotlin/com/philkes/notallyx/feature/sync/
    └── SyncSettingsScreenshotTest.kt                                        # Update/add SMB screenshot verification

desktopApp/
└── src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt  # Wire SmbSyncClient into RoutingSyncClient

documentation/docs/features/sync.mdx                                         # Document SMB / NAS (FRITZ!NAS, Synology, Windows/Linux) setup & WireGuard VPN tip
```

**Structure Decision**: Single pure-JVM `SmbSyncClient` in `:shared:commonMain` serves Android, Windows 11, Linux, and macOS identically through `RoutingSyncClient`, keeping platform host modules (`:app` and `:desktopApp`) minimal and ensuring 100% sync layout parity across all three backends.

## Complexity Tracking

No Constitution Check violations. No complexity exemptions needed.
