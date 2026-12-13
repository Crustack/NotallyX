# Feature Specification: Desktop-Native UI & Platform Layout Separation

**Feature Branch**: `012-desktop-native-ui`

**Created**: 2026-12-12

**Status**: Draft

**Input**: User description: "Analyze the current desktop UI and make it feel desktop-native across the main screens (notes overview views, note and checklist editors, settings view, and application shell), while sharing as much common UI behavior as possible and cleanly separating desktop-specific layouts from Android mobile views so Android is not polluted with desktop-only layouts or interactions."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Desktop Application Shell, Persistent Sidebar & Native Window Ergonomics (Priority: P1)

As a desktop user, I want NotallyX to open in a properly sized, remembered desktop window with a persistent collapsible navigation sidebar (including my folders and labels), a native application menu bar, visible scrollbars on every scrollable area, clear mouse hover and cursor feedback, tooltips with keyboard shortcut hints, native operating system file dialogs, a resizable split-pane layout, and predictable layered Escape-key dismissal so the application feels like a first-class desktop app rather than a stretched mobile app.

**Why this priority**: The application shell frames every single screen. Moving away from a hidden mobile drawer, adding scrollbars, cursor/tooltip feedback, native file dialogs, and fixing global Escape-key interception immediately improves every user workflow across the entire desktop app.

**Independent Test**: Can be fully tested by launching the desktop application, resizing and reopening the window, navigating across folders and labels via the persistent sidebar and application menu bar, dragging the split-pane divider, hovering over interactive controls, scrolling long lists via visible scrollbars, invoking a file open/save action, and pressing Escape while menus, search bars, or editors are open.

**Acceptance Scenarios**:

1. **Given** a desktop window at standard desktop width (900px or wider), **When** the user launches NotallyX, **Then** a persistent navigation sidebar is visible on the left displaying primary folders (Notes, Reminders, Labels, Unlabeled), the user's individual labels, and utility destinations (Archived, Deleted, Settings) without requiring a hamburger menu click; the sidebar can be collapsed and automatically adapts to a compact rail or drawer when the window becomes narrow.
2. **Given** the user resizes or moves the desktop window and closes the application, **When** the user launches NotallyX again, **Then** the window restores its previous size and position (defaulting to a comfortable desktop size on first launch, such as 1160 × 760, rather than a cramped 800 × 650 window).
3. **Given** the user is viewing a folder alongside an open note in split-pane mode, **When** the user drags the vertical divider between the list pane and the editor pane, **Then** the pane proportions resize smoothly within sensible minimum widths and switching between notes uses subtle desktop-appropriate transitions rather than full-width mobile horizontal slide animations.
4. **Given** any scrollable content area in the desktop application (notes overview, note/checklist editor, settings, sync settings, labels list, or long dialogs), **When** content exceeds the visible viewport height, **Then** a visible vertical scrollbar appears and can be dragged with the mouse.
5. **Given** any interactive desktop control (note cards, toolbar buttons, sidebar items, preference rows, links, drag handles, or dialog actions), **When** the user hovers over it with a mouse pointer, **Then** the pointer cursor reflects interactivity, clickable surfaces show subtle hover visual feedback, and icon-only buttons display a descriptive tooltip including any associated keyboard shortcut.
6. **Given** a note editor is open with an active in-note search bar, formatting menu, or open dialog, **When** the user presses `Escape`, **Then** only the topmost transient overlay/mode is dismissed (dialog or popover first, then in-note search, then selection mode, and only when nothing transient is open does `Escape` close the active note pane).
7. **Given** the desktop application is running, **When** the user opens the native operating system menu bar (File, Edit, View, Help) or triggers a file/folder selection dialog, **Then** standard desktop actions are accessible from the menu bar and file/folder pickers open using native operating system dialogs parented to the application window and filtered to relevant file types.

---

### User Story 2 - Desktop-Native Note & Checklist Editing Experience (Priority: P2)

