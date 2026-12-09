---

description: "Executable task list for Cross-Platform User-Experience E2E Test Suite"
---

# Tasks: Cross-Platform User-Experience E2E Test Suite

**Input**: Design documents from `/specs/006-cross-platform-e2e-tests/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/e2e-journey-matrix.md`, `contracts/test-harness-contract.md`, `quickstart.md`

**Tests**: Explicitly requested as the core deliverable of this feature across `:shared`, `:composeApp`, `:desktopApp`, `:app`, and `:test-lib`. CI workflow files (`.github/workflows/`) are strictly out of scope (FR-012).

**Organization**: Tasks are grouped by user story (`US1`–`US5`) in priority order so each phase delivers an independently verifiable quality increment.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story label (`US1`–`US5`); omitted in Setup, Foundational, and Polish phases
- Exact repository file paths are included in every task

---

## Phase 1: Setup (Shared Test Infrastructure & Build Alignment)

**Purpose**: Align local build verification, standardize semantic test tags, and clean dead/duplicate test files and resources before harness and story work begins.

- [ ] T001 Wire `verifyDesktopBuild` to depend on `desktopTest` in `desktopApp/build.gradle.kts` without modifying any file under `.github/workflows/`
- [ ] T002 [P] Add missing semantic test tag constants (`NAV_REMINDERS`, `CONFIRM_DIALOG_CONFIRM`, `UNARCHIVE_SELECTED_BUTTON`, `RESTORE_SELECTED_BUTTON`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/views/TestTags.kt`
- [ ] T003 [P] Delete dead, empty, and duplicate test files: `app/src/androidTest/kotlin/com/philkes/notallyx/presentation/viewmodel/BaseNoteModelBiometricLockTest.kt`, `app/src/androidTest/kotlin/com/philkes/notallyx/presentation/viewmodel/BaseNoteModelDataInPublicTest.kt`, `app/src/test/kotlin/com/philkes/notallyx/sorting/ListItemSortedListTest.kt`, and `app/src/test/kotlin/com/philkes/notallyx/utils/IOExtensionsTest.kt`
- [ ] T004 [P] Remove duplicate importer/markdown fixture files in `shared/src/androidHostTest/resources/` that already exist identically in `shared/src/commonTest/resources/` and verify `shared/src/androidHostTest/kotlin/com/philkes/notallyx/data/imports/NotesImporterTest.kt` resolves fixtures from shared test resources

---

## Phase 2: Foundational (Hermetic E2E Harnesses & Cross-Platform Parity Fixes)

**Purpose**: Upgrade Desktop and Android E2E harnesses to meet `contracts/test-harness-contract.md` and fix the discovered Desktop UX divergences and Room `Migration6` defect (FR-013, Option A) so all user-story tests assert unified, real-user behavior.

**⚠️ CRITICAL**: Complete this phase before executing user-story E2E suites.

- [ ] T005 Upgrade `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopComposeUiTestBase.kt` to default to file-backed SQLite (`inMemory = false`) inside `tempDir`, add `restartDesktopApp()` (executing `database.checkpoint()` -> `database.close()` -> `NotallyDatabase.clearInstance()` -> `stopKoin()` -> reloading `DesktopPreferencesStore(pathProvider)` and reopening `NotallyDatabase` against the same `tempDir`), close `database.close()` in `@After tearDown()`, and add rendered card-order assertion helpers using semantics bounds
- [ ] T006 [P] Update `composeApp/src/commonTest/kotlin/com/philkes/notallyx/test/CommonComposeUiTestBase.kt` to call `database.close()` before `NotallyDatabase.clearInstance()` in `@After tearDown()` and add rendered card-order assertion helpers
- [ ] T007 [P] Add hermetic `@After fun tearDown()` in `test-lib/src/main/java/com/philkes/notallyx/test/UiTestBase.kt` (clearing `BaseNote` and `Label` tables, resetting `NotallyXPreferences` to defaults, calling `AuthenticatorProvider.reset()`, resetting `NotallyXApplication.locked.value = false`, cancelling active `NotificationManager` notifications, and cleaning temporary test files) and add Compose rendered card-order assertion helpers in `test-lib/src/main/java/com/philkes/notallyx/test/UiUtils.kt`
- [ ] T008 [P] Extract `DesktopAppLifecycle.shutdown(database)` (executing `database.checkpoint()` and Koin teardown) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopAppLifecycle.kt` and wire it into `onCloseRequest`, `WindowAdapter.windowClosing`, and `DisposableEffect.onDispose` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/Main.kt`
- [ ] T009 Create unified `NotallyDatabaseMigrations` (`Migration2` through `Migration11` and `ALL_MIGRATIONS`) in `shared/src/commonMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabaseMigrations.kt` fixing `Migration6` to run `ALTER TABLE BaseNote ADD COLUMN modifiedTimestamp INTEGER NOT NULL DEFAULT 0` followed by `UPDATE BaseNote SET modifiedTimestamp = timestamp`, and delegate `ALL_MIGRATIONS` from both `shared/src/androidMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabase.kt` and `shared/src/desktopMain/kotlin/com/philkes/notallyx/core/database/NotallyDatabase.kt`
- [ ] T010 [P] Fix `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteRoute.kt` so `EditAction.DELETE` moves `Folder.NOTES`/`Folder.ARCHIVED` notes to `Folder.DELETED` (only hard-deleting when already in `Folder.DELETED`), awaits `Dispatchers.IO` save completion before invoking `onBack()`, and accepts `labelDao: LabelDao? = null` to support in-editor label assignment
- [ ] T011 [P] Fix `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditListRoute.kt` so `EditAction.DELETE` moves `Folder.NOTES`/`Folder.ARCHIVED` lists to `Folder.DELETED` (only hard-deleting when already in `Folder.DELETED`), awaits `Dispatchers.IO` save completion before invoking `onBack()`, and accepts `labelDao: LabelDao? = null` to support in-editor label assignment
- [ ] T012 [P] Fix `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/main/routes/notes/NotesRoute.kt` to accept persisted `notesSort: NotesSort` and `onNotesSortChanged: ((NotesSort) -> Unit)?` (replacing local-only `remember`) and sort `pinned == true` notes strictly ahead of unpinned notes
- [ ] T013 [P] Fix `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/main/routes/archived/ArchivedRoute.kt` to replace blind `notes.firstOrNull()` unarchiving with multi-select selection mode (unarchiving only selected notes to `Folder.NOTES`) and replace hardcoded English strings with `stringResource(Res.string.*)`
- [ ] T014 [P] Update `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/main/routes/deleted/DeletedRoute.kt` to support restoring selected trashed note(s) to `Folder.NOTES` alongside emptying trash / permanent deletion, and replace hardcoded English strings with `stringResource(Res.string.*)`
- [ ] T015 [P] Fix `testTag(TestTags.NAV_DRAWER)` typo to `testTag(TestTags.NAV_REMINDERS)` and localize menu icon content description in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/reminder/RemindersRoute.kt`
- [ ] T016 Wire `preferences.notesSort` / `onNotesSortChanged` through `DesktopPreferencesStore`, pass `labelDao` into `EditNoteRoute` and `EditListRoute`, add the missing `Unlabeled` `NavigationDrawerItem` (`NotallyNavKey.Unlabeled`, localized via `stringResource(Res.string.unlabeled)`), and replace all hardcoded English drawer labels (`"Notes"`, `"Search"`, `"Labels"`, `"Reminders"`, `"Archive"`, `"Trash"`, `"Settings"`) with `stringResource(Res.string.*)` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt` (depends on T010, T011, T012, T015)

**Checkpoint**: Hermetic harnesses, unified Room migrations, and Desktop UX parity fixes are ready — all user-story work can now proceed cleanly.

---

## Phase 3: User Story 1 - Eliminate False-Confidence Tests & Enforce Real-User Verification Rules (Priority: P1) 🎯 MVP

**Goal**: Remediate every existing false-confidence, tautological, UI-bypassing, and polling-flaky test across `:app`, `:composeApp`, and `:desktopApp`, and ensure Koin DI verification genuinely validates all module bindings on both platforms.

**Independent Test**: Run `:app:testDebugUnitTest`, `:composeApp:testAndroidHostTest`, `:composeApp:desktopTest`, `:desktopApp:desktopTest`, and remediated `:app:connectedDebugAndroidTest` classes; confirm every remediated test asserts real user-visible outcomes (sort order, dismissal, intermediate toggles, startup restoration) with zero mid-scenario state mutations or bogus fallbacks.

- [ ] T017 [P] [US1] Fix `app/src/test/kotlin/com/philkes/notallyx/di/CheckModulesTest.kt` to invoke real Koin dependency verification (`verify()` / `checkModules`) on `appModules` with required Android framework extra types
- [ ] T018 [P] [US1] Create `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopDiVerificationTest.kt` verifying all bindings in `desktopAppModules` resolve without missing dependencies
- [ ] T019 [P] [US1] Remediate `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/main/NotesRouteCommonTest.kt` (assert exact rendered card order `Apple -> Mango -> Zebra` after sorting, not just count `3`) and `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/main/SettingsRouteCommonTest.kt` (pass `onPreferencesChanged`, save dialog selections instead of clicking Cancel, and add assertions after every preference toggle)
- [ ] T020 [P] [US1] Remediate `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/editor/EditRouteCommonTest.kt` (verify pin AND unpin, real label add/remove, and `waitUntil` after save), `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/editor/EditListRouteCommonTest.kt` (assert checked states after Check All and Uncheck All, test `swipeLeft` outdent, assert exact item count and text after undo/redo), and `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/labels/LabelsRouteCommonTest.kt` (test edit and delete through real `LabelsRoute` + DB rather than stubbed `LabelsScreen`)
- [ ] T021 [P] [US1] Remediate shallow assertions in `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/media/PlayAudioScreenTest.kt` (wire real callbacks and assert back/color selection), `composeApp/src/commonTest/kotlin/com/philkes/notallyx/navigation/NavigatorTest.kt` (add `ResultEventBus` delivery and removal assertions), and `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/main/SearchRouteCommonTest.kt` (assert non-matching notes disappear and test Trash folder filter)
- [ ] T022 [P] [US1] Replace `Thread.sleep(10)` busy-wait loops with deterministic coroutine/Flow synchronization in `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/labels/LabelsViewModelTest.kt`, `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/labels/SelectLabelsViewModelTest.kt`, `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/main/routes/search/SearchViewModelTest.kt`, `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/reminder/NoteRemindersViewModelTest.kt`, `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/feature/reminder/RemindersViewModelTest.kt`, `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/viewmodel/main/NotesRouteViewModelTest.kt`, and `composeApp/src/androidHostTest/kotlin/com/philkes/notallyx/viewmodel/main/fragment/SettingsViewModelTest.kt` (also removing direct internal ViewModel field mutation in `SettingsViewModelTest.kt`)
- [ ] T023 [P] [US1] Remediate `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopOsIntegrationTest.kt` by asserting `onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertDoesNotExist()` after pressing Escape and removing the tautological `windowState_dimensionPersistence` test and in-memory `appExit_triggersDatabaseCheckpoint` stub
- [ ] T024 [P] [US1] Remediate existing Desktop false-confidence and UI-bypassing tests in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopNotesWorkflowTest.kt` (assert exact rendered card order in `sortNotes_changesGridOrder` and actual checkbox toggling in `createChecklist_addsItemsAndToggles`), `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopChecklistWorkflowTest.kt` (assert intermediate states after Check All and Uncheck All), and `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopSettingsWorkflowTest.kt` (replace direct `preferencesStore.updatePreferences` calls with real Settings UI interactions)
- [ ] T025 [P] [US1] Remediate `app/src/androidTest/kotlin/com/philkes/notallyx/activity/main/MainActivityTest.kt` so `restorePinnedNotifications` verifies automatic startup restoration without calling `activity.refreshStatusBarPin(...)` manually (adding startup pinned-notification restoration in `app/src/main/java/com/philkes/notallyx/feature/main/MainActivity.kt` if not triggered on launch)
- [ ] T026 [P] [US1] Remediate `app/src/androidTest/kotlin/com/philkes/notallyx/presentation/widget/WidgetTest.kt` by removing the bogus `else { database.getBaseNoteDao().updateChecked(...) }` fallback and manual DAO delete / `NoteWidget.updateWidgetSuspend` shortcuts, asserting genuine editor-triggered widget updates and UI note deletion
- [ ] T027 [P] [US1] Remediate `app/src/androidTest/kotlin/com/philkes/notallyx/activity/main/routes/SettingsRouteTest.kt` to execute `AutoRemoveDeletedNotesWorker` via `TestListenableWorkerBuilder` instead of calling `removeOldDeletedNotes()` directly, replace hardcoded `"30 Days"`/`"7 Days"`/`"1 Day"` with localized plural string resources, and wrap every `Intents.init()`/`Intents.release()` in `try/finally`
- [ ] T028 [P] [US1] Remediate `app/src/androidTest/kotlin/com/philkes/notallyx/activity/edit/EditRouteTest.kt` (assert persisted DB and card color in `moreOptions()`, replace hardcoded `"Image Pager"` with string resource/tag, wrap `ActivityScenario` in `try/finally`) and `app/src/androidTest/kotlin/com/philkes/notallyx/activity/edit/EditListRouteTest.kt` (complete the missing Backspace empty-item deletion assertion and remove silent `catch (_: Throwable)` swallowing)
- [ ] T029 [P] [US1] Remediate `app/src/androidTest/kotlin/com/philkes/notallyx/activity/LockedActivityTest.kt` (wrap `ActivityScenario` in `try/finally` and test `secureFlag` through Settings UI instead of calling `activity.setEnabledSecureFlag` directly) and `app/src/androidTest/kotlin/com/philkes/notallyx/activity/main/routes/ArchivedRouteTest.kt` (wrap `ActivityScenario` in `try/finally`)
- [ ] T030 [US1] Replace all hardcoded `"ConfirmDialog_Confirm"` tags and hardcoded English UI strings with `TestTags.CONFIRM_DIALOG_CONFIRM` and `getString(Res.string.*)` across `desktopApp/src/desktopTest/` and `composeApp/src/commonTest/` (depends on T019, T020, T021, T023, T024)

**Checkpoint**: MVP baseline clean — zero false-confidence, tautological, or UI-bypassing tests remain across Android, Desktop, or `commonTest`.

---

## Phase 4: User Story 2 - Durable Cross-Platform Storage, Upgrade & Export Integrity (Priority: P1)

**Goal**: Consolidate shared database, DAO, export, repair/split, step-by-step v1→v11 migration, and bidirectional Android↔Desktop storage tests into `shared/src/commonTest/` so every invariant runs identically on both Android Host and Desktop JVM.

**Independent Test**: Execute `./gradlew :shared:testAndroidHostTest :shared:desktopTest` and verify all S1–S4 contract tests pass on both targets, confirming step-by-step v1→v11 migration integrity (including `Migration6` `modifiedTimestamp == timestamp`), exact query filtering, HTML/TXT/Markdown/JSON export accuracy, and bidirectional DB readability.

- [ ] T031 [P] [US2] Merge `shared/src/androidHostTest/kotlin/com/philkes/notallyx/core/database/NotallyDatabaseJvmTest.kt` and `shared/src/desktopTest/kotlin/com/philkes/notallyx/core/database/DesktopDatabaseTest.kt` into `shared/src/commonTest/kotlin/com/philkes/notallyx/core/database/NotallyDatabaseCommonTest.kt` and delete both duplicate files
- [ ] T032 [P] [US2] Move `NoteRepairUtilsDbTest.kt` and `NoteSplitUtilsDbTest.kt` from `shared/src/androidHostTest/kotlin/com/philkes/notallyx/utils/` to `shared/src/commonTest/kotlin/com/philkes/notallyx/utils/` using `DesktopDatabaseDriverFactory`, and add multi-chunk `splitOversizedExistingNoteForMigration` coverage
- [ ] T033 [P] [US2] Create `shared/src/commonTest/kotlin/com/philkes/notallyx/data/dao/BaseNoteDaoCommonTest.kt` (contract S1) verifying `getByKeyword` across all 3 label modes (`null`, `""`, specific label), `getByLabel` substring false-positive rejection (`"Work"` must not match `"Homework"`), `getWithoutLabel`, `insertSafe` truncation callback, `updateChecked`, `moveBaseNotes`, `getDeletedNoteIdsOlderThan`, and `LabelDao` ordering and `exists`
- [ ] T034 [P] [US2] Create `shared/src/commonTest/kotlin/com/philkes/notallyx/core/database/NotallyDatabaseMigrationsCommonTest.kt` (contract S2) verifying step-by-step schema upgrades v1→v2→…→v11 on both Android Host and Desktop JVM, explicitly asserting `Migration6` sets `modifiedTimestamp == timestamp` (not literal `'timestamp'`), `Migration8` converts color enum names to hex strings, and `Migration11` populates sequential `Label.order`
- [ ] T035 [P] [US2] Create `shared/src/commonTest/kotlin/com/philkes/notallyx/data/model/NoteExportFormattingCommonTest.kt` (contract S3) covering `BaseNote.toHtml()` (overlapping spans, HTML escaping, checklist items, Base64 image embedding), `BaseNote.toTxt()`, `CommonDao.importBackup` deduplication/splitting, `DesktopPathProvider` OS directory resolution, `MimeTypeUtils`, and `CommonExtensions.findAllOccurrences`
- [ ] T036 [P] [US2] Create `shared/src/commonTest/kotlin/com/philkes/notallyx/core/database/CrossDriverStorageCompatibilityTest.kt` (contract S4) verifying bidirectional write/checkpoint/read SQLite compatibility across fresh driver instances, and add reverse **Desktop-write → Android-read** verification in `app/src/androidTest/kotlin/com/philkes/notallyx/core/database/ConcurrentAndroidDesktopDatabaseTest.kt`
- [ ] T037 [US2] Validate `:shared` cross-driver suite by running `./gradlew :shared:testAndroidHostTest :shared:desktopTest` and resolving any driver-specific discrepancies (depends on T031–T036)

**Checkpoint**: Shared storage, query, export, repair, and migration guarantees are verified identically on Android and Desktop engines.

---

## Phase 5: User Story 3 - Core End-to-End User Journeys Across Both Android and Desktop (Priority: P1)

**Goal**: Implement all 7 core cross-platform user journeys (`J1`–`J7`) end-to-end through the real app UI and across full app restarts on both Desktop (`desktopApp/src/desktopTest/`) and Android (`app/src/androidTest/`).

**Independent Test**: Run `:desktopApp:desktopTest` and the J1–J7 Android E2E classes in `:app:connectedDebugAndroidTest`; verify every journey executes strictly via UI interactions and survives a full cold restart.

### Desktop Core User Journeys (J1–J7)

- [ ] T038 [P] [US3] Expand `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopNotesWorkflowTest.kt` and `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopEditorWorkflowTest.kt` for full **J1** (create note, pin, pick Coral color, assert pinned-first card order, reopen, edit, Undo/Redo, empty-note discard on exit, `restartDesktopApp()` durability) and **J2** (Bold/Italic/Strikethrough/Monospace, clear formatting subrange, hyperlink insertion, reopen and cold-restart persistence)
- [ ] T039 [P] [US3] Expand `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopChecklistWorkflowTest.kt` for full **J3** (create checklist via FAB, add items via UI/Enter, indent & `swipeLeft` outdent, reorder, single-item delete, convert to text note, and `restartDesktopApp()` durability)
- [ ] T040 [P] [US3] Create `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopSearchWorkflowTest.kt` for **J4** (global search across title, body, and checklist items in `NOTES`/`ARCHIVED`/`DELETED`/labels, folder filter switching, opening matched note, in-note search stepping Next/Prev `1/3 -> 2/3 -> 3/3 -> 2/3`, and clearing search)
- [ ] T041 [P] [US3] Create `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopLabelsWorkflowTest.kt` for **J5** (create `"Work"` and `"Personal"`, rename `"Work"` to `"Work2"` asserting card propagation, reorder labels, assign `"Work2"` inside editor label dialog, filter by label and `Unlabeled` view, delete `"Work2"` asserting removal from note cards and DB)
- [ ] T042 [P] [US3] Create `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopOrganizationWorkflowTest.kt` for **J6** (multi-select bulk pin/color/archive, Archive selected unarchive to `NOTES`, Delete to Trash from both overview and editor, Trash restore selected note to `NOTES`, and Empty Trash / Delete Forever remaining notes)
- [ ] T043 [P] [US3] Expand `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopSettingsWorkflowTest.kt` for full **J7** cold-restart coverage across Theme, List/Grid view, Notes Sort (`Title Asc` and `Title Desc`), `maxLines`, `maxItems`, `textSizeOverview` (`GetTextLayoutResult` font size), and Date/Time format strictly via Settings UI + `restartDesktopApp()`

### Android Core User Journeys (J1–J7)

- [ ] T044 [P] [US3] Create `app/src/androidTest/kotlin/com/philkes/notallyx/activity/edit/EditFormattingAndLinksE2ETest.kt` for **J2** (and J1 undo/redo/restart): apply Bold/Italic/Strikethrough/Monospace, clear formatting, insert/remove/click hyperlinks, Undo/Redo text and formatting, verify rendered spans with `assertSubtextIsBold`/`Italic`/`Strikethrough`/`Monospace`/`HasLink` across reopen and `MainActivity` relaunch
- [ ] T045 [P] [US3] Create `app/src/androidTest/kotlin/com/philkes/notallyx/activity/edit/ChecklistWorkflowE2ETest.kt` for **J3**: create checklist, add/indent/outdent/reorder items, toggle check, Check All / Uncheck All / Delete Checked with intermediate assertions, single-item & Backspace delete, auto-sort checked items to bottom, convert to text note, and relaunch durability
- [ ] T046 [P] [US3] Create `app/src/androidTest/kotlin/com/philkes/notallyx/activity/main/SearchE2ETest.kt` for **J4**: global search by title/body/checklist item, folder filter switching (`Notes`/`Archived`/`Deleted`), search within `DisplayLabel`, always-show search bar toggle, opening result, and in-note & in-list search occurrence stepping
- [ ] T047 [P] [US3] Create `app/src/androidTest/kotlin/com/philkes/notallyx/activity/main/NotesOrganizationE2ETest.kt` for **J1, J5, J6**: top-of-list Pinning (`Pinned`/`Others` ordering), bulk multi-select range selection, bulk pin/color/tri-state labels/duplicate/archive/delete, editor `SelectLabels` (including inline label creation and `DisplayLabel` new-note label inheritance), Archive → Unarchive, Trash → **Restore** & Delete Forever, **Undo Snackbar** recovery, and relaunch persistence
- [ ] T048 [P] [US3] Create `app/src/androidTest/kotlin/com/philkes/notallyx/activity/main/SettingsVisualAndBackupE2ETest.kt` for **J7**: change Theme, List/Grid view, Notes Sort (`Title Asc`/`Desc` verified by card bounds order), `maxLines`/`maxItems`/`textSizeOverview`, Start View, and Date/Time format strictly via Settings UI, verify live Notes overview updates, and verify persistence on cold relaunch
- [ ] T049 [US3] Run `./gradlew :desktopApp:desktopTest :composeApp:desktopTest :composeApp:testAndroidHostTest :app:compileDebugAndroidTestKotlin` to verify all J1–J7 Desktop/common suites pass and all Android E2E suites compile cleanly (depends on T038–T048)

**Checkpoint**: All 7 core cross-platform user journeys (J1–J7) are implemented and verified across Android and Desktop.

---

## Phase 6: User Story 4 - Desktop-Specific End-to-End Experience Verification (Priority: P2)

**Goal**: Verify Desktop-only user journeys: file-backed exit checkpointing & cold restart (`D1`), two-pane note switching & compact window resizing (`D2`), keyboard-first shortcuts (`D3`), and full navigation drawer coverage (`D4`).

**Independent Test**: Execute `./gradlew :desktopApp:verifyDesktopBuild` twice consecutively and verify all D1–D4 scenarios pass with zero temp-directory or DB-handle leaks.

- [ ] T050 [P] [US4] Create `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopPersistenceAndLifecycleTest.kt` for **D1**: create notes, checklists, formatting spans, labels, and settings through `DesktopNavDisplay` on disk (`inMemory = false`), invoke `DesktopAppLifecycle.shutdown(database)`, assert WAL truncation and file durability, reopen fresh `NotallyDatabase` + `DesktopPreferencesStore` + `DesktopNavDisplay`, and verify complete UI and DB restoration
- [ ] T051 [P] [US4] Expand `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopNavigationWorkflowTest.kt` for **D2 & D4**: in expanded width (≥600dp) open Note A, edit it, click Note B directly in list pane verifying Note A's edits are preserved and Note B opens; resize to compact width (<600dp) verifying single-pane detail view and working Back navigation; navigate via drawer to all destinations (`Notes`, `Search`, `Labels` + clicking a label to filter, `Reminders` asserting `TestTags.NAV_REMINDERS`, `Archive`, `Trash`, `Settings`, `Unlabeled`)
- [ ] T052 [P] [US4] Expand `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopOsIntegrationTest.kt` for **D3** additions (building on T023): verify `Meta+N` (macOS shortcut) opens a new note and `Escape` closes an open navigation drawer
- [ ] T053 [US4] Run `./gradlew :desktopApp:verifyDesktopBuild` twice consecutively and confirm all D1–D4 + J1–J7 Desktop tests pass deterministically with zero leftover temp directories (depends on T050–T052)

**Checkpoint**: Desktop E2E coverage (J1–J7 + D1–D4) is complete and verified against on-disk storage.

---

## Phase 7: User Story 5 - Android-Specific End-to-End Experience Verification (Priority: P2)

**Goal**: Verify Android-specific system and mobile journeys: internal note-to-note links (`A1`), Share-To intents / deep links / shortcuts (`A2`), backup password / Clear Data / restore / third-party imports via UI (`A3`), Read-Only mode & adaptive two-pane (`A4`), plus missing Android importer/preference backup unit coverage.

**Independent Test**: Run `:app:testDebugUnitTest`, `:app:verifyRoborazziDebug`, `:app:validateDebugScreenshotTest`, `:shared:testAndroidHostTest`, and `:app:connectedDebugAndroidTest` covering `A1`–`A4`; confirm every scenario exercises genuine UI/system flows without shortcuts.

- [ ] T054 [P] [US5] Extend `app/src/androidTest/kotlin/com/philkes/notallyx/activity/edit/EditFormattingAndLinksE2ETest.kt` for **A1**: create Note A and Note B, insert internal note link to Note B via `PickNote`, save, tap the internal link in Note A, and assert Note B opens in the editor
- [ ] T055 [P] [US5] Create `app/src/androidTest/kotlin/com/philkes/notallyx/activity/main/SystemIntegrationE2ETest.kt` for **A2 & A4**: launch `MainActivity` with `ACTION_SEND` (plain text, URL, single image), `ACTION_SEND_MULTIPLE` (multiple attachments), `onNewIntent` deep-link switch while another note has unsaved edits, launcher shortcut intents (`takeNote`, `makeList`), Read-Only / View mode toggling (non-editable text, checkable checklist items), and Adaptive Two-Pane List-Detail rendering at wide/tablet width (≥600dp)
- [ ] T056 [P] [US5] Extend `app/src/androidTest/kotlin/com/philkes/notallyx/activity/main/SettingsVisualAndBackupE2ETest.kt` for **A3**: configure backup folder and backup password via Settings UI, export backup, run Clear Data via Settings UI, attempt restore with wrong password (assert error feedback), restore with correct password (assert all notes restored), and import Evernote, Quillpad, Google Keep, and PlainText files via Settings import UI
- [ ] T057 [P] [US5] Add `PlainTextImporter` and `JsonImporter` end-to-end tests in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/data/imports/NotesImporterTest.kt` and add `PreferenceBackupExtensions` export/import round-trip tests in `shared/src/androidHostTest/kotlin/com/philkes/notallyx/preference/NotallyXPreferencesImportExportTest.kt`
- [ ] T058 [US5] Validate Android suites and both visual regression gates by running `./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug :app:validateDebugScreenshotTest :shared:testAndroidHostTest :app:compileDebugAndroidTestKotlin` (and `:app:connectedDebugAndroidTest` when an emulator/device is connected) (depends on T054–T057)

**Checkpoint**: Android-specific E2E coverage (A1–A4) and importer/backup unit tests are complete.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Remove unused legacy Espresso helpers, keep agent documentation accurate, format all code with `ktfmt`, and execute the full `quickstart.md` validation pass.

- [ ] T059 [P] Remove dead pre-Compose RecyclerView/EditText helpers with zero remaining callers in `test-lib/src/main/java/com/philkes/notallyx/test/UiUtils.kt` and audit all modified test suites against `specs/006-cross-platform-e2e-tests/contracts/test-harness-contract.md`
- [ ] T060 [P] Update `AGENTS.md` CLI test commands section to document `:shared:desktopTest`, `:composeApp:desktopTest`, `:desktopApp:desktopTest`, and `:desktopApp:verifyDesktopBuild`
- [ ] T061 Run `./gradlew ktfmtFormat && ./gradlew ktfmtCheck` across the repository to enforce 100% Kotlin formatting compliance
- [ ] T062 Execute the full local validation sequence in `specs/006-cross-platform-e2e-tests/quickstart.md`—including `:app:verifyRoborazziDebug`, `:app:validateDebugScreenshotTest`, consecutive-run determinism across `:shared`, `:composeApp`, `:desktopApp`, and `:app` (`--rerun-tasks`), and `git status -- .github/workflows/` confirming zero CI workflow modifications (depends on T059–T061)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — start immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 — **BLOCKS** all user stories (`US1`–`US5`).
- **Phase 3 (US1 — Remediate False-Confidence Tests, P1 MVP)**: Depends on Phase 2.
- **Phase 4 (US2 — Shared Storage/Migration/Export Parity, P1)**: Depends on Phase 2 (`T009` unified migrations). Can run in parallel with US1.
- **Phase 5 (US3 — Core Cross-Platform User Journeys J1–J7, P1)**: Depends on Phase 2 (`T005`, `T007`, `T010`–`T016`) and US1 (`T024`, `T028`, `T030`) so expanded Desktop/Android journeys build cleanly on remediated test files.
- **Phase 6 (US4 — Desktop-Specific E2E D1–D4, P2)**: Depends on Phase 2 (`T005`, `T008`, `T016`) and US1 (`T023` on `DesktopOsIntegrationTest`).
- **Phase 7 (US5 — Android-Specific E2E A1–A4, P2)**: Depends on Phase 2 (`T007`) and US3 (`T044`, `T048` for extensions to `EditFormattingAndLinksE2ETest` and `SettingsVisualAndBackupE2ETest`).
- **Phase 8 (Polish)**: Depends on all desired user stories (`US1`–`US5`).

### Parallel Opportunities

- **Phase 1**: `T002`, `T003`, `T004` run in parallel alongside `T001`.
- **Phase 2**: Harnesses (`T005`, `T006`, `T007`, `T008`) and product parity fixes (`T009`, `T010`, `T011`, `T012`, `T013`, `T014`, `T015`) touch separate files and can execute in parallel before `T016`.
- **Phase 3 (US1)**: `T017`–`T029` operate on independent test files and can all run in parallel before `T030`.
- **Phase 4 (US2)**: `T031`–`T036` operate on independent shared test files and run in parallel before `T037`.
- **Phase 5 (US3)**: Desktop journeys (`T038`–`T043`) and Android journeys (`T044`–`T048`) are completely independent files and can run in parallel before `T049`.
- **Phase 6 (US4)**: `T050`, `T051`, `T052` run in parallel before `T053`.
- **Phase 7 (US5)**: `T054`, `T055`, `T056`, `T057` run in parallel before `T058`.

---

## Parallel Example: User Story 3 (Cross-Platform J1–J7)

```bash
# Desktop J1–J7 files (all parallel):
Task T038: "DesktopNotesWorkflowTest.kt & DesktopEditorWorkflowTest.kt (J1, J2)"
Task T039: "DesktopChecklistWorkflowTest.kt (J3)"
Task T040: "DesktopSearchWorkflowTest.kt (J4)"
Task T041: "DesktopLabelsWorkflowTest.kt (J5)"
Task T042: "DesktopOrganizationWorkflowTest.kt (J6)"
Task T043: "DesktopSettingsWorkflowTest.kt (J7)"

# Android J1–J7 files (all parallel with Desktop):
Task T044: "EditFormattingAndLinksE2ETest.kt (J2)"
Task T045: "ChecklistWorkflowE2ETest.kt (J3)"
Task T046: "SearchE2ETest.kt (J4)"
Task T047: "NotesOrganizationE2ETest.kt (J1, J5, J6)"
Task T048: "SettingsVisualAndBackupE2ETest.kt (J7)"
```

---

## Implementation Strategy

### MVP First (Phases 1–3: Setup + Foundational + US1)
1. Complete Phase 1 (Setup) and Phase 2 (Foundational harnesses + Desktop/Migration parity fixes).
2. Complete Phase 3 (`US1`) to eliminate all false-confidence tests, broken DI checks, UI-bypassing Desktop/Android tests, and `Thread.sleep` flakiness.
3. **STOP & VALIDATE**: Run all existing JVM/Desktop/Android tests to confirm a rock-solid, trustworthy baseline.

### Incremental Delivery
1. **Increment 1 (MVP)**: Phases 1–3 (`US1`) → Clean, honest baseline + fixed Desktop UX & `Migration6`.
2. **Increment 2 (Shared Data Safety)**: Phase 4 (`US2`) → Full DAO, export, repair, v1→v11 migration, and bidirectional DB parity across Android & Desktop.
3. **Increment 3 (Core Cross-Platform E2E)**: Phase 5 (`US3`) → Real-user J1–J7 journeys verified on both Android & Desktop across restarts.
4. **Increment 4 (Platform-Specific Depth)**: Phases 6–7 (`US4`, `US5`) → Desktop D1–D4 & Android A1–A4 system integrations.
5. **Increment 5 (Polish)**: Phase 8 → Cleanup, `AGENTS.md`, `ktfmtCheck`, both visual regression gates, and full consecutive-run `quickstart.md` validation (zero CI changes).
