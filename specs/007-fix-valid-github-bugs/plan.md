# Implementation Plan: Remediation of All 18 Valid & Partially-Valid GitHub Bug Issues

**Branch**: `007-fix-valid-github-bugs` | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/007-fix-valid-github-bugs/spec.md`

## Summary

Remediate all 18 non-obsolete GitHub bug issues from the latest 20 open bug reports (`#1154`, `#1157`, `#1162`, `#1163`, `#1168`, `#1169`, `#1170`, `#1171`, `#1172`, `#1173`, `#1174`, `#1179`, `#1181`, `#1183`, `#1189`, `#1190`, `#1192`, `#1194`) across NotallyX's Kotlin Multiplatform architecture (`:shared`, `:composeApp`, `:app`, `:desktopApp`). The work groups into 7 tightly scoped engineering clusters: (1) Android SAF truncating I/O, cloud read-back verification, `CancellationException` handling, and cache orphan sweeping/coalescing; (2) Android `WebView`/`PrintDocumentAdapter` PDF lifecycle + batch isolation and real Desktop JVM PDF export via `openhtmltopdf-pdfbox`; (3) Jetpack Glance widget manifest `exported="true"`, `LockedActivity` enforcement, and async-safe config persistence; (4) Editor loading guards, `SavedStateHandle` + `ON_STOP` persistence, edge-to-edge bottom insets, unified checklist `LazyColumn`, and `SearchState.scrollTrigger` + Desktop list search; (5) Type-safe legacy `SharedPreferences` migration, null-safe/clamped JSON settings import, post-import `backupsFolder` authorization, and Desktop settings export/import; (6) Private internal audio temp storage + recorder failure reporting and read-only/FUSE-safe external media directory resolution; and (7) Legacy SQLCipher WAL-preserving startup decryption/recovery + ascending alphabetical label import ranking.

## Technical Context

**Language/Version**: Kotlin `2.4.20`, JVM Target `17`, Gradle Kotlin DSL (`AGP 9.4.1`, `KSP 2.3.12`)

**Primary Dependencies**:
- Jetpack Compose (`BOM 2026.09.00`) & Compose Multiplatform (`1.12.2`), Material 3 (`1.9.0` desktop / BOM Android)
- Navigation 3 (`1.2.0`), Room 3 (`3.0.3`), Jetpack DataStore (`1.3.0`) + Tink AEAD (`1.16.0`)
- Koin (`4.2.2`) + Koin Compiler Plugin (`1.2.1`), WorkManager (`2.12.0`), Jetpack Glance (`1.1.1`)
- Zip4j (`2.11.6`), Jsoup (`1.23.2`), SQLCipher (`4.19.1`), Coil 3 (`3.6.3`), Media3 (`1.11.1`)
- **New Desktop-only dependency**: `io.github.openhtmltopdf:openhtmltopdf-pdfbox:1.2.4` (Apache PDFBox 3, added exclusively to `:shared` `desktopMain` for `#1168`)

**Storage**: Room 3 SQLite (`NotallyDatabase`, schema unchanged), Jetpack DataStore (`UserPreferences` / `SecurePreferences`), Desktop JSON preferences (`DesktopPreferencesStore`), Android SAF / `DocumentFile` & local filesystem (`FileStorage` / `PathProvider`)

**Testing**: JUnit 4, AssertJ, MockK, Mockito-Kotlin, Robolectric (`4.17`), `kotlinx-coroutines-test`, WorkManager testing (`work-testing`), Compose Desktop UI Test (`ui-test-junit4`), Roborazzi (`1.76.0`), Android instrumented tests (`UiTestBase`)

**Target Platform**: Android (Min SDK `24`, Compile/Target SDK `37`) and Desktop JVM (Linux/macOS/Windows, JVM `17`)

**Project Type**: Modular Kotlin Multiplatform (KMP) mobile + desktop application (`:shared`, `:composeApp`, `:app`, `:desktopApp`, `:test-lib`)

**Performance Goals**: Zero Main-thread file/DB I/O blocking; bounded cache footprint (0 accumulated orphan files across repeated backup/import/export cycles); single-`LazyColumn` 60/120 FPS checklist scrolling; sub-second single-note Desktop PDF rendering

**Constraints**: Offline-first, zero telemetry, zero destructive database changes, strict `ktfmt` (`kotlinLangStyle`) formatting, localized string resources for all new UI-visible text, backward-compatible legacy Android upgrade paths