As a desktop user editing text notes and checklists, I want all editing and formatting controls organized in a docked top toolbar rather than a mobile bottom bar, contextual popover menus instead of mobile bottom sheets, standard desktop keyboard shortcuts, comfortable maximum reading/editing line width on wide windows, and effortless mouse and keyboard checklist management so writing and organizing notes feels fast and natural with keyboard and mouse.

**Why this priority**: Note and checklist editing is the core value of NotallyX. Eliminating mobile bottom bars, full-width bottom sheets, broken `Ctrl+S` closing behavior, missing Undo/Redo/Find shortcuts, and touch-swipe-only checklist indentation unlocks productive desktop editing.

**Independent Test**: Can be fully tested by opening a text note and a checklist note in the desktop app, formatting text via top toolbar and keyboard shortcuts, triggering Undo/Redo/Find/Save/Insert-Link via keyboard, opening Add/More/Export/Attachment menus as anchored popovers, indenting/reordering/creating checklist items with Tab/Enter/mouse drag, clicking links with Ctrl/Cmd+Click, and navigating attached images with mouse arrows.

**Acceptance Scenarios**:

1. **Given** a text note is open on desktop, **When** the user views the editor, **Then** primary editing actions (Undo, Redo, Add, Pin, Color, Reminders, Search, More) are positioned in a unified top toolbar and rich-text formatting controls (Bold, Italic, Strikethrough, Monospace, Link, Clear Formatting) appear in a docked top formatting row that never hides Undo or Redo — with no mobile bottom action bar.
2. **Given** a note or checklist is open on desktop, **When** the user triggers Add, More, Export, Action Swap, or Attachment options, **Then** the options open in an anchored contextual popover menu next to the triggering control (or at the pointer for right-click) rather than a full-width mobile bottom sheet sliding up from the window bottom.
3. **Given** a user is editing a note on desktop, **When** they press standard desktop shortcuts:
   - `Ctrl/Cmd+Z` performs Undo and `Ctrl/Cmd+Y` or `Ctrl/Cmd+Shift+Z` performs Redo (with coherent word/edit-level undo steps including title and body changes),
   - `Ctrl/Cmd+S` saves immediately in place and shows subtle confirmation without closing the editor,
   - `Ctrl/Cmd+F` opens an in-note search bar that immediately receives keyboard focus, supports `Enter` / `Shift+Enter` for next/previous match, counts matches across both title and body/items, shows readable match highlights in both light and dark themes, and closes on `Escape`,
   - `Ctrl/Cmd+B`, `Ctrl/Cmd+I`, `Ctrl/Cmd+Shift+X`, `Ctrl/Cmd+E`, and `Ctrl/Cmd+K` toggle Bold, Italic, Strikethrough, Monospace, and Insert Link respectively (and `Ctrl/Cmd+U` does not unexpectedly apply strikethrough).
4. **Given** a user is editing a checklist note on desktop, **When** they press `Tab` or `Shift+Tab` inside an item, **Then** the item indents or outdents while maintaining valid parent-child hierarchy; pressing `Enter` inserts a new item immediately below the current item at the same nesting level; pressing `ArrowUp`/`ArrowDown` moves cleanly between items; and dragging a checklist item's drag handle with a mouse immediately reorders the item together with its child items without requiring a long-press hold.
5. **Given** a note is open in a wide desktop pane, **When** the user views or edits the note, **Then** the title and body share aligned edges centered within a comfortable maximum reading width (e.g., around 720–800px), clicking empty space below short body text places the cursor at the end of the body, clicking a link in edit mode places the text cursor while `Ctrl/Cmd+Click` opens the link (with hover cursor and URL preview), attached image galleries provide clickable previous/next arrows, and label selection dialogs scroll cleanly when many labels exist.

---

### User Story 3 - Desktop-Native Notes Overview, Multi-Select & Search (Priority: P3)

As a desktop user browsing and organizing my notes, I want top-level note and list creation buttons instead of floating mobile buttons, hover-driven card feedback and selection checkboxes, right-click context menus, desktop keyboard/mouse multi-select (`Ctrl/Cmd+Click`, `Shift+Click`, `Ctrl/Cmd+A`, `Delete`), responsive column limits on wide screens, unified keyboard-accessible search, and consistent views across all folders (Notes, Archived, Deleted, Unlabeled, Labels, Reminders).

