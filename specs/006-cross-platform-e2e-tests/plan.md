# Implementation Plan: Cross-Platform User-Experience E2E Test Suite

**Branch**: `006-cross-platform-e2e-tests` | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/006-cross-platform-e2e-tests/spec.md`

## Summary

Remediate all existing false-confidence, UI-bypassing, and dead tests across `:app`, `:desktopApp`, `:composeApp`, `:shared`, and `:test-lib`; fix discovered Desktop UX divergences and the shared Room `Migration6` timestamp bug so both platforms deliver unified user behavior; harden both Desktop (file-backed SQLite + full cold-restart simulation) and Android (`UiTestBase` `@After` hermetic teardown) E2E harnesses; consolidate shared DAO, export, repair, and step-by-step v1→v11 migration tests into `:shared/src/commonTest/` so they execute on both Android and Desktop; and implement full user-journey E2E test suites covering J1–J7 on both platforms plus Desktop-specific (D1–D4) and Android-specific (A1–A4) journeys. Continuous Integration (`.github/workflows/`) is explicitly left untouched.

## Technical Context

**Language/Version**: Kotlin 2.4.20 (JVM Target 17), Gradle Kotlin DSL, Android Gradle Plugin 9.4.1, KSP (`com.google.devtools.ksp`)  
**Primary Dependencies**: Jetpack Compose / Compose Multiplatform + Material 3, Jetpack Navigation 3 (`NavDisplay`, `Navigator`, `ListDetailScene`), Room 3 (`NotallyDatabase`, `BundledSQLiteDriver` / `BackupSQLiteDriver`), Koin 4.x + Koin Compiler Plugin, Jetpack DataStore + Tink AEAD (Android), `DesktopPreferencesStore` JSON (Desktop), WorkManager, Jetpack Glance, Compose Multiplatform Resources (`Res.string.*`)  
**Storage**: Room 3 SQLite (`NotallyDatabase`, v1–v11 migrations) + Jetpack DataStore (`NotallyXPreferences` on Android) + JSON file (`desktop_preferences.json` on Desktop)  
**Testing**: Compose Multiplatform UI Test v2 (`org.jetbrains.compose.ui:ui-test-junit4:1.12.2` + Skiko AWT on Desktop), Jetpack Compose UI Test + Espresso + UiAutomator + `ANDROIDX_TEST_ORCHESTRATOR` (`app/src/androidTest/`), Robolectric + Roborazzi (`app/src/test/`, `composeApp/src/androidHostTest/`), JUnit 4 + AssertJ + `kotlinx-coroutines-test` (`commonTest`, `desktopTest`, `androidHostTest`), Koin Test (`verify`/`checkModules`)  
**Target Platform**: Android (Min SDK 24, Compile/Target SDK 37) and Desktop JVM (Linux/macOS/Windows via Compose Desktop)  
**Project Type**: Modular Kotlin Multiplatform (KMP) mobile + desktop application (`:shared`, `:composeApp`, `:app`, `:desktopApp`, `:test-lib`)  
**Performance Goals**: Deterministic test synchronization (`waitUntil` / `runTest`) with zero fixed `Thread.sleep` polling; full local JVM/Desktop suite executes smoothly on developer workstations; file-backed Desktop E2E tests remain isolated in fast temp directories  
**Constraints**: Offline-first; zero XML layouts; zero hardcoded UI strings; zero mid-scenario direct DB/preference/ViewModel state mutations in E2E tests; zero modifications to `.github/workflows/`; preserve backward compatibility for all historical database schemas v1–v11  
**Scale/Scope**: 5 Gradle modules; 7 cross-platform E2E user journeys (J1–J7) × 2 platforms, 4 Desktop-specific journeys (D1–D4), 4 Android-specific journeys (A1–A4), 4 shared storage contract suites (S1–S4), ~12 existing test files remediated, 4 dead/duplicate test files deleted, and targeted Desktop/migration product fixes across 6–8 source files

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

### Pre-Design & Post-Design Gate Evaluation

| Constitution Principle | Pre-Design Status | Post-Design Status | Compliance Notes |
|---|---|---|---|
| **I. Compose-First UI & Zero XML** | PASS | PASS | Zero XML introduced. Hardcoded strings in `DesktopNavDisplay.kt` and commonMain routes are replaced with Compose Multiplatform `Res.string.*` resources, and tests use localized resources / `TestTags.*`. |
| **II. Feature-First MVI & 4-File Feature Quad** | PASS (with note) | PASS (with note) | All Android routes remain strict 4-File Feature Quad MVI. Existing Desktop `commonMain` routes (`NotesRoute`, `EditNoteRoute`, `ArchivedRoute`, `DeletedRoute`, `RemindersRoute`) receive targeted behavioral parity fixes without introducing new non-MVI Android destinations (logged in Complexity Tracking). |
| **III. Data Integrity & Non-Destructive Storage** | PASS | PASS | Strengthened directly: `ALL_MIGRATIONS` unified in `commonMain`, `Migration6` bug fixed (`modifiedTimestamp` backfilled from `timestamp`), step-by-step v1→v11 migration tests added on both drivers, and `checkpoint()` verified on disk during Desktop exit/restart. |
| **IV. Privacy-First & Offline-First Security** | PASS | PASS | Zero network/telemetry; biometric app-access locking tested cleanly on Android; sunset DB encryption tests remain excluded per spec. |
| **V. Strict Thread & Concurrency Discipline** | PASS | PASS | Editor save-on-back awaits `Dispatchers.IO` cleanly before navigation callback; 7 ViewModel test files purged of `Thread.sleep(10)` polling. |
| **VI. Comprehensive Multi-Layer Testing** | PASS | PASS | Directly fulfills Principle VI across Android, Desktop, and Shared: removes all mid-scenario state mutations and bogus fallbacks, adds real Koin DI verification, adds full user-journey E2E suites, and enforces both `verifyRoborazziDebug` and `validateDebugScreenshotTest` visual regression gates. |
| **VII. Code Health, Formatting & Idiomatic Kotlin** | PASS | PASS | All edits formatted with `./gradlew ktfmtFormat`, explicit exception handling (no silent `catch (_: Throwable)` swallowing assertions), and Koin 4.x DI verified. |

## Project Structure

### Documentation (this feature)

```text
specs/006-cross-platform-e2e-tests/
├── plan.md                              # This implementation plan
├── research.md                          # Phase 0 technical decisions & rationale
├── data-model.md                        # Durable test sessions, domain invariants & v1–v11 schema model
├── quickstart.md                        # Local runnable validation commands for all modules
├── contracts/
│   ├── e2e-journey-matrix.md            # J1–J7, D1–D4, A1–A4, S1–S4 journey & invariant contracts
│   └── test-harness-contract.md         # Interaction, assertion, teardown & synchronization rules
├── checklists/
│   └── requirements.md                  # Spec quality checklist (16/16 passed)
└── tasks.md                             # Phase 2 output (/speckit-tasks — not created here)
```

### Source Code (repository root)

```text
shared/
├── schemas/
│   └── com.philkes.notallyx.core.database.NotallyDatabase/      # Room 3 schema exports
└── src/
    ├── commonMain/kotlin/com/philkes/notallyx/core/database/
    │   ├── NotallyDatabase.kt                                   # expect class referencing shared migrations
    │   └── NotallyDatabaseMigrations.kt                         # NEW: unified Migration2..11 (fixed Migration6)
    ├── androidMain/kotlin/com/philkes/notallyx/core/database/
    │   └── NotallyDatabase.kt                                   # Delegate ALL_MIGRATIONS to NotallyDatabaseMigrations
    ├── desktopMain/kotlin/com/philkes/notallyx/core/database/
    │   └── NotallyDatabase.kt                                   # Delegate ALL_MIGRATIONS to NotallyDatabaseMigrations
    ├── commonTest/kotlin/com/philkes/notallyx/
    │   ├── core/database/
    │   │   ├── NotallyDatabaseCommonTest.kt                     # NEW (merged from androidHostTest & desktopTest)
    │   │   ├── NotallyDatabaseMigrationsCommonTest.kt           # NEW: step-by-step v1->v11 migration suite
    │   │   └── CrossDriverStorageCompatibilityTest.kt           # NEW: bidirectional SQLite compatibility
    │   ├── data/
    │   │   ├── dao/BaseNoteDaoCommonTest.kt                     # NEW: search, label exact match, insertSafe, etc.
    │   │   └── model/NoteExportFormattingCommonTest.kt          # NEW: toHtml, toTxt, toMarkdown, toJson
    │   └── utils/
    │       ├── NoteRepairUtilsDbTest.kt                         # MOVED from androidHostTest
    │       └── NoteSplitUtilsDbTest.kt                          # MOVED from androidHostTest
    ├── androidHostTest/                                         # Deduplicated resources & removed redundant copies
    └── desktopTest/                                             # Keep DesktopPlatformTest; remove duplicate DesktopDatabaseTest

