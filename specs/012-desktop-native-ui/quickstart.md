# Quickstart & Validation Guide: Desktop-Native UI & Platform Layout Separation

**Feature**: `012-desktop-native-ui` | **Spec**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md)

Use this guide to build, run, and validate both Desktop UX improvements and zero-regression Android isolation end-to-end.

---

## 1. Prerequisites

- JDK 17+ configured (`./gradlew --version` resolves JVM 17)
- Android SDK installed for Android unit/Roborazzi verification
- Graphical display (or Xvfb/headless JVM for automated `:desktopApp:desktopTest`)

---

## 2. Automated Verification Commands

### Formatting & Static Style Gate
```bash
./gradlew ktfmtCheck
```
*(Run `./gradlew ktfmtFormat` to auto-format Kotlin files before committing.)*

### Desktop Compilation, Unit & UI Workflow Tests
```bash
./gradlew :shared:desktopTest :composeApp:desktopTest :desktopApp:verifyDesktopBuild
```
Expected: All desktop UI workflow tests (`DesktopNavigationWorkflowTest`, `DesktopNotesWorkflowTest`, `DesktopEditorWorkflowTest`, `DesktopChecklistWorkflowTest`, `DesktopSearchWorkflowTest`, `DesktopLabelsWorkflowTest`, `DesktopSettingsWorkflowTest`, `DesktopPersistenceAndLifecycleTest`, `DesktopEditorParityIntegrationTest`, plus new desktop-native shell/shortcut/multi-select/settings/dialog tests) compile and pass.

### Android Zero-Regression Gate
```bash
./gradlew :shared:testAndroidHostTest :composeApp:testAndroidHostTest :app:testDebugUnitTest
./gradlew :app:verifyRoborazziDebug
```
Expected:
- All existing Android unit & Robolectric tests pass without modification.
- `verifyRoborazziDebug` reports **zero unexpected visual diffs** on Android screens (confirming desktop layout changes did not leak into Android views).

### Promotional Desktop Screenshot Refresh (Visual Check)
```bash
./gradlew :desktopApp:copyDesktopScreenshotsToDocumentation
```
Expected: Generates updated Light/Dark desktop screenshots cleanly.

---

## 3. End-to-End Manual Desktop Walkthrough

Launch the desktop app locally:
```bash
./gradlew :desktopApp:run
```

### Scenario A — Desktop Shell, Sidebar, Window Persistence & Native Dialogs (US1)
1. **First launch**: Verify window opens at a comfortable size (`~1160 × 760`) with a **persistent left sidebar** showing `Notes`, `Reminders`, `Labels`, `Unlabeled`, individual labels, and bottom-pinned `Archived`, `Deleted`, `Settings`.
2. **Collapse & Narrow Resize**: Click the sidebar collapse button (or `Ctrl/Cmd+\`) to collapse to a compact rail. Shrink window below `900dp` width and confirm it transitions smoothly into a toggleable drawer.
3. **Window Persistence**: Resize/move the window, quit, and relaunch — verify size, position, sidebar collapsed state, and split ratio restore cleanly.
4. **Menu Bar & Native Picker**: Open the OS `MenuBar` (`File`, `Edit`, `View`, `Help`) and invoke `File → New Note` and `Settings → Export Settings` — verify a native OS file dialog opens parented to the main window with `.json` filtering.
5. **Scrollbars, Cursors & Tooltips**: Hover over note cards, sidebar items, and icon buttons; confirm pointer cursor changes to hand, hover highlights appear, tooltips show shortcut hints (`Ctrl+...` or `⌘...`), and draggable vertical scrollbars appear on overflowing lists/notes.

### Scenario B — Desktop Note & Checklist Editor (US2)
1. Click a note from the overview — confirm layout expands from **2-pane** (sidebar + full-width overview) to **3-pane** (sidebar + overview + editor) with a draggable split divider and subtle transition.
2. Verify **no bottom toolbar** exists; confirm Undo, Redo, Add, Pin, Color, Reminders, Search, and More live in the top toolbar with the **docked formatting row** directly underneath.
3. Click `+` Add and `⋮` More — verify **anchored popover menus** open instead of full-width mobile bottom sheets.
4. Test shortcuts: `Ctrl/Cmd+B`, `Ctrl/Cmd+I`, `Ctrl/Cmd+Shift+X`, `Ctrl/Cmd+E`, `Ctrl/Cmd+K`, `Ctrl/Cmd+Z`, `Ctrl/Cmd+Shift+Z`/`Ctrl/Cmd+Y`, `Ctrl/Cmd+S` (saves in place with subtle confirmation, does **not** close editor), `Ctrl/Cmd+F` (auto-focuses find bar, `Enter`/`Shift+Enter` steps matches across title & body, `Esc` closes find bar without closing editor).
5. Click empty space below short body text — confirm cursor focuses the body; click a link normally (places caret) vs `Ctrl/Cmd+Click` (opens link); test image carousel prev/next arrow buttons.
6. Open a checklist note: press `Tab`/`Shift+Tab` to indent/outdent, `Enter` to insert immediately below current item, `ArrowUp`/`ArrowDown` to move between rows, and drag the reorder handle immediately with mouse (moving parent + children together).
7. Press `Esc` with no dialog/search open — confirm editor closes and layout collapses back to **2-pane**.

### Scenario C — Notes Overview, Multi-Select & Search (US3)
1. Confirm **no stacked FABs** overlap note cards; create a note and a list via top toolbar / sidebar buttons (`+ New Note`, `+ New List`).
2. Hover a note card to reveal the selection checkbox; test `Ctrl/Cmd+Click` toggle, `Shift+Click` range select, `Ctrl/Cmd+A` select all, `Esc` to clear selection, and `Delete` to move to Deleted.
3. Right-click a note card — confirm themed context menu offers folder-appropriate actions (Pin, Color, Labels, Duplicate, Archive, Delete, Export).
4. Resize window wide (1440px+ / 2560px) — confirm Grid caps column density and List constrains cards to a centered max width (`840dp`).
5. Click a label in the sidebar — verify exact label filtering (not substring search). Open `Archived`, `Deleted`, `Unlabeled`, `Reminders` and confirm consistent View/Sort controls, image thumbnails, and bulk actions.
6. Press `Ctrl/Cmd+F` or `Ctrl/Cmd+K` in overview — verify search input auto-focuses, matches title/body/items/labels, and opens selected result on `Enter`.

### Scenario D — Settings, Sync & Dialogs (US4)
1. Open Settings — verify **two-pane layout** (categories on left, max-`720dp` scrollable pane on right).
2. Confirm zero Android-only rows (`Use dynamic colors`, `Disallow screenshots`, `Rate`) and zero unbuilt Backup/Auto-Backup rows appear.
3. Verify inline `Switch`es, inline segmented/dropdown controls (Theme, Notes View, Date/Time Format, Sync Interval), always-visible slider readouts, and keyboard typing inside unit-formatted steppers (e.g. `"5s"`).
4. Test local desktop utilities: change `Start view` and restart, open `View logs`, click `Send feedback`, verify real desktop version in `About`, and test `Reset settings` (with confirmation).
5. Open `Synchronization` — verify form stays within max width and `"Browse…"` / `"Choose…"` buttons sit inline beside path fields.
6. Open `Color Create` dialog and a `Text Input` dialog — confirm Color dialog renders as a centered bounded card (not edge-to-edge full screen) and text dialogs auto-focus and confirm on `Enter`.
