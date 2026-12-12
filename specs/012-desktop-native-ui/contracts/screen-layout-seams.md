# Contract: Tier 2 Screen Layout Seams & Shared Content Blocks

This contract defines how the three major feature surfaces (**App Shell**, **Note/List Editors**, **Settings**, and **Notes Overview**) share maximum UI code in `commonMain` while cleanly isolating Android vs. Desktop layout structures.

---

## 1. App Shell & Split-Pane Navigation

### Android (`composeApp/src/androidMain/.../feature/main/`)
- **Unchanged**: `NotallyApp.kt` + `MainScreen.kt` continue owning `ModalNavigationDrawer`, mobile `TopAppBar`, dual stacked `FloatingActionButton`s, and `ActionMode` top bar.
- `ListDetailScene.kt` continues using fixed `0.42f / 0.58f` weights and mobile slide transitions when `PlatformLayoutConfig.useSubtleTransitions == false`.

### Desktop (`desktopApp/src/desktopMain/.../desktop/`)
- **`Main.kt`**:
  - Loads & persists `DesktopWindowState` via `DesktopWindowStateStore`.
  - Hosts native Compose Desktop `MenuBar` emitting `DesktopCommand`s.
  - Registers `window` reference for `DesktopFilePicker` parenting.
  - Removes redundant outer `NotallyXTheme {}` wrapper (single theme application inside `DesktopNavDisplay`).
- **`DesktopShell.kt` (called by `DesktopNavDisplay.kt`)**:
  - Measures window width (`BoxWithConstraints`):
    - `maxWidth >= 900.dp`: `Row` containing `DesktopSidebar` (width `220.dp` expanded / `64.dp` collapsed rail, tagged `TestTags.NAV_DRAWER`) + `VerticalDivider` + content host.
    - `maxWidth < 900.dp`: `ModalNavigationDrawer` with `DesktopSidebar` inside `ModalDrawerSheet` (tagged `TestTags.NAV_DRAWER`).
  - `DesktopSidebar` displays:
    - Top header: App brand + `+ New Note` / `+ New List` quick action buttons (or compact icons when collapsed) + collapse/expand toggle (`TestTags.DESKTOP_SIDEBAR_TOGGLE`).
    - Primary navigation: `Notes`, `Reminders`, `Labels`, `Unlabeled`.
    - Scrollable inline user labels section (observed live from `LabelDao`, respecting visibility).
    - Bottom pinned section: `Archived`, `Deleted`, `Settings`.
- **`ListDetailScene.kt` (shared, parameterized by optional resize callbacks)**:
  - Accepts `splitRatio: Float = 0.42f` and `onSplitRatioChange: ((Float) -> Unit)? = null`.
  - When `onSplitRatioChange != null` (Desktop), renders a `6.dp` interactive drag zone around the `VerticalDivider` with `Modifier.resizeHorizontalHoverIcon()`.
  - When `PlatformLayoutConfig.useSubtleTransitions == true`, uses `fadeIn(tween(120)) togetherWith fadeOut(tween(120))` instead of horizontal slides.
  - 2-pane when stack top is a `ListKey` entry; expands to 3-pane when a `DetailKey` entry is pushed; collapses back to 2-pane when closed.

---

## 2. Note & List Editor Layout Seam

