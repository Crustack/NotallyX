# Phase 1 Data Model: Desktop-Native UI & Platform Layout Separation

**Feature**: `012-desktop-native-ui` | **Date**: 2026-12-12

No Room database schema changes are required for this feature. All new models are in-memory UI/state contracts or local Desktop JSON preference models stored via `PathProvider.getPreferencesDirectory()`.

---

## 1. `DesktopWindowState` (`desktopApp`)

Persisted locally at `<preferencesDir>/desktop_window_state.json`. Kept separate from `PreferencesUiModel` so window bounds are machine-local and excluded from cross-device settings export/import.

| Field | Type | Default | Validation / Constraints |
|---|---|---|---|
| `widthDp` | `Float` | `1160f` | Coerced to `>= 400f` and finite |
| `heightDp` | `Float` | `760f` | Coerced to `>= 300f` and finite |
| `positionX` | `Float?` | `null` | `null` → `WindowPosition(Alignment.Center)`; if non-null, validated against active screen bounds (`>= 100×100` intersection) else reset to `null` |
| `positionY` | `Float?` | `null` | Same screen-bounds validation as `positionX` |
| `isMaximized` | `Boolean` | `false` | Maps to `WindowPlacement.Maximized` vs `WindowPlacement.Floating` |
| `isSidebarCollapsed` | `Boolean` | `false` | Controls expanded sidebar (`220.dp`) vs collapsed rail (`64.dp`) on wide windows |
| `splitRatio` | `Float` | `0.42f` | Coerced to `0.28f..0.62f` |

**State Transitions**:
- `Launch` → Read JSON (fallback to defaults on missing/corrupt file) → Validate bounds against active `GraphicsDevice`s → Initialize `WindowState` & shell layout state.
- `Resize / Move / Toggle Sidebar / Drag Divider` → Update in-memory state → Debounced async write (`300ms`, `Dispatchers.IO`).
- `WindowClosing` → Synchronous flush alongside `DesktopAppLifecycle.checkpoint(database)`.

---

## 2. `SettingsCapabilities` (`composeApp/commonMain`)

Immutable platform capability descriptor attached to `SettingsUiState` so shared settings sections only emit features supported by the host platform without inline `if (isDesktop)` checks.

| Field | Type | Android Default | Desktop Value | Controls |
|---|---|---|---|---|
| `supportsDynamicColors` | `Boolean` | `Build.VERSION.SDK_INT >= 31` | `false` | Dynamic colors toggle in Appearance / Theme dialog |
| `supportsSecureFlag` | `Boolean` | `true` | `false` | "Disallow screenshots" (`FLAG_SECURE`) row |
| `supportsBiometrics` | `Boolean` | Device biometric check | `false` | Biometric lock row (replaces standalone `isBiometricsAvailable`) |
| `supportsBackup` | `Boolean` | `true` | `false` | Backup & Auto-Backup category/section + Backup password row |
| `supportsPlayStoreRating` | `Boolean` | `true` | `false` | "Rate" row in About |
| `supportsExportImportSettings` | `Boolean` | `true` | `true` | Export / Import Settings JSON rows |
| `supportsStartView` | `Boolean` | `true` | `true` | Start view preference |
| `supportsResetAndClearData` | `Boolean` | `true` | `true` | Reset settings & Clear data rows |
| `supportsLogsViewer` | `Boolean` | `true` | `true` | View logs / Open logs folder row |
| `supportsCrashLogs` | `Boolean` | `true` | `false` | Android CustomActivityOnCrash logs row |
| `supportsFeedback` | `Boolean` | `true` | `true` | Send feedback row |

---

## 3. `SettingsCategory` (`composeApp/commonMain`)

Logical grouping of settings sections used both as section headers on Android (single scrolling list) and as selectable navigation categories on Desktop (two-pane layout).

```kotlin
enum class SettingsCategory {
    APPEARANCE,       // Theme, Dynamic Colors (Android), Text Size Overview/Editor, Date/Time Formats
    BEHAVIOR,         // Start View, Notes View, Sorting, Always Show Search Bar, List Item Sorting, Default List View Mode, Auto-Save Idle Time
    CONTENT_DENSITY,  // Max Title Lines, Max Body Lines, Max Checklist Items, Max Labels, Hide Labels/Images in Overview
    SYNCHRONIZATION,  // Sync status summary + embedded/linked Sync Settings
    BACKUP,           // Hidden when !capabilities.supportsBackup
    SECURITY,         // Biometric Lock, Disallow Screenshots, Backup Password (hidden if none supported)
    GENERAL,          // Export/Import Settings, Auto-remove deleted notes, Reset Settings, Clear Data
    ABOUT,            // Send Feedback, Documentation, Source Code, Donate, Rate (Android), View Logs, App Version
}
```

