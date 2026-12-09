# Quickstart & Validation Guide: Remediation of All 18 Valid & Partially-Valid GitHub Bug Issues

**Feature**: `007-fix-valid-github-bugs` | **Spec**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md)

Use this guide after implementation to verify every success criterion (`SC-001`–`SC-014`) across Android, Desktop, and shared modules.

---

## Prerequisites

- JDK 17 installed and configured (`JAVA_HOME`).
- Android SDK (Compile/Target SDK 37) for Android host/instrumented tests.
- Clean working tree or feature branch `007-fix-valid-github-bugs`.

---

## 1. Automated Verification Commands

### Formatting & Static Verification
```bash
./gradlew ktfmtCheck
```

### Shared Module Unit & Android Host Tests
Covers: SAF truncating output stream (`#1190`, `#1181`, `#1154`), SHA-256 verification retry/fallback (`#1171`), `SharedPreferencesToUserPreferencesMigration` & `LegacyNotallyXPreferences` sanitization (`#1169`), `getTempAudioFile()` (`#1192`), `getExternalMediaDirectoryIfExists()` & broken-symlink/FUSE `createDirectory()` (`#1157`), `NotallyDatabase` WAL-preserving startup decryption & recovery (`#1174`), `CommonDao` / `NotesImporter` label import rank (`#1189`), and `DesktopPdfExporter` (`#1168`).
```bash
./gradlew :shared:desktopTest :shared:testAndroidHostTest
```

### Compose Presentation Host Tests
Covers: `SearchState.scrollTrigger` & unified checklist match mapping (`#1183`), `EditNoteViewModel` / `EditListViewModel` `initJob` guard & missing-note safety (`#1173`), `SavedStateHandle` process-death restoration (`#1163`), `SettingsViewModel` post-import `backupsFolder` (`#1169`), and `EditListScreen` unified scrolling (`#1194`).
```bash
./gradlew :composeApp:testAndroidHostTest
```

### Desktop Application & E2E Tests
Covers: Desktop `DesktopPdfExporter` real PDF generation & `%PDF-` + text-extraction check (`#1168`), Desktop checklist in-note search (`#1183`), Desktop unified checklist scrolling (`#1194`), Desktop Settings export/import round-trip (`#1169`), and Desktop label import ordering (`#1189`).
```bash
./gradlew :desktopApp:verifyDesktopBuild
```

### Android App Unit, Robolectric, & Visual Regression Tests
Covers: `AutoBackupExtensions` cancellation rethrow (`#1189`, `#1179`, `#1172`), `CacheCleanupManager` startup orphan sweep & `ImportExtensions` `finally` cleanup (`#1162`), `AndroidPdfExporter` & `PdfExtensions` lifecycle + batch isolation (`#1168`), `AudioRecordService` error handling (`#1192`), `AndroidManifest` `exported="true"` + `ConfigureWidgetActivity` lock/ID/await (`#1170`), `LockUtils` authenticator compatibility (`#1174`).
```bash
./gradlew :app:testDebugUnitTest
./gradlew verifyRoborazziDebug
```

### Android Instrumented Tests (Connected Device / Emulator)
```bash
./gradlew :app:connectedDebugAndroidTest
```

---

## 2. Targeted End-to-End Validation Scenarios

| Success Criteria | Validation Scenario | Expected Outcome |
| :--- | :--- | :--- |
| **SC-001, SC-002** | Trigger backup against mock pipe `OutputStream` (`truncate` throws `IOException("Illegal seek")`), shrink-overwrite on local file, and cancel `AutoBackupWorker` mid-run. | Pipe write succeeds; local shrink leaves 0 trailing bytes; cancellation cleans temp files with 0 error notifications. |
| **SC-003** | Seed `cacheDir` with stale `auto_backup_*`, `export*.tmp`, `backup/`, `exported/temp.pdf`; launch app; run failed password import & PDF export. | Startup sweep removes orphaned entries; failed import & PDF export leave 0 temp files behind. |
| **SC-004** | Inspect merged manifest for `ConfigureWidgetActivity` & `NoteWidgetReceiver`; add widget from external launcher on Android with app lock enabled. | Both components have `android:exported="true"`; launcher opens widget picker without error; biometric/PIN prompt gates note list; widget renders chosen note immediately. |
| **SC-005** | Export single note & checklist on Android and Desktop, plus 5-note batch PDF export on Android. | Every output file is non-empty, starts with `%PDF-`, parses cleanly (and opens in an external PDF viewer); forced failure removes 0-byte placeholder and notifies user. |
| **SC-006** | Open existing note with simulated slow `BaseNoteDao.get`, tap Reminders immediately; also open nonexistent `noteId = 99999L`. | Reminders opens for existing note (0 new empty notes); missing note shows toast and navigates back without creating a note. |
| **SC-007** | Open 50-line text note (IME closed & open) and 40-item checklist (30 unchecked + 10 checked) on Android (edge-to-edge) and Desktop. | Bottom bar sits above navigation bar & IME; line 50, "Add Item", and all 10 checked items scroll cleanly into view. |
| **SC-008** | Migrate legacy `SharedPreferences` containing `Int` `textSizeNoteEditor = 16`; import JSON with `16`, `null` fields, unknown enum, `maxTitle = 0`; export & import settings on Desktop. | Zero `ClassCastException`; valid keys apply; out-of-range values clamp safely; Desktop round-trips all supported settings. |
| **SC-009** | Simulate `externalCacheDir == null` during audio recording, discard recording, and simulate `MediaRecorder.prepare()` throwing. | Recording succeeds in `cacheDir/audio_records/Temp.m4a`; discard deletes that file; prepare failure shows error and never enters `RECORDING`. |
| **SC-010** | Search for 1-occurrence term in long note/checklist, scroll away, tap Next/Prev; search checked item & cross-item boundary `"foo bar"` on Android & Desktop. | Single-match arrow scrolls match back into view; checked items highlight & scroll; cross-item query returns 0 matches. |
| **SC-011** | Edit new & existing notes, send app to background (`ON_STOP`), simulate process death & relaunch. | Edits survive; new note reopens with same ID (0 duplicate notes). |
| **SC-012** | Place a regular file and a broken symlink at external `Images` path; launch fresh install & resolve attachments with `dataInPublicFolder = false`. | Read/migration paths do not attempt external dir creation; write-path dir creation safely removes/renames conflict without crashing. |
| **SC-013** | Simulate legacy SQLCipher DB with uncommitted `-wal` edits and a separate corrupted encrypted DB on startup. | Valid encrypted DB preserves WAL edits after decryption; corrupt DB backs up files and surfaces recoverable error without crash loop. |
| **SC-014** | Import notes/backup containing labels `Alpha`, `Beta`, `Gamma`. | Labels render in ascending order `Alpha`, `Beta`, `Gamma` in drawer and Labels screen on Android and Desktop. |