**Why this priority**: Users spend substantial time finding, triaging, and bulk-organizing notes across folders. Removing overlapping FABs, replacing touch long-press selection with mouse/keyboard conventions, and fixing feature parity gaps across secondary folders makes daily navigation effortless.

**Independent Test**: Can be fully tested by creating notes/lists from the top toolbar/sidebar, hovering and right-clicking note cards and labels, multi-selecting notes using hover checkboxes, `Ctrl/Cmd+Click`, `Shift+Click`, and `Ctrl/Cmd+A`, performing bulk actions across folders, resizing the window from narrow to ultrawide to verify column/row bounds, searching via `Ctrl/Cmd+F`/`Ctrl/Cmd+K`, and filtering by exact label.

**Acceptance Scenarios**:

1. **Given** the desktop Notes overview is open, **When** the user looks for note/list creation controls, **Then** clear primary buttons (`New Note` and `New List` with `Ctrl/Cmd+N` and `Ctrl/Cmd+Shift+N` tooltips) appear in the top toolbar or sidebar header instead of stacked bottom-right floating action buttons, so no note cards are obscured.
2. **Given** the user hovers over a note card on desktop, **When** the pointer enters the card, **Then** the card displays subtle hover feedback and a selection checkbox; right-clicking the card opens a context menu with folder-appropriate actions (Open, Pin/Unpin, Change Color, Labels, Duplicate, Archive/Restore, Delete/Delete Forever, Export).
3. **Given** the user wants to act on multiple notes in any note folder (Notes, Search, Unlabeled, Display Label, Archived, Deleted, Reminders), **When** the user clicks hover checkboxes, uses `Ctrl/Cmd+Click` to toggle items, `Shift+Click` to select a range, or `Ctrl/Cmd+A` to select all, **Then** selected cards show an unmistakable selection state, a selection toolbar offers complete folder-appropriate bulk actions (including uniform Pin/Unpin, Labels, Color, Duplicate, Archive/Restore, Export, Delete), pressing `Delete` moves selected notes to Trash (or prompts to delete forever in Deleted), and pressing `Escape` clears the selection.
4. **Given** the user views notes on a wide or ultrawide desktop monitor, **When** viewing in grid mode or list mode, **Then** grid mode caps column density so cards remain comfortably readable rather than spawning excessive cramped columns, and list mode constrains card rows to a centered comfortable maximum width; all secondary folders (Archived, Deleted, Unlabeled, Display Label, Search, Reminders) support View toggle, Sort, image thumbnails, and proper folder-specific empty states with helpful actions.
5. **Given** the user clicks a label in the sidebar or Labels view, **When** the filtered notes view opens, **Then** it displays only notes explicitly tagged with that exact label (rather than performing an unrelated substring text search across all note bodies).
6. **Given** the user wants to search notes on desktop, **When** they press `Ctrl/Cmd+F` or `Ctrl/Cmd+K`, **Then** a unified search input receives immediate keyboard focus, searches across title, body, checklist items, and labels without freezing the UI, supports folder filtering, clears on `Escape`, and allows keyboard navigation (`Up`/`Down`/`Enter`) to open a matching note.
7. **Given** the user opens the Labels view on desktop, **When** they type a new label name and press `Enter`, **Then** the label is created immediately; dragging a label's handle reorders immediately on mouse press-and-drag; and right-clicking a label provides Rename, Toggle Visibility, and Delete actions.
8. **Given** the user opens the Notes Overview on a wide desktop window with no note currently open, **When** the screen renders, **Then** the application displays a 2-pane layout (persistent sidebar + full-width notes overview) so card grids maximize available browsing space, expands smoothly to a 3-pane layout (sidebar + notes list/grid + editor) when a note is opened, and collapses back to the 2-pane layout when the active note is closed.

---