**Validation Rule**: A category is only displayed in the Desktop left pane if at least one item inside it is enabled by `SettingsCapabilities` (e.g., `BACKUP` and `SECURITY` are automatically omitted on Desktop when all their items are unsupported).

---

## 4. `PlatformLayoutDefaults` (`composeApp/commonMain` `expect val`)

Immutable layout tokens supplied per platform via `expect`/`actual` so shared screens adapt cleanly to wide desktop viewports without altering Android layouts.

| Property | Type | Android `actual` | Desktop `actual` |
|---|---|---|---|
| `maxEditorContentWidth` | `Dp` | `Dp.Unspecified` | `760.dp` |
| `maxOverviewListWidth` | `Dp` | `Dp.Unspecified` | `840.dp` |
| `maxGridColumns` | `Int` | `Int.MAX_VALUE` | `5` |
| `minGridCardWidth` | `Dp` | `180.dp` | `220.dp` |
| `maxSettingsContentWidth` | `Dp` | `Dp.Unspecified` | `720.dp` |
| `useCompactDesktopControls` | `Boolean` | `false` | `true` |
| `useSubtleTransitions` | `Boolean` | `false` | `true` |

---

## 5. `ContextualActionItem` (`composeApp/commonMain`)

Unified action descriptor rendered as a row inside `ActionModalBottomSheet` on Android and inside an anchored Material 3 `DropdownMenu` popover or right-click context menu on Desktop.

| Field | Type | Description |
|---|---|---|
| `id` | `String` | Stable identifier (also used for deterministic test tags) |
| `label` | `StringResource` | Localized action label |
| `icon` | `DrawableResource?` | Optional leading icon |
| `shortcutHint` | `String?` | Optional OS-formatted shortcut string (e.g., `"Ctrl+D"` / `"⌘D"`), rendered only on Desktop |
| `isDestructive` | `Boolean` | Uses `error` tint when `true` |
| `enabled` | `Boolean` | Disables click and dims label when `false` |
| `showDividerAfter` | `Boolean` | Renders a horizontal divider after this item in Desktop menus |
| `onClick` | `() -> Unit` | Action callback |

---

## 6. `DesktopSelectionState` (`composeApp/desktopMain`)

Tracks multi-selection state across all Desktop overview folders (`Notes`, `Search`, `Unlabeled`, `DisplayLabel`, `Archived`, `Deleted`, `Reminders`).

| Field | Type | Description |
|---|---|---|
| `selectedIds` | `Set<Long>` | Currently selected note IDs |
| `anchorId` | `Long?` | Last toggled/clicked note ID for `Shift+Click` range selection |

**Selection Operations** (pure functions, unit-tested in `desktopTest`):
- `toggle(id)`: Adds/removes `id` and updates `anchorId = id`.
- `selectRange(targetId, orderedIds)`: Computes contiguous slice between `anchorId` (or `targetId` if null) and `targetId` in `orderedIds` and adds all IDs in that slice to `selectedIds`.
- `selectAll(orderedIds)`: Sets `selectedIds = orderedIds.toSet()`.
- `clear()`: Empties `selectedIds` and resets `anchorId = null`.
- `prune(validIds)`: Removes IDs no longer present after deletion/archiving/filtering.

---

## 7. `DesktopCommand` (`desktopApp`)

Typed event bus emitted by the native OS `MenuBar` and consumed by the active destination in `DesktopNavDisplay`:

- **Global Navigation / Creation**: `NewNote`, `NewList`, `OpenSettings`, `FocusSearch`, `ToggleSidebar`, `ToggleGridList`, `NavigateTo(key: NotallyNavKey)`, `OpenDocs`, `OpenLogsFolder`, `SendFeedback`, `ShowAbout`
- **Active Context (Editor / Overview)**: `Save`, `Undo`, `Redo`, `Find`, `SelectAll`, `DeleteSelected`, `Export`, `CloseActivePane`

---

## 8. `TransientDismissLayer` (Implicit Priority Contract)

Defines the deterministic `Escape` dismissal cascade on Desktop (FR-007):
1. **Layer 1**: Active modal dialog or `DropdownMenu` popover (consumed natively by Compose dialog/popup).
2. **Layer 2**: Active in-note search bar (`SearchTopAppBar` / floating find bar) or overview search query focus.
3. **Layer 3**: Active note multi-selection (`selectedIds.isNotEmpty()`).
4. **Layer 4**: Open modal navigation drawer (when window width < 900dp).
5. **Layer 5**: Active detail pane or sub-route (`navigator.goBack()`, collapsing 3-pane back to 2-pane).
