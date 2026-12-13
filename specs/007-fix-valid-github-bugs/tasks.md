---

description: "Actionable, dependency-ordered task list for remediating all 18 valid & partially-valid GitHub bug issues (#1154–#1194)"
---

# Tasks: Remediation of All 18 Valid & Partially-Valid GitHub Bug Issues

**Input**: Design documents from `/specs/007-fix-valid-github-bugs/`

**Prerequisites**: `plan.md` (required), `spec.md` (required for user stories), `research.md`, `data-model.md`, `contracts/`, `quickstart.md`

**Tests**: Included per specification assumptions and Constitution Principle VI (multi-layer regression coverage across `:shared`, `:composeApp`, `:app`, and `:desktopApp`). Write failing tests first within each story before implementing fixes.

**Organization**: Tasks are grouped by user story (`US1`–`US13`) in priority order (`P1` → `P2` → `P3`) to enable independent implementation, testing, and incremental delivery.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks in the same phase)
- **[Story]**: Maps task to its User Story (`[US1]`–`[US13]`; omitted in Setup, Foundational, and Polish phases)
- Every task includes exact repository-relative file paths and explicit constraints from `data-model.md` and `contracts/`.

---

## Phase 1: Setup (Shared Infrastructure & Dependencies)

**Purpose**: Register the Desktop-only PDF rendering dependency and add localized string resources required by new user-facing error and recovery messages (Constitution Principle I).

- [X] T001 Add `openhtmltopdf = "1.2.4"` and `openhtmltopdf-pdfbox = { group = "io.github.openhtmltopdf", name = "openhtmltopdf-pdfbox", version.ref = "openhtmltopdf" }` to `gradle/libs.versions.toml`
- [X] T002 Add `implementation(libs.openhtmltopdf.pdfbox)` exclusively to the `desktopMain` source set in `shared/build.gradle.kts` (verifying zero impact on `androidMain`)
- [X] T003 [P] Add localized string resources for audio recording start failure, PDF export failure, transient offline backup notice, and legacy encrypted database recovery dialog in `shared/src/androidMain/res/values/strings.xml` and `composeApp/src/commonMain/composeResources/values/strings.xml`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Shared Android SAF truncating output stream helper used by both backup writers (US1) and Android PDF export (US4).

**⚠️ CRITICAL**: Complete before starting US1 and US4.

- [X] T004 Write unit test verifying `ContentResolver.openTruncatingOutputStream(uri)` tries `"wt"` first, falls back to `"w"` when `"wt"` throws `IllegalArgumentException`/`UnsupportedOperationException`, ignores non-seekable pipe `IOException("Illegal seek")` on `channel.truncate(0)`, truncates seekable streams when shrinking, and throws `IOException` when `openOutputStream` returns `null` in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/core/common/extensions/AndroidExtensionsTruncateTest.kt`
- [X] T005 Implement `ContentResolver.openTruncatingOutputStream(uri: Uri): OutputStream` honoring the exact fallback, pipe `ESPIPE` tolerance, and non-null `IOException` contract in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/common/extensions/AndroidExtensions.kt`

**Checkpoint**: Foundation ready — user story phases can now execute independently in priority order or in parallel.

---

## Phase 3: User Story 1 - Reliable Auto-Backup & Manual Backup with Cloud and External Folders (Priority: P1) 🎯 MVP

**Goal**: Eliminate SAF pipe seek crashes (`#1190`, `#1181`), false "Auto Backup failed" alerts on coroutine cancellation (`#1189`, `#1179`, `#1172`), swallowed cloud SHA-256 read-back errors (`#1171`), and unhandled cloud download failures (`#1154`).

**Independent Test**: Run Robolectric/host tests simulating a pipe-backed SAF provider, shrink-overwrite on a local file, `JobCancellationException` preemption during `createBackup`/`autoBackupOnSave`, delayed/unreadable cloud SAF read-back, and `FileNotFoundException` reading an existing `NotallyX_AutoBackup.zip`.

### Tests for User Story 1

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T006 [P] [US1] Add tests for `DigestOutputStream` verification, preserved read-back `Throwable` cause, retry backoff (`0ms`, `250ms`, `750ms`), and `content://` cloud fallback verification in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/core/common/extensions/ZipVerificationExtensionsTest.kt`
- [X] T007 [P] [US1] Add Robolectric tests verifying `createBackup`, `autoBackupOnSave`, and `requireBackupFolder` rethrow `CancellationException` without calling `tryPostErrorNotification`, clean up partial files on cancellation, and handle `FileNotFoundException` reading existing cloud `NotallyX_AutoBackup.zip` in `app/src/test/kotlin/com/philkes/notallyx/feature/migration/backup/AutoBackupResilienceTest.kt`

### Implementation for User Story 1

- [X] T008 [P] [US1] Add streaming SHA-256 `DigestOutputStream` helper and retry-with-backoff + preserved-cause verification helper in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/common/extensions/ZipVerificationExtensions.kt`
- [X] T009 [P] [US1] Replace `openOutputStream` + `channel.truncate(0)` with `openTruncatingOutputStream(fileUri)` in `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/backup/DatabaseBackupExtensions.kt`
- [X] T010 [US1] Update `exportAsZip` to use `openTruncatingOutputStream(fileUri)` (failing explicitly on null stream), compute `DigestOutputStream` SHA-256, and verify with backoff + preserved cause + cloud `content://` fallback in `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/backup/ExportExtensions.kt`
- [X] T011 [US1] Update `writeFileVerified`, `createBackup`, `autoBackupOnSave`, and `requireBackupFolder` to use `openTruncatingOutputStream`, add `catch (e: CancellationException)` cleanup + rethrow before `catch (e: Exception)`, handle `FileNotFoundException`/`IOException` on existing cloud backup read (falling back to full backup or transient offline notice), and apply verified backoff read-back in `app/src/main/java/com/philkes/notallyx/feature/migration/backup/AutoBackupExtensions.kt`