### User Story 4 - Desktop-Native Settings, Sync Configuration & Modal Dialogs (Priority: P4)

As a desktop user configuring NotallyX, I want a categorized two-pane Settings layout with comfortable maximum content width, native inline controls (toggle switches, dropdowns/segmented controls, always-visible slider values), zero dead or mobile-only settings, and properly sized keyboard-friendly modal dialogs so configuration feels clean, trustworthy, and tailored to desktop.

**Why this priority**: Currently, Desktop Settings exposes ~25 clickable rows that silently do nothing, shows Android-only options (like Material You dynamic colors and screenshot blocking), stretches sync forms edge-to-edge across wide monitors, and opens edge-to-edge full-screen overlays for simple color pickers. Fixing this completes desktop polish and user trust.

**Independent Test**: Can be fully tested by opening Settings on desktop, switching categories in the left pane, toggling booleans and changing enum/slider/stepper preferences inline, opening Sync Settings, opening Color Create/Edit and Text Input dialogs to verify bounded sizing, auto-focus, and `Enter`/`Escape` keyboard confirmation/dismissal, and verifying every visible row performs a working action.

**Acceptance Scenarios**:

1. **Given** the user opens Settings on desktop at standard window width, **When** Settings renders, **Then** a two-pane layout displays settings categories on the left (e.g., Appearance, Behavior, Content Density, Synchronization, Backup, Security, General, About) and the selected category's controls on the right within a comfortably constrained maximum width (around 680–740px) with a visible scrollbar.
2. **Given** the user browses Desktop Settings, **When** viewing all sections, **Then** Android-only options (`Use dynamic colors`, `Disallow screenshots`, Play Store `Rate`, and mobile `"Tap to set up"` phrasing) and currently unbuilt backup subsystems (`Backup`, `Auto-Backup`, and `Backup password`) are hidden via platform capability filtering, while all displayed desktop settings — including `Start view`, `Reset settings`, `Clear data`, `View logs` / opening the logs folder, `Send feedback`, and the real desktop application version in `About` — are fully functional with zero silent no-op clicks.
3. **Given** a user adjusts preferences on desktop, **When** interacting with boolean, small-choice enum, date/time format, slider, or numeric stepper settings, **Then**:
   - Boolean preferences render as direct inline toggle switches (1 click, clear on/off state),
   - Small enum preferences (2–5 options, including sync interval) render as inline segmented controls or inline dropdown menus rather than modal radio dialogs,
   - Sliders have a compact width and display their current numeric value at all times (not only while actively dragged),
   - Numeric steppers with unit suffixes (e.g., `"5s"`, `"7 days"`) allow direct keyboard digit editing without failing validation due to unit text.
4. **Given** the user opens Synchronization settings on desktop, **When** viewing the configuration form on a wide window, **Then** inputs, status cards, and buttons are constrained to a comfortable maximum width, and folder-browse actions appear as compact inline `"Browse…"` buttons beside their path fields rather than full-width stacked buttons.
5. **Given** the user opens any dialog on desktop (Color Create/Edit, Rename/Create text input, Sync passphrase, Folder browser, Selection list), **When** the dialog appears, **Then** color creation/editing displays inside a centered, bounded modal dialog card rather than hijacking the full window edge-to-edge; text input dialogs automatically focus the input field and submit on `Enter`; password inputs offer a visibility toggle; and long list dialogs constrain height with a visible scrollbar.

---

### User Story 5 - Zero Android Regression & Isolated Cross-Platform Experience (Priority: P5)

As a NotallyX maintainer and Android user, I want Android and Desktop to continue sharing common visual building blocks and core note/settings logic wherever behavior is identical, while isolating desktop-only layouts, toolbars, scrollbars, hover states, and contextual popovers from Android views so Android remains completely uncluttered and unchanged in look, feel, and performance.

**Why this priority**: Preserving NotallyX's mature Android UX while enabling desktop-native evolution without code duplication or tangled conditional branching is an explicit core requirement for long-term maintainability.

