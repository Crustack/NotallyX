# Data Model & Test Architecture Entities

**Feature**: `006-cross-platform-e2e-tests` | **Date**: 2026-12-09

This document models the test architecture entities, storage/preference durability lifecycles, and domain state invariants verified by the cross-platform E2E suite.

---

## 1. Durable Test Session (`DesktopComposeUiTestBase` & `UiTestBase`)

Represents an isolated, hermetic test execution environment backed by real storage and preferences.

### Desktop Durable Session
| Field | Type | Lifecycle & Validation Rules |
|---|---|---|
| `tempDir` | `File` | Created fresh in `@Before` (`notallyx-desktop-test-<nanoTime>`); recursively deleted in `@After` **after** DB close. |
| `pathProvider` | `DesktopPathProvider` | Scoped strictly to `baseDirOverride = tempDir`; never reads or writes user home directories. |
| `preferencesStore` | `DesktopPreferencesStore` | Reads/writes `desktop_preferences.json` inside `tempDir`; reloaded from disk on `restartDesktopApp()`. |
| `driverFactory` | `DesktopDatabaseDriverFactory` | Configured with `pathProvider` using `BundledSQLiteDriver`. |
| `database` | `NotallyDatabase` | File-backed (`inMemory = false`) by default for E2E suites; closed cleanly in `restartDesktopApp()` and `@After`. |

**State Transitions (Cold Restart Cycle)**:
```text
[Initialized (fresh tempDir)]
   ──(runDesktopAppTest: mount DesktopNavDisplay)──▶ [Active Session 1]
   ──(user UI actions -> DAO / PreferencesStore writes)──▶ [Persisted on Disk]
   ──(restartDesktopApp: checkpoint -> database.close -> clearInstance -> stopKoin)──▶ [Closed]
   ──(reopen DesktopPreferencesStore + NotallyDatabase(inMemory=false) + startKoin)──▶ [Rehydrated]
   ──(runDesktopAppTest: mount fresh DesktopNavDisplay)──▶ [Active Session 2 (verify UI + DB)]
   ──(tearDown: database.close -> clearInstance -> stopKoin -> delete tempDir)──▶ [Cleaned]
```

### Android Hermetic Session (`UiTestBase`)
| Field | Type | Lifecycle & Validation Rules |
|---|---|---|
| `context` | `ContextWrapper` | Real target application context. |
| `database` | `NotallyDatabase` | Real on-disk Room database; all `BaseNote` and `Label` rows cleared in `@After`. |
| `preferences` | `NotallyXPreferences` | Real DataStore preferences; reset to defaults in `@After` (theme, sort, view, density, retention, backups, `dataInPublicFolder`, `biometricLock`, `autoSaveAfterIdleTime`, `secureFlag`, `labelsHidden`). |
| `authenticator` | `AuthenticatorProvider` | Reset via `AuthenticatorProvider.reset()` in `@After` so fake authenticators never leak. |
| `lockState` | `NotallyXApplication.locked` | Reset to `false` in `@After`. |
| `notifications` | `NotificationManager` | All active app notifications cancelled in `@After`. |

---

## 2. Core Domain State Invariants Verified End-to-End

### `BaseNote` Lifecycle Transitions (Unified Across Android & Desktop)
- **Creation**: Empty title + empty body/items → discarded on exit (no DB row created). Non-empty → persisted in `Folder.NOTES` with `timestamp > 0` and `modifiedTimestamp >= timestamp`.
- **Pinning**: `pinned: false ↔ true` → pinned notes render strictly before unpinned notes in `Notes` overview on both Android and Desktop.
- **Color**: `color` persists hex string (e.g., `Color.CORAL.toColorString()`) and updates both editor background and overview card styling.
- **Formatting Spans (`List<SpanRepresentation>`)**: Bold, Italic, Strikethrough, Monospace, and URL/Note Link ranges (`start`, `end`, flags, `linkData`) survive save → DB → reopen → restart without range drift or dropped spans.
- **Checklist Items (`List<ListItem>`)**:
  - `body`, `checked`, `isChild`, `order`, `id`, `checkedTimestamp`.
  - Invariant: Top-most item (`index == 0`) cannot be a child (`isChild == false`).
  - Conversion: `Type.LIST ↔ Type.NOTE` preserves item text and completion syntax cleanly.