**Checkpoint**: User Story 1 is independently functional and testable (MVP backup reliability complete).

---

## Phase 4: User Story 2 - Bounded Cache Storage & Automatic Cleanup of Temporary Files (Priority: P1)

**Goal**: Stop cache explosion (`#1162`) by sweeping orphaned temp artifacts on startup, removing redundant 3× `copyRecursively` staging, moving import cleanup into `finally`, and coalescing rapid `performCheckBackupOnSave` triggers via WorkManager.

**Independent Test**: Seed `cacheDir` with stale `auto_backup_*`, `export*.tmp`, `NotallyDatabase*`, `previous*.zip`, `copy*.zip`, `import_*`, `backup/`, `exported/` entries; invoke startup cleanup, failed password import, and rapid backup-on-save triggers; assert 0 orphaned cache entries remain and `AutoBackupOnSaveWorker` coalesces via `ExistingWorkPolicy.REPLACE`.

### Tests for User Story 2

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T012 [P] [US2] Add unit tests verifying `CacheCleanupManager.sweepOrphanedCache` removes orphaned backup/import/export cache entries while preserving active `audio_records/Temp.m4a` when recording, and verifying `AutoBackupOnSaveWorker` coalescing in `app/src/test/kotlin/com/philkes/notallyx/feature/migration/backup/CacheCleanupManagerTest.kt`
- [X] T013 [P] [US2] Add host test verifying `ImportExtensions` clears `cacheDir/backup/` inside `finally` when import fails (e.g., wrong password or corrupt ZIP) in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/feature/migration/backup/ImportExtensionsCleanupTest.kt`

### Implementation for User Story 2

- [X] T014 [P] [US2] Move `databaseFolder.clearDirectory()` into a `finally` block in `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/backup/ImportExtensions.kt`
- [X] T015 [P] [US2] Create `CacheCleanupManager` sweeping `auto_backup_*`, `export*.tmp`, `NotallyDatabase*`, `previous*.zip`, `copy*.zip`, `import_*`, `backup/`, and `exported/` on `Dispatchers.IO` coordinated with backup mutexes in `app/src/main/java/com/philkes/notallyx/feature/migration/backup/CacheCleanupManager.kt`
- [X] T016 [P] [US2] Create `AutoBackupOnSaveWorker` (`CoroutineWorker`) executing coalesced backup-on-save safely and rethrowing `CancellationException` in `app/src/main/java/com/philkes/notallyx/feature/migration/backup/AutoBackupOnSaveWorker.kt`
- [X] T017 [US2] Eliminate `previousDir.copyRecursively(newDir)` (update `previousDir` in place) and update `performCheckBackupOnSave()` to enqueue `AutoBackupOnSaveWorker` with unique work name `"AutoBackupOnSave"` and `ExistingWorkPolicy.REPLACE` in `app/src/main/java/com/philkes/notallyx/feature/migration/backup/AutoBackupExtensions.kt`
- [X] T018 [US2] Invoke `CacheCleanupManager.sweepOrphanedCache(cacheDir)` asynchronously on `Dispatchers.IO` during startup in `app/src/main/java/com/philkes/notallyx/NotallyXApplication.kt`

**Checkpoint**: User Story 2 is independently functional and testable; cache growth vectors are eliminated.

---

## Phase 5: User Story 3 - Reliable Home Screen Widget Placement & Lock Privacy (Priority: P1)

**Goal**: Fix launcher `"Failed to read the app data. Cannot start the app."` error (`#1170`), close biometric lock bypass on widget configuration, guard `INVALID_APPWIDGET_ID`, await DataStore + Glance updates before `finish()`, and prevent initial empty widget flashes / unguarded DB crashes.

**Independent Test**: Run Robolectric manifest & activity tests verifying `ConfigureWidgetActivity` and `NoteWidgetReceiver` are `exported="true"`, `ConfigureWidgetActivity` extends `LockedActivity`, `INVALID_APPWIDGET_ID` exits with `RESULT_CANCELED`, `onNotePicked` awaits persistence before `finish()`, and `NoteWidget.provideGlance` handles DB init errors cleanly.

### Tests for User Story 3

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T019 [P] [US3] Add Robolectric test asserting merged manifest sets `android:exported="true"` on both `ConfigureWidgetActivity` and `NoteWidgetReceiver`, `ConfigureWidgetActivity` extends `LockedActivity`, `INVALID_APPWIDGET_ID` finishes with `RESULT_CANCELED` without writing preferences, and `onNotePicked` persists before finishing in `app/src/test/kotlin/com/philkes/notallyx/feature/widget/ConfigureWidgetActivityTest.kt`

### Implementation for User Story 3

