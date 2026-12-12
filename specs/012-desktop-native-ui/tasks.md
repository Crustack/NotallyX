---

description: "Executable task list for Desktop-Native UI & Platform Layout Separation"
---

# Tasks: Desktop-Native UI & Platform Layout Separation

**Input**: Design documents from `/specs/012-desktop-native-ui/`
**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/platform-ui-primitives.md`, `contracts/screen-layout-seams.md`, `quickstart.md`

**Tests**: Included per Constitution Principle VI (Comprehensive Multi-Layer Testing) and `quickstart.md` validation gates across unit, Desktop Compose UI, Android host, and Roborazzi screenshot suites.

**Organization**: Tasks are grouped by user story (US1–US5) to enable independent implementation, verification, and incremental delivery while keeping Android views completely isolated from desktop-only layouts.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story label (`[US1]`–`[US5]`) — used only in User Story phases
- Exact repository-relative file paths included in every task

## Path Conventions

- `:shared` — `shared/src/{commonMain,desktopMain,androidMain}/kotlin/com/philkes/notallyx/...`
- `:composeApp` — `composeApp/src/{commonMain,androidMain,desktopMain,desktopTest,commonTest}/kotlin/com/philkes/notallyx/...`
- `:desktopApp` — `desktopApp/src/{desktopMain,desktopTest}/kotlin/com/philkes/notallyx/desktop/...`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Shared string resources, semantic test tags, and core cross-platform data models required before platform primitive implementations.

- [ ] T001 Add missing localized strings (replacing hardcoded English strings in `NotesGridScreen`, `BaseNoteCard`, `NotesRoute`, `LabelsScreen`, `LabelsRoute`, `ReminderChip`, `ConfirmDialog`, `TextInputDialog`, `ListDialog`, `SettingsScreen`, `SettingsRoute`, `StepperPreferenceRow`, `DesktopFilePicker`, plus desktop sidebar/menu/tooltip/empty-state labels) in `composeApp/src/commonMain/composeResources/values/strings.xml`
- [ ] T002 [P] Add desktop UI test tags (`DESKTOP_SIDEBAR_TOGGLE`, `SPLIT_PANE_DIVIDER`, `DESKTOP_CREATE_NOTE_BUTTON`, `DESKTOP_CREATE_LIST_BUTTON`, `NOTE_CARD_SELECT_CHECKBOX`, `EDITOR_TOP_FORMATTING_BAR`, `SETTINGS_CATEGORY_LIST`, `SETTINGS_DETAIL_PANE`, `IN_NOTE_SEARCH_INPUT`, `IN_NOTE_SEARCH_CLEAR`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/views/TestTags.kt`
- [ ] T003 [P] Create `ContextualActionItem` data class (`id`, `label`, `icon`, `shortcutHint`, `isDestructive`, `enabled`, `showDividerAfter`, `onClick`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/ContextualActionItem.kt`
- [ ] T004 [P] Create `PlatformLayoutDefaults` data class, `expect val PlatformLayoutConfig`, and `expect object PlatformShortcutFormatter` declarations in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformLayoutDefaults.kt`

---

## Phase 2: Foundational (Tier 1 Platform UI Primitives & Shared History — Blocking Prerequisites)

**Purpose**: Build the zero-overhead Android / native Desktop `expect`/`actual` UI primitives and relocate pure-Kotlin `ChangeHistory` to `commonMain` so all user stories can build cleanly without inline `if (isDesktop)` checks.

**⚠️ CRITICAL**: No user story work should begin until this phase compiles on both Android and Desktop targets.

- [ ] T005 [P] Implement Android `actual` for `PlatformLayoutConfig` (`maxEditorContentWidth = Dp.Unspecified`, `maxOverviewListWidth = Dp.Unspecified`, `maxGridColumns = Int.MAX_VALUE`, `minGridCardWidth = 180.dp`, `maxSettingsContentWidth = Dp.Unspecified`, `useCompactDesktopControls = false`, `useSubtleTransitions = false`) and `PlatformShortcutFormatter` in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformLayoutDefaults.android.kt`
- [ ] T006 [P] Implement Desktop `actual` for `PlatformLayoutConfig` (`maxEditorContentWidth = 760.dp`, `maxOverviewListWidth = 840.dp`, `maxGridColumns = 5`, `minGridCardWidth = 220.dp`, `maxSettingsContentWidth = 720.dp`, `useCompactDesktopControls = true`, `useSubtleTransitions = true`) and macOS/Win/Linux `PlatformShortcutFormatter` (`⌘`/`⇧⌘` vs `Ctrl+`) in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformLayoutDefaults.desktop.kt`
- [ ] T007 [P] Declare `expect` scrollbar containers (`PlatformVerticalScrollContainer` for `ScrollState`, `LazyListState`, `LazyGridState`, `LazyStaggeredGridState`, plus `PlatformHorizontalScrollContainer`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformScrollbars.kt`
- [ ] T008 [P] Declare `expect` hover/tooltip primitives (`Modifier.clickableHoverIcon`, `Modifier.resizeHorizontalHoverIcon`, `PlatformTooltip`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformHoverAndTooltips.kt`
- [ ] T009 [P] Declare `expect` menu primitives (`PlatformActionMenu`, `PlatformContextMenu`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformMenus.kt`
- [ ] T010 [P] Declare `expect` `PlatformModalSheetDialog` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformModalSheetDialog.kt`
- [ ] T011 [P] Declare `expect` desktop pointer interaction modifiers (`Modifier.platformDragHandle`, `Modifier.platformCardPointerSelect`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformInteractions.kt`
- [ ] T012 [P] Implement zero-overhead Android `actual`s for `PlatformScrollbars`, `PlatformHoverAndTooltips`, `PlatformMenus` (delegating `PlatformActionMenu` to `ActionModalBottomSheet`), `PlatformModalSheetDialog` (delegating to full-screen mobile dialog), and `PlatformInteractions` (no-op modifiers) in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformScrollbars.android.kt`, `PlatformHoverAndTooltips.android.kt`, `PlatformMenus.android.kt`, `PlatformModalSheetDialog.android.kt`, and `PlatformInteractions.android.kt`
- [ ] T013 [P] Implement Desktop `actual` for `PlatformScrollbars` (`VerticalScrollbar` / `HorizontalScrollbar` + custom `ScrollbarAdapter` for `LazyStaggeredGridState`) in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformScrollbars.desktop.kt`
- [ ] T014 [P] Implement Desktop `actual` for `PlatformHoverAndTooltips` (`pointerHoverIcon(PointerIcon.Hand)`, horizontal resize cursor `Cursor.E_RESIZE_CURSOR`, Material 3 `TooltipBox` with `PlainTooltip` + shortcut hint) in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformHoverAndTooltips.desktop.kt`
- [ ] T015 [P] Implement Desktop `actual` for `PlatformMenus` (`PlatformActionMenu` anchored Material 3 `DropdownMenu` with icons/shortcut hints/dividers/destructive tint; `PlatformContextMenu` right-click `PointerEventType.Press` `isSecondaryPressed` popup at pointer offset) in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformMenus.desktop.kt`
- [ ] T016 [P] Implement Desktop `actual` for `PlatformModalSheetDialog` (centered `Dialog` card with `widthIn(min = 420.dp, max = 560.dp)`, `heightIn(max = 680.dp)`, `extraLarge` rounded corners, `Escape` dismissal) and `PlatformInteractions` (immediate `detectDragGestures` handle + `Ctrl/Meta`/`Shift` primary-click detection) in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/platform/PlatformModalSheetDialog.desktop.kt` and `PlatformInteractions.desktop.kt`
- [ ] T017 Move `ChangeHistory.kt`, `Change.kt`, `AnnotatedStringExt.kt`, and `changes/*` from `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/history/` to `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/history/`, replacing `android.util.Log` with an optional `Logger?` parameter while preserving `maxSize: Int = 500` and all existing Android unit tests
- [ ] T018 [P] Add unit tests for `PlatformShortcutFormatter` and `PlatformLayoutConfig` desktop bounds in `composeApp/src/desktopTest/kotlin/com/philkes/notallyx/core/ui/platform/PlatformShortcutFormatterAndLayoutTest.kt`

**Checkpoint**: Tier 1 primitives and shared `ChangeHistory` compile on both `:composeApp:desktopTest` and `:composeApp:testAndroidHostTest`. User story phases can now begin.

---

## Phase 3: User Story 1 - Desktop Application Shell, Persistent Sidebar & Native Window Ergonomics (Priority: P1) 🎯 MVP

**Goal**: Deliver a desktop-native application shell with persistent collapsible sidebar (including live user labels), native OS `MenuBar`, persisted multi-monitor-validated window geometry, resizable 2→3 pane `ListDetailScene` with subtle transitions, native OS file dialogs, and layered `Escape` dismissal.

**Independent Test**: Launch the desktop app at standard and narrow widths; verify persistent sidebar with live labels, collapse toggle, window resize/restart persistence, native `MenuBar` commands, resizable split divider, 2→3→2 pane expansion/collapse, native file picker dialog, and layered `Escape` dismissal without breaking existing desktop navigation tests.

### Tests for User Story 1

- [ ] T019 [P] [US1] Write unit tests for `DesktopWindowState` serialization, clamping (`widthDp >= 400f`, `heightDp >= 300f`, `splitRatio in 0.28f..0.62f`), and off-screen multi-monitor bounds fallback to centered position in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/DesktopWindowStateStoreTest.kt`
- [ ] T020 [P] [US1] Write UI workflow tests covering persistent sidebar display at wide width (`>= 900.dp`), collapse-to-rail toggle, narrow `< 900.dp` drawer fallback, live label list navigation, 2→3→2 pane expansion/collapse, split divider drag, and layered `Escape` dismissal in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopShellAndShortcutsTest.kt`

### Implementation for User Story 1

- [ ] T021 [P] [US1] Create `DesktopWindowState` (`widthDp = 1160f`, `heightDp = 760f`, `positionX: Float? = null`, `positionY: Float? = null`, `isMaximized = false`, `isSidebarCollapsed = false`, `splitRatio = 0.42f`) and `DesktopWindowStateStore` (persisting `desktop_window_state.json` via `PathProvider.getPreferencesDirectory()`, validating `>= 100×100` screen intersection against `GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices`, debounced 300ms IO save + sync flush) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopWindowState.kt`
- [ ] T022 [P] [US1] Create `DesktopCommand` sealed interface (`NewNote`, `NewList`, `OpenSettings`, `FocusSearch`, `ToggleSidebar`, `ToggleGridList`, `NavigateTo`, `OpenDocs`, `OpenLogsFolder`, `SendFeedback`, `ShowAbout`, `Save`, `Undo`, `Redo`, `Find`, `SelectAll`, `DeleteSelected`, `Export`, `CloseActivePane`) and `DesktopCommandBus` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopCommandBus.kt`
- [ ] T023 [P] [US1] Create `DesktopSidebar` composable (`220.dp` expanded / `64.dp` collapsed icon rail, `TestTags.NAV_DRAWER`, `TestTags.DESKTOP_SIDEBAR_TOGGLE`, quick `+ New Note`/`+ New List` actions, primary destinations `Notes`/`Reminders`/`Labels`/`Unlabeled`, scrollable live `LabelDao` user labels respecting visibility with `PlatformVerticalScrollContainer`, bottom-pinned `Archived`/`Deleted`/`Settings`, `clickableHoverIcon`, and `PlatformTooltip`) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopSidebar.kt`
- [ ] T024 [US1] Enhance `ListDetailScene` and `rememberListDetailSceneStrategy` with optional `splitRatio: Float = 0.42f` and `onSplitRatioChange: ((Float) -> Unit)? = null` rendering a `6.dp` draggable divider (`TestTags.SPLIT_PANE_DIVIDER`, `Modifier.resizeHorizontalHoverIcon()`, clamped `0.28f..0.62f`), preserving 2-pane default → 3-pane on detail push → 2-pane on close, and using `120ms` fade transitions when `PlatformLayoutConfig.useSubtleTransitions` is true (leaving Android slide transitions untouched) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/navigation/ListDetailScene.kt`
- [ ] T025 [US1] Upgrade `DesktopFilePicker` to accept a parent `java.awt.Window?` provider, use native `java.awt.FileDialog` for open/multi-open/save with MIME-to-extension `FilenameFilter`, use macOS `apple.awt.fileDialogForDirectories` and Linux/Windows system-L&F parented fallback for `pickDirectory`, use localized `Res.string.*` titles, and preserve headless/test lambda overrides in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/platform/DesktopFilePicker.kt`
- [ ] T026 [US1] Refactor `DesktopNavDisplay` to host responsive `DesktopShell` (persistent `DesktopSidebar` at `maxWidth >= 900.dp`, `ModalNavigationDrawer` below `900.dp`), observe `labelDao.getAll()` for sidebar labels, wire `DesktopWindowStateStore` (`isSidebarCollapsed`, `splitRatio`), consume `DesktopCommandBus`, use `120ms` crossfade route transitions, honor persisted `startView`, remove root `onPreviewKeyEvent` `Escape` interception and focus-stealing `LaunchedEffect`, and implement bottom-up `onKeyEvent` `Escape` fallback in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`
- [ ] T027 [US1] Update `Main.kt` and `DesktopModule.kt` to register `DesktopWindowStateStore`, `DesktopCommandBus`, and active parent `ComposeWindow` for `DesktopFilePicker`, restore/save window geometry & placement on resize/move/close, add native Compose Desktop `MenuBar` (`File`, `Edit`, `View`, `Help`), and remove the duplicate outer `NotallyXTheme {}` wrapper in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/Main.kt` and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt`
- [ ] T028 [US1] Update `DesktopComposeUiTestBase.openDrawerAndNavigate` so it clicks `onDrawerItem(res)` directly when persistent `TestTags.NAV_DRAWER` is already displayed and opens the hamburger drawer when running narrow-window tests in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopComposeUiTestBase.kt`

**Checkpoint**: User Story 1 (MVP) is complete and independently verifiable via `:desktopApp:desktopTest` (`DesktopShellAndShortcutsTest` + existing navigation tests).

---

## Phase 4: User Story 2 - Desktop-Native Note & Checklist Editing Experience (Priority: P2)

**Goal**: Replace mobile bottom bars and full-width `ModalBottomSheet`s in desktop editors with a unified top toolbar + docked formatting row + anchored popovers, full desktop shortcuts with shared `ChangeHistory` undo/redo, centered max line width, dark-mode-safe in-note search, and full desktop checklist ergonomics (`Tab`/`Shift+Tab`, insert-below `Enter`, immediate handle drag, parent+child hierarchy parity).

**Independent Test**: Open text notes and checklists on desktop; verify docked top toolbar/formatting row, anchored popovers, `Ctrl/Cmd+Z/Y/Shift+Z/S/F/B/I/Shift+X/E/K`, `Ctrl/Cmd+S` in-place save, `Ctrl/Cmd+F` title+body search + `Esc` dismissal, `Ctrl/Cmd+Click` links, image gallery prev/next arrows, and checklist `Tab`/`Shift+Tab`/insert-below/handle-drag while verifying Android editor layout stays unchanged.

### Tests for User Story 2

- [ ] T029 [P] [US2] Write unit tests for coalesced `ChangeHistory` text-delta undo/redo (title + body edits, word/pause coalescing, `maxSize = 500` eviction) and checklist parent+child move/delete/indent/outdent in `composeApp/src/desktopTest/kotlin/com/philkes/notallyx/feature/editor/DesktopEditorLogicTest.kt`
- [ ] T030 [P] [US2] Write Desktop UI workflow tests covering unified top toolbar & docked formatting bar (no bottom bar), anchored `PlatformActionMenu` popovers, `Ctrl/Cmd+S` in-place save without closing, `Ctrl/Cmd+Z/Y`, `Ctrl/Cmd+F` auto-focus + `Enter`/`Shift+Enter` + `Esc` dismissal, `Ctrl/Cmd+U` not applying strikethrough, checklist `Tab`/`Shift+Tab`/`Enter` insert-below/immediate handle drag, and read-only shortcut protection in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopEditorErgonomicsTest.kt`

### Implementation for User Story 2

- [ ] T031 [P] [US2] Declare `expect @Composable fun EditScreenScaffold(...)` and extract shared stateless editor building blocks (`EditorHeaderBlock` with unified `16.dp` padding, `EditorAttachmentsBlock` with mouse prev/next arrows on image `HorizontalPager`, formatted `mm:ss` audio durations, and `PlatformContextMenu` + hover delete on `FileAttachmentPreviewChip`, plus `EditorFormattingButtons`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreenScaffold.kt` and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreen.kt`
- [ ] T032 [P] [US2] Implement Android `actual` `EditScreenScaffold` preserving the exact mobile top bar, bottom action/formatting bar with `WindowInsets.ime`, and `ActionModalBottomSheet` behavior in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreenScaffold.android.kt`
- [ ] T033 [P] [US2] Implement Desktop `actual` `EditScreenScaffold` with unified top toolbar (`Close` with save-and-close description/tooltip, Undo, Redo, Add popover, Pin, Color, Reminders, Search, View Mode, More popover, subtle `"Saved"` indicator), docked top formatting row (`TestTags.EDITOR_TOP_FORMATTING_BAR`, visible by default for text notes, never hiding Undo/Redo), docked/floating Find bar, anchored `PlatformActionMenu` popovers (zero `ModalBottomSheet`s), centered `Modifier.widthIn(max = PlatformLayoutConfig.maxEditorContentWidth)` (`760.dp`), `PlatformVerticalScrollContainer`, and `PlatformTooltip` + `clickableHoverIcon` on all controls in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreenScaffold.desktop.kt`
- [ ] T034 [P] [US2] Upgrade `SearchTopAppBar` and `InNoteSearch` with auto-focus `FocusRequester` (`TestTags.IN_NOTE_SEARCH_INPUT`), clear `X` button (`TestTags.IN_NOTE_SEARCH_CLEAR`), `Enter`/`Shift+Enter` next/previous stepping, `Escape` dismissal, hiding `"0/0"` when query is empty, respecting `LocalBackButtonVisibility`, and theme-aware light/dark highlight colors in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/SearchTopAppBar.kt` and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/InNoteSearch.kt`
- [ ] T035 [P] [US2] Upgrade `EditorDialogs` so `SelectLabels` constrains height and wraps label checkboxes in `PlatformVerticalScrollContainer` (preventing overflow clipping with many labels) and adds `PlatformActionMenu` support for file attachment options in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditorDialogs.kt`
- [ ] T036 [US2] Update `EditNoteScreen` to remove the duplicated `keyboardShortcutModifier`, wire single clean desktop shortcut handling (`Ctrl/Cmd+Z`, `Ctrl/Cmd+Y`, `Ctrl/Cmd+Shift+Z`, `Ctrl/Cmd+S` in-place save, `Ctrl/Cmd+F`, `Ctrl/Cmd+B`, `Ctrl/Cmd+I`, `Ctrl/Cmd+Shift+X`, `Ctrl/Cmd+E`, `Ctrl/Cmd+K`; remove `Ctrl/Cmd+U` strikethrough), make body `BasicTextField` fill remaining viewport height for click-below-text focus, and support `Ctrl/Cmd+Click` link opening with hover cursor + URL tooltip while plain click places the caret in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditNoteScreen.kt`
- [ ] T037 [US2] Update `ChecklistItemRow` and `EditListScreen` to support `Tab` / `Shift+Tab` indent/outdent, `Enter` inserting a new item immediately below the focused item at the same nesting level, `ArrowUp` / `ArrowDown` row focus movement, `Modifier.platformDragHandle` for immediate mouse drag on the handle icon, and strict `isReadOnly` guards on checked & unchecked items in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/ChecklistItemRow.kt` and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditListScreen.kt`
- [ ] T038 [US2] Relocate and upgrade Desktop note editor route into `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/editor/DesktopEditNoteRoute.kt`: replace unbounded snapshot undo with shared `ChangeHistory(maxSize = 500)` coalescing title + body deltas, match in-note search across title and body, make `Ctrl/Cmd+S` flush save in place with subtle confirmation, filter already-pinned actions & support reset in action swap popover, fix `FileType` import error types, consume `DesktopCommandBus` editor commands (`Save`/`Undo`/`Redo`/`Find`/`Export`), and delete old `commonMain/.../EditNoteRoute.kt`
- [ ] T039 [US2] Relocate and upgrade Desktop checklist editor route into `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/editor/DesktopEditListRoute.kt`: wire `ListItemCollectionExtensions` (`moveWithChildren`, `removeWithChildren`, `checkItem`, `initChildren`, `initOrders`) for parent+child integrity, insert new items below focused index on `Enter`, integrate shared `ChangeHistory(maxSize = 500)` for title + items, match search across title and items, guard `ItemDeleted` on `READ_ONLY`, consume `DesktopCommandBus`, and delete old `commonMain/.../EditListRoute.kt`
- [ ] T040 [US2] Wire `DesktopEditNoteRoute` and `DesktopEditListRoute` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`

**Checkpoint**: User Stories 1 and 2 are complete and independently verifiable via `:composeApp:desktopTest` and `:desktopApp:desktopTest`.

---

## Phase 5: User Story 3 - Desktop-Native Notes Overview, Multi-Select & Search (Priority: P3)

**Goal**: Deliver desktop-native note browsing across all 7 folders with toolbar/sidebar creation buttons (zero overlapping FABs), hover checkboxes, right-click context menus, `Ctrl`/`Shift`-click & `Ctrl+A` multi-select with complete bulk actions, bounded wide-screen grid/list layouts, unified keyboard search (`Ctrl/Cmd+F`/`K`), exact `DisplayLabel` filtering, attachment cleanup on permanent delete, and immediate drag + `Enter` creation on Labels.

**Independent Test**: Browse all 7 desktop folders (`Notes`, `Search`, `Unlabeled`, `DisplayLabel`, `Archived`, `Deleted`, `Reminders`) and `Labels`; create notes/lists via toolbar/sidebar, multi-select via hover checkboxes/`Ctrl+Click`/`Shift+Click`/`Ctrl+A`, run bulk actions & right-click context menus, test exact label filtering, test unified `Ctrl+F`/`Ctrl+K` search, and verify bounded layouts at 1440px/2560px widths.

### Tests for User Story 3

- [ ] T041 [P] [US3] Write unit tests for `DesktopSelectionState` (`toggle`, `selectRange` forward/backward/empty-anchor, `selectAll`, `clear`, `prune`) in `composeApp/src/desktopTest/kotlin/com/philkes/notallyx/feature/main/routes/DesktopSelectionStateTest.kt`
- [ ] T042 [P] [US3] Write Desktop UI workflow tests verifying toolbar creation buttons (no FABs), hover selection checkbox, `Ctrl/Cmd+Click`, `Shift+Click`, `Ctrl/Cmd+A`, `Delete`, `Esc` selection clearing, right-click context menu actions, exact `DisplayLabel` filtering, unified `Ctrl/Cmd+F`/`K` search across title/body/items/labels, Reminders schedule display, Deleted attachment file cleanup, and Labels `Enter`-to-create + context menu in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopMultiSelectAndContextMenuTest.kt`

### Implementation for User Story 3

- [ ] T043 [P] [US3] Create `DesktopSelectionState` pure state holder (`selectedIds`, `anchorId`, `toggle`, `selectRange`, `selectAll`, `clear`, `prune`) in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/main/routes/DesktopSelectionState.kt`
- [ ] T044 [US3] Enhance `BaseNoteCard` and `NotesGridScreen` to wrap `LazyStaggeredGridState` and `LazyListState` in `PlatformVerticalScrollContainer`, enforce `PlatformLayoutConfig.maxGridColumns` (`5`), `minGridCardWidth` (`220.dp`), and centered `maxOverviewListWidth` (`840.dp`), support hover highlight + hover-reveal selection checkbox (`TestTags.NOTE_CARD_SELECT_CHECKBOX`), apply `Modifier.platformCardPointerSelect` and `PlatformContextMenu`, render folder-specific localized empty states with optional CTA, fix `ReminderRow` `nextNotificationText`, and add hover tooltip with scheduled date on `ReminderIconBadge` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/components/BaseNoteCard.kt` and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/main/routes/NotesGridScreen.kt`
- [ ] T045 [US3] Create shared `DesktopNotesFolderChrome` composable providing consistent folder top toolbar (narrow-only drawer toggle, folder title, unified search input focused on `Ctrl/Cmd+F`/`K` with debounced `Dispatchers.Default` matching across title/body/items/labels and `Up`/`Down`/`Enter`/`Esc` keyboard navigation, Grid/List toggle, Sort menu, `+ New Note` / `+ New List` buttons with `TestTags.DESKTOP_CREATE_NOTE_BUTTON`/`DESKTOP_CREATE_LIST_BUTTON` and zero FABs), full folder-appropriate selection action bar (Select All, uniform Pin/Unpin, Labels dialog, Color picker, Duplicate, Archive/Restore, Export, Delete/Delete Forever), keyboard `Ctrl+A` / `Delete` / `Esc`, and right-click card `ContextualActionItem` builder in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/main/routes/DesktopNotesFolderChrome.kt`
- [ ] T046 [P] [US3] Relocate and upgrade `DesktopNotesRoute` (using `DesktopNotesFolderChrome`, passing `imageRoot`, adding `Pinned`/`Others` section headers, consuming `DesktopCommandBus`) in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/main/routes/DesktopNotesRoute.kt` and delete old `commonMain/.../notes/NotesRoute.kt`
- [ ] T047 [P] [US3] Create `DesktopDisplayLabelRoute` querying exact `noteDao.getByLabel(label)` with `DesktopNotesFolderChrome` and `imageRoot` in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/main/routes/DesktopDisplayLabelRoute.kt`
- [ ] T048 [P] [US3] Relocate and upgrade `DesktopSearchRoute`, `DesktopUnlabeledRoute`, `DesktopArchivedRoute`, and `DesktopRemindersRoute` (querying `getAllWithReminders()` and formatting reminder schedules in both list and grid modes) using `DesktopNotesFolderChrome` with `imageRoot`, View/Sort toggles, and full multi-select in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/main/routes/DesktopSearchRoute.kt`, `DesktopUnlabeledRoute.kt`, `DesktopArchivedRoute.kt`, and `DesktopRemindersRoute.kt` (deleting the old `commonMain` desktop-only equivalents)
- [ ] T049 [P] [US3] Relocate and upgrade `DesktopDeletedRoute` using `DesktopNotesFolderChrome`, passing `imageRoot`, supporting permanent deletion of selected/all notes with `Dispatchers.IO` local attachment file cleanup via `PathProvider`, and deleting old `commonMain/.../deleted/DeletedRoute.kt` in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/main/routes/DesktopDeletedRoute.kt`
- [ ] T050 [US3] Upgrade `LabelsScreen` (`PlatformVerticalScrollContainer`, immediate `Modifier.platformDragHandle` on `LabelItemRow`, right-click `PlatformContextMenu` with Rename/Toggle Visibility/Delete, dark-mode-safe empty icon tint) and relocate `DesktopLabelsRoute` (adding `Enter` key submission to create label, wiring functional `ToggleVisibility` persistence, `F2` rename shortcut) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/labels/LabelsScreen.kt`, `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/labels/LabelItemRow.kt`, and `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/labels/DesktopLabelsRoute.kt` (deleting old `commonMain/.../labels/LabelsRoute.kt`)
- [ ] T051 [US3] Wire all relocated desktop folder routes (`DesktopNotesRoute`, `DesktopDisplayLabelRoute`, `DesktopSearchRoute`, `DesktopUnlabeledRoute`, `DesktopArchivedRoute`, `DesktopDeletedRoute`, `DesktopRemindersRoute`, `DesktopLabelsRoute`) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`

**Checkpoint**: User Stories 1, 2, and 3 are complete and independently verifiable across all 7 overview destinations and Labels.

---

## Phase 6: User Story 4 - Desktop-Native Settings, Sync Configuration & Modal Dialogs (Priority: P4)

**Goal**: Deliver a two-pane categorized Desktop Settings view with inline native controls (switches, segmented/dropdown pickers, always-visible slider readouts, fixed unit-formatted steppers), capability-filtered visibility hiding Android-only and unbuilt Backup rows, functional local desktop utilities (`Start view`, `Reset settings`, `Clear data`, `View logs`, `Send feedback`, real `About` app version), width-constrained Sync Settings with inline `"Browse…"` buttons, and bounded keyboard-friendly modal dialogs.

**Independent Test**: Open Desktop Settings at standard and narrow widths; verify two-pane category navigation, zero Android-only or dead rows, working local utilities, inline preference controls, width-constrained Sync Settings with inline Browse buttons, bounded Color Create/Edit dialog card, and auto-focused `Enter`-submitting text dialogs.

### Tests for User Story 4

- [ ] T052 [P] [US4] Write unit tests for `SettingsCapabilities` desktop vs. Android category/item visibility and `StepperPreferenceRow` unit-formatted numeric parsing in `composeApp/src/desktopTest/kotlin/com/philkes/notallyx/feature/settings/SettingsCapabilitiesAndStepperTest.kt`
- [ ] T053 [P] [US4] Write Desktop UI workflow tests covering two-pane category switching, narrow `< 700.dp` collapse, absence of Android-only/unbuilt-backup rows, real app version display, inline `Switch`/`DropdownMenu`/`SegmentedButton` updates, always-visible slider value, `Start view`/`Reset settings`/`Clear data`/`View logs`/`Send feedback`, bounded Color Create dialog, and `TextInputDialog` auto-focus + `Enter` submit in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopSettingsAndDialogsTest.kt`

### Implementation for User Story 4

- [ ] T054 [P] [US4] Add `SettingsCapabilities` (all 11 capability flags with Android-compatible defaults) and `SettingsCategory` enum (`APPEARANCE`, `BEHAVIOR`, `CONTENT_DENSITY`, `SYNCHRONIZATION`, `BACKUP`, `SECURITY`, `GENERAL`, `ABOUT`) to `SettingsUiState` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsModel.kt`
- [ ] T055 [P] [US4] Declare `expect @Composable fun SettingsLayout(...)`, `expect @Composable fun PlatformBooleanPreferenceRow(...)`, and `expect @Composable fun <T> PlatformEnumPreferenceRow(...)` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsLayout.kt`
- [ ] T056 [P] [US4] Implement Android `actual` for `SettingsLayout` (single scrolling `Column` of visible sections) and `PlatformBooleanPreferenceRow` / `PlatformEnumPreferenceRow` (existing `PreferenceRow` delegating to modal dialogs) in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/settings/SettingsLayout.android.kt`
- [ ] T057 [P] [US4] Implement Desktop `actual` for `SettingsLayout` (two-pane `220.dp` category list `TestTags.SETTINGS_CATEGORY_LIST` omitting empty categories + right `TestTags.SETTINGS_DETAIL_PANE` constrained to `widthIn(max = 720.dp)` with `PlatformVerticalScrollContainer`, collapsing cleanly below `700.dp`) and inline `PlatformBooleanPreferenceRow` (`Switch` + hover) / `PlatformEnumPreferenceRow` (`SingleChoiceSegmentedButtonRow` for 2–3 short options, `ExposedDropdownMenuBox` for 4+ options or date/time formats) in `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/settings/SettingsLayout.desktop.kt`
- [ ] T058 [US4] Decompose `SettingsScreen` into shared category section composables (`AppearanceSettingsSection`, `BehaviorSettingsSection`, `ContentDensitySettingsSection`, `SyncSettingsSection`, `BackupSettingsSection`, `SecuritySettingsSection`, `GeneralSettingsSection`, `AboutSettingsSection`) driven by `state.capabilities` and delegating layout/controls to `SettingsLayout`, `PlatformBooleanPreferenceRow`, and `PlatformEnumPreferenceRow` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/sections/SettingsSections.kt` and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsScreen.kt`
- [ ] T059 [P] [US4] Update `SeekBarPreferenceRow` (always-visible numeric readout + compact `280.dp` max slider width when `PlatformLayoutConfig.useCompactDesktopControls`), `StepperPreferenceRow` (keep raw numeric edit buffer while focused so `labelFormatter` suffixes like `"5s"`/`"7 days"` never break `toIntOrNull()`), and align `SectionHeaderItem` horizontal padding to `16.dp` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SeekBarPreferenceRow.kt`, `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/StepperPreferenceRow.kt`, and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/components/SectionHeaderItem.kt`
- [ ] T060 [P] [US4] Update `SyncSettingsScreen` to center content within `Modifier.widthIn(max = PlatformLayoutConfig.maxSettingsContentWidth)` (`720.dp`) wrapped in `PlatformVerticalScrollContainer`, place `"Browse…"` / `"Choose…"` buttons inline beside folder path fields when `useCompactDesktopControls`, replace modal sync-interval dialog with inline dropdown on desktop, and add `PlatformVerticalScrollContainer` + auto-focus + `Enter` submit to sync dialogs in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/SyncSettingsScreen.kt`
- [ ] T061 [P] [US4] Upgrade shared dialogs: delegate `FullScreenDialog` to `PlatformModalSheetDialog`, add `FocusRequester` auto-focus + `Enter` submit + password visibility toggle + localized defaults to `TextInputDialog` and `DualTextInputDialog`, add auto-focus + `Enter` submit to `ImportNotesDialog`, add localized defaults to `ConfirmDialog`, constrain `ListDialog` and `IconListDialog` with `heightIn(max = 420.dp)` + `PlatformVerticalScrollContainer`, and set non-dismissible `DialogProperties` in `ProgressDialog` when `onDismissRequest == null` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/dialog/FullScreenDialog.kt`, `TextInputDialog.kt`, `ConfirmDialog.kt`, `ListDialog.kt`, `ProgressDialog.kt`, `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/dialog/IconListDialog.kt`, and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/dialogs/ImportNotesDialog.kt`
- [ ] T062 [P] [US4] Enhance `DesktopLogger` to append timestamped log entries to a rotating `notallyx.log` file inside `PathProvider.getLogsDirectory()` on `Dispatchers.IO`, and add `resetToDefaults()` + `startView` persistence to `DesktopPreferencesStore` in `shared/src/desktopMain/kotlin/com/philkes/notallyx/core/platform/DesktopLogger.kt`, `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt`, and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopPreferencesStore.kt`
- [ ] T063 [US4] Relocate and upgrade `DesktopSettingsRoute` into `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/feature/settings/DesktopSettingsRoute.kt`: supply Desktop `SettingsCapabilities` (`supportsDynamicColors = false`, `supportsSecureFlag = false`, `supportsBiometrics = false`, `supportsBackup = false`, `supportsPlayStoreRating = false`, `supportsCrashLogs = false`), inject `AppInfo.versionName`, wire `Start view`, `Reset settings` (with `ConfirmDialog`), `Clear data` (with `ConfirmDialog`, WAL checkpoint, DB clear, and attachment directory cleanup on `Dispatchers.IO`), `View logs` (opening `PathProvider.getLogsDirectory()` via `ShareHandler.openFileExternally` with path fallback snackbar), and `Send feedback` (`ShareHandler.sendBugReportEmail` with `AppInfo` diagnostics), remove old `commonMain/.../settings/SettingsRoute.kt`, and wire in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`

**Checkpoint**: User Stories 1–4 are complete and independently testable with zero dead or mobile-only Desktop Settings rows.

---

## Phase 7: User Story 5 - Zero Android Regression, Localization Audit & Cross-Platform Verification (Priority: P5)

**Goal**: Verify complete isolation between Android and Desktop layouts, clean up moved test/route artifacts, confirm zero hardcoded English strings remain, and prove zero regressions across Android unit, Robolectric, and Roborazzi screenshot suites.

**Independent Test**: Run Android host tests, app unit tests, Roborazzi visual regression suite, and localization/commonMain audits alongside the full Desktop verification suite.

- [ ] T064 [P] [US5] Relocate desktop-route tests (such as `SettingsRouteCommonTest.kt` if referencing relocated desktop routes) from `composeApp/src/commonTest/` to `composeApp/src/desktopTest/` so `commonTest` only exercises truly cross-platform code in `composeApp/src/desktopTest/kotlin/com/philkes/notallyx/`
- [ ] T065 [P] [US5] Audit all modified/touched `commonMain` and `desktopMain` UI files for any remaining hardcoded English user-facing strings and replace with `stringResource(Res.string.*)` in `composeApp/src/commonMain/` and `desktopApp/src/desktopMain/`
- [ ] T066 [P] [US5] Audit `composeApp/src/androidMain/` to verify zero desktop-only imports, zero `if (isDesktop)` branches, and zero unintended signature changes in Android routes/screens (`NotallyApp.kt`, `MainScreen.kt`, `AndroidEditNoteRoute.kt`, `AndroidEditListRoute.kt`, `SettingsRoute.kt`)
- [ ] T067 [US5] Run full Android regression gate (`./gradlew :shared:testAndroidHostTest :composeApp:testAndroidHostTest :app:testDebugUnitTest :app:verifyRoborazziDebug`) and fix any compilation or visual diff issues affecting Android
- [ ] T068 [US5] Update `DesktopDocsScreenshotGeneratorTest` to verify/showcase the updated desktop UI layout and run `./gradlew :shared:desktopTest :composeApp:desktopTest :desktopApp:verifyDesktopBuild` in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/screenshot/DesktopDocsScreenshotGeneratorTest.kt`

**Checkpoint**: All 5 user stories pass automated verification across both Desktop and Android with zero Android regressions.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Previews, formatting compliance, documentation updates, and final end-to-end validation.

- [ ] T069 [P] Add or update `@Preview` composables wrapped in `NotallyXTheme` for new desktop and shared components (`DesktopSidebar`, `EditScreenScaffold.desktop`, `SettingsLayout.desktop`, `DesktopNotesFolderChrome`, `PlatformModalSheetDialog.desktop`) across `composeApp/src/desktopMain/` and `desktopApp/src/desktopMain/`
- [ ] T070 [P] Document desktop keyboard shortcuts and layout ergonomics in `documentation/` (VitePress desktop guide)
- [ ] T071 Run `./gradlew ktfmtFormat && ./gradlew ktfmtCheck` to enforce zero formatting violations across all modules
- [ ] T072 Execute the full automated and manual validation checklist in `specs/012-desktop-native-ui/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — start immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 (`T001`–`T004`). **Blocks all User Stories (Phases 3–7)** because every story uses Tier 1 `expect`/`actual` primitives and/or shared `ChangeHistory`.
- **Phase 3 (US1 — Shell & Window Ergonomics)**: Depends on Phase 2. Recommended **MVP**.
- **Phase 4 (US2 — Editors)**: Depends on Phase 2; integrates `DesktopCommandBus` from `T022` (US1).
- **Phase 5 (US3 — Notes Overview, Multi-Select & Search)**: Depends on Phase 2; integrates `DesktopCommandBus` / `DesktopNavDisplay` wiring from US1.
- **Phase 6 (US4 — Settings, Sync & Dialogs)**: Depends on Phase 2; integrates `DesktopNavDisplay` / `DesktopPreferencesStore` from US1.
- **Phase 7 (US5 — Zero Android Regression & Cleanup)**: Depends on Phases 3–6 completing so final Android + Desktop + localization gates verify the entire feature.
- **Phase 8 (Polish)**: Depends on Phase 7.

### Parallel Opportunities

- **Phase 1**: `T002`, `T003`, `T004` run in parallel alongside `T001`.
- **Phase 2**: All `expect` declarations (`T007`–`T011`), Android `actual`s (`T005`, `T012`), Desktop `actual`s (`T006`, `T013`–`T016`), `ChangeHistory` move (`T017`), and unit tests (`T018`) run heavily in parallel across separate files.
- **Post-US1**: Once `DesktopCommandBus` (`T022`) and `DesktopNavDisplay` shell (`T026`) land, **US2 (Editors)**, **US3 (Overview)**, and **US4 (Settings & Dialogs)** touch disjoint feature packages and can proceed in parallel.

### Parallel Examples

```text
# Phase 2 parallel batch (after T004):
- T005: PlatformLayoutDefaults.android.kt
- T006: PlatformLayoutDefaults.desktop.kt
- T007: PlatformScrollbars.kt
- T008: PlatformHoverAndTooltips.kt
- T009: PlatformMenus.kt
- T010: PlatformModalSheetDialog.kt
- T011: PlatformInteractions.kt
- T017: Move ChangeHistory to commonMain

# Phase 3 (US1) parallel batch:
- T021: DesktopWindowState.kt
- T022: DesktopCommandBus.kt
- T023: DesktopSidebar.kt
- T025: DesktopFilePicker.kt

# Phase 4 (US2) parallel batch:
- T031: EditScreenScaffold.kt & EditScreen.kt
- T034: SearchTopAppBar.kt & InNoteSearch.kt
- T035: EditorDialogs.kt
- T029: DesktopEditorLogicTest.kt

# Phase 5 (US3) parallel batch (after T045):
- T046: DesktopNotesRoute.kt
- T047: DesktopDisplayLabelRoute.kt
- T048: DesktopSearchRoute / Unlabeled / Archived / Reminders
- T049: DesktopDeletedRoute.kt

# Phase 6 (US4) parallel batch:
- T054: SettingsModel.kt
- T055: SettingsLayout.kt
- T059: SeekBarPreferenceRow / StepperPreferenceRow / SectionHeaderItem
- T060: SyncSettingsScreen.kt
- T061: Shared Dialogs
- T062: DesktopLogger / DesktopPreferencesStore
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)
1. Complete Phase 1 (Setup) + Phase 2 (Tier 1 Primitives & `ChangeHistory`).
2. Complete Phase 3 (US1 — Persistent Sidebar, `MenuBar`, Window State Persistence, Resizable 2→3 Pane, Native File Picker, Layered `Escape`).
3. **STOP & VALIDATE**: Run `:desktopApp:desktopTest` and `:app:verifyRoborazziDebug` to prove Desktop shell works end-to-end with zero Android regression.

### Incremental Delivery
1. Setup + Foundational → Clean KMP UI seam ready.
2. **US1 (MVP)** → Desktop feels like a native windowed app with permanent sidebar & scrollbars.
3. **US2** → Desktop note & checklist editing becomes keyboard-and-mouse native (top toolbar, popovers, shortcuts, shared undo/checklist parity).
4. **US3** → All 7 overview folders & Labels gain desktop multi-select, right-click menus, unified search, and zero FAB overlap.
5. **US4** → Desktop Settings, Sync, and Dialogs become two-pane, inline, bounded, and 100% free of dead/Android-only rows.
6. **US5 + Polish** → Full Android Roborazzi + Desktop build verification, previews, formatting, and docs.
