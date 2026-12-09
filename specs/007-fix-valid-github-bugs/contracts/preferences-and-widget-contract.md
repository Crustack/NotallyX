# Contract: Settings Migration/Import, Glance Widgets, Storage Dirs, Audio & Legacy Encryption

**Issues**: `#1169`, `#1170`, `#1157`, `#1192`, `#1174`, `#1189` (`FR-009`–`FR-011`, `FR-020`–`FR-026`, `FR-033`–`FR-038`)

---

## 1. Settings Migration & Import/Export Contract (`#1169`)

- **`SharedPreferencesToUserPreferencesMigration`**:
  - Reads from `val all = sharedPreferences.all` via safe helpers:
    - `safeFloat(all, key, default)`: `(v as? Number)?.toFloat() ?: (v as? String)?.toFloatOrNull() ?: default`
    - `safeInt(all, key, default)`: `(v as? Number)?.toInt() ?: (v as? String)?.toIntOrNull() ?: default`
    - `safeLong(all, key, default)`: `(v as? Number)?.toLong() ?: (v as? String)?.toLongOrNull() ?: default`
    - `safeBoolean(all, key, default)`: `(v as? Boolean) ?: (v as? String)?.toBooleanStrictOrNull() ?: default`
  - Never throws `ClassCastException` on legacy integer-stored floats (`textSizeNoteEditor = 16`, `textSizeOverview = 16`).
- **`LegacyNotallyXPreferences.normalize` & `UserPreferences.sanitized()`**:
  - Drops `JsonNull` entries, drops unrecognized enum entries in `widgetNoteTypes`, and coerces/skips malformed individual keys without failing the whole import.
  - Clamps numeric display bounds (`textSizeNoteEditor`, `textSizeOverview`, `maxTitle`, `maxLines`, `maxItems`, `maxLabels`).
  - Removes dead buggy `Context.importPreferences` from `PreferenceBackupExtensions.kt`.
- **Android Post-Import `backupsFolder`**:
  - `SettingsViewModel.finishImportPreferences` reads freshly saved state via `userDataStore.data.first()`.
  - If imported `backupsFolder` is a `content://` URI lacking persisted read/write URI permission, clears/defers auto-backup activation and wires `EXTRA_SHOW_IMPORT_BACKUPS_FOLDER` in `MainActivity` / `NotallyApp` so Settings prompts the user to re-authorize the folder.
- **Desktop Settings Export/Import**:
  - `DesktopPreferencesStore` exposes `exportToJson(): String` and `importFromJson(jsonString: String): Result<PreferencesUiModel>` applying normalization + clamping.
  - Common `SettingsRoute.kt` handles `SettingsAction.RequestExportSettings` and `SettingsAction.RequestImportSettings` using injected `FilePicker` / callbacks from `DesktopNavDisplay.kt`.

---

## 2. Glance Widget & Manifest Contract (`#1170`)

- `AndroidManifest.xml`: Both `ConfigureWidgetActivity` and `NoteWidgetReceiver` declare `android:exported="true"`.
- `ConfigureWidgetActivity`:
  - Extends `LockedActivity` (enforcing biometric/PIN lock when enabled).
  - Early-exits (`setResult(RESULT_CANCELED); finish()`) if `EXTRA_APPWIDGET_ID == AppWidgetManager.INVALID_APPWIDGET_ID`.
  - Awaits `preferences.updateWidgetSuspend(id, noteId, noteType)` and `NoteWidget.updateWidgetSuspend(application, id)` inside `lifecycleScope.launch` **before** calling `setResult(RESULT_OK, result)` and `finish()`.
- `NoteWidget.provideGlance`:
  - Loads initial `BaseNote?` on `Dispatchers.IO` wrapped in `runCatching` before `provideContent`, preventing empty `"Select note"` flashes and uncaught DB init crashes.

---

## 3. Media Directory Resilience (`#1157`) & Audio Temp Path (`#1192`)

- **Read-only external media check (`#1157`)**:
  - `Context.getExternalMediaDirectoryIfExists(name: String): File?` returns `File` iff `exists() && isDirectory`, never invoking `createDirectory()`.
  - Used by `migrateAllAttachments(toPrivate = true)` (for `src`) and `resolveAttachmentFile()` / `AndroidPathProvider` (for alternate fallback lookup).
- **Hardened directory creation (`#1157`)**:
  - `getDirectory()` / `createDirectory()` checks `Files.exists(path, LinkOption.NOFOLLOW_LINKS)` (catching broken symlinks), calls `Files.deleteIfExists(path)`, and if deletion fails on FUSE, attempts renaming the conflicting file to `${name}_conflict_${System.currentTimeMillis()}` before `Files.createDirectories(path)`.
  - `DataSchemaMigrations.moveAttachments` catches and logs external media errors when `toPrivate = true` so fresh-install startup never crashes.
- **Audio temp path (`#1192`)**:
  - `Context.getTempAudioFile()` returns `File(File(cacheDir, "audio_records").apply { mkdirs() }, "Temp.m4a")`, identical to `PathProvider.getCacheDirectory("audio_records")`.
  - `AudioRecordService.start()` aborts and emits an error callback if `prepareRecorder()` fails (`recorder == null`), never setting `_status = RECORDING`.

---

## 4. Legacy Encrypted Database Upgrade Recovery (`#1174`)

- `NotallyDatabase.decryptDatabaseOnStartupIfNeeded()` copies companion `-wal` and `-shm` files alongside `dbFile` before SQLCipher export/decryption.
- If startup decryption fails, backs up DB files (`backupDatabaseFiles()`), records recoverable `startupDecryptionError` state, and avoids crash-looping in `initializeDecryption()`.
- `DatabaseTransitionManager.pendingCipher` is the single canonical holder (removing duplicate `DatabaseTransitionActivity.pendingCipher`), and `fallbackDatabaseEncryptionKey.value` is null-checked without `!!`.
- `LockUtils.showBiometricOrPinPrompt` never passes `CryptoObject` alongside `DEVICE_CREDENTIAL`.

---

## 5. Label Import Rank Assignment (`#1189` comment)

- `NotesImporter.kt`, `CommonDao.kt`, and `XmlParserExtensions.kt` assign `order = maxOrder + sortedNewLabels.size - index` for ascending sorted imported labels so `LabelDao`'s `ORDER BY \`order\` DESC, value ASC` displays them `A → Z`.