- [X] T020 [P] [US3] Change `android:exported="false"` to `android:exported="true"` on both `ConfigureWidgetActivity` and `NoteWidgetReceiver` in `app/src/main/AndroidManifest.xml`
- [X] T021 [P] [US3] Add `suspend fun updateWidgetSuspend(id: Int, noteId: Long, noteType: Type)` (awaiting DataStore write completion) in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/preference/NotallyXPreferences.kt`
- [X] T022 [US3] Update `ConfigureWidgetActivity` to extend `LockedActivity`, early-exit with `RESULT_CANCELED` when `id == AppWidgetManager.INVALID_APPWIDGET_ID`, and await `preferences.updateWidgetSuspend` + `NoteWidget.updateWidgetSuspend` in `lifecycleScope.launch` before `setResult(RESULT_OK)` and `finish()` in `app/src/main/java/com/philkes/notallyx/feature/widget/ConfigureWidgetActivity.kt`
- [X] T023 [US3] Update `NoteWidget.provideGlance` to load initial `BaseNote?` on `Dispatchers.IO` inside `runCatching` before `provideContent` (avoiding empty `"Select note"` flash and uncaught DB init crashes) in `app/src/main/java/com/philkes/notallyx/feature/widget/NoteWidget.kt`

**Checkpoint**: User Story 3 is independently functional and testable.

---

## Phase 6: User Story 4 - Readable Single & Batch PDF Note Exports on Android and Desktop (Priority: P1)

**Goal**: Fix unreadable/0-byte single and batch PDF exports on Android and implement real readable JVM PDF export on Desktop (`#1168`).

**Independent Test**: Run Android host/Robolectric tests for `PdfExtensions` lifecycle, `AndroidPdfExporter` temp-file isolation + `%PDF-` validation + failure cleanup, and serialized batch exports; run Desktop tests verifying `DesktopPdfExporter` generates valid `%PDF-` files whose extracted text (via PDFBox `Loader.loadPDF` + `PDFTextStripper`) matches exported text notes and checklists.

### Tests for User Story 4

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T024 [P] [US4] Add Desktop unit test verifying `DesktopPdfExporter.exportHtmlToPdf` writes non-empty `%PDF-` files with accurate extracted text for rich-text notes, nested checklists, Unicode text, and multi-page notes, cleans up temp files, and returns `Result.failure` on invalid target paths in `shared/src/desktopTest/kotlin/com/philkes/notallyx/feature/migration/backup/DesktopPdfExporterTest.kt`
- [X] T025 [P] [US4] Add Android Robolectric/host tests verifying `PdfExtensions` attaches `WebViewClient` before `loadDataWithBaseURL`, closes `ParcelFileDescriptor` before `onSuccess`, validates `%PDF-` header, and `AndroidPdfExporter` serializes concurrent exports with unique temp files cleaned in `finally` in `app/src/test/kotlin/com/philkes/notallyx/feature/migration/backup/AndroidPdfExportTest.kt`
- [X] T026 [P] [US4] Add ViewModel test verifying `NotesRouteViewModel` batch PDF export runs sequentially without overwriting temp files and emits user error feedback on failure in `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/viewmodel/main/NotesRouteViewModelTest.kt`

### Implementation for User Story 4

- [X] T027 [P] [US4] Fix `PdfExtensions.kt`: attach `webViewClient` before `loadDataWithBaseURL`, guard `onPageFinished` with `AtomicBoolean`, call `adapter.onStart()` / `adapter.onFinish()` / `webView.destroy()`, open `ParcelFileDescriptor` with `"rwt"`, close FD in both `onWriteFinished` and `onWriteFailed` before callbacks, and validate non-empty `pages`, `length() > 0`, and `%PDF-` prefix in `shared/src/androidMain/kotlin/android/print/PdfExtensions.kt`
- [X] T028 [P] [US4] Implement `DesktopPdfExporter : PdfExporter` using `Jsoup` HTML→XHTML normalization + `openhtmltopdf-pdfbox` (`PdfRendererBuilder`) on `Dispatchers.IO` with system Unicode TrueType font discovery, isolated temp file, `%PDF-` header check, atomic target write, and `finally` cleanup in `shared/src/desktopMain/kotlin/com/philkes/notallyx/feature/migration/backup/DesktopPdfExporter.kt`
- [X] T029 [US4] Update `AndroidPdfExporter` to serialize via `Mutex`, use unique temp files (`File.createTempFile("export_", ".pdf", ...)`), copy on `Dispatchers.IO` via `openTruncatingOutputStream` + `.use` on `InputStream`, validate `%PDF-`, and delete temp file in `finally` in `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/backup/AndroidPdfExporter.kt`
- [X] T030 [US4] Update `NoteExportExtensions.kt` to use unique temp files deleted in `finally`, `.use` on `InputStream`, `openTruncatingOutputStream` on `Dispatchers.IO`, and remove destructive `clearDirectory()` calls during concurrent batch exports in `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/backup/NoteExportExtensions.kt`
- [X] T031 [US4] Serialize batch PDF exports sequentially through `AndroidPdfExporter` and emit error toast + delete empty 0-byte placeholder file on failure in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/main/routes/notes/NotesRouteViewModel.kt`, `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteViewModel.kt`, and `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditListViewModel.kt`
- [X] T032 [US4] Bind `single<PdfExporter> { DesktopPdfExporter() }` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt` and wire `EditAction.EXPORT` → `ExportFileType.PDF` via `FilePicker` + `PdfExporter` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteRoute.kt`, `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditListRoute.kt`, and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`
- [X] T033 [US4] Add Desktop E2E workflow test exporting a text note and checklist to PDF via UI and verifying valid `%PDF-` output and extracted note text in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopEditorWorkflowTest.kt`

**Checkpoint**: User Story 4 is independently functional and testable across both Android and Desktop.

---

## Phase 7: User Story 5 - Safe Reminder Editing Without Creating Spurious Empty Notes (Priority: P1)

**Goal**: Prevent ghost empty note creation when tapping Reminders during note loading or when an existing note ID cannot be loaded (`#1173`).