**Scale/Scope**: 18 GitHub bug issues across 13 User Stories (`FR-001`–`FR-038`, `SC-001`–`SC-014`) spanning ~35 source files and corresponding regression test suites across 4 modules

## Constitution Check

*GATE: Evaluated before Phase 0 research and re-verified after Phase 1 design.*

| Principle | Pre-Research Gate | Post-Design Re-Check | Notes |
| :--- | :---: | :---: | :--- |
| **I. Compose-First UI & Zero XML** | PASS | PASS | Zero XML layouts added. All UI edits are pure Compose / Glance (`EditScreen`, `EditListScreen`, `SettingsRoute`, `NoteWidget`). Only `AndroidManifest.xml` attribute fix (`android:exported="true"`) for existing widget components. All new user strings will use localized resources. |
| **II. Feature-First MVI & 4-File Quad** | PASS | PASS | Preserves `UiState` / `Action` / `SideEffect` MVI contracts. `SearchState.scrollTrigger`, `isLoading`, and recovery dialogs are modeled in state rather than transient closures or lambda bags. |
| **III. Data Integrity & Non-Destructive Storage** | PASS | PASS | No Room schema alterations. Strengthens durability via WAL-preserving legacy decryption, backup-before-recovery, `ON_STOP` saves, `SavedStateHandle`, and SAF truncating writes + SHA-256 verification. |
| **IV. Privacy-First & Offline-First Security** | PASS | PASS | Offline-first preserved with zero network additions. `ConfigureWidgetActivity` extending `LockedActivity` closes a biometric-lock privacy gap (`#1170`). |
| **V. Strict Thread & Concurrency Discipline** | PASS | PASS | Moves PDF copy/rendering, startup cache sweeping, and background saves onto `Dispatchers.IO`; keeps `Dispatchers.Main` strictly for UI and `WebView` lifecycle callbacks. |
| **VI. Comprehensive Multi-Layer Testing** | PASS | PASS | Automated regression tests planned for every one of the 18 issues across `:shared` (`desktopTest`, `androidHostTest`), `:composeApp` (`androidHostTest`), `:desktopApp` (`desktopTest`), and `:app` (`testDebugUnitTest`, Roborazzi). |
| **VII. Code Health, Formatting & Idiomatic Kotlin** | PASS | PASS | Explicitly eliminates swallowed `CancellationException` and `.getOrNull()` anti-patterns, removes dead `PreferenceBackupExtensions.importPreferences`, preserves Koin 4.x DI, and verifies via `ktfmtCheck`. |

**Gate Result**: **PASS** (zero unjustified constitution violations).

## Project Structure

### Documentation (this feature)

```text
specs/007-fix-valid-github-bugs/
├── plan.md                                      # This file (/speckit-plan output)
├── research.md                                  # Phase 0 technical decisions (R-01..R-07)
├── data-model.md                                # Phase 1 state, sanitization & entity rules
├── quickstart.md                                # Phase 1 runnable validation & SC matrix
├── contracts/
│   ├── pdf-exporter-contract.md                 # Android + Desktop PdfExporter contract (#1168)
│   ├── saf-backup-io-contract.md                # SAF I/O, SHA-256, cancellation, cache (#1190..#1162)
│   ├── editor-search-lifecycle-contract.md      # Reminders race, SavedStateHandle, insets, search (#1173..#1183)
│   └── preferences-and-widget-contract.md       # Settings, Glance widgets, media dirs, audio, SQLCipher, labels
├── checklists/
│   └── requirements.md                          # Specification quality checklist (16/16 passed)
└── tasks.md                                     # Phase 2 output (/speckit-tasks — not created here)
```

### Source Code (repository root)