**Independent Test**: Can be fully tested by running the full Android test and visual regression suites alongside Desktop UI tests, verifying that Android screens retain their exact mobile navigation drawer, floating action buttons, bottom editor toolbar, modal bottom sheets, single-column settings, and full-screen mobile dialogs with zero visual or behavioral regressions, while verifying that shared fixes (localization, checklist hierarchy, search matching, dark-mode highlights) work consistently on both platforms.

**Acceptance Scenarios**:

1. **Given** all desktop UI enhancements are in place, **When** a user runs NotallyX on an Android phone or tablet, **Then** Android retains its native mobile navigation drawer, floating action buttons, bottom editor action/formatting bar, bottom sheets, single-column settings, and full-screen mobile dialogs without any desktop-only controls, desktop scrollbars, or unexpected visual changes.
2. **Given** a developer inspects or modifies an Android screen or shared content component, **When** reviewing platform boundaries, **Then** Android-specific views contain no desktop-only layout logic or inline platform branching, and shared content components remain reusable across both platforms without duplicating core note rendering, formatting, or settings section definitions.
3. **Given** all user-visible text across desktop and shared screens, **When** switching application languages, **Then** zero hardcoded English strings remain in note cards, empty states, dialogs, steppers, settings headers, or desktop file pickers — all user-facing strings use the shared localization system.

---

### Edge Cases

- **Narrow Desktop Window Resizing**: When a user shrinks the desktop window down toward its minimum size (e.g., 400–650px wide), the persistent sidebar automatically collapses (into a rail or toggleable drawer), the two-pane Settings layout collapses cleanly into a single-pane list-then-detail view, and the split-pane Notes + Editor view collapses cleanly into single-pane navigation with a visible Back button.
- **Ultrawide Monitor (2560px+ wide)**: Notes grid caps maximum columns so cards stay legible, list-mode notes and Settings/Sync forms remain centered within a comfortable max width instead of stretching edge-to-edge, and the editor body maintains a comfortable maximum line width.
- **High-DPI & Multi-Monitor Displays**: Window size/position restoration validates that the saved bounds still intersect an active screen (falling back to centered default bounds if an external monitor was disconnected).
- **Empty & Large Datasets**: Empty folders show folder-specific localized empty states (and primary creation/clear-search actions where appropriate); notes with 50+ labels, 200+ checklist items, or long rich-text bodies remain smoothly scrollable with visible scrollbars and bounded dialogs (such as Select Labels) that scroll cleanly instead of clipping.
- **Read-Only / Deleted Notes**: In Read-Only mode or Deleted folder, destructive or mutating keyboard shortcuts (`Enter`, `Backspace`, `Tab`, `Ctrl+B/I`, `Delete` inside checklist items) are strictly ignored so read-only content cannot be modified accidentally.
- **Permanently Deleting Notes on Desktop**: Emptying the Deleted folder or permanently deleting selected notes cleans up associated local attachment files just like Android, preventing orphaned files on disk.
- **macOS vs. Windows/Linux Shortcut Conventions**: Primary modifier shortcuts work naturally with `Cmd` on macOS and `Ctrl` on Windows/Linux, and tooltips display the platform-appropriate modifier label (`⌘` / `Ctrl`).
- **Dark Theme & High-Contrast Readability**: In-note search match highlights, selected note card outlines/badges, hover states, and empty-state icons maintain clear visual contrast in Light, Dark, and Super Dark themes.

## Requirements *(mandatory)*

### Functional Requirements