**Independent Test**: Run host ViewModel tests simulating delayed `BaseNoteDao.get(42L)` while dispatching `EditAction.REMINDERS` immediately, plus missing `noteId = 99999L`, verifying 0 spurious empty notes are inserted and `NavigateBack` + toast fire on missing notes.

### Tests for User Story 5

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T034 [P] [US5] Add unit tests verifying `NoteModel.setState(existingId)` awaits non-null `BaseNoteDao` and returns `false` without calling `createBaseNote` when `existingId != 0L` is missing in `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/editor/NoteModelTest.kt`
- [X] T035 [P] [US5] Add unit tests verifying `EditNoteViewModel` and `EditListViewModel` await `initJob?.join()` before handling `EditAction.REMINDERS` (opening reminders for existing `id` with 0 new notes inserted) and emit `NavigateBack` when an existing note cannot be found in `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/editor/EditListLogicTest.kt`

### Implementation for User Story 5

- [X] T036 [US5] Resolve `BaseNoteDao` via `database.filterNotNull().first().getBaseNoteDao()` and make `setState(id)` return `Boolean` without calling `createBaseNote(createInDb)` when `id != 0L && baseNote == null` in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/NoteModel.kt`
- [X] T037 [US5] Track `initJob: Job?`, await `initJob?.join()` before handling `EditAction.REMINDERS` (and other `id`-dependent actions), and emit toast + `NavigateBack` when `setState` returns `false` in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteViewModel.kt` and `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditListViewModel.kt`
- [X] T038 [US5] Disable mutating top-bar actions while `state.isLoading == true` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreen.kt`

**Checkpoint**: User Story 5 is independently functional and testable.

---

## Phase 8: User Story 6 - Unobstructed Note & Checklist Scrolling (Priority: P1)

**Goal**: Fix bottom-line clipping under system navigation bars/IME in text notes and unify checklist scrolling into a single `LazyColumn` so "Add Item" and checked items are never pushed off-screen (`#1194`).

**Independent Test**: Run Compose UI tests on Android and Desktop with a 50-line text note and a 40-item checklist (30 unchecked + 10 checked), scrolling to the bottom and verifying the last text line, "Add Item", and last checked item are visible and reachable.

### Tests for User Story 6

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T039 [P] [US6] Add Compose test verifying a 40-item checklist (30 unchecked + 10 checked) scrolls smoothly to "Add Item" and the final checked item in `app/src/test/kotlin/com/philkes/notallyx/feature/editor/EditListScreenTest.kt`
- [X] T040 [P] [US6] Add Desktop UI test verifying long checklist scrolling reaches "Add Item" and checked items in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopChecklistWorkflowTest.kt`

### Implementation for User Story 6

- [X] T041 [P] [US6] Apply `.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))` to the default bottom bar `Row` and clean `innerPadding` + `consumeWindowInsets(innerPadding)` + `imePadding()` to the scrollable text note `Column` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreen.kt`
- [X] T042 [US6] Unify unchecked items, optional "Add Item" row (`key = "add_item_row"`), optional checked header/divider (`key = "checked_divider"`), and checked items into a single `LazyColumn(state = listState, modifier = Modifier.weight(1f))` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditListScreen.kt`

**Checkpoint**: User Story 6 is independently functional and testable on Android and Desktop (and prepares unified `LazyColumn` for US9).

---

## Phase 9: User Story 7 - Safe Settings Upgrade Migration & Resilient Settings Import/Export (Priority: P1)

**Goal**: Prevent v7.11.x upgrade `ClassCastException` on integer-typed float preferences, strip `JsonNull` and clamp numeric bounds on JSON import, handle ungranted `backupsFolder` URIs after restart, remove dead buggy legacy helper, and add Desktop settings export/import parity (`#1169`).

**Independent Test**: Run Android host tests migrating legacy `SharedPreferences` containing `Int` `textSizeNoteEditor = 16`, importing JSON with `16`, `null` fields, invalid `widgetNoteTypes`, and `maxTitle = 0` / `textSizeNoteEditor = -5`, verifying `EXTRA_SHOW_IMPORT_BACKUPS_FOLDER` flow, and running Desktop E2E settings export/import round-trip.

