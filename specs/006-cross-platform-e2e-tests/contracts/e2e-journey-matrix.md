# Contract: Cross-Platform User-Journey E2E Matrix & Shared Storage Invariants

**Feature**: `006-cross-platform-e2e-tests` | **Date**: 2026-12-09

This contract defines every mandatory user-journey test suite, its exact platform targets, user-driven interaction rules, and required behavioral assertions.

---

## 1. Cross-Platform Core User Journeys (Parity Required on BOTH Android & Desktop)

| Journey ID | Android Test Target (`app/src/androidTest/`) | Desktop Test Target (`desktopApp/src/desktopTest/`) | Required End-to-End User Steps & Assertions |
|---|---|---|---|
| **J1 — Note Lifecycle & Cold Restart** | `NotesOrganizationE2ETest` / `EditRouteTest` | `DesktopNotesWorkflowTest` / `DesktopEditorWorkflowTest` | Create note via FAB → type title & multi-line body → pin note → pick Coral color → save/back → assert pinned position & Coral color in overview → reopen note → edit body → Undo → Redo → save → **cold restart** → assert pinned, Coral color, and final edited body both in overview and on reopen. Also verify empty note is discarded on exit. |
| **J2 — Rich-Text Formatting & Links** | `EditFormattingAndLinksE2ETest` | `DesktopEditorWorkflowTest` | Create/open note → select ranges & apply Bold, Italic, Strikethrough, Monospace → clear formatting on subrange → insert hyperlink → save → **reopen & cold restart** → assert exact rendered formatting spans (`assertSubtextIsBold`/etc. on Android, `AnnotatedString` spans & DB spans on Desktop) and link presence. |
| **J3 — Checklist Workflow & Hierarchy** | `ChecklistWorkflowE2ETest` / `EditListRouteTest` | `DesktopChecklistWorkflowTest` | Create checklist via FAB → add 3 items via UI & Enter → indent item 2 under item 1 → outdent → reorder → toggle item checked → run Check All (**assert all checked**) → run Uncheck All (**assert all unchecked**) → check 1 item → Delete Checked (**assert exact remaining items**) → delete single item (including Backspace on empty item) → convert to text note (and verify markdown items) → **cold restart** → verify persisted state. |
| **J4 — Global & In-Note Search** | `SearchE2ETest` | `DesktopSearchWorkflowTest` | Seed notes & checklists across `NOTES`, `ARCHIVED`, `DELETED`, and labels → search globally by title, body, and checklist text → assert matching cards shown & non-matching hidden → switch search folder filters (`Notes`, `Archived`, `Trash`) → open matched note → invoke In-Note Search → step Next/Prev verifying occurrence counter (`1/3 → 2/3 → 3/3 → 2/3`) → clear search. |
| **J5 — Labels Organization** | `LabelsRouteTest` / `NotesOrganizationE2ETest` | `DesktopLabelsWorkflowTest` | Open Labels → create `"Work"` & `"Personal"` → rename `"Work"` → `"Work2"` → assert existing note cards update to `"Work2"` → reorder labels → open note editor → assign `"Work2"` via editor label dialog → navigate to label filter (`DisplayLabel` / filtered search) and `Unlabeled` view → assert exact filtering → delete `"Work2"` → assert removed from note cards and DB. |
| **J6 — Bulk Actions, Archive, Trash & Restore** | `NotesOrganizationE2ETest` / `ArchivedRouteTest` / `DeletedRouteTest` | `DesktopOrganizationWorkflowTest` | Multi-select notes via long-press → bulk Pin / Change Color / Archive → navigate to Archive → select & Unarchive note → verify restored in Notes → move notes to Trash (from overview AND from editor Delete) → open Trash → **Restore** 1 note to Notes → **Empty Trash / Delete Forever** remaining → verify DB & UI. (Android also verifies range selection, tri-state bulk labels, bulk duplicate, and Undo snackbar.) |
| **J7 — Settings UI → Live App Display → Restart** | `SettingsVisualAndBackupE2ETest` / `SettingsRouteTest` | `DesktopSettingsWorkflowTest` | Navigate to Settings via Drawer → **strictly via UI controls** change Theme, List/Grid view, Notes Sort (`Title Asc` & `Title Desc`), `maxLines`, `maxItems`, `textSizeOverview`, and Date/Time format → return to Notes → assert **exact card sort order** (by semantics Y/X bounds), layout mode, truncated lines/items, updated font size (`GetTextLayoutResult`), and formatted date → **cold restart** → assert all settings & visual effects persist. |

---

## 2. Desktop-Specific User Journeys (`desktopApp/src/desktopTest/`)