### Shared Content Blocks (`composeApp/src/commonMain/.../feature/editor/screens/`)
Extracted stateless composables reused identically by both Android and Desktop:
- `EditorHeaderBlock`: Title `BasicTextField`, created/modified timestamp row, reminder chips, label chips (unified `16.dp` horizontal padding so title and body edges align).
- `EditorAttachmentsBlock`: Image pager (with `desktopMain`-only or `PlatformLayoutConfig.useCompactDesktopControls`-enabled prev/next arrow overlays), file attachment chips (`PlatformContextMenu` + hover delete on desktop), audio attachment rows (formatted `mm:ss` duration).
- `NoteBodyBlock`: Rich-text `BasicTextField` filling remaining viewport height (so clicking below short text focuses body), `Ctrl/Cmd+Click` link handling on desktop vs tap on Android, dark-mode-safe search match highlights (`MaterialTheme.colorScheme.tertiaryContainer` / `primaryContainer`).
- `ChecklistBodyBlock`: `LazyColumn` of `ChecklistItemRow`s (supporting `Tab`/`Shift+Tab`, `Enter` insert-below, `ArrowUp`/`ArrowDown`, and `Modifier.platformDragHandle` on the drag handle icon).
- `EditorFormattingButtons`: Shared formatting button row (Link, Bold, Italic, Strikethrough, Monospace, Clear Formatting) with `PlatformTooltip` + `clickableHoverIcon`.
- `EditorFindBar`: Shared in-note search controls (auto-focus `FocusRequester`, query input, clear `X` button, hidden `"0/0"` when query empty, `Enter`/`Shift+Enter` next/prev, `Esc` to close).

### Platform Editor Scaffold (`expect @Composable fun EditScreenScaffold(...)`)
- **Android `actual`** (`composeApp/src/androidMain/.../feature/editor/screens/EditScreenScaffold.android.kt`):
  - Preserves exact current Android layout: `Scaffold(topBar = TopBarOrSearchBar, bottomBar = BottomActionOrFormattingBar)` with `imePadding()` and `ActionModalBottomSheet` for Add/More/Export/Swap.
- **Desktop `actual`** (`composeApp/src/desktopMain/.../feature/editor/screens/EditScreenScaffold.desktop.kt`):
  - **No bottom bar**.
  - Top chrome stack:
    1. **Unified Top Toolbar**: Close (`X`, tooltip `"Save and close (Esc)"`), Undo (`Ctrl+Z`), Redo (`Ctrl+Shift+Z`), Add (`+` opening anchored `PlatformActionMenu`), Pin, Color, Reminders, Search (`Ctrl+F`), View Mode toggle, More (`⋮` opening anchored `PlatformActionMenu`), subtle `"Saved"` status indicator on `Ctrl+S`.
    2. **Docked Formatting Row** (for text notes, collapsible via Format toggle, **visible by default**, never hiding Undo/Redo).
    3. **Compact Floating/Docked Find Bar** (when search is active, never displacing the main toolbar).
  - Body wrapped in `PlatformVerticalScrollContainer` and centered inside `Modifier.widthIn(max = PlatformLayoutConfig.maxEditorContentWidth)`.
  - Keyboard shortcut modifier attached **once** (fixes existing duplicate handler in `EditNoteScreen.kt`), wiring `Ctrl/Cmd+Z`, `Ctrl/Cmd+Y`, `Ctrl/Cmd+Shift+Z`, `Ctrl/Cmd+S` (save in place), `Ctrl/Cmd+F`, `Ctrl/Cmd+B`, `Ctrl/Cmd+I`, `Ctrl/Cmd+Shift+X`, `Ctrl/Cmd+E`, `Ctrl/Cmd+K`, and layered `Escape`.

---

## 3. Settings & Sync Settings Layout Seam

### Shared Settings Sections (`composeApp/src/commonMain/.../feature/settings/sections/`)
Decompose `SettingsScreen.kt` into 8 pure section composables taking `(state: SettingsUiState, onAction: (SettingsAction) -> Unit)`:
- `AppearanceSettingsSection`
- `BehaviorSettingsSection`
- `ContentDensitySettingsSection`
- `SyncSettingsSection`
- `BackupSettingsSection` (empty when `!state.capabilities.supportsBackup`)
- `SecuritySettingsSection` (empty when no security capability is supported)
- `GeneralSettingsSection`
- `AboutSettingsSection`

