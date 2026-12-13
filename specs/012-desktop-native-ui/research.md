# Phase 0 Research: Desktop-Native UI & Platform Layout Separation

**Feature**: `012-desktop-native-ui` | **Date**: 2026-12-12

This document resolves all technical design decisions for delivering a desktop-native UI across NotallyX’s shell, overview screens, editors, settings, and dialogs while preserving 100% Android UI isolation and maximizing shared KMP code.

---

## R-01: 3-Tier KMP UI Separation Pattern

- **Decision**: Separate cross-platform UI into three explicit tiers across `:composeApp` (`commonMain`, `androidMain`, `desktopMain`) and `:desktopApp`:
  1. **Tier 1 — Thin `expect`/`actual` Ergonomic Primitives** (`composeApp/src/{common,android,desktop}Main/kotlin/com/philkes/notallyx/core/ui/platform/`): Zero-overhead Android no-ops/passthroughs paired with native Desktop implementations (`VerticalScrollbar`, `pointerHoverIcon`, `TooltipBox`, right-click `ContextMenu`, `PlatformActionMenu` popover vs `ModalBottomSheet`, `PlatformModalSheetDialog` bounded card vs full-screen dialog, `platformDragHandle`, `PlatformLayoutDefaults`).
  2. **Tier 2 — Shared Content Blocks + Platform Layout Shells**: Screens whose macro layout diverges (`EditScreen`, `SettingsScreen`, App Navigation Chrome) decompose into shared stateless content blocks in `commonMain` rendered inside platform-specific `expect`/`actual` or platform-module layout shells (`androidMain` keeps mobile bottom bars, FABs, and single-column settings; `desktopMain`/`desktopApp` hosts docked top toolbars, persistent sidebar, and two-pane settings).
  3. **Tier 3 — Capability-Driven Visibility & Shared State Logic**: Replace dead desktop actions and Android-only settings with an explicit `PlatformCapabilities` / `SettingsCapabilities` model, move Desktop-only stateful routes out of `commonMain` into `desktopMain`/`desktopApp`, and migrate pure-Kotlin shared state logic (`ChangeHistory`, checklist hierarchy ops) to `commonMain`.
- **Rationale**: Keeps ~85–90% of UI rendering shared in `commonMain` with **zero `if (isDesktop)` checks inside Android views**. Android compiles away desktop scrollbars, tooltips, and context menus at compile time without runtime or visual regressions.
- **Alternatives Considered**:
  - *Runtime `isDesktop` boolean / `CompositionLocal` flags inside `commonMain` screens*: Rejected — pollutes Android screens with desktop-only branches, forces Android builds to carry desktop chrome code paths, and degrades readability.
  - *Forking entire screens into `desktopApp`*: Rejected — duplicates note card rendering, formatting logic, settings items, and dialogs, worsening the parity drift already observed in Desktop `NotesRoute`/`EditListRoute`/`SettingsRoute`.

---

## R-02: Persistent Collapsible Sidebar & Resizable 2→3 Pane `ListDetailScene`