- **Folder Transitions**:
  ```text
  NOTES ──(Archive)──▶ ARCHIVED ──(Unarchive)──▶ NOTES
  NOTES / ARCHIVED ──(Delete / Trash)──▶ DELETED ──(Restore)──▶ NOTES
  DELETED ──(Delete Forever / Empty Trash)──▶ [Removed from DB & attachments cleaned]
  ```
  *(Fixes Desktop `EditNoteRoute` / `EditListRoute` so deleting a `NOTES`/`ARCHIVED` note moves it to `DELETED` instead of hard-deleting immediately.)*

### `Label` Lifecycle & Propagation
- **Rename (`CommonDao.updateLabel`)**: Renaming `"Work"` → `"Work2"` updates `Label.value` AND rewrites every `BaseNote.labels` entry containing `"Work"` so overview cards and editor chips reflect `"Work2"` immediately.
- **Delete (`CommonDao.deleteLabel`)**: Deleting a label removes it from `Label` table AND strips it from all referencing `BaseNote.labels`.
- **Substring Safety (`BaseNoteDao.getByLabel`)**: Filtering by `"Work"` MUST match notes labeled `"Work"` and MUST NOT match notes labeled only `"Homework"`.
- **Order (`Label.order`)**: Drag/reorder updates `order` deterministically and persists across navigation and restarts.

### `PreferencesUiModel` / `NotallyXPreferences` Propagation
Changes made strictly via Settings UI MUST propagate to live overview/editor rendering AND survive restart:
- `theme` (`FOLLOW_SYSTEM`, `LIGHT`, `DARK`, `SUPER_DARK`)
- `notesView` (`LIST`, `GRID`)
- `notesSort` (`NotesSortBy.{TITLE, CREATION_DATE, MODIFIED_DATE, COLOR}` × `SortDirection.{ASC, DESC}`) — *fixed to persist in `DesktopPreferencesStore` and drive `NotesRoute`*.
- `maxTitle`, `maxLines`, `maxItems`, `maxLabels`, `textSizeOverview`, `textSizeNoteEditor`
- `dateFormatOverview`, `timeFormatOverview`
- `labelTagsHiddenInOverview`, `imagesHiddenInOverview`

---

## 3. Unified Storage Schema Upgrade Model (`NotallyDatabaseMigrations`)

| Version Transition | Schema Change | Verified Invariant |
|---|---|---|
| `v1 → v2` | Add `BaseNote.color` (`DEFAULT 'DEFAULT'`) | Legacy rows receive `'DEFAULT'`. |
| `v2 → v3` | Add `BaseNote.images` (`DEFAULT '[]'`) | Deserializes to empty list. |
| `v3 → v4` | Add `BaseNote.audios` (`DEFAULT '[]'`) | Deserializes to empty list. |
| `v4 → v5` | Add `BaseNote.files` (`DEFAULT '[]'`) | Deserializes to empty list. |
| `v5 → v6` | Add `BaseNote.modifiedTimestamp` (`DEFAULT 0`) + backfill `= timestamp` | **Fixed bug**: `modifiedTimestamp` equals original integer `timestamp`, NOT literal `'timestamp'`. |
| `v6 → v7` | Add `BaseNote.reminders` (`DEFAULT '[]'`) | Deserializes to empty list. |
| `v7 → v8` | Convert `BaseNote.color` enum names → hex strings | e.g., `'CORAL'` → `Color.CORAL.toColorString()`, `'DEFAULT'` → `BaseNote.COLOR_DEFAULT`. |
| `v8 → v9` | Add `BaseNote.viewMode` (`DEFAULT 'EDIT'`) | Maps to `NoteViewMode.EDIT`. |
| `v9 → v10` | Add `BaseNote.isPinnedToStatus` (`DEFAULT 0`) | Maps to `false`. |
| `v10 → v11` | Add `Label.order` + deterministic descending-value initialization | Labels retain sequential integer `order`. |
