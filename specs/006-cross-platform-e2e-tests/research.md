# Phase 0 Research: Cross-Platform User-Experience E2E Test Suite

**Feature**: `006-cross-platform-e2e-tests` | **Date**: 2026-12-09

## 1. Desktop E2E Persistence & App-Restart Simulation

- **Decision**: Upgrade `DesktopComposeUiTestBase` (`desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopComposeUiTestBase.kt`) to use a **file-backed Room SQLite database (`inMemory = false`)** inside a per-test temporary directory (`DesktopPathProvider(baseDirOverride = tempDir)`), and expose a `restartDesktopApp()` helper that flushes WAL via `database.checkpoint()`, closes `database`, clears `NotallyDatabase.instance`, stops Koin, re-instantiates `DesktopPreferencesStore(pathProvider)` and `NotallyDatabase.createDatabase(driverFactory, inMemory = false)` against the same `tempDir`, and mounts a fresh `DesktopNavDisplay` session.
- **Rationale**: Every current Desktop UI test runs with `inMemory = true`, meaning WAL checkpointing, file creation, schema durability, and cold-restart data/preference recovery are never exercised. Furthermore, `DesktopComposeUiTestBase.tearDown()` currently omits `database.close()`, leaking SQLite file descriptors.
- **Alternatives considered**:
  - Keeping `inMemory = true` and adding a separate DB-only persistence test: Rejected because it fails to verify full UI → DAO → disk → restart → UI re-hydration end to end.
  - Spawning a separate OS JVM process via `ProcessBuilder` per test: Rejected as too slow, flaky under headless AWT environments, and unable to drive Compose semantics deterministically.

## 2. Desktop Exit Lifecycle & `Main.kt` Verification