#### Desktop Shell & Cross-Cutting Ergonomics
- **FR-001**: The desktop application MUST display a persistent, collapsible navigation sidebar on standard desktop widths (≥ 900px) containing primary folders (Notes, Reminders, Labels, Unlabeled), individual user labels, and bottom utility destinations (Archived, Deleted, Settings), collapsing cleanly at narrow window widths.
- **FR-002**: The desktop application MUST open at a comfortable desktop default window size on first launch (at least 1100 × 720) and persist/restore window size and valid on-screen position across sessions.
- **FR-003**: The desktop application MUST provide a native operating system menu bar exposing common File, Edit, View, and Help actions with their corresponding keyboard shortcuts.
- **FR-004**: Every vertically or horizontally scrollable view on desktop (notes lists/grids, editors, settings, sync settings, label lists, and overflowing dialogs) MUST display a draggable scrollbar when content exceeds the viewport.
- **FR-005**: Interactive controls on desktop MUST provide pointer cursor feedback on hover, subtle hover visual states on clickable surfaces, and hover tooltips (including keyboard shortcut hints where applicable) on all icon-only buttons.
- **FR-006**: The desktop split-pane layout MUST display a 2-pane layout (persistent sidebar + full-width notes overview) by default when no note is open, expand to a 3-pane layout (sidebar + notes overview + editor) when a note is opened, collapse back to 2-pane when the editor is closed, allow users to drag-resize the divider between list and detail panes within safe minimum bounds, and use subtle desktop-appropriate transitions when switching notes.
- **FR-007**: Pressing `Escape` on desktop MUST dismiss transient UI layers from innermost to outermost (open dialog or popover → active search bar or formatting mode → active multi-selection → open editor/detail pane) rather than unconditionally navigating back.
- **FR-008**: File open, save, and directory selection actions on desktop MUST use native operating system file dialogs parented to the main application window and respect requested file type filters.

#### Notes Overview, Multi-Select & Search
- **FR-009**: The desktop Notes overview MUST present primary creation actions (`New Note`, `New List`) in the top toolbar or sidebar header rather than bottom-right floating action buttons, ensuring note cards are never obscured.
- **FR-010**: Note cards on desktop MUST support hover-reveal selection checkboxes, right-click context menus with folder-appropriate actions, and desktop multi-select via `Ctrl/Cmd+Click` (toggle), `Shift+Click` (range), `Ctrl/Cmd+A` (select all), `Delete`/`Backspace` (move to trash or confirm permanent delete), and `Escape` (clear selection).
- **FR-011**: Multi-select and bulk actions (Select All, uniform Pin/Unpin, Labels, Change Color, Duplicate, Archive/Restore, Export, Delete/Delete Forever) MUST work consistently across all note overview folders (Notes, Search, Unlabeled, Display Label, Archived, Deleted, Reminders).
- **FR-012**: Notes overview layouts on desktop MUST enforce sensible width/column bounds on wide windows (capping grid columns so cards stay readable and constraining list-mode rows to a centered max width) and provide View toggle, Sort controls, image thumbnails, and folder-specific localized empty states across all note folders.
- **FR-013**: Selecting a user label MUST filter notes strictly to those carrying that exact label, and Reminders overview MUST display reminder schedules accurately in both list and grid presentations.
- **FR-014**: Desktop search MUST be accessible via a unified `Ctrl/Cmd+F` / `Ctrl/Cmd+K` shortcut that immediately focuses the search input, searches across title, body, checklist items, and labels without blocking user input, supports folder filtering, clears on `Escape`, and allows keyboard navigation (`Up`/`Down`/`Enter`) to open results.
- **FR-015**: The desktop Labels screen MUST support pressing `Enter` to create a new label, immediate mouse press-and-drag reordering via the drag handle, right-click actions (Rename, Toggle Visibility, Delete), and functional label navigation visibility toggling.

