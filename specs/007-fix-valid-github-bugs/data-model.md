# Phase 1 Data Model: Remediation of All 18 Valid & Partially-Valid GitHub Bug Issues

**Feature**: `007-fix-valid-github-bugs` | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

> **Database Schema Impact**: **None.** No Room entity tables, columns, or indices are added or altered (`NotallyDatabase` schema version remains unchanged). All data model changes apply to in-memory UI state models, preference sanitization/serialization models, temporary file lifecycles, and rank assignment rules.

---

## 1. In-Note Search State (`SearchState`)

**Location**: `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreenState.kt`
**Addresses**: `#1183` (`FR-027`, `FR-028`, `FR-029`)

| Field | Type | Default | Validation / Invariants |
| :--- | :--- | :--- | :--- |
| `isActive` | `Boolean` | `false` | Controls search bar visibility and highlight rendering. |
| `query` | `String` | `""` | Active case-insensitive search substring. |
| `resultsCount` | `Int` | `0` | Must be `>= 0`. Computed per-item for checklists (`sumOf { it.body.findAllOccurrences(query).size }`) across exact displayed item order (`activeItems + checkedItems`), never via `joinToString(" ")`. |
| `resultPos` | `Int` | `0` | `0` when `resultsCount == 0`; otherwise `0 until resultsCount`. |
| `scrollTrigger` | `Int` | `0` | **New monotonic counter.** Incremented on every `NextSearchResult`, `PrevSearchResult`, and non-empty `SearchQueryChanged` so `StateFlow` emits and `LaunchedEffect` re-runs even when `resultsCount == 1` (`resultPos` stays `0`). |

### Checklist Match Index Mapping
In unified `EditListScreen` (`#1194` + `#1183`), the single `LazyColumn` renders items in deterministic flat index order:
1. Unchecked/active items: `0 until activeItems.size`
2. Optional "Add Item" row (`+1` if editable)
3. Optional checked-items header/divider (`+1` if `checkedItems.isNotEmpty()`)
4. Checked items: `checkedStartOffset until (checkedStartOffset + checkedItems.size)`

A shared pure helper maps `(activeItems, checkedItems, query, resultPos, hasAddItemRow, hasCheckedHeader)` → `targetLazyListIndex: Int?`, eliminating index drift between match counting and scrolling.

---

## 2. Editor Session Persistence Model (`EditNoteViewModel` / `EditListViewModel`)

**Locations**:
- `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteViewModel.kt`
- `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/EditListViewModel.kt`
- `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/NoteModel.kt`
**Addresses**: `#1173`, `#1163` (`FR-016`, `FR-017`, `FR-030`, `FR-031`, `FR-032`)

| State Field | Storage | Lifecycle / Transition Rules |
| :--- | :--- | :--- |
| `KEY_NOTE_ID` (`"editor_note_id"`) | `SavedStateHandle` (`Long`) | Written immediately whenever a newly created note obtains a persisted Room ID (`id > 0L`). On `Init(key)`, effective ID resolves as `key.noteId?.takeIf { it > 0L } ?: savedStateHandle.get<Long>(KEY_NOTE_ID) ?: 0L`. |
| `initJob` | `Job?` (ViewModel-scoped) | Created during `Init(key)`. Any DB-mutating or navigation action depending on `id` (including `EditAction.REMINDERS`) awaits `initJob?.join()` before proceeding. |
| `isLoading` | `StateFlow<Boolean>` in `UiState` | `true` while `Init(key)` loads from Room; disables top-bar mutating actions until `false`. |
| Missing-note outcome | `SideEffect.NavigateBack` + toast | If `requestedId != 0L` and `baseNoteDao.get(requestedId) == null`, transition directly to toast + `NavigateBack`; **never** invoke `createBaseNote()`. |
| Background save trigger | `Lifecycle.Event.ON_STOP` | Saves dirty edits asynchronously (`checkBackupOnSave = false`) before potential OS process kill without blocking the Main thread. |

---

## 3. User Preferences Sanitization & Clamping (`UserPreferences` / `PreferencesUiModel`)

**Locations**:
- `shared/src/commonMain/kotlin/com/philkes/notallyx/core/preference/LegacyNotallyXPreferences.kt`
- `shared/src/androidMain/kotlin/com/philkes/notallyx/core/preference/model/UserPreferences.kt`
- `shared/src/androidMain/kotlin/com/philkes/notallyx/core/preference/migration/SharedPreferencesToUserPreferencesMigration.kt`
- `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopPreferencesStore.kt`
**Addresses**: `#1169` (`FR-020`, `FR-021`, `FR-022`, `FR-023`)

### Sanitization & Clamping Rules

| Field | Accepted Legacy / JSON Inputs | Valid Clamped Range / Fallback |
| :--- | :--- | :--- |
| `textSizeNoteEditor` | `Float`, `Int`, `Double`, numeric `String` | Clamped to `TEXT_SIZE_MIN..TEXT_SIZE_MAX` (e.g., `10f..36f`); default if invalid/null |
| `textSizeOverview` | `Float`, `Int`, `Double`, numeric `String` | Clamped to `TEXT_SIZE_MIN..TEXT_SIZE_MAX` (e.g., `10f..36f`); default if invalid/null |
| `maxTitle` | `Int`, `Number`, numeric `String` | Clamped to `MAX_TITLE_MIN..MAX_TITLE_MAX` (`>= 1`) |
| `maxLines` | `Int`, `Number`, numeric `String` | Clamped to `MAX_LINES_MIN..MAX_LINES_MAX` (`>= 0`) |
| `maxItems` | `Int`, `Number`, numeric `String` | Clamped to `MAX_ITEMS_MIN..MAX_ITEMS_MAX` (`>= 0`) |
| `maxLabels` | `Int`, `Number`, numeric `String` | Clamped to `MAX_LABELS_MIN..MAX_LABELS_MAX` (`>= 0`) |
| `autoSaveAfterIdleTime` | `Int`, `Number`, numeric `String` | `-1` (disabled) or clamped to valid positive seconds |
| `autoRemoveDeletedNotesAfterDays` | `Int`, `Number`, numeric `String` | `0` (disabled) or positive days within supported range |
| `widgetNoteTypes` | Map of widget ID → `Type` enum name | Unknown enum entries dropped per-key rather than aborting import |
| Any `JsonNull` entry | `null` in imported JSON | Stripped during normalization so existing/default value is retained |
| `backupsFolder` (Android import) | `content://` URI string | Checked against `contentResolver.persistedUriPermissions`; if ungranted, cleared (or deferred to `EXTRA_SHOW_IMPORT_BACKUPS_FOLDER` prompt) so startup auto-backup does not fire on an unauthorized URI |