| Journey ID | Test Target | Required Scope & Assertions |
|---|---|---|
| **D1 — File-Backed Exit Checkpoint & Restart** | `DesktopPersistenceAndLifecycleTest` | Create notes, checklists, formatting, labels, and settings via `DesktopNavDisplay` on disk (`inMemory = false`) → invoke `DesktopAppLifecycle.shutdown(database)` → verify WAL checkpointed & files present → reopen fresh `NotallyDatabase` + `DesktopPreferencesStore` + `DesktopNavDisplay` → assert full UI + DB restoration. |
| **D2 — Adaptive Two-Pane & Compact Resize** | `DesktopNavigationWorkflowTest` | In expanded width (≥600dp): open Note A → edit → click Note B directly in list pane → assert Note A edits saved and Note B loaded in detail pane. Resize to compact width (<600dp): open note → assert single-pane detail view with working Back navigation returning to list. |
| **D3 — Keyboard-First Desktop UX** | `DesktopOsIntegrationTest` | `Ctrl+N` opens new note → type → `Ctrl+S` saves → verify in overview → click note → press `Escape` → assert **`NOTE_TITLE_INPUT.assertDoesNotExist()`** (editor actually closed!) → open drawer → press `Escape` → assert drawer closed. |
| **D4 — All Drawer Destinations & Koin DI Graph** | `DesktopNavigationWorkflowTest` + `DesktopDiVerificationTest` | Navigate via drawer to every destination (`Notes`, `Search`, `Labels`, `Reminders`, `Archive`, `Trash`, `Settings`, `Unlabeled` + clicking a label from `Labels`), verifying non-empty rendering & test tags (`NAV_REMINDERS`, etc.); run Koin `desktopAppModules` verification ensuring every binding resolves cleanly. |

---

## 3. Android-Specific User Journeys (`app/src/androidTest/` & `app/src/test/`)

| Journey ID | Test Target | Required Scope & Assertions |
|---|---|---|
| **A1 — Internal Note-to-Note Links** | `EditFormattingAndLinksE2ETest` | In Note A open `PickNote` → select Note B → save → tap internal link in Note A → assert Note B opens in editor. |
| **A2 — Share-To Intents, Deep Links & Shortcuts** | `SystemIntegrationE2ETest` | Launch `MainActivity` via `ACTION_SEND` (plain text, URL, image) and `ACTION_SEND_MULTIPLE`; verify `onNewIntent` deep-link switch while another note is open preserves prior edits; verify launcher shortcut entry points (`takeNote`, `makeList`). |
| **A3 — Backup Password, Clear Data & Multi-Source Imports** | `SettingsVisualAndBackupE2ETest` | Configure backup password & export backup via Settings UI → Clear Data via Settings UI → attempt import with wrong password (assert rejection) → import with correct password (assert notes restored); import Evernote, Quillpad, Google Keep, and PlainText files via Settings import UI. |
| **A4 — Real System Integrations, View Mode & Adaptive Layout** | `MainActivityTest`, `WidgetTest`, `SettingsRouteTest`, `SystemIntegrationE2ETest`, `CheckModulesTest` | Fix `MainActivityTest.restorePinnedNotifications` (startup restores without manual `refreshStatusBarPin`); fix `WidgetTest` (remove fake DAO fallback, verify editor-save widget refresh); fix `SettingsRouteTest.autoRemoveDeletedNotesRetention` (`TestListenableWorkerBuilder` + localized strings); test Read-Only / View mode; test tablet two-pane layout; fix `CheckModulesTest` to run real Koin `verify()`/`checkModules()`. |

---

## 4. Shared Storage Contract (`shared/src/commonTest/` & Cross-Driver)

| Contract ID | Test Target | Required Invariants (Executed on Both Android Host & Desktop JVM) |
|---|---|---|
| **S1 — `BaseNoteDaoCommonTest`** | `shared/src/commonTest/.../BaseNoteDaoCommonTest.kt` | `getByKeyword` (all 3 label modes: null, empty, specific label), `getByLabel` substring false-positive rejection (`"Work"` vs `"Homework"`), `getWithoutLabel`, `insertSafe` oversized-note truncation callback, `updateChecked`, `moveBaseNotes`, `getDeletedNoteIdsOlderThan`, `LabelDao` ordering & `exists`. |
| **S2 — Unified Migrations & DB Parity** | `shared/src/commonTest/.../NotallyDatabaseCommonTest.kt` + `NotallyDatabaseMigrationsCommonTest.kt` + moved `NoteRepairUtilsDbTest` & `NoteSplitUtilsDbTest` | Single `NotallyDatabaseMigrations.ALL_MIGRATIONS` in `commonMain`; step-by-step v1→v2→…→v11 migration tests asserting `Migration6` sets `modifiedTimestamp == timestamp`, `Migration8` converts color enums to hex, `Migration11` populates `Label.order`; `checkpoint()` and `ping()` verified on both targets. |
| **S3 — Export & Utility Formatting** | `shared/src/commonTest/.../NoteExportFormattingCommonTest.kt` | `BaseNote.toHtml()` (overlapping spans, HTML escaping, checklist items, Base64 image embedding), `BaseNote.toTxt()`, `CommonDao.importBackup` deduplication/splitting, `DesktopPathProvider` path resolution, `MimeTypeUtils`, `CommonExtensions.findAllOccurrences`. |
| **S4 — Bidirectional Android ↔ Desktop Compatibility** | `app/src/androidTest/.../ConcurrentAndroidDesktopDatabaseTest.kt` + `shared/src/commonTest/.../CrossDriverStorageCompatibilityTest.kt` | Notes written by Android are readable by Desktop (`BundledSQLiteDriver`) **and** notes written by Desktop are readable by Android after `checkpoint()`. |