```text
gradle/
└── libs.versions.toml                                           # Add openhtmltopdf-pdfbox:1.2.4

shared/
├── build.gradle.kts                                             # Add openhtmltopdf-pdfbox to desktopMain only
└── src/
    ├── commonMain/kotlin/com/philkes/notallyx/
    │   ├── core/preference/LegacyNotallyXPreferences.kt         # #1169: strip JsonNull, validate enums, coerce
    │   ├── data/dao/CommonDao.kt                                # #1189: descending order for ascending imported labels
    │   └── feature/migration/backup/PdfExporter.kt              # #1168: contract (retained)
    ├── androidMain/kotlin/
    │   ├── android/print/PdfExtensions.kt                       # #1168: WebViewClient order, AtomicBoolean, close PFD, %PDF check
    │   └── com/philkes/notallyx/
    │       ├── core/common/extensions/
    │       │   ├── AndroidExtensions.kt                         # #1190/#1181/#1154: openTruncatingOutputStream()
    │       │   ├── IOExtensions.kt                              # #1192: internal audio_records/Temp.m4a; #1157: read-only & FUSE/symlink createDirectory
    │       │   └── ZipVerificationExtensions.kt                 # #1171: DigestOutputStream / preserved error details
    │       ├── core/database/
    │       │   ├── DataSchemaMigrations.kt                      # #1157: non-fatal external media guard on private migration
    │       │   └── NotallyDatabase.kt                           # #1174: copy -wal/-shm on startup decrypt, backup & recovery state
    │       ├── core/platform/AndroidPathProvider.kt             # #1157: read-only alt dir check in resolveAttachmentFile
    │       ├── core/preference/
    │       │   ├── NotallyXPreferences.kt                       # #1169: sanitized/clamped import, suspend updateWidget
    │       │   ├── migration/SharedPreferencesToUserPreferencesMigration.kt # #1169: sp.all type-safe coercion
    │       │   └── model/UserPreferences.kt                     # #1169: sanitized() numeric range clamping
    │       └── feature/migration/
    │           ├── backup/
    │           │   ├── AndroidPdfExporter.kt                    # #1168: Mutex, unique temp file, IO copy, finally cleanup
    │           │   ├── DatabaseBackupExtensions.kt              # #1190/#1181: openTruncatingOutputStream
    │           │   ├── ExportExtensions.kt                      # #1190/#1181/#1171: openTruncatingOutputStream, explicit null check, backoff verify
    │           │   ├── ImportExtensions.kt                      # #1162: clearDirectory() inside finally
    │           │   ├── NoteExportExtensions.kt                  # #1168/#1162: unique temp file, .use, IO copy, finally delete
    │           │   └── PreferenceBackupExtensions.kt            # #1169: remove dead buggy Context.importPreferences
    │           └── imports/
    │               ├── NotesImporter.kt                         # #1189: descending order for ascending imported labels
    │               └── XmlParserExtensions.kt                   # #1189: descending order for ascending imported labels
    ├── desktopMain/kotlin/com/philkes/notallyx/
    │   └── feature/migration/backup/DesktopPdfExporter.kt       # #1168: NEW real HTML->XHTML->PDFBox renderer
    ├── desktopTest/kotlin/com/philkes/notallyx/                 # #1168, #1189, #1169 unit tests
    └── androidHostTest/kotlin/com/philkes/notallyx/             # #1190/#1181, #1171, #1169, #1192, #1157, #1174, #1189 tests

composeApp/
└── src/
    ├── commonMain/kotlin/com/philkes/notallyx/
    │   └── feature/
    │       ├── editor/
    │       │   ├── EditListRoute.kt                             # #1183: wire search actions; #1168: wire PDF export
    │       │   ├── EditNoteRoute.kt                             # #1183: scrollTrigger; #1168: wire PDF export
    │       │   └── screens/
    │       │       ├── EditListScreen.kt                        # #1194/#1183: single LazyColumn, checked highlight & index mapping
    │       │       ├── EditNoteScreen.kt                        # #1183: scrollTrigger in LaunchedEffect
    │       │       ├── EditScreen.kt                            # #1194: ime+navigationBars insets on default bottomBar; #1173: isLoading toolbar guard
    │       │       └── EditScreenState.kt                       # #1183: SearchState.scrollTrigger
    │       └── settings/SettingsRoute.kt                        # #1169: wire Desktop RequestExportSettings / RequestImportSettings
    ├── androidMain/kotlin/com/philkes/notallyx/
    │   └── feature/
    │       ├── editor/
    │       │   ├── AndroidEditListRoute.kt                      # #1163: ON_STOP background save
    │       │   ├── AndroidEditNoteRoute.kt                      # #1163: ON_STOP background save
    │       │   ├── EditListViewModel.kt                         # #1173: initJob; #1163: SavedStateHandle + null-safe DAO; #1183: per-item match count & scrollTrigger; #1168: failure toast/cleanup
    │       │   ├── EditNoteViewModel.kt                         # #1173: initJob; #1163: SavedStateHandle + null-safe DAO; #1183: scrollTrigger; #1168: failure toast/cleanup
    │       │   └── NoteModel.kt                                 # #1173: suspend DAO resolve & no createBaseNote on missing ID; #1163: null-safe imageRoot/filesRoot
    │       ├── main/
    │       │   ├── NotallyApp.kt                                # #1169: handle EXTRA_SHOW_IMPORT_BACKUPS_FOLDER; #1174: startup decryption recovery dialog
    │       │   └── routes/notes/NotesRouteViewModel.kt          # #1168: serialize batch PDF exports via AndroidPdfExporter + error toast
    │       ├── migration/backup/DatabaseTransitionManager.kt    # #1174: canonical pendingCipher holder
    │       └── settings/SettingsViewModel.kt                    # #1169: read userDataStore.data.first(), validate backupsFolder URI permission
    └── androidHostTest/kotlin/com/philkes/notallyx/             # #1183, #1173, #1163, #1194, #1169 ViewModel & logic tests

app/
└── src/
    ├── main/
    │   ├── AndroidManifest.xml                                  # #1170: exported="true" on ConfigureWidgetActivity & NoteWidgetReceiver
    │   └── java/com/philkes/notallyx/
    │       ├── NotallyXApplication.kt                           # #1162: invoke CacheCleanupManager; #1169: skip ungranted backupsFolder
    │       ├── core/security/LockUtils.kt                       # #1174: never combine CryptoObject with DEVICE_CREDENTIAL
    │       ├── feature/
    │       │   ├── main/MainActivity.kt                         # #1169: forward EXTRA_SHOW_IMPORT_BACKUPS_FOLDER to NotallyApp
    │       │   ├── media/audio/AudioRecordService.kt            # #1192: emit error & never enter RECORDING when prepareRecorder fails
    │       │   ├── migration/backup/
    │       │   │   ├── AutoBackupExtensions.kt                  # #1189/#1179/#1172: rethrow CancellationException; #1190/#1181: openTruncatingOutputStream; #1171: backoff/fallback verify; #1154: catch FileNotFoundException; #1162: in-place staging & WorkManager coalescing
    │       │   │   ├── AutoBackupOnSaveWorker.kt                # #1162: NEW WorkManager worker for coalesced backup-on-save
    │       │   │   ├── CacheCleanupManager.kt                   # #1162: NEW startup orphan cache sweeper
    │       │   │   └── DatabaseTransitionActivity.kt            # #1174: read DatabaseTransitionManager.pendingCipher, null-safe fallback key
    │       │   └── widget/
    │       │       ├── ConfigureWidgetActivity.kt               # #1170: extend LockedActivity, INVALID_APPWIDGET_ID guard, await update before finish
    │       │       └── NoteWidget.kt                            # #1170: load initial note in provideGlance inside runCatching
    └── test/kotlin/com/philkes/notallyx/                        # #1189/#1179/#1172, #1162, #1170, #1168, #1192, #1174 tests

desktopApp/
└── src/
    ├── desktopMain/kotlin/com/philkes/notallyx/desktop/
    │   ├── DesktopNavDisplay.kt                                 # #1168: pass PdfExporter & FilePicker to editors; #1169: wire Desktop settings export/import
    │   ├── DesktopPreferencesStore.kt                           # #1169: exportToJson() & importFromJson() with sanitization/clamping
    │   └── di/DesktopModule.kt                                  # #1168: bind DesktopPdfExporter instead of NoOpPdfExporter
    └── desktopTest/kotlin/com/philkes/notallyx/desktop/         # #1168, #1169, #1183, #1194, #1189 Desktop E2E tests
```

**Structure Decision**: Existing 4-module KMP layout (`:shared`, `:composeApp`, `:app`, `:desktopApp`) is preserved without adding new Gradle modules. All cross-platform business logic, data sanitization, and Desktop PDF generation live in `:shared`; shared Compose UI and ViewModels live in `:composeApp`; Android-only services, workers, manifest, and Glance widgets live in `:app`; Desktop DI and preferences wiring live in `:desktopApp`.

## Complexity Tracking

No Constitution Check violations require justification. The sole new third-party dependency (`io.github.openhtmltopdf:openhtmltopdf-pdfbox:1.2.4`) is scoped exclusively to `:shared`'s `desktopMain` source set to deliver full readable Desktop PDF export (`FR-014`) with zero Android APK size impact.