### Tests for User Story 7

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T043 [P] [US7] Add migration tests verifying `SharedPreferencesToUserPreferencesMigration` safely converts legacy `Int` `textSizeNoteEditor = 16`, `textSizeOverview = 16`, and `Int` `periodicBackupLastExecution` without `ClassCastException` in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/preference/DataStoreMigrationTest.kt`
- [X] T044 [P] [US7] Add import/export tests covering integer `textSizeNoteEditor: 16`, `JsonNull` keys, unknown enum entries in `widgetNoteTypes`, and out-of-range numeric clamping (`textSizeNoteEditor`, `textSizeOverview`, `maxTitle >= 1`, `maxLines >= 0`, `maxItems >= 0`, `maxLabels >= 0`) via `NotallyXPreferences.import` in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/preference/NotallyXPreferencesImportExportTest.kt`
- [X] T045 [P] [US7] Add ViewModel test verifying `SettingsViewModel.finishImportPreferences` reads `userDataStore.data.first()` and defers/prompts for ungranted `content://` `backupsFolder` URIs in `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/viewmodel/main/fragment/SettingsViewModelTest.kt`
- [X] T046 [P] [US7] Add Desktop workflow test verifying Settings export to file and import from file (including integer text sizes and `null` keys) round-trip cleanly in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopSettingsWorkflowTest.kt`

### Implementation for User Story 7

- [X] T047 [P] [US7] Replace raw `sp.getFloat`/`sp.getInt`/`sp.getLong`/`sp.getBoolean` calls with type-safe `sp.all` coercion helpers (`safeFloat`, `safeInt`, `safeLong`, `safeBoolean`) in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/preference/migration/SharedPreferencesToUserPreferencesMigration.kt`
- [X] T048 [P] [US7] Update `LegacyNotallyXPreferences.normalize` to strip `JsonNull` values, drop unrecognized enum values in `widgetNoteTypes`, and coerce per-key primitives without aborting the whole import in `shared/src/commonMain/kotlin/com/philkes/notallyx/core/preference/LegacyNotallyXPreferences.kt`
- [X] T049 [P] [US7] Add `UserPreferences.sanitized()` clamping `textSizeNoteEditor`/`textSizeOverview` (`10f..36f`), `maxTitle` (`>= 1`), `maxLines`/`maxItems`/`maxLabels` (`>= 0`), `autoSaveAfterIdleTime`, and `autoRemoveDeletedNotesAfterDays` in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/preference/model/UserPreferences.kt`
- [X] T050 [US7] Apply `sanitized()` inside `NotallyXPreferences.import()` in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/preference/NotallyXPreferences.kt` and remove dead buggy `Context.importPreferences` from `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/backup/PreferenceBackupExtensions.kt`
- [X] T051 [US7] Update `SettingsViewModel.finishImportPreferences` to read `userDataStore.data.first()` and guard ungranted `content://` `backupsFolder` URIs in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/settings/SettingsViewModel.kt`, check URI permission before startup backup in `app/src/main/java/com/philkes/notallyx/NotallyXApplication.kt`, and forward/handle `EXTRA_SHOW_IMPORT_BACKUPS_FOLDER` in `app/src/main/java/com/philkes/notallyx/feature/main/MainActivity.kt` and `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/main/NotallyApp.kt`
- [X] T052 [US7] Add `exportToJson()` and `importFromJson(jsonString)` (with `LegacyNotallyXPreferences.normalize` + numeric clamping) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopPreferencesStore.kt` and wire `SettingsAction.RequestExportSettings` / `RequestImportSettings` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsRoute.kt` and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`

**Checkpoint**: User Story 7 is independently functional and testable across Android and Desktop.

---

## Phase 10: User Story 8 - Dependable Audio Recording When External Cache Is Unavailable (Priority: P2)

**Goal**: Resolve temp audio recordings inside internal `cacheDir/audio_records/Temp.m4a`, unify discard cleanup path, and emit honest errors instead of faking `RECORDING` when `prepareRecorder()` fails (`#1192`).

**Independent Test**: Run Robolectric/host tests with `externalCacheDir == null` confirming `getTempAudioFile()` points inside `cacheDir/audio_records/Temp.m4a` matching `RecordAudioViewModel`, and forcing `prepareRecorder()` failure confirming `AudioRecordService` stays non-recording and emits an error.

### Tests for User Story 8

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T053 [P] [US8] Add Robolectric test verifying `Context.getTempAudioFile()` returns `cacheDir/audio_records/Temp.m4a` even when `externalCacheDir == null` and verifying `AudioRecordService.start()` does not transition to `RECORDING` and emits an error callback when `prepareRecorder()` fails in `app/src/test/kotlin/com/philkes/notallyx/feature/media/audio/AudioRecordServiceTest.kt`
- [X] T054 [P] [US8] Update `RecordAudioViewModelTest` to assert discard deletes the exact temp file path used by `getTempAudioFile()` and handles recorder init error feedback in `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/media/audio/RecordAudioViewModelTest.kt`

### Implementation for User Story 8

- [X] T055 [P] [US8] Change `Context.getTempAudioFile()` to `File(File(cacheDir, "audio_records").apply { mkdirs() }, "Temp.m4a")` in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/common/extensions/IOExtensions.kt`
- [X] T056 [US8] Update `AudioRecordService.start()` to abort without setting `_status = RECORDING` and expose/notify error state when `prepareRecorder()` leaves `recorder == null` in `app/src/main/java/com/philkes/notallyx/feature/media/audio/AudioRecordService.kt` and propagate error toast in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/media/audio/RecordAudioViewModel.kt`

**Checkpoint**: User Story 8 is independently functional and testable.

---

## Phase 11: User Story 9 - Reliable In-Note Search Navigation & Highlighting (Priority: P2)

**Goal**: Ensure single-match search Next/Prev arrows always re-trigger scrolling, fix checklist match counting/highlighting/scrolling across both unchecked and checked items (zero cross-item false matches), and wire Desktop checklist search (`#1183`).