### Platform Preference Primitives (`PlatformPreferenceControls.kt`)
```kotlin
@Composable
expect fun PlatformBooleanPreferenceRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit,
    onRowClickForDialog: () -> Unit,
    modifier: Modifier = Modifier,
)

@Composable
expect fun <T> PlatformEnumPreferenceRow(
    title: String,
    selected: T,
    options: List<Pair<T, String>>,
    onOptionSelected: (T) -> Unit,
    onRowClickForDialog: () -> Unit,
    modifier: Modifier = Modifier,
)
```
- **Android `actual`**: Renders existing `PreferenceRow(title, value)` delegating clicks to `onRowClickForDialog()` (preserving exact Android modal dialogs).
- **Desktop `actual`**:
  - `PlatformBooleanPreferenceRow`: Renders a row with trailing Material 3 `Switch` + hover highlight + `clickableHoverIcon`.
  - `PlatformEnumPreferenceRow`: Renders trailing `SingleChoiceSegmentedButtonRow` (for 2–3 short options) or compact `ExposedDropdownMenuBox` dropdown (for 4+ options or date/time formats) directly inline, eliminating redundant modal dialogs.
- **Shared improvements in `commonMain`**:
  - `SeekBarPreferenceRow`: Always shows numeric value readout when `PlatformLayoutConfig.useCompactDesktopControls` is true (compact max slider width `280.dp` on Desktop).
  - `StepperPreferenceRow`: Fixes `labelFormatter` keyboard editing bug on both platforms by keeping raw numeric editing string while focused and displaying unit suffix cleanly.
  - `SyncSettingsScreen`: Applies `Modifier.widthIn(max = PlatformLayoutConfig.maxSettingsContentWidth)` centered inside `PlatformVerticalScrollContainer`, and places `"Browse…"` / `"Choose…"` button inline beside path fields on Desktop.

### Platform Settings Layout (`expect @Composable fun SettingsLayout(...)`)
- **Android `actual`**: Existing single scrolling `Column` rendering all non-empty sections separated by `HorizontalDivider`.
- **Desktop `actual`**:
  - When `maxWidth >= 700.dp`: Two-pane `Row` with a `220.dp` left category list (`TestTags.SETTINGS_CATEGORY_LIST`) + `VerticalDivider` + right scrollable detail pane (`TestTags.SETTINGS_DETAIL_PANE`) constrained to `widthIn(max = 720.dp)` with `PlatformVerticalScrollContainer`.
  - When `maxWidth < 700.dp`: Falls back cleanly to single-column scrollable list.

---

## 4. Notes Overview & Folder Routes

- **Shared (`commonMain`)**: `NotesGridScreen`, `BaseNoteCard`, `LabelsScreen`, `RemindersScreen`.
  - `NotesGridScreen` creates/accepts `LazyStaggeredGridState` and `LazyListState` wrapped in `PlatformVerticalScrollContainer`, applies `PlatformLayoutConfig.maxGridColumns` / `maxOverviewListWidth`, supports `showSelectionCheckbox` on hover/selection, and delegates card right-clicks to `PlatformContextMenu`.
  - `BaseNoteCard` accepts optional `isHovered`/`onToggleSelect` and right-click context menu items without adding desktop-only code to Android.
- **Desktop Folder Routes (`composeApp/src/desktopMain/.../feature/main/routes/`)**:
  - Shared `DesktopNotesFolderChrome` composable used across `Notes`, `Unlabeled`, `DisplayLabel`, `Archived`, `Deleted`, `Reminders`, and `Search` providing:
    - Consistent top toolbar (sidebar toggle only when narrow, folder title, unified Search bar focused via `Ctrl/Cmd+F`/`K`, View Grid/List toggle, Sort menu, and `+ New Note` / `+ New List` buttons in `Notes`/`DisplayLabel`/`Unlabeled` — **zero FABs**).
    - Consistent `DesktopSelectionState` (`Ctrl+Click`, `Shift+Click`, `Ctrl+A`, `Delete`, `Esc`) and complete folder-appropriate selection action bar + right-click context menu.
    - Proper `imageRoot` passed everywhere so thumbnails always load.
    - Exact `DisplayLabel` DAO query (`noteDao.getByLabel(label)`) instead of substring search.
    - Proper `RemindersRoute` displaying reminder dates accurately in both list and grid modes.