- **Decision**: Extract a small reusable lifecycle coordinator (`DesktopAppLifecycle.shutdown(database)` invoked by `Main.kt`'s `onCloseRequest`, `WindowAdapter.windowClosing`, and `DisposableEffect.onDispose`) so D1 tests can invoke the exact shutdown path against a file-backed DB and verify WAL truncation and Koin teardown without needing an interactive OS window manager. Replace the tautological `windowState_dimensionPersistence` test with real window-size layout responsiveness tests using `CompositionLocalProvider` / constrained `Box(Modifier.size(...))` in `DesktopNavDisplay`.
- **Rationale**: `DesktopOsIntegrationTest.appExit_triggersDatabaseCheckpoint` previously called `database.checkpoint()` manually on an in-memory DB, and `windowState_dimensionPersistence` executed zero NotallyX code.
- **Alternatives considered**:
  - Using AWT `Robot` on a real OS `Window`: Rejected because headless Linux/CI/dev environments lack a reliable desktop compositor and AWT window focus is notoriously flaky.

## 3. Remediating Desktop UX Divergences for Cross-Platform Parity (FR-013)

- **Decision**: Fix the concrete Desktop/commonMain defects discovered during the audit before writing parity assertions:
  1. **Editor Delete → Trash (`EditNoteRoute.kt`, `EditListRoute.kt`)**: When deleting a note/list currently in `Folder.NOTES` or `Folder.ARCHIVED`, move it to `Folder.DELETED` (`noteDao.moveBaseNotes(...)` / `folder = Folder.DELETED`) rather than permanently deleting it; only show `DeleteForeverConfirm` + `noteDao.delete(noteId)` when already in `Folder.DELETED`.
  2. **Archive Unarchive Selection (`ArchivedRoute.kt`)**: Replace the top-bar button that blindly unarchives `notes.firstOrNull()` with multi-select action mode (matching `NotesRoute` & Android) so users select and restore specific archived notes.
  3. **Trash Restore (`DeletedRoute.kt`)**: Ensure individual/selected trashed notes can be restored to `Folder.NOTES` as well as permanently deleted / emptied.
  4. **Sort Persistence & Pinned Grouping (`NotesRoute.kt`, `DesktopNavDisplay.kt`)**: Pass `notesSort` and `onNotesSortChanged` from `DesktopPreferencesStore` into `NotesRoute` (removing local-only `remember { NotesSort(...) }`), and sort `pinned` notes ahead of unpinned notes so pinning has immediate visible effect in `NotesRoute`.
  5. **Editor Label Assignment (`EditNoteRoute.kt`, `EditListRoute.kt`, `DesktopNavDisplay.kt`)**: Pass `labelDao: LabelDao? = null` (wired in `DesktopNavDisplay`) and support opening the label-selection dialog from the editor so J5 works end-to-end on Desktop.
  6. **Reminders Tag Typo (`RemindersRoute.kt`, `TestTags.kt`)**: Replace `testTag(TestTags.NAV_DRAWER)` on `RemindersRoute`'s `Scaffold` with a dedicated `TestTags.NAV_REMINDERS`.
  7. **Localized Strings (`DesktopNavDisplay.kt`, common routes)**: Replace hardcoded English drawer/toolbar strings with Compose Multiplatform `Res.string.*` resources to satisfy Constitution Principle I and FR-011.
  8. **Deterministic Save on Back (`EditNoteRoute.kt`, `EditListRoute.kt`)**: Await `withContext(Dispatchers.IO) { saveNoteSuspend() }` before invoking `onBack()` so UI navigation back to the overview never races with the DB write.
- **Rationale**: User selected Option A in specification clarification, requiring unified user-expected behavior across Android and Desktop rather than codifying broken Desktop behavior in tests.
- **Alternatives considered**:
  - Migrating Desktop entirely to Android's MVI ViewModels right now: Out of scope and high-risk refactor; targeted fixes to `commonMain` routes achieve full parity cleanly while respecting the current KMP module split.

## 4. Unifying Room 3 Migrations & Fixing `Migration6`

- **Decision**: Move `Migration2` through `Migration11` and `ALL_MIGRATIONS` into a single `commonMain` object `NotallyDatabaseMigrations` (`shared/src/commonMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabaseMigrations.kt`) referenced by both `androidMain` and `desktopMain` `actual class NotallyDatabase`. Fix `Migration6` to execute:
  ```sql
  ALTER TABLE `BaseNote` ADD COLUMN `modifiedTimestamp` INTEGER NOT NULL DEFAULT 0;
  UPDATE `BaseNote` SET `modifiedTimestamp` = `timestamp`;
  ```
  Verify step-by-step migrations (v1 → v2 → … → v11) in `shared/src/commonTest/` using `BundledSQLiteDriver` (which runs on both `:shared:testAndroidHostTest` and `:shared:desktopTest`) by creating raw schema tables at each historical version (matching exported schema JSONs) and running `NotallyDatabase.createDatabase(...)` through every migration step.
- **Rationale**: `ALL_MIGRATIONS` was copy-pasted verbatim across `androidMain` and `desktopMain`. `Migration6` used `DEFAULT 'timestamp'`, which in SQLite stores the string literal `'timestamp'` instead of copying the integer `timestamp` column. Running step-by-step migration verification in `commonTest` tests both platform targets automatically without needing Android-only `MigrationTestHelper` (which currently sits unused in dependencies and only runs on Android).
- **Alternatives considered**:
  - Using Android-only `androidx.room3.testing.MigrationTestHelper` exclusively: Rejected as the sole solution because it cannot execute in `:shared:desktopTest`. (Can optionally complement in `androidHostTest`, while `commonTest` guarantees parity across both targets.)

## 5. Consolidating `:shared` Tests & Bidirectional Android ↔ Desktop DB Compatibility

- **Decision**:
  - Merge `NotallyDatabaseJvmTest.kt` (`androidHostTest`) and `DesktopDatabaseTest.kt` (`desktopTest`) into a single `shared/src/commonTest/kotlin/com/philkes/notallyx/core/database/NotallyDatabaseCommonTest.kt`.
  - Move `NoteRepairUtilsDbTest.kt` and `NoteSplitUtilsDbTest.kt` from `androidHostTest` into `commonTest` using `DesktopDatabaseDriverFactory`.
  - Add `BaseNoteDaoCommonTest.kt` and `NoteExportFormattingCommonTest.kt` (`toHtml`, `toTxt`, `toMarkdown`, `toJson`) in `shared/src/commonTest/`.
  - Deduplicate `shared/src/androidHostTest/resources/` (delete copies already in `commonTest/resources/`) and delete duplicate `app/src/test/.../IOExtensionsTest.kt` (moving `sha256Hash` test coverage cleanly).
  - Extend `ConcurrentAndroidDesktopDatabaseTest.kt` (or add a JVM cross-driver compatibility test + reverse direction in `ConcurrentAndroidDesktopDatabaseTest`) so both **Android → Desktop** and **Desktop → Android** writes/reads against a shared SQLite file are verified.
- **Rationale**: `shared/build.gradle.kts` already substitutes `sqlite-bundled-android` → `sqlite-bundled-jvm` for host tests, proven by `CommonDaoCommonTest.kt`. Moving pure KMP DB tests to `commonTest` doubles coverage across Android and Desktop while reducing duplication.
- **Alternatives considered**:
  - Keeping separate Android and Desktop copies of DB tests: Rejected due to proven drift (`NotallyDatabaseJvmTest` vs `DesktopDatabaseTest` already duplicated 170 lines).

## 6. Android E2E Harness Hardening & Test Remediation

- **Decision**:
  - Add `@After fun tearDown()` to `UiTestBase` (`test-lib/src/main/java/com/philkes/notallyx/test/UiTestBase.kt`) to clear Room tables (`BaseNote`, `Label`), reset `NotallyXPreferences`, call `AuthenticatorProvider.reset()`, reset `NotallyXApplication.locked.value = false`, cancel active `NotificationManager` notifications, and remove temporary test files.
  - Fix `CheckModulesTest.kt` (`app/src/test/kotlin/com/philkes/notallyx/di/CheckModulesTest.kt`) to call real Koin verification (`verify()` / `checkModules`) with required Android framework extra types, and add an equivalent `DesktopDiVerificationTest.kt` in `desktopApp/src/desktopTest/`.
  - Remediate compromised tests:
    - `WidgetTest`: remove the bogus `else { database.getBaseNoteDao().updateChecked(...) }` fallback; verify editor save updates widget data and real `ToggleChecklistAction` invocation on a real registered Glance ID.
    - `MainActivityTest.restorePinnedNotifications`: launch `MainActivity` with pre-seeded `isPinnedToStatus = true` notes and verify startup restores notifications **without** calling `activity.refreshStatusBarPin(...)` manually (fixing `MainActivity` startup restoration if missing!).
    - `SettingsRouteTest.autoRemoveDeletedNotesRetention`: run `AutoRemoveDeletedNotesWorker` via `TestListenableWorkerBuilder` instead of calling `removeOldDeletedNotes()` directly, and replace hardcoded `"30 Days"`/`"7 Days"`/`"1 Day"` with localized plural string resources; wrap `Intents.init()`/`Intents.release()` in `try/finally` across all tests.
    - `LockedActivityTest`: trigger locking through real lifecycle/screen-off flows where feasible and wrap all `ActivityScenario` instances in `try/finally`.
    - `EditRouteTest`: assert DB & card color persistence in `moreOptions()`, wrap `ActivityScenario` in `try/finally`, replace hardcoded `"Image Pager"` with string resource / semantic tag.
    - `EditListRouteTest`: complete the missing Backspace-delete assertion on empty list item.
    - Delete dead files: `BaseNoteModelBiometricLockTest.kt`, `BaseNoteModelDataInPublicTest.kt`, `ListItemSortedListTest.kt`.
  - Add dedicated Android E2E test suites in `app/src/androidTest/` for all uncovered journeys (J1–J7 + A1–A4) following `.agents/skills/write-ui-tests/SKILL.md`, and eliminate `Thread.sleep(10)` loops across the 7 `composeApp/src/androidHostTest/` ViewModel tests using `kotlinx.coroutines.test` / Turbine / `waitUntil` Flow helpers.
- **Rationale**: Eliminates cross-test leaks when running without Orchestrator, removes false-confidence shortcuts, and covers every user-facing workflow identified in the audit.
- **Alternatives considered**:
  - Relying solely on `ANDROIDX_TEST_ORCHESTRATOR` `clearPackageData`: Rejected because developers running tests from Android Studio or selective runs still hit state leaks, and Orchestrator does not reset static singletons within shared test harnesses or external media directories reliably across all API levels.
  - Rewriting all Android E2E tests as Robolectric-only tests: Rejected because Robolectric cannot verify real Android IME/keyboard behavior, SAF `Intents`, `AudioRecordService`, Glance widgets, or real `NotificationManager` interactions. However, existing Robolectric `ScreenshotTests` + `commonTest` Robolectric Compose tests continue to provide fast headless JVM UI validation alongside real `androidTest` E2E suites.

## 7. Build Verification Alignment (Excluding CI Workflows)

- **Decision**: Wire `:desktopApp:verifyDesktopBuild` (`desktopApp/build.gradle.kts:62-66`) to depend on `desktopTest` so local desktop verification runs tests automatically, while making **zero** changes under `.github/workflows/` per FR-012.
- **Rationale**: Directly fulfills user constraint ("Skip CI workflow changes for now") while keeping local desktop verification honest.
- **Alternatives considered**: Leaving `verifyDesktopBuild` build-only: Rejected because it misses test regressions during local desktop verification.