**Dependency Note**: Builds on the unified single `LazyColumn` created in US6 (`T042`).

**Independent Test**: Run unit and UI tests on Android and Desktop searching a single-match query (scrolling away then clicking Next/Prev), searching a checked item, and searching a cross-item phrase `"foo bar"`.

### Tests for User Story 9

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T057 [P] [US9] Add unit tests verifying `SearchState.scrollTrigger` increments on Next/Prev when `resultsCount == 1`, per-item match counting returns `0` for cross-item `"foo bar"`, and `resolveChecklistMatchLazyIndex` maps unchecked and checked item matches to exact unified `LazyColumn` indices in `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/editor/EditListLogicTest.kt`
- [X] T058 [P] [US9] Add Desktop UI test verifying checklist in-note search (`EditAction.SEARCH`, query input, single-match Next/Prev scroll, checked-item match, and Close Search) in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopChecklistWorkflowTest.kt`

### Implementation for User Story 9

- [X] T059 [P] [US9] Add `val scrollTrigger: Int = 0` to `SearchState` and add pure helpers `countChecklistMatches` and `resolveChecklistMatchLazyIndex` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreenState.kt`
- [X] T060 [US9] Increment `scrollTrigger` on Next/Prev/Query change in `EditNoteViewModel.kt`, `EditListViewModel.kt`, and common `EditNoteRoute.kt`, and replace `items.joinToString(" ")` with `countChecklistMatches` over `activeItems + checkedItems` in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditListViewModel.kt`
- [X] T061 [US9] Key scroll `LaunchedEffect` on `(searchState.isActive, searchState.query, searchState.resultPos, searchState.scrollTrigger)` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditNoteScreen.kt` and `EditListScreen.kt`, apply `createSearchHighlightListItemTransformation` to checked rows, and scroll using `resolveChecklistMatchLazyIndex` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditListScreen.kt`
- [X] T062 [US9] Wire `EditAction.SEARCH`, `SearchQueryChanged`, `NextSearchResult`, `PrevSearchResult`, and `CloseSearch` (with `scrollTrigger` and `countChecklistMatches`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditListRoute.kt`

**Checkpoint**: User Story 9 is independently functional and testable across Android and Desktop.

---

## Phase 12: User Story 10 - Reliable Editor State Preservation Across Idle & Background Termination (Priority: P2)

**Goal**: Persist edits on `ON_STOP` before background process kill, restore newly created note ID via `SavedStateHandle` to prevent duplicate empty notes on relaunch, and remove `!!` force-unwraps on nullable storage/DAO references (`#1163`).

**Dependency Note**: Touches `EditNoteViewModel`, `EditListViewModel`, and `NoteModel` (run after US5 `T036`–`T037` to avoid merge conflicts).

**Independent Test**: Run ViewModel tests simulating `SavedStateHandle` restoration when `key.noteId == null`, verifying `saveOnBackground()` persists dirty edits cleanly, and testing missing `imageRoot`/`filesRoot`/`baseNoteDao` without throwing `NullPointerException`.

### Tests for User Story 10

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T063 [P] [US10] Add unit tests verifying `EditNoteViewModel` and `EditListViewModel` persist resolved `noteId` in `SavedStateHandle`, reopen the same note on `Init(noteId = null)` after simulated process death (0 duplicate notes), save on `saveOnBackground()`, and safely handle null `imageRoot`/`filesRoot`/`baseNoteDao` without NPE in `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/editor/EditorProcessDeathTest.kt`

### Implementation for User Story 10

- [X] T064 [US10] Inject `savedStateHandle: SavedStateHandle`, persist `KEY_NOTE_ID = "editor_note_id"` whenever `id > 0L`, resolve `key.noteId?.takeIf { it > 0L } ?: savedStateHandle.get<Long>(KEY_NOTE_ID) ?: 0L`, add non-blocking `saveOnBackground()`, and replace `baseNoteDao!!` with safe null handling in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteViewModel.kt`, `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditListViewModel.kt`, and Koin bindings in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/di/ComposeFeatureModule.kt`
- [X] T065 [P] [US10] Replace `imageRoot!!` and `filesRoot!!` force-unwraps with null-safe checks + user error feedback in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/NoteModel.kt`
- [X] T066 [P] [US10] Add `LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.saveOnBackground() }` in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/AndroidEditNoteRoute.kt` and `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/AndroidEditListRoute.kt`

**Checkpoint**: User Story 10 is independently functional and testable.

---

## Phase 13: User Story 11 - Resilient Media Folder Initialization on Fresh Installs & Storage Lookups (Priority: P2)

**Goal**: Eliminate first-launch `FileAlreadyExistsException` crashes (`#1157`) by avoiding external directory creation on read-only/private-migration paths and hardening `createDirectory()` for broken symlinks and FUSE delete failures.

**Independent Test**: Run Android host tests placing a regular file and a broken symlink at external `Images`, verifying read-only checks return `null` without creating directories, `migrateAllAttachments(toPrivate = true)` succeeds without crashing, and write-time `createDirectory()` removes or renames conflicting files safely.