#### Note & Checklist Editors
- **FR-016**: Desktop note and checklist editors MUST place editing actions (Undo, Redo, Add, Pin, Color, Reminders, Search, More) in a unified top toolbar and display text formatting controls in a docked top formatting row that does not obscure Undo or Redo, with zero mobile bottom action bars.
- **FR-017**: Editor action menus (Add, More, Export, Action Swap, Attachment options) MUST open as anchored contextual popover menus on desktop rather than full-width mobile bottom sheets.
- **FR-018**: Desktop editors MUST support standard keyboard shortcuts: `Ctrl/Cmd+Z` (Undo), `Ctrl/Cmd+Y` and `Ctrl/Cmd+Shift+Z` (Redo), `Ctrl/Cmd+S` (save in place with visual confirmation, without closing the editor), `Ctrl/Cmd+F` (in-note Find), `Ctrl/Cmd+B` (Bold), `Ctrl/Cmd+I` (Italic), `Ctrl/Cmd+Shift+X` (Strikethrough), `Ctrl/Cmd+E` (Monospace), and `Ctrl/Cmd+K` (Insert Link). `Ctrl/Cmd+U` MUST NOT trigger strikethrough.
- **FR-019**: Desktop Undo/Redo MUST operate at coherent edit granularity (coalesced edits rather than unbounded single-keystroke snapshots), include title changes, and have bounded memory usage.
- **FR-020**: Desktop in-note search MUST auto-focus the search input on open, match text across both title and body/checklist items, step through matches via `Enter` and `Shift+Enter`, provide a clear button, hide `"0/0"` when the query is empty, close on `Escape`, and use theme-aware highlight colors readable in light and dark modes.
- **FR-021**: Desktop checklist editing MUST support `Tab` / `Shift+Tab` to indent/outdent items with proper parent-child hierarchy integrity, `Enter` to insert a new item immediately below the focused item at the same nesting level, `ArrowUp`/`ArrowDown` navigation between items, immediate mouse press-and-drag reordering via drag handles (moving parent items together with their children), and full read-only protection against mutation shortcuts.
- **FR-022**: Desktop editors MUST align title and body padding inside a centered maximum reading/editing width on wide panes, allow clicking empty space below short note text to place the cursor in the body, support `Ctrl/Cmd+Click` to open links while normal click places the text cursor (with hover cursor and URL preview), provide clickable previous/next buttons on attached image carousels, format audio durations cleanly (e.g. `mm:ss`), and ensure label selection dialogs scroll cleanly when many labels exist.

#### Settings, Sync & Dialogs
- **FR-023**: Desktop Settings MUST render as a two-pane categorized layout on standard desktop widths (category navigation on the left, scrollable detail pane constrained to a comfortable maximum width on the right), collapsing cleanly on narrow windows.
- **FR-024**: Desktop Settings MUST hide mobile-only options (Android dynamic colors, screenshot blocking, Play Store rating, and mobile `"Tap to set up"` wording) as well as unbuilt desktop backup features (Backup, Auto-Backup, and Backup password) via platform capability filtering, MUST wire and make functional all local desktop utilities (`Start view`, `Reset settings`, `Clear data`, `View logs` / opening the logs folder, and `Send feedback`), and MUST display the real desktop application version in `About` so zero visible rows result in silent no-ops.
- **FR-025**: Desktop preference controls MUST use desktop-appropriate inline controls: inline toggle switches for booleans, inline segmented controls or dropdowns for 2–5 option choices (including sync interval and date/time formats), compact sliders with always-visible current numeric values, numeric steppers that accept direct keyboard editing even when formatted with unit suffixes, and compact inline `"Browse…"` buttons beside folder path fields in Sync Settings (with the entire Sync form constrained to a comfortable max width).
- **FR-026**: Desktop modal dialogs MUST constrain full-screen mobile dialogs (such as Color Create/Edit) into centered bounded modal cards, automatically focus primary input fields and confirm on `Enter` in all text-input dialogs, provide password visibility toggles, and constrain tall selection lists with visible scrollbars.

#### Platform Isolation, Localization & Parity
- **FR-027**: All desktop-specific layouts, navigation shells, scrollbars, hover behaviors, tooltips, context menus, and inline preference controls MUST be cleanly isolated from Android mobile views so Android retains its existing mobile UX without visual regressions or desktop-only layout clutter.
- **FR-028**: Shared core capabilities (note card content display, rich-text formatting, checklist parent-child manipulation, permanent deletion attachment cleanup, and search matching) MUST behave consistently across Android and Desktop without diverging logic.
- **FR-029**: All user-visible strings across Desktop and shared UI components (including empty states, note card labels, dialogs, steppers, and file picker titles) MUST be localized with zero hardcoded English strings.

### Key Entities *(include if feature involves data)*