composeApp/
└── src/
    ├── commonMain/kotlin/com/philkes/notallyx/
    │   ├── core/ui/views/TestTags.kt                            # Add NAV_REMINDERS, CONFIRM_DIALOG_CONFIRM, etc.
    │   └── feature/
    │       ├── editor/{EditNoteRoute.kt,EditListRoute.kt}       # Fix delete->Trash, IO save sync, label selection
    │       ├── main/routes/
    │       │   ├── notes/NotesRoute.kt                          # Persist notesSort via callback; pinned-first sorting
    │       │   ├── archived/ArchivedRoute.kt                    # Multi-select unarchive (no blind firstOrNull)
    │       │   └── deleted/DeletedRoute.kt                      # Support restore selected + empty trash
    │       └── reminder/RemindersRoute.kt                       # Fix NAV_DRAWER -> NAV_REMINDERS tag typo
    ├── commonTest/kotlin/com/philkes/notallyx/
    │   ├── test/CommonComposeUiTestBase.kt                      # Close DB in tearDown
    │   └── feature/...                                          # Remediate weak assertions in Route & Screen tests
    └── androidHostTest/kotlin/com/philkes/notallyx/             # Replace Thread.sleep(10) loops in 7 ViewModel tests

desktopApp/
├── build.gradle.kts                                             # Wire verifyDesktopBuild -> dependsOn(desktopTest)
└── src/
    ├── desktopMain/kotlin/com/philkes/notallyx/desktop/
    │   ├── Main.kt                                              # Use DesktopAppLifecycle.shutdown(database)
    │   ├── DesktopAppLifecycle.kt                               # NEW: testable shutdown checkpoint + Koin teardown
    │   └── DesktopNavDisplay.kt                                 # Wire notesSort, labelDao, Unlabeled drawer item, localized Res.string.*
    └── desktopTest/kotlin/com/philkes/notallyx/desktop/test/
        ├── DesktopComposeUiTestBase.kt                          # File-backed SQLite + restartDesktopApp() + close()
        ├── DesktopNotesWorkflowTest.kt                          # J1, real sort-order assertions
        ├── DesktopEditorWorkflowTest.kt                         # J1, J2, real editor-dismissal & formatting reopen
        ├── DesktopChecklistWorkflowTest.kt                      # J3 (intermediate assertions, outdent, conversion)
        ├── DesktopSearchWorkflowTest.kt                         # NEW: J4 (global + in-note search)
        ├── DesktopLabelsWorkflowTest.kt                         # NEW: J5 (CRUD, rename propagation, editor assign)
        ├── DesktopOrganizationWorkflowTest.kt                   # NEW: J6 (multi-select bulk, archive/trash restore, empty trash)
        ├── DesktopNavigationWorkflowTest.kt                     # D2, D4 (two-pane switch, compact resize, all routes)
        ├── DesktopSettingsWorkflowTest.kt                       # J7 (strictly via Settings UI + restart)
        ├── DesktopOsIntegrationTest.kt                          # D3 (Ctrl/Meta+N, Ctrl+S, Escape closes editor & drawer)
        ├── DesktopPersistenceAndLifecycleTest.kt                # NEW: D1 (disk checkpoint on exit + cold restart)
        └── DesktopDiVerificationTest.kt                         # NEW: D4 (desktopAppModules Koin verification)