### Tests for User Story 11

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T067 [P] [US11] Add Android host tests covering `getExternalMediaDirectoryIfExists` (no dir creation), broken symlink detection (`LinkOption.NOFOLLOW_LINKS`), FUSE-unremovable file rename fallback (`Images_conflict_<ts>`), and `DataSchemaMigrations.moveAttachments` resilience in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/core/common/extensions/MediaDirectoryResilienceTest.kt`

### Implementation for User Story 11

- [X] T068 [US11] Add read-only `getExternalMediaDirectoryIfExists(name)` (never calls `createDirectory()`), use it in `migrateAllAttachments(toPrivate = true)` and `resolveAttachmentFile()`, and harden `getDirectory()`/`createDirectory()` with `Files.exists(path, LinkOption.NOFOLLOW_LINKS)`, `Files.deleteIfExists(path)`, and `${name}_conflict_${timestamp}` rename fallback in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/common/extensions/IOExtensions.kt`
- [X] T069 [P] [US11] Update fallback lookup in `resolveAttachmentFile` to perform read-only existence check without creating external media directories in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/platform/AndroidPathProvider.kt`
- [X] T070 [P] [US11] Guard `DataSchemaMigrations.moveAttachments` against non-fatal external media directory conflicts when migrating to private storage in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/database/DataSchemaMigrations.kt`

**Checkpoint**: User Story 11 is independently functional and testable.

---

## Phase 14: User Story 12 - Safe Recovery & Transition for Legacy Encrypted Note Libraries (Priority: P2)

**Goal**: Preserve uncommitted `-wal`/`-shm` pages during automatic legacy SQLCipher startup decryption, back up & surface recoverable errors instead of crash-looping on corrupt/unreadable legacy DBs, unify `pendingCipher`, and separate `CryptoObject` from `DEVICE_CREDENTIAL` (`#1174`).

**Independent Test**: Run host/Robolectric tests simulating legacy SQLCipher DB decryption with companion `-wal`/`-shm` files, simulating corrupt encrypted DB startup (asserting backup files exist and no crash loop), verifying `DatabaseTransitionManager.pendingCipher` handoff, and verifying `LockUtils` never pairs `CryptoObject` with `DEVICE_CREDENTIAL`.

### Tests for User Story 12

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T071 [P] [US12] Add tests verifying `NotallyDatabase.decryptDatabaseOnStartupIfNeeded` copies companion `-wal`/`-shm` files and backs up DB files + sets recoverable `startupDecryptionError` state on corruption/key failure without crash-looping in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/data/NotallyDatabaseCorruptionTest.kt`
- [X] T072 [P] [US12] Add unit test verifying `LockUtils.showBiometricOrPinPrompt` never passes `CryptoObject` alongside `DEVICE_CREDENTIAL` in `app/src/test/kotlin/com/philkes/notallyx/utils/security/AuthenticatorProviderTest.kt`

### Implementation for User Story 12

- [X] T073 [US12] Update `NotallyDatabase.decryptDatabaseOnStartupIfNeeded()` and `setupEncryption()` to copy companion `-wal` and `-shm` files alongside `dbFile`, and on decryption failure call `backupDatabaseFiles()` and expose recoverable `startupDecryptionError` state instead of falling through to crash-looping `initializeDecryption()` in `shared/src/androidMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabase.kt`
- [X] T074 [P] [US12] Remove duplicate `pendingCipher` from `DatabaseTransitionActivity`, read/clear canonical `DatabaseTransitionManager.pendingCipher`, and replace `fallbackDatabaseEncryptionKey.value!!` with null-safe handling in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/backup/DatabaseTransitionManager.kt` and `app/src/main/java/com/philkes/notallyx/feature/migration/backup/DatabaseTransitionActivity.kt`
- [X] T075 [P] [US12] Update `LockUtils.showBiometricOrPinPrompt` so `CryptoObject` is only passed with `BIOMETRIC_STRONG` alone (never combined with `DEVICE_CREDENTIAL`) in `app/src/main/java/com/philkes/notallyx/core/security/LockUtils.kt`
- [X] T076 [US12] Observe `NotallyDatabase.startupDecryptionError` and present a recoverable user dialog (pointing to backed-up files / restore backup action) in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/main/NotallyApp.kt`

**Checkpoint**: User Story 12 is independently functional and testable.

---

## Phase 15: User Story 13 - Accurate Alphabetical Label Ordering After Import (Priority: P3)

**Goal**: Assign descending `order` ranks (`maxOrder + sortedNewLabels.size - index`) to ascending imported labels so `LabelDao`'s `ORDER BY \`order\` DESC, value ASC` displays imported labels in ascending alphabetical order `A → Z` on Android and Desktop (`#1189` comment).

**Independent Test**: Import labels `Alpha`, `Beta`, `Gamma` into both empty and custom-ordered label tables via `CommonDao`, `NotesImporter`, and `XmlParserExtensions`, and verify `LabelDao` returns `Alpha`, `Beta`, `Gamma` in ascending order while preserving existing custom label ranks.

### Tests for User Story 13

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [X] T077 [P] [US13] Add host tests verifying `NotesImporter`, `CommonDao`, and `XmlParserExtensions` import labels `Alpha`, `Beta`, `Gamma` in ascending display order (`A → Z`) while preserving existing custom-ordered labels in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/data/imports/NotesImporterTest.kt`
- [X] T078 [P] [US13] Add Desktop test verifying imported labels render in ascending order `Alpha`, `Beta`, `Gamma` in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopLabelsWorkflowTest.kt`