- **Desktop Window State**: Represents persisted desktop window dimensions, screen position, maximized state, sidebar collapsed state, and split-pane divider ratio.
- **Platform Capabilities Profile**: Represents the set of features supported by the current host platform (e.g., biometrics, dynamic system colors, screenshot blocking, status-bar pinning, Play Store rating, local backup/restore) used to determine which settings and actions are presented to the user.
- **Settings Category**: Represents a logical grouping of user preferences (Appearance, Behavior, Content Density, Synchronization, Backup, Security, General, About) navigable in the desktop two-pane settings view.
- **Contextual Action Group**: Represents a structured list of user actions (label, icon, optional keyboard shortcut hint, destructive flag, enabled state) rendered as a mobile bottom sheet on Android or an anchored popover / right-click context menu on Desktop.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of scrollable views on Desktop (overview folders, note/checklist editors, settings, sync settings, labels, and overflowing dialogs) display a functional draggable scrollbar when content overflows.
- **SC-002**: 0 clickable rows in Desktop Settings result in a silent no-op or expose Android-only non-functional preferences.
- **SC-003**: A desktop user can complete core note-taking workflows — creating a note (`Ctrl/Cmd+N`), formatting text (`Ctrl/Cmd+B/I`), undoing/redoing (`Ctrl/Cmd+Z/Y`), finding text (`Ctrl/Cmd+F`), saving (`Ctrl/Cmd+S`), and creating/indenting/reordering checklist items (`Enter`, `Tab`/`Shift+Tab`, mouse handle drag) — 100% using standard desktop keyboard/mouse interactions without needing touch-style long-presses, horizontal swipes, or bottom sheets.
- **SC-004**: Desktop users can multi-select and perform bulk actions on notes across all 7 overview destinations (Notes, Search, Unlabeled, Display Label, Archived, Deleted, Reminders) via hover checkboxes, `Ctrl/Cmd+Click`, `Shift+Click`, `Ctrl/Cmd+A`, and right-click context menus with 0 parity regressions compared to Android.
- **SC-005**: 100% of existing Android unit tests, instrumented UI tests, and visual screenshot regression checks pass with zero unintended visual or behavioral changes to Android screens.
- **SC-006**: 0 hardcoded English user-facing strings remain across audited Desktop and shared overview, editor, settings, and dialog screens.
- **SC-007**: On wide desktop displays (1440px and 2560px widths), all primary reading/editing surfaces (editor body, list-mode notes, settings, sync settings) stay within comfortable bounded widths with zero edge-to-edge stretched forms or overlapping floating action buttons.

## Assumptions

- **Multi-window / Tabbed Editing Out of Scope**: Opening multiple notes simultaneously in separate OS windows or browser-style editor tabs is out of scope for this iteration; the desktop app operates as a single main window with an adaptive 2/3-pane layout.
- **Cross-Platform OS Targets**: Desktop improvements apply consistently to Linux, macOS, and Windows builds, respecting platform modifier conventions (`Cmd` on macOS, `Ctrl` on Windows/Linux).
- **Mobile Tablet / Foldable Android Experience**: Android continues using its existing mobile navigation drawer, floating action buttons, bottom editor toolbar, bottom sheets, and existing adaptive split-pane behavior without regression; bringing desktop-only features (such as hover checkboxes or persistent scrollbars) to Android is not required in this feature.
- **Existing Data Formats Preserved**: No database schema changes or breaking preference file changes are required; existing user notes, attachments, sync configurations, and saved desktop preferences continue to load seamlessly.
- **Desktop Local Backup / Auto-Backup Out of Scope**: Full desktop ZIP Backup, Auto-Backup scheduling, and backup password management remain out of scope for this feature and are hidden from Desktop Settings until implemented in a dedicated feature; simple local desktop utilities (`Start view`, `Reset settings`, `Clear data`, `View logs`, `Send feedback`, and `About` version display) are in scope.
- **Audio Recording on Desktop**: Desktop audio recording remains disabled where unsupported; audio attachment import and playback remain supported.