---

## 4. Temporary Cache Artifacts & Cleanup Scope (`CacheCleanupManager`)

**Location**: `app/src/main/java/com/philkes/notallyx/feature/migration/backup/CacheCleanupManager.kt`
**Addresses**: `#1162`, `#1168`, `#1192` (`FR-006`, `FR-007`, `FR-008`, `FR-024`, `FR-025`)

| Cache Entry Pattern (under `cacheDir`) | Producer | Normal Cleanup | Startup Orphan Sweep |
| :--- | :--- | :--- | :--- |
| `auto_backup_*` (dirs) | `autoBackupOnSave` | `finally { workDir.deleteRecursively() }` | Yes (under `autoBackupOnSaveMutex`) |
| `export*.tmp` (files) | `exportAsZip` | `finally` | Yes (under backup mutexes) |
| `NotallyDatabase*` (temp copies) | `exportAsZip` / `exportRawDatabase` | `finally` | Yes (under backup mutexes) |
| `previous*.zip`, `copy*.zip` | `copyDocumentVerified` / backups | `finally` | Yes |
| `import_*`, `backup/` | `ImportExtensions` | `finally { databaseFolder.clearDirectory() }` | Yes |
| `exported/export_*.pdf`, `exported/temp.pdf` | `AndroidPdfExporter` / `NoteExportExtensions` | `finally { tempPdf.delete() }` | Yes |
| `audio_records/Temp.m4a` | `AudioRecordService` / `IOExtensions.getTempAudioFile()` | Moved on save; deleted on discard (`RecordAudioViewModel`) | Only when recorder is idle |

---

## 5. Audio Recording Status & Error State (`AudioRecordService`)

**Location**: `app/src/main/java/com/philkes/notallyx/feature/media/audio/AudioRecordService.kt`
**Addresses**: `#1192` (`FR-024`, `FR-025`, `FR-026`)

### State Transitions
- `READY` → `start()` calls `prepareRecorder()` if `recorder == null`:
  - **Success**: `recorder != null` → `recorder.start()` → transition to `RECORDING`.
  - **Failure**: `recorder == null` or `start()` throws → keep status `READY` (or `ERROR`), release partial recorder, emit failure callback/event (`onError` / `SideEffect.ShowToast`) — **never** transition to `RECORDING`.
- `RECORDING` → `pause()` → `PAUSED` → `resume()` → `RECORDING`.
- `RECORDING` / `PAUSED` → `stop()` → `READY` (temp file ready at `cacheDir/audio_records/Temp.m4a`).

---

## 6. Label Import Display Rank (`Label.order`)

**Locations**:
- `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/imports/NotesImporter.kt`
- `shared/src/commonMain/kotlin/com/philkes/notallyx/data/dao/CommonDao.kt`
- `shared/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/imports/XmlParserExtensions.kt`
**Addresses**: `#1189` comment (`FR-038`)

- Query invariant (`LabelDao`): `ORDER BY \`order\` DESC, value ASC` (higher `order` appears first).
- Import invariant: Given newly imported labels sorted ascending `L[0] < L[1] < ... < L[n-1]` and existing `maxOrder`:
  - Assign `order(L[i]) = maxOrder + (n - i)` so `order(L[0]) > order(L[1]) > ... > order(L[n-1]) > maxOrder`.
  - Result: Newly imported labels display in ascending alphabetical order (`L[0], L[1], ..., L[n-1]`), while existing custom-ordered labels remain intact below them.

---

## 7. Legacy Encrypted Database Startup Recovery State

**Locations**:
- `shared/src/androidMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabase.kt`
- `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/migration/backup/DatabaseTransitionManager.kt`
- `app/src/main/java/com/philkes/notallyx/feature/migration/backup/DatabaseTransitionActivity.kt`
**Addresses**: `#1174` (`FR-035`, `FR-036`, `FR-037`)

| State | Meaning | Transition / Action |
| :--- | :--- | :--- |
| `DECRYPT_SUCCEEDED` | Legacy SQLCipher DB + `-wal`/`-shm` cleanly decrypted to plaintext | Persist `biometricLockEncryptsDb = false`, open plaintext Room DB normally. |
| `DECRYPT_FAILED_RECOVERABLE` | Decryption threw corruption or Keystore key invalidation | Call `backupDatabaseFiles()` to preserve original encrypted DB + `-wal`/`-shm`, record `startupDecryptionError` state, avoid blind crash-loop in `initializeDecryption()`, and surface a user recovery dialog (retry / restore backup / export backup copy). |
| `DatabaseTransitionManager.pendingCipher` | Single canonical holder for active biometric unlock `Cipher` | Written by `DatabaseTransitionManager.start(...)` and read/cleared by `DatabaseTransitionActivity` (removing the duplicate unused `DatabaseTransitionActivity.pendingCipher`). |