### Implementation for User Story 13

- [X] T079 [P] [US13] Assign `order = maxOrder + sortedNewLabels.size - index` for ascending imported labels in `shared/src/commonMain/kotlin/com/philkes/notallyx/data/dao/CommonDao.kt`
- [X] T080 [P] [US13] Assign `order = maxOrder + sortedNewLabels.size - index` for ascending imported labels in `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/imports/NotesImporter.kt` and `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/imports/XmlParserExtensions.kt`

**Checkpoint**: All 13 User Stories (all 18 GitHub bug issues) are independently functional and verified.

---

## Phase 16: Polish & Cross-Cutting Verification

**Purpose**: Formatting, full cross-platform test verification, visual regression checks, and `quickstart.md` sign-off.

- [X] T081 Format all modified Kotlin files with `./gradlew ktfmtFormat` and verify zero violations via `./gradlew ktfmtCheck`
- [X] T082 [P] Run shared module tests across Desktop and Android host targets: `./gradlew :shared:desktopTest :shared:testAndroidHostTest`
- [X] T083 [P] Run Compose presentation host tests: `./gradlew :composeApp:testAndroidHostTest`
- [X] T084 [P] Run Desktop application build & full E2E test suite: `./gradlew :desktopApp:verifyDesktopBuild`
- [X] T085 Run Android app unit/Robolectric tests and Roborazzi visual verification: `./gradlew :app:testDebugUnitTest verifyRoborazziDebug` (updating golden snapshots only if intentionally changed by `EditScreen`/`EditListScreen` inset/layout fixes)
- [X] T086 Execute full validation checklist against `specs/007-fix-valid-github-bugs/quickstart.md` verifying `SC-001` through `SC-014`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1: `T001`–`T003`)**: Starts immediately — blocks US4 (`T001`–`T002` for Desktop PDF dependency) and new error string references (`T003`).
- **Foundational (Phase 2: `T004`–`T005`)**: Depends on Phase 1 — blocks US1 (`T009`–`T011`) and US4 (`T029`–`T030`).
- **User Stories (Phases 3–15)**:
  - **Fully independent after Phase 2**: US1, US2, US3, US4, US5, US6, US7, US8, US11, US12, US13 can execute in parallel across different files!
  - **Sequential story dependencies (shared files)**:
    - **US6 → US9**: US6 (`T042`) unifies `EditListScreen.kt` into one `LazyColumn`; US9 (`T061`) adds checked-item search scrolling on top of that unified `LazyColumn`.
    - **US5 → US10**: Both modify `EditNoteViewModel.kt`, `EditListViewModel.kt`, and `NoteModel.kt` — execute US5 (`T036`–`T037`) before US10 (`T064`–`T065`) to avoid conflicts.
    - **US1 → US2**: Both modify `AutoBackupExtensions.kt` — execute US1 (`T011`) before US2 (`T017`) for clean edits.
    - **US7 & US12**: Both touch `NotallyApp.kt` (`T051` and `T076`) — apply sequentially or merge cleanly.
- **Polish (Phase 16: `T081`–`T086`)**: Runs after all desired user stories complete.

### Parallel Execution Examples

```text
# Example 1: P1 Wave A (no overlapping files — run simultaneously after Phase 2)
- Stream 1: US1 (SAF Backup Reliability, T006–T011) -> then US2 (Cache Hygiene, T012–T018)
- Stream 2: US3 (Glance Widgets, T019–T023)
- Stream 3: US4 (Android + Desktop PDF Export, T024–T033)
- Stream 4: US5 (Reminders Race, T034–T038) -> then US10 (Idle/Process Death, T063–T066)
- Stream 5: US6 (Editor Insets & Unified List, T039–T042) -> then US9 (In-Note Search, T057–T062)
- Stream 6: US7 (Settings Migration & Desktop Import/Export, T043–T052)

# Example 2: P2/P3 Wave B (completely independent modules/files)
- Stream 1: US8 (Audio Temp Path, T053–T056)
- Stream 2: US11 (Media Directory Resilience, T067–T070)
- Stream 3: US12 (Legacy SQLCipher Recovery, T071–T076)
- Stream 4: US13 (Label Import Ordering, T077–T080)
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)
1. Complete **Phase 1 (Setup)** + **Phase 2 (Foundational)** (`T001`–`T005`).
2. Complete **Phase 3 (US1: Backup Reliability)** (`T006`–`T011`), resolving 7 of the 18 open bug reports (`#1190`, `#1181`, `#1189`, `#1179`, `#1172`, `#1171`, `#1154`).
3. **STOP and VALIDATE**: Run `:shared:testAndroidHostTest` and `:app:testDebugUnitTest` for backup suites.

### Incremental Priority Delivery
1. **P1 Release Blockers (US1–US7)**: Backups → Cache → Widgets → Android & Desktop PDF → Reminders → Editor Scrolling → Settings Migration & Import/Export (resolves 13 of 18 issues).
2. **P2 Stability & Parity (US8–US12)**: Audio Recording → In-Note Search → Idle Process Death → Fresh-Install Media Dirs → Legacy SQLCipher Upgrade Recovery (resolves 5 more issues).
3. **P3 Polish (US13 + Phase 16)**: Label Import Order (`#1189` comment) + full `ktfmt`, multi-module Gradle test suites, Roborazzi, and `quickstart.md` verification.