- **Decision**:
  - Replace `ModalNavigationDrawer` in `desktopApp/.../DesktopNavDisplay.kt` with a responsive `DesktopShell`:
    - **Width ≥ 900dp**: Persistent left sidebar (`220.dp` expanded, collapsible to `64.dp` compact icon rail via toggle button or `Ctrl/Cmd+B`/`Ctrl/Cmd+\`) displaying primary folders (`Notes`, `Reminders`, `Labels`, `Unlabeled`), live-observed individual labels from `LabelDao` (sorted by order, filtered by visibility), and bottom-pinned utilities (`Archived`, `Deleted`, `Settings`).
    - **Width < 900dp**: Automatically falls back to a toggleable `ModalNavigationDrawer` with the hamburger button in the top bar.
    - Keep `Modifier.testTag(TestTags.NAV_DRAWER)` on both the persistent sidebar and modal drawer sheet so existing desktop E2E tests remain compatible.
  - Extend `ListDetailScene` (or provide a desktop-configured `ListDetailSceneStrategy`) with:
    - Default **2-pane** presentation on wide screens when only a list destination is active (sidebar + full-width notes overview), expanding to **3-pane** when a detail entry (`EditNote`, `EditList`, `NoteReminders`, `ViewImage`, `PlayAudio`, `PickNote`) is pushed, and collapsing back to 2-pane on close (per Spec Q1: Option A).
    - **Draggable vertical split handle** on Desktop (`PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR))` / horizontal resize cursor + `draggable` orientation horizontal) clamping the list pane ratio between `0.28f` and `0.62f` (default `0.42f`, persisted in `DesktopWindowState`).
    - **Desktop-appropriate transitions**: Replace 300ms full-width horizontal slide transitions in `DesktopNavDisplay` and `ListDetailScene` with crisp `120ms` crossfade (or instant swap for detail note switching) while keeping Android’s slide transitions untouched in `NotallyApp.kt`.
- **Rationale**: Matches the desktop layout vision already showcased in `DesktopDocsScreenshotGeneratorTest.kt`, eliminates repeated hamburger clicks, gives users direct 1-click access to labels, and provides native resizable split panes.
- **Alternatives Considered**:
  - *Always-visible 3-pane with empty placeholder*: Rejected per user decision (Q1: Option A) to maximize grid browsing space when no note is open.
  - *Compose Material 3 `NavigationSuiteScaffold`*: Evaluated from the `adaptive` skill; however, `NavigationSuiteScaffold` does not natively support a collapsible sidebar with dynamic scrollable user label lists + bottom-pinned utility section as cleanly as a dedicated `DesktopSidebar` in `desktopApp`, and `composeApp` excludes `androidx.compose.material3.adaptive` artifacts on desktop via Gradle resolution rules (`composeApp/build.gradle.kts:152`).

---

## R-03: Native OS File Picker on JVM Desktop

- **Decision**: Upgrade `composeApp/src/desktopMain/.../DesktopFilePicker.kt` to accept a parent `java.awt.Window?` provider (supplied from `Main.kt`’s `ComposeWindow` via Koin/registry) and use native OS dialogs where supported:
  - **File open & save (`pickFile`, `pickMultipleFiles`, `createDocument`)**: Use `java.awt.FileDialog` (`FileDialog.LOAD` / `FileDialog.SAVE`) parented to the active `Frame`, with `isMultipleMode` for multi-select and `FilenameFilter` mapped from requested MIME types (e.g., `image/*` → `png, jpg, jpeg, gif, webp`; `audio/*` → `mp3, wav, m4a, ogg, flac`; `application/json` → `json`; `application/pdf` → `pdf`), invoked cleanly on the EDT (`SwingUtilities.invokeAndWait` / coroutine bridge) without blocking Compose.
  - **Directory selection (`pickDirectory`)**:
    - On **macOS**: Use `java.awt.FileDialog` with system property `apple.awt.fileDialogForDirectories = true` (restoring the previous property value in `finally`) to get the true native macOS Finder folder sheet.
    - On **Linux / Windows**: Attempt system-look-and-feel native picker (on Linux, optional `zenity`/`kdialog` portal command if available on `PATH`, falling back to `JFileChooser` configured with `UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())` and parented to the main window); on Windows, use system-L&F parented `JFileChooser` (or native folder dialog if available without adding heavy native JNI dependencies).
  - **Localization**: Pass localized dialog titles from Compose Multiplatform `Res.string.*` instead of hardcoded English strings.
  - **Headless / Test Safety**: Preserve existing `GraphicsEnvironment.isHeadless()` guard and lambda overrides so all desktop tests continue running deterministically in headless CI.
- **Rationale**: Zero new external JNI/native dependencies, keeps native distributions (`Dmg`, `Msi`, `Deb`, `Rpm`) lean, immediately eliminates the 1990s Metal Swing dialog for open/save on all 3 OSes and for directories on macOS/Linux, and fixes window z-order parenting.
- **Alternatives Considered**:
  - *Adding LWJGL/tinyfiledialogs/JNA native libraries*: Rejected — adds per-OS native binary packaging complexity across `linux-x64`, `macos-arm64`, `macos-x64`, and `windows-x64` for `jpackage` distributions.
  - *Keeping `JFileChooser` with Metal L&F*: Rejected — violates FR-008 and looks visibly non-native on all desktop OSes.

---

## R-04: Layered `Escape` Handling & Desktop Keyboard Shortcut Architecture

- **Decision**:
  - Remove the root-level `onPreviewKeyEvent { Key.Escape -> navigator.goBack() }` from `DesktopNavDisplay.kt:201-207`.
  - Replace it with **bottom-up `onKeyEvent` handling** (so focused children consume `Escape` first) combined with a lightweight `DesktopDismissRegistry` / screen-level priority order:
    1. Open modal dialog / `DropdownMenu` popover (handled natively by Compose popup/dialog first)
    2. In-note search bar / overview search focus (clears query or closes find bar)
    3. Active multi-selection mode (clears `selectedNoteIds`)
    4. Narrow modal drawer (closes drawer)
    5. Detail pane / sub-route (`navigator.goBack()`)
  - Remove the focus-stealing `LaunchedEffect(navigator.currentRoute) { focusRequester.requestFocus() }` (`DesktopNavDisplay.kt:216-220`) that fights with editor/search `FocusRequester`s; instead, request focus only on explicit screen focus targets (e.g., Search input on `Ctrl+F`, new note title/body, dialog input).
  - Add a **native `MenuBar`** inside `Window` in `Main.kt` wired to a shared `DesktopCommandBus` (`MutableSharedFlow<DesktopCommand>`), exposing:
    - **File**: New Note (`Ctrl/Cmd+N`), New List (`Ctrl/Cmd+Shift+N`), Save (`Ctrl/Cmd+S`), Export…, Settings (`Ctrl/Cmd+,`), Close Editor (`Esc`), Quit (`Ctrl/Cmd+Q`).
    - **Edit**: Undo (`Ctrl/Cmd+Z`), Redo (`Ctrl/Cmd+Shift+Z` / `Ctrl+Y`), Find (`Ctrl/Cmd+F`), Select All (`Ctrl/Cmd+A`), Delete Selected (`Delete`).
    - **View**: Toggle Sidebar (`Ctrl/Cmd+\`), Toggle Grid/List, Search Notes (`Ctrl/Cmd+K`), Notes / Reminders / Labels / Archived / Deleted.
    - **Help**: Documentation, Send Feedback, View Logs Folder, About NotallyX.
  - Provide `PlatformShortcutFormatter` (`isMacOs` detection via `os.name`) so tooltips render `⌘B`, `⌘F`, `⌘Z` on macOS and `Ctrl+B`, `Ctrl+F`, `Ctrl+Z` on Windows/Linux.
- **Rationale**: Eliminates the root-level `Escape` bug completely, ensures shortcuts work regardless of which child widget currently holds focus, and provides OS-authentic menu bar discoverability.
- **Alternatives Considered**:
  - *Handling all shortcuts in a single giant `onPreviewKeyEvent` at the root*: Rejected — conflicts with `BasicTextField` editing keys (`Ctrl+A`/`Ctrl+Z` inside text inputs vs list multi-select) and breaks child `Escape` dismissal.

---

## R-05: Desktop Window State Persistence & Multi-Monitor Validation

- **Decision**: Create `DesktopWindowStateStore` in `desktopApp` persisting `DesktopWindowState` as JSON in `File(pathProvider.getPreferencesDirectory(), "desktop_window_state.json")`:
  - Stores `widthDp: Float` (default `1160f`), `heightDp: Float` (default `760f`), `x: Float?`, `y: Float?`, `isMaximized: Boolean` (default `false`), `isSidebarCollapsed: Boolean` (default `false`), and `splitRatio: Float` (default `0.42f`).
  - On restore, validate `(x, y, width, height)` against all active screens from `GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices`: ensure at least a `100×100` title-bar/window region intersects an active monitor’s `defaultConfiguration.bounds`; otherwise fall back to `WindowPosition(Alignment.Center)` while keeping clamped size.
  - Debounce persistence writes (e.g. `300ms` via `snapshotFlow`) and flush synchronously on `windowClosing` alongside `DesktopAppLifecycle.checkpoint(database)`.
- **Rationale**: Cleanly separates ephemeral window geometry from synced/exportable user preferences (`DesktopPreferencesStore`) so exporting/importing settings JSON does not overwrite window bounds across different machines.
- **Alternatives Considered**:
  - *Storing window bounds inside `PreferencesUiModel`*: Rejected — `PreferencesUiModel` is exported/imported across devices (including Android) where desktop window coordinates make no sense.

---

## R-06: Shared Editor History, Checklist Hierarchy & Desktop Route Relocation

- **Decision**:
  1. **Move `ChangeHistory` and `history/changes/*` from `androidMain` to `commonMain`**: Inspection verified that the **only** Android import across the entire `feature/editor/history/` package is a single `import android.util.Log` in `ChangeHistory.kt:3` (2 debug log calls). Replacing `Log.d` with an optional `Logger?` (or removing debug spam) makes the entire delta-based undo/redo stack 100% multiplatform!
     - Desktop `EditNote` and `EditList` will use `ChangeHistory(maxSize = 500)` with coalesced word/pause-boundary text deltas (e.g., 400ms idle / whitespace boundary grouping) covering both **title** and **body/items**, replacing the unbounded per-keystroke snapshot lists.
  2. **Fix Desktop `EditList` hierarchy operations using existing `commonMain` `ListItemCollectionExtensions.kt`**:
     - `ListItemCollectionExtensions.kt` (`moveWithChildren`, `removeWithChildren`, `checkItem`, `initChildren`, `initOrders`, `findParentPosition`, `findChildrenPositions`) is **already in `commonMain`**! Wire Desktop `EditList` actions (`ItemMove`, `ItemDeleted`, `ItemSwipeRight` / `Indent`, `ItemSwipeLeft` / `Outdent`, `ItemCheckedChanged`, `AddItemAfter`) to these exact shared functions so parent+children move, delete, indent, outdent, and check propagation match Android 100%.
  3. **Fix Desktop `DeletedRoute` permanent deletion**: Delete associated image, file, and audio attachment files via `PathProvider` when permanently deleting single/selected/all notes from `Folder.DELETED` (matching Android `DeletedViewModel.kt:144-167`).
  4. **Relocate Desktop-only stateful routes out of `commonMain`**: Move desktop-only DAO-wired routes (`NotesRoute`, `EditNoteRoute`, `EditListRoute`, `SettingsRoute`, `ArchivedRoute`, `DeletedRoute`, `CommonUnlabeledRoute`, `SearchRoute`, `RemindersRoute`, `LabelsRoute`) to `composeApp/src/desktopMain` (or refactor shared business logic into `commonMain` helpers while keeping platform routes in their respective source sets) so `commonMain` strictly contains cross-platform code used by both Android and Desktop.
     - Note: Verify any `commonTest` references (e.g., `SettingsRouteCommonTest.kt`) and move desktop-route tests to `desktopTest` if routes move to `desktopMain`, OR keep pure MVI state helpers in `commonMain` so `commonTest` tests them directly on both platforms.
- **Rationale**: Eliminates the worst sources of Desktop/Android divergence and bugs (orphaned checklist children, unbounded undo RAM growth, leaked attachment files, cluttered `commonMain`) using code that mostly already exists in the repo.
- **Alternatives Considered**:
  - *Full rewrite of Android `EditNoteViewModel`/`NotesViewModel` to KMP ViewModels right now*: Rejected for this feature — Android’s ViewModels are deeply coupled to `NotallyXPreferences`, `ActionMode`, and Robolectric/instrumented tests; rewriting them risks Android regressions (violating US5). Sharing `ChangeHistory` + `ListItemCollectionExtensions` + pure UI components achieves 100% behavioral parity with zero Android churn.

---

## R-07: Desktop Settings Two-Pane Layout, Capabilities & Local Utilities

- **Decision**:
  - Add an immutable `SettingsCapabilities` data class to `SettingsUiState` (defaulting to full Android capabilities so Android requires minimal changes):
    - `supportsDynamicColors: Boolean` (Android 12+ `true`, Desktop `false`)
    - `supportsSecureFlag: Boolean` (Android `true`, Desktop `false`)
    - `supportsBiometrics: Boolean` (replaces/unifies `isBiometricsAvailable`; Desktop `false`)
    - `supportsBackup: Boolean` (Android `true`, Desktop `false` — hides Backup & Auto-Backup section + Backup password per Q2: Option B)
    - `supportsPlayStoreRating: Boolean` (Android `true`, Desktop `false`)
    - `supportsExportImportSettings: Boolean` (`true` on both)
    - `supportsLocalUtilities: Boolean` (`true` on both — `Start view`, `Reset settings`, `Clear data`, `View logs` / open logs folder, `Send feedback`, `App version`)
  - Decompose `SettingsScreen.kt` into shared category section composables in `commonMain`:
    - `AppearanceSettingsSection`, `BehaviorSettingsSection`, `ContentDensitySettingsSection`, `SyncSettingsSection`, `BackupSettingsSection`, `SecuritySettingsSection`, `GeneralSettingsSection`, `AboutSettingsSection`.
  - Provide `expect @Composable fun SettingsLayout(...)` + platform preference controls:
    - **Android (`androidMain`)**: Single scrolling `Column` rendering all visible sections + existing dialog-based `PreferenceRow`s (zero visual change).
    - **Desktop (`desktopMain`)**: Two-pane layout (left category rail/list showing only categories that have at least one enabled setting; right detail pane constrained to `widthIn(max = 720.dp)` with `VerticalScrollbar`), inline `Switch` for booleans, inline `SingleChoiceSegmentedButtonRow` / `ExposedDropdownMenuBox` for 2–5 option enums (including Theme, Notes View, List Item Sorting, Default View Mode, Date/Time Format, Sync Interval), always-visible numeric readout on `SeekBarPreferenceRow`, and fixed `StepperPreferenceRow` editing (edit raw integer string while focused, apply `labelFormatter` only when unfocused or as a trailing suffix label).
  - Wire Desktop local utilities (per Q2: Option B):
    - **Start view**: Persist `startView` in `DesktopPreferencesStore` and use it as `startRoute` in `DesktopNavDisplay` on launch.
    - **Reset settings**: Show `ConfirmDialog`, then reset `DesktopPreferencesStore` to `PreferencesUiModel()` and show confirmation snackbar.
    - **Clear data**: Show `ConfirmDialog`, checkpoint & clear notes/labels tables + delete local attachments on `Dispatchers.IO`, and show confirmation snackbar.
    - **View logs / Open logs folder**: Enhance `DesktopLogger` to also append timestamped lines to a rotating log file inside `pathProvider.getLogsDirectory()` (`notallyx.log`), and open the logs folder via `ShareHandler.openFileExternally(PlatformUri.fromFile(logsDir), ...)` (or display a copyable path fallback).
    - **Send feedback**: Call `ShareHandler.sendBugReportEmail(...)` (already implemented in `DesktopShareHandler.kt:51-67`!) with `DesktopAppInfo` diagnostics.
    - **About app version**: Inject `DesktopAppInfo.versionName` into `PreferencesUiModel.appVersion` in `DesktopNavDisplay`.
- **Rationale**: Eliminates 100% of dead rows and Android-only rows in Desktop Settings, matches user decision Q2: Option B cleanly, and keeps Android Settings untouched.
- **Alternatives Considered**:
  - *Building a separate Desktop-only Settings screen from scratch*: Rejected — duplicates all 8 sections and string resources; splitting into shared section composables keeps both platforms synchronized.

---

## R-08: Desktop Mouse Ergonomics (Hover, Multi-Select, Right-Click, Immediate Drag)

- **Decision**:
  - **Hover & Selection Checkbox on `BaseNoteCard`**:
    - Use `MutableInteractionSource` + `collectIsHoveredAsState()` inside a `desktopMain` card decorator (or Tier 1 `PlatformNoteCardContainer` wrapper) so Android incurs zero hover-state recompositions while Desktop gets subtle hover elevation/tint, `PointerIcon.Hand`, and a top-start hover-reveal selection `Checkbox` (always visible when any note is selected).
  - **Desktop Multi-Select (`Ctrl/Cmd+Click`, `Shift+Click`, `Ctrl/Cmd+A`, `Delete`)**:
    - On Desktop, intercept primary pointer clicks with `Modifier.pointerInput` / `onPointerEvent(PointerEventType.Press)` reading `event.keyboardModifiers.isCtrlPressed || isMetaPressed` and `isShiftPressed`:
      - Plain click (when no selection active): opens note.
      - Plain click (when selection active): toggles selection (or clicking hover checkbox toggles selection).
      - `Ctrl/Cmd+Click`: toggles clicked note in `selectedNoteIds` and sets `selectionAnchorId`.
      - `Shift+Click`: selects contiguous visual range between `selectionAnchorId` and clicked note ID in the currently displayed ordered list.
  - **Right-Click Context Menu**:
    - Use a Tier 1 `expect @Composable fun PlatformContextMenu(items: List<ContextualActionItem>, content: @Composable () -> Unit)`:
      - `androidMain`: renders `content()` directly (no-op).
      - `desktopMain`: wraps `content()` with `PointerEventType.Press` checking `event.buttons.isSecondaryPressed`, opening a Material 3 `DropdownMenu` anchored at the pointer offset (`DpOffset`) with icons, labels, shortcut hints, and dividers (looks much more cohesive with `NotallyXTheme` dark/light mode than raw Swing `ContextMenuArea`).
  - **Immediate Mouse Drag on Handles**:
    - Provide `expect fun Modifier.platformDragHandle(...)`:
      - `androidMain`: no-op (retains Android's existing `detectDragGesturesAfterLongPress` on the list).
      - `desktopMain`: attaches `PointerIcon.Hand` + immediate `detectDragGestures` (no long-press delay) directly on the drag handle icon in `ChecklistItemRow` and `LabelItemRow`, while preserving normal text selection inside checklist text fields.
- **Rationale**: Material 3 right-click `DropdownMenu` respects `NotallyXTheme` (Light, Dark, Super Dark) and supports icons + shortcut labels consistently across Linux, macOS, and Windows, unlike Compose Desktop’s basic `ContextMenuArea` popup.
- **Alternatives Considered**:
  - *`androidx.compose.foundation.ContextMenuArea`*: Rejected for primary menus because it renders a plain text-only menu without Material 3 icons, shortcut hints, or destructive styling (though standard text-field cut/copy/paste `ContextMenuArea` remains intact for text inputs).

---

## R-09: Localization & Existing Test Suite Compatibility

- **Decision**:
  - Migrate all hardcoded English strings found in the audit (`NotesGridScreen`, `BaseNoteCard`, `NotesRoute`, `LabelsScreen`, `LabelsRoute`, `ReminderChip`, `ConfirmDialog`, `TextInputDialog`, `ListDialog`, `SettingsScreen`, `SettingsRoute`, `StepperPreferenceRow`, `DesktopFilePicker`, plus new desktop strings for sidebar collapse, menu bar, shortcuts, and empty states) into `composeApp/src/commonMain/composeResources/values/strings.xml` (and mirror into `shared/src/androidMain/res/values/strings.xml` where Android `R.string` references exist).
  - Update `DesktopComposeUiTestBase.openDrawerAndNavigate(res)` (`desktopApp/src/desktopTest/.../DesktopComposeUiTestBase.kt:135-139`) so that if `TestTags.NAV_DRAWER` is already displayed (persistent sidebar at `1024×768`), it clicks `onDrawerItem(res)` directly; otherwise (narrow window tests) it clicks `TestTags.NAVIGATION` first.
  - Add new `TestTags` constants for desktop-specific testable elements (e.g., `DESKTOP_SIDEBAR_TOGGLE`, `SPLIT_PANE_DIVIDER`, `DESKTOP_CREATE_NOTE_BUTTON`, `DESKTOP_CREATE_LIST_BUTTON`, `NOTE_CARD_SELECT_CHECKBOX`, `EDITOR_TOP_FORMATTING_BAR`, `SETTINGS_CATEGORY_LIST`, `SETTINGS_DETAIL_PANE`, `IN_NOTE_SEARCH_INPUT`, `IN_NOTE_SEARCH_CLEAR`).
- **Rationale**: Guarantees zero hardcoded strings (Constitution Principle I) and prevents false breakage of existing desktop E2E workflow tests when transitioning from modal drawer to persistent sidebar.
- **Alternatives Considered**:
  - *Keeping hamburger button always visible at 1024px just for tests*: Rejected — defeats the persistent sidebar UX; updating the single test helper cleanly supports both wide and narrow window tests.