test-lib/
└── src/main/java/com/philkes/notallyx/test/
    ├── UiTestBase.kt                                            # Add hermetic @After teardown
    └── UiUtils.kt                                               # Add card-order assertion helpers; clean unused legacy code

app/
└── src/
    ├── test/kotlin/com/philkes/notallyx/
    │   ├── di/CheckModulesTest.kt                               # Fix to call real Koin verification
    │   ├── sorting/ListItemSortedListTest.kt                    # DELETE (empty dead file)
    │   └── utils/IOExtensionsTest.kt                            # DELETE (duplicate of shared ZipVerificationExtensionsTest)
    └── androidTest/kotlin/com/philkes/notallyx/
        ├── activity/
        │   ├── LockedActivityTest.kt                            # Harden lifecycle & try/finally cleanup
        │   ├── edit/
        │   │   ├── EditRouteTest.kt                             # Assert color DB/UI persistence, try/finally
        │   │   ├── EditListRouteTest.kt                         # Complete Backspace-delete assertion
        │   │   ├── EditFormattingAndLinksE2ETest.kt             # NEW: J2 + A1 (rich text, links, internal links, undo/redo)
        │   │   └── ChecklistWorkflowE2ETest.kt                  # NEW: J3 (bulk actions, auto-sort, read-only, conversion)
        │   └── main/
        │       ├── MainActivityTest.kt                          # Fix startup pinned-notification restore (no manual call)
        │       ├── SearchE2ETest.kt                             # NEW: J4 (global + in-note/in-list search)
        │       ├── NotesOrganizationE2ETest.kt                  # NEW: J1, J5, J6 (pin, bulk ActionMode, restore, undo, labels)
        │       ├── SettingsVisualAndBackupE2ETest.kt            # NEW: J7 + A3 (live UI effects, restart, backup password, imports)
        │       ├── SystemIntegrationE2ETest.kt                  # NEW: A2 + A4 (Share-To, shortcuts, two-pane, read-only)
        │       └── routes/SettingsRouteTest.kt                  # Run AutoRemoveDeletedNotesWorker properly, localized strings
        ├── core/database/ConcurrentAndroidDesktopDatabaseTest.kt # Add reverse Desktop -> Android write/read verification
        ├── presentation/
        │   ├── widget/WidgetTest.kt                             # Remove fake DAO fallback; real editor->widget update
        │   └── viewmodel/BaseNoteModel{BiometricLock,DataInPublic}Test.kt # DELETE (100% commented out)
```

**Structure Decision**: Retain the existing 5-module KMP layout (`:shared`, `:composeApp`, `:desktopApp`, `:app`, `:test-lib`) with zero new Gradle modules. Consolidate cross-driver data tests into `shared/src/commonTest/`, place Desktop full-app E2E suites in `desktopApp/src/desktopTest/`, place Android on-device E2E suites in `app/src/androidTest/`, and apply targeted UX/migration parity fixes directly in existing `shared/src/commonMain/`, `composeApp/src/commonMain/`, and `desktopApp/src/desktopMain/` files.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| Updating existing `remember`-based `commonMain` Desktop routes (`NotesRoute`, `EditNoteRoute`, `ArchivedRoute`, `DeletedRoute`, `RemindersRoute`) instead of rewriting Desktop to 4-File Feature Quad MVI (Constitution Principle II) | Feature `006` is scoped to E2E test reliability and fixing specific UX divergences uncovered by those tests (`FR-013`), not rewriting Desktop's presentation architecture from scratch. | Rewriting all 10 Desktop routes + Koin ViewModels + shared DataStore preferences would turn this testing initiative into a massive architectural migration unrelated to the immediate stability goal. |
