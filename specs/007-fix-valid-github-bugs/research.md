# Phase 0 Research: Remediation of All 18 Valid & Partially-Valid GitHub Bug Issues

**Feature**: `007-fix-valid-github-bugs` | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

This document resolves all technical design decisions across the 18 in-scope GitHub bug issues (`#1154`, `#1157`, `#1162`, `#1163`, `#1168`, `#1169`, `#1170`, `#1171`, `#1172`, `#1173`, `#1174`, `#1179`, `#1181`, `#1183`, `#1189`, `#1190`, `#1192`, `#1194`).

---

## R-01: Android SAF Output Stream Truncation & Cloud Provider Resilience (`#1190`, `#1181`, `#1171`, `#1154`)

- **Decision**:
  1. Introduce a shared Android helper `ContentResolver.openTruncatingOutputStream(uri: Uri): OutputStream` in `shared/androidMain`:
     - Attempts `openOutputStream(uri, "wt")` first so providers truncate on open and cloud providers do not try to pre-download existing remote content (`#1154`).
     - If a provider rejects `"wt"` (`IllegalArgumentException` or `UnsupportedOperationException`), falls back to `openOutputStream(uri, "w")` and attempts `(out as? FileOutputStream)?.channel?.truncate(0)` inside a `try/catch (IOException)` that ignores non-seekable pipe FD errors (`ESPIPE` / `"Illegal seek"`, `#1190`, `#1181`).
     - Throws an explicit `IOException("Could not open output stream for '$uri'")` when the provider returns `null` (fixing the silent `?.use` no-op in `ExportExtensions.kt:165`).
  2. Replace all four SAF write call sites (`ExportExtensions.kt`, `AutoBackupExtensions.kt#writeFileVerified`, `DatabaseBackupExtensions.kt#exportRawDatabase`, and PDF export's `AndroidPdfExporter`/`NoteExportExtensions`) with `openTruncatingOutputStream`.
  3. Harden post-write SHA-256 verification (`#1171`):
     - Compute the written digest on the fly via `DigestOutputStream` while writing, and preserve the actual `Throwable` from `runCatching { sha256Hash(target) }` instead of discarding it via `.getOrNull()`.
     - On read-back failure or mismatch, retry read-back up to 2 times with short exponential backoff (e.g., 250ms, 750ms) to tolerate async cloud SAF sync latency.
     - If read-back still throws a cloud/write-only provider `IOException`/`FileNotFoundException` on a `content://` URI while `DigestOutputStream` matched the expected source SHA-256 and `OpenableColumns.SIZE` (if reported) matches `source.length()`, log a warning and accept the verified write rather than failing an otherwise succeeded cloud backup.
  4. In `AutoBackupExtensions.kt#autoBackupOnSave` (`#1154`), catch `FileNotFoundException` and `IOException` when reading the previous `NotallyX_AutoBackup.zip` (not only `ZipException`): if the destination folder is still writable, fall back cleanly to writing a fresh full backup; if the cloud provider is genuinely offline/unreachable on write as well, surface a clear non-bug transient error notice rather than a "Report Bug" crash prompt.
- **Rationale**: Fixes `#1190`/`#1181` (pipe `ESPIPE`), `#1154` (cloud download failure on `"w"` open and read), and `#1171` (swallowed read-back errors & silent null stream) through one cohesive SAF I/O abstraction while preserving truncation guarantees on local/external FUSE storage.
- **Alternatives Considered**:
  - *Always calling `truncate(0)` unconditionally*: Fails with `IOException: Illegal seek` on pipe-backed cloud SAF providers.
  - *Dropping truncation completely*: Leaves trailing stale bytes on Android 10+ local FUSE when overwriting a larger ZIP with a smaller ZIP, corrupting ZIP central directories.
  - *Deleting and recreating the SAF file before every write*: Breaks on cloud providers that keep duplicate filenames or fail `delete()`/`renameTo()` when offline.

---

## R-02: Background Backup Cancellation & Cache Hygiene (`#1189`, `#1179`, `#1172`, `#1162`)

- **Decision**:
  1. **Cancellation discipline (`#1189`, `#1179`, `#1172`)**: In `AutoBackupExtensions.kt` (`createBackup`, `autoBackupOnSave`, `requireBackupFolder`), catch `CancellationException` **before** `catch (e: Exception)`. On cancellation, clean up any incomplete `zipDocument` / `workDir` silently, do **not** call `tryPostErrorNotification(e)`, and **rethrow** `e` so WorkManager cancels/reschedules natively.
  2. **Startup cache sweeper (`#1162`)**: Add a `CacheCleanupManager` (invoked asynchronously on `Dispatchers.IO` during `NotallyXApplication.onCreate`, coordinated via `autoBackupOnSaveMutex` / `createBackupMutex`) that removes orphaned `auto_backup_*`, `export*.tmp`, `NotallyDatabase*`, `previous*.zip`, `copy*.zip`, `import_*`, `backup/`, and `exported/` entries in `cacheDir` left behind by abrupt process kills.
  3. **Eliminate 3× disk amplification (`#1162`)**: In `AutoBackupExtensions.kt#autoBackupOnSave`, mutate `previousDir` in place instead of calling `previousDir.copyRecursively(newDir)` (cutting peak cache footprint by a third to a half).
  4. **Guaranteed cleanup in `finally` (`#1162`)**: Move `databaseFolder.clearDirectory()` into `finally` in `ImportExtensions.kt:259` and delete per-export PDF temp files in `finally` in `AndroidPdfExporter` / `NoteExportExtensions`.
  5. **Coalesce rapid backup-on-save triggers (`#1162`)**: Replace un-debounced `MainScope().launch` queuing in `performCheckBackupOnSave()` with WorkManager `OneTimeWorkRequest` (`AutoBackupOnSaveWorker`) enqueued with `ExistingWorkPolicy.REPLACE` (or `APPEND_OR_REPLACE` with a short initial delay/debounce), ensuring rapid consecutive note exits coalesce into a single resilient background job that WorkManager can cleanly cancel/retry across process lifecycle changes.
- **Rationale**: Directly eliminates false "Auto Backup failed" notifications from WorkManager preemption (`#1189`/`#1179`/`#1172`) and stops all four cache explosion vectors (`#1162`).
- **Alternatives Considered**:
  - *Swallowing `CancellationException` and returning `Result.success()`*: Violates Kotlin structured concurrency and prevents WorkManager from rescheduling preempted work.
  - *Keeping fire-and-forget `MainScope().launch` with an in-memory debounce only*: Still leaves orphaned `auto_backup_<UUID>` directories if Android kills the process mid-write; pairing WorkManager coalescing with a startup sweeper handles both normal and crash/swipe-kill paths.

---

## R-03: Android & Desktop PDF Export (`#1168`)

- **Decision**:
  1. **Android (`PdfExtensions.kt`, `AndroidPdfExporter.kt`, `NoteExportExtensions.kt`, `NotesRouteViewModel.kt`)**:
     - Assign `webView.webViewClient` **before** calling `webView.loadDataWithBaseURL(...)`.
     - Guard `onPageFinished` with an `AtomicBoolean(false)` so multiple callbacks never trigger overlapping writes.
     - Follow the full `PrintDocumentAdapter` lifecycle: call `adapter.onStart()` before `onLayout()`, open `ParcelFileDescriptor` with `"rwt"` (checking for `null`), **explicitly close `fileDescriptor` inside `onWriteFinished` and `onWriteFailed` BEFORE invoking `pdfPrintListener.onSuccess(file)`**, then invoke `adapter.onFinish()` and `webView.destroy()`.
     - Validate that `pages` is non-empty and the temp PDF file has `length() > 0` and begins with `%PDF-` magic bytes before reporting success.
     - Use unique per-export temp files (`File.createTempFile("export_", ".pdf", exportedDir)`) deleted in `finally`, wrap `openInputStream` in `.use`, copy bytes on `Dispatchers.IO` via `openTruncatingOutputStream(outputUri)`, and serialize exports through a `Mutex` in `AndroidPdfExporter`.
     - Route batch PDF exports (`NotesRouteViewModel.exportSelectedNotes`) sequentially through `AndroidPdfExporter` instead of firing concurrent uncoordinated `exportPdfFileFolder` calls against one shared `temp.pdf`.
     - On failure in `EditNoteViewModel`, `EditListViewModel`, and `NotesRouteViewModel`, attempt to delete any 0-byte created `DocumentFile` and emit a user-facing error toast.
  2. **Desktop (`DesktopPdfExporter` in `shared/desktopMain` + `DesktopModule.kt` + common `EditNoteRoute.kt` / `EditListRoute.kt`)**:
     - Add `io.github.openhtmltopdf:openhtmltopdf-pdfbox:1.2.4` (Apache PDFBox 3, Java 17 compatible) **exclusively to `shared`'s `desktopMain` source set** (zero Android APK impact).
     - Implement `DesktopPdfExporter : PdfExporter` using existing `Jsoup` (already in `shared/commonMain`) to normalize `htmlContent` into well-formed XHTML (`Document.OutputSettings.Syntax.xml`) and render it via `PdfRendererBuilder` onto `Dispatchers.IO` into the target file (with atomic temp-file write + `%PDF-` validation + cleanup on failure).
     - Register system Unicode sans-serif/monospace TrueType fonts when present on Linux/macOS/Windows so international characters render cleanly alongside standard PDF fonts.
     - Replace `NoOpPdfExporter()` with `DesktopPdfExporter()` in `DesktopModule.kt`, and wire `EditAction.EXPORT` -> `ExportFileType.PDF` (alongside TXT/MD/HTML/JSON) in common `EditNoteRoute.kt` and `EditListRoute.kt` via injected `FilePicker` + `PdfExporter`.
- **Rationale**: `openhtmltopdf-pdfbox:1.2.4` directly consumes the exact HTML already produced by `BaseNote.toHtml(...)`, supports CSS, headings, bold/italic/strikethrough/monospace, hyperlinks, nested checklists, and automatic multi-page pagination with minimal custom layout code, and bundles PDFBox 3 so `desktopTest` can parse back and verify rendered PDF text end-to-end.
- **Alternatives Considered**:
  - *Manual Apache PDFBox 3 text-drawing renderer*: High maintenance burden for HTML rich-text spans, inline styles, links, nested checklists, and multi-page wrapping.
  - *Pure hand-written PDF 1.4 byte writer*: Fragile font metrics, Unicode encoding, and pagination bugs.
  - *JavaFX WebView / headless Chromium*: Heavy platform-specific native binaries unsuitable for lightweight Compose Desktop distribution.

---

## R-04: Jetpack Glance Widget Manifest, Security, & Race Conditions (`#1170`)

- **Decision**:
  1. In `app/src/main/AndroidManifest.xml`, set `android:exported="true"` on both `ConfigureWidgetActivity` (line 128) and `NoteWidgetReceiver` (line 148), per Android AppWidget & Jetpack Glance requirements.
  2. Change `ConfigureWidgetActivity` to extend `LockedActivity` (instead of `AppCompatActivity`), so biometric/device-credential app lock protects `PickNoteScreen` before any note titles/bodies are displayed.
  3. Guard `ConfigureWidgetActivity.onCreate`: immediately `finish()` with `RESULT_CANCELED` if `id == AppWidgetManager.INVALID_APPWIDGET_ID`.
  4. Make `NotallyXPreferences.updateWidget(...)` / `ConfigureWidgetActivity.onNotePicked(...)` execute inside `lifecycleScope.launch` and `await` both DataStore persistence and `NoteWidget.updateWidgetSuspend(application, id)` before calling `setResult(RESULT_OK, result)` and `finish()`.
  5. In `NoteWidget.provideGlance()`, load the initial `BaseNote` on `Dispatchers.IO` inside `runCatching` before calling `provideContent` (passing the loaded initial value to the state observer), avoiding both the empty `"Select note"` flash and uncaught DB init crashes.
- **Rationale**: Directly resolves ColorOS / third-party launcher `"Failed to read the app data. Cannot start the app."` (`SecurityException` from `exported="false"`), closes the biometric lock bypass, and eliminates the finish-before-save race.
- **Alternatives Considered**:
  - *Adding a custom permission on `ConfigureWidgetActivity`*: Launchers do not hold custom app permissions, so `APPWIDGET_CONFIGURE` and `GlanceAppWidgetReceiver` must be `exported="true"` without custom permissions (Android's `AppWidgetManager` manages binding, and `LockedActivity` protects note content).

---

## R-05: Editor Loading Race, `SavedStateHandle`, `ON_STOP` Persistence, Insets, & Search (`#1173`, `#1163`, `#1194`, `#1183`)

- **Decision**:
  1. **Reminders loading race & missing-note safety (`#1173`)**:
     - Store `private var initJob: Job? = null` in `EditNoteViewModel` and `EditListViewModel`.
     - In `EditAction.REMINDERS` (and other DB-mutating toolbar actions), `initJob?.join()` before inspecting `id`. Also reflect `state.isLoading` in `EditNoteScreen` / `EditListScreen` so toolbar actions are disabled while loading.
     - In `NoteModel.kt`, resolve `baseNoteDao` via `database.filterNotNull().first().getBaseNoteDao()` rather than an asynchronously populated nullable `var`.
     - In `NoteModel.setState(id)`, when `id != 0L` and `baseNote == null`, do **not** call `createBaseNote(createInDb)`; emit a toast + `NavigateBack` side effect instead.
  2. **Idle / process-death persistence (`#1163`)**:
     - Inject `SavedStateHandle` into `EditNoteViewModel` and `EditListViewModel` (supported automatically by Koin `viewModelOf`). Persist `savedStateHandle[KEY_NOTE_ID] = id` whenever a new note receives a Room ID, and resolve `key.noteId?.takeIf { it > 0L } ?: savedStateHandle.get<Long>(KEY_NOTE_ID) ?: 0L` during `Init`.
     - In `AndroidEditNoteRoute` and `AndroidEditListRoute`, observe `LifecycleEventEffect(Lifecycle.Event.ON_STOP)` to trigger `viewModel.saveOnBackground()` (non-blocking coroutine save in `viewModelScope` / application scope with `checkBackupOnSave = false`) so edits survive OS background kill even when `onDispose` never runs.
     - Replace `imageRoot!!`, `filesRoot!!` (`NoteModel.kt:173,182`), and `baseNoteDao!!` (`EditListViewModel.kt:756`, `EditNoteViewModel.kt:859`) with safe null checks + user feedback.
  3. **Edge-to-edge bottom insets & unified checklist `LazyColumn` (`#1194`)**:
     - In `EditScreen.kt:378-446`, add `.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))` to the default bottom bar `Row` (matching `TextFormattingBar.kt:72-76`) and properly apply `innerPadding` + `consumeWindowInsets(innerPadding)` + `imePadding()` to the scrollable text note `Column`.
     - In `EditListScreen.kt:174-309`, merge unchecked items, the "Add Item" row, divider, and checked items into a **single** `LazyColumn(modifier = Modifier.weight(1f))` sharing one `LazyListState`.
  4. **In-note search scroll trigger & unified checklist search (`#1183`)**:
     - Add `val scrollTrigger: Int = 0` to `SearchState` (`EditScreenState.kt`), increment it on every `NextSearchResult`, `PrevSearchResult`, and non-empty `SearchQueryChanged`, and include `searchState.scrollTrigger` in the `LaunchedEffect` keys in `EditListScreen.kt` and `EditNoteScreen.kt`.
     - Compute checklist match counts per item (`sumOf { it.body.findAllOccurrences(query).size }`) in exact rendered order (`activeItems + checkedItems`, eliminating `joinToString(" ")` cross-item false matches), highlight checked items with `createSearchHighlightListItemTransformation`, and compute exact flat `LazyColumn` item indices for `animateScrollToItem`.
     - Wire `EditAction.SEARCH`, `SearchQueryChanged`, `NextSearchResult`, `PrevSearchResult`, and `CloseSearch` in common/Desktop `EditListRoute.kt`.
- **Rationale**: Unifying `EditListScreen` into one `LazyColumn` solves both `#1194` (viewport crowding) and `#1183` (checked-item scrolling) cleanly in one shared composable for Android and Desktop.
- **Alternatives Considered**:
  - *Two `LazyColumn`s with fixed `weight(0.5f)` splits*: Still wastes half the screen when one section is empty or small.
  - *`Channel` / `SharedFlow` for search scroll events instead of `SearchState.scrollTrigger`*: Works on Android ViewModels, whereas `SearchState.scrollTrigger: Int` works identically across both Android MVI ViewModels and stateless/common Desktop `EditNoteRoute` / `EditListRoute`.

---

## R-06: Settings Upgrade Safety, Resilient JSON Import, & Desktop Import/Export (`#1169`)

- **Decision**:
  1. **`SharedPreferencesToUserPreferencesMigration.kt`**: Replace direct `sp.getFloat`, `sp.getInt`, `sp.getLong`, `sp.getBoolean`, `sp.getString` calls with safe coercion helpers reading from `val all = sp.all` (e.g., `(all[key] as? Number)?.toFloat() ?: (all[key] as? String)?.toFloatOrNull() ?: default`).
  2. **`LegacyNotallyXPreferences.kt` & `NotallyXPreferences.kt`**:
     - Filter out `JsonNull` values during normalization.
     - Coerce primitives per key and validate enum entries (including `widgetNoteTypes`), skipping invalid individual keys instead of aborting the whole import.
     - Add a `UserPreferences.sanitized()` / clamping pass bounding `textSizeNoteEditor`, `textSizeOverview`, `maxTitle`, `maxLines`, `maxItems`, `maxLabels`, `autoSaveAfterIdleTime`, and `autoRemoveDeletedNotesAfterDays` to valid ranges.
     - Remove the unused buggy `Context.importPreferences` helper from `PreferenceBackupExtensions.kt` and migrate any tests using it to `NotallyXPreferences.import`.
  3. **Post-import `backupsFolder` & restart (`SettingsViewModel.kt`, `MainActivity.kt` / `NotallyApp.kt`, `NotallyXApplication.kt`)**:
     - Read the newly written preferences from `userDataStore.data.first()` instead of stale `getFreshValue()`.
     - Before persisting an imported `content://` `backupsFolder` URI without active SAF permission, clear or mark it pending re-authorization so `NotallyXApplication` does not immediately fire failing backups on startup, and handle `EXTRA_SHOW_IMPORT_BACKUPS_FOLDER` in `MainActivity` / `NotallyApp` to navigate to Settings and show the re-select backup folder dialog.
  4. **Desktop Settings export/import (`SettingsRoute.kt`, `DesktopPreferencesStore.kt`, `DesktopNavDisplay.kt`)**:
     - Add `exportToJson(): String` and `importFromJson(jsonString: String): Result<PreferencesUiModel>` (using the same `LegacyNotallyXPreferences.normalize` + numeric clamping) on `DesktopPreferencesStore`.
     - Wire `SettingsAction.RequestExportSettings` and `SettingsAction.RequestImportSettings` in common `SettingsRoute.kt` via optional `FilePicker` / export & import callbacks supplied by `DesktopNavDisplay.kt`.
- **Rationale**: Protects upgrading v7.11.x users who already suffered `#1169` from startup `ClassCastException`, hardens JSON import against malformed/null inputs, prevents post-import backup failures, and brings Desktop to parity with Android.
- **Alternatives Considered**:
  - *Catching `ClassCastException` at the whole-migration level and resetting all preferences*: Loses all other valid user settings when only `textSizeNoteEditor` was stored as an `Int`; per-key coercion preserves 100% of settings.

---

## R-07: Audio Temp Storage (`#1192`), Media Directory Creation (`#1157`), Legacy SQLCipher Decryption (`#1174`), & Label Import Order (`#1189`)

- **Decision**:
  1. **Audio temp path (`#1192`)**: Change `Context.getTempAudioFile()` in `IOExtensions.kt:203-205` to `File(File(cacheDir, "audio_records").apply { mkdirs() }, "Temp.m4a")` (matching `PathProvider.getCacheDirectory("audio_records")` used by `RecordAudioViewModel.kt:118`). In `AudioRecordService.start()`, if `recorder == null` after `prepareRecorder()`, emit an error state/message and do **not** transition `_status` to `RECORDING`.
  2. **Media directory resilience (`#1157`)**:
     - Add read-only `getExternalMediaDirectoryIfExists(name)` (returns `File?` only if `exists() && isDirectory`, never calls `createDirectory()`), and use it for the source directory in `migrateAllAttachments(toPrivate = true)` and the fallback check in `resolveAttachmentFile()` (`IOExtensions.kt` and `AndroidPathProvider.kt`).
     - In `getDirectory()` / `createDirectory()` (`IOExtensions.kt:453-476`), detect broken symlinks via `Files.exists(path, LinkOption.NOFOLLOW_LINKS)`, delete via `Files.deleteIfExists(path)`, and if deletion fails on Android FUSE, attempt renaming to `${name}_conflict_${System.currentTimeMillis()}` before `Files.createDirectories(path)`. Wrap `DataSchemaMigrations.moveAttachments` against non-fatal external media errors when migrating to private storage.
  3. **Legacy SQLCipher upgrade recovery (`#1174`)**:
     - In `NotallyDatabase.decryptDatabaseOnStartupIfNeeded()`, copy companion `-wal` and `-shm` files alongside `dbFile` before running SQLCipher decryption so uncheckpointed WAL frames are preserved.
     - If startup decryption fails (corrupt DB or missing Keystore key), call `backupDatabaseFiles()` and record a recoverable startup state (clearing/disabling the broken crash-loop path and surfacing a user-visible recovery notice/dialog pointing to the backed-up DB files) instead of unconditionally crashing in `initializeDecryption()`.
     - Unify `pendingCipher` exclusively in `DatabaseTransitionManager` (removing the duplicate companion property on `DatabaseTransitionActivity`) and guard `fallbackDatabaseEncryptionKey.value` without `!!`.
     - In `LockUtils.kt:26-44`, never pass `CryptoObject(cipher)` when `DEVICE_CREDENTIAL` is included in `allowedAuthenticators` (only attach `CryptoObject` with `BIOMETRIC_STRONG` alone when `isForDecrypt && biometricLockEncryptsDb`).
  4. **Label import order (`#1189`)**:
     - Because `LabelDao` queries `ORDER BY \`order\` DESC, value ASC`, assign **descending** `order` values for ascending sorted imported labels (`maxOrder + sortedLabels.size - index`) in `NotesImporter.kt:61-67`, `CommonDao.kt:75-77, 167-169`, and `XmlParserExtensions.kt:34`, so imported labels render in natural `A → Z` order on both Android and Desktop.
- **Rationale**: Every change is minimal, targeted, non-destructive, and preserves Constitution Principle III (zero data loss) and Principle IV (privacy-first).
- **Alternatives Considered**:
  - *Re-adding deprecated `androidx.security:security-crypto` for `#1174`*: Deprecated by Google and previously intentionally removed from the project; preserving Keystore decryption + WAL copy + safe backup-before-recovery handles upgrading users without reintroducing deprecated dependencies.
  - *Changing `LabelDao` from `ORDER BY order DESC` to `ORDER BY order ASC`*: Would invert every existing user's manually reordered label list on upgrade! Fixing the import rank assignment preserves existing user orders while fixing newly imported labels.
