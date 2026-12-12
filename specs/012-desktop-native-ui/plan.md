# Implementation Plan: Desktop-Native UI & Platform Layout Separation

**Branch**: `012-desktop-native-ui` | **Date**: 2026-12-12 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/012-desktop-native-ui/spec.md`

## Summary

Transform NotallyX’s Desktop UI from a stretched mobile port into a first-class desktop experience across the **App Shell** (persistent collapsible sidebar with labels, native `MenuBar`, persisted window geometry, resizable 2→3 pane `ListDetailScene`, native OS file dialogs, layered `Escape` handling), **Notes Overview** (toolbar/sidebar creation actions replacing overlapping FABs, hover checkboxes, right-click context menus, `Ctrl`/`Shift`-click & `Ctrl+A` multi-select across all folders, bounded wide-screen layouts, unified keyboard search, exact label filtering), **Note & Checklist Editors** (docked top toolbar + formatting row replacing mobile bottom bar, anchored popovers replacing `ModalBottomSheet`s, full keyboard shortcuts + coalesced `ChangeHistory` undo/redo, `Tab`/`Shift+Tab` + immediate mouse handle drag for checklists, centered reading width), and **Settings / Dialogs** (two-pane categorized layout, capability-based hiding of Android-only & unbuilt backup rows, working local desktop utilities, inline controls, bounded modal dialogs).

To maximize composable reuse without polluting Android views with desktop-only code, the architecture introduces a **3-tier KMP separation** in `:composeApp` and `:desktopApp`: (1) thin `expect`/`actual` ergonomic primitives (zero-overhead Android no-ops), (2) shared stateless content blocks rendered inside platform-specific layout shells (`androidMain` vs `desktopMain`/`desktopApp`), and (3) capability-driven visibility + shared `commonMain` state logic (`ChangeHistory` and `ListItemCollectionExtensions`).

## Technical Context

**Language/Version**: Kotlin 2.4.20 (JVM Target 17), Gradle Kotlin DSL, AGP 9.4.1
**Primary Dependencies**: Compose Multiplatform 1.12.2 (`compose.desktop.currentOs`, `compose.components.resources`), Material 3 (`androidx.compose.material3` via Compose BOM 2026.09.00 on Android, `org.jetbrains.compose.material3:material3-desktop:1.9.0` on Desktop), Jetpack Navigation 3 (`1.2.0`), Koin `4.2.2` (+ Koin Compiler Plugin `1.2.1`), Room 3 (`3.0.3`), Coil 3 (`3.6.3`), `kotlinx.serialization-json` (`1.11.0`)
**Storage**: Room 3 SQLite (`NotallyDatabase`, no schema migration required), `DesktopPreferencesStore` (`desktop_preferences.json`), new `DesktopWindowStateStore` (`desktop_window_state.json`) via `PathProvider.getPreferencesDirectory()`, rotating desktop log file in `PathProvider.getLogsDirectory()`
**Testing**: JUnit 4 + AssertJ + `kotlinx-coroutines-test`, Compose Desktop UI Test (`org.jetbrains.compose.ui:ui-test-junit4:1.12.2` via `DesktopComposeUiTestBase`), Android host Robolectric tests, Roborazzi (`1.76.0`) visual regression verification (`verifyRoborazziDebug`)
**Target Platform**: Desktop JVM (Linux x64, macOS arm64/x64, Windows x64) + Android (Min SDK 24, Compile/Target SDK 37) with zero Android regression
**Project Type**: Multiplatform Desktop + Mobile (Android) note-taking application (`:shared`, `:composeApp`, `:app`, `:desktopApp`, `:test-lib`)
**Performance Goals**: 60fps desktop scrolling/resizing, non-blocking search & disk I/O (`Dispatchers.IO` / `Dispatchers.Default`), bounded undo history (`maxSize = 500` deltas instead of unbounded full-text snapshots), debounced window state persistence (`300ms`)
**Constraints**: Offline-first (zero telemetry/network requests), zero Room schema changes, zero Android UI regressions (must pass `verifyRoborazziDebug` & Android tests untouched), zero new native JNI packaging dependencies (AWT/JVM native dialogs only), 100% localized strings in Compose Multiplatform `Res.string.*`
**Scale/Scope**: 4 primary desktop surfaces (App Shell, 7 Overview Folders, Note & List Editors, Settings + Sync + Dialogs) across ~150 Compose files in `:composeApp` and `:desktopApp`

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Pre-Design Status | Post-Design Status | Verification Notes |
|---|---|---|---|
| **I. Compose-First UI & Zero XML** | PASS | PASS | 100% Jetpack Compose / Compose Multiplatform + Material 3; zero XML layouts introduced; all hardcoded English strings migrated to `composeResources/values/strings.xml` (`Res.string.*`); previews added for new desktop & shared composables. |
| **II. Feature-First MVI & 4-File Quad** | PASS | PASS | Preserves Android's 4-File MVI quads untouched; consolidates shared UI models (`SettingsCapabilities`, `ContextualActionItem`, `DesktopSelectionState`) with unidirectional state down / actions up; eliminates transient `remember` callback closures where touched. |
| **III. Data Integrity & Non-Destructive Storage** | PASS | PASS | Zero Room schema changes; `DesktopAppLifecycle.checkpoint(database)` preserved on shutdown/closing; fixes desktop `Deleted` folder permanent deletion to clean up attachment files safely after DB removal; `Clear data` executes WAL checkpoint and confirmation dialog before clearing. |
| **IV. Privacy-First & Offline-First Security** | PASS | PASS | Zero telemetry or unrequested network calls; desktop window geometry stored locally in OS standard app data directory via `PathProvider.getPreferencesDirectory()`. |
| **V. Strict Thread & Concurrency Discipline** | PASS | PASS | All DB queries, search filtering, attachment file cleanup, log file writes, and `DesktopWindowStateStore` JSON writes execute off main thread on `Dispatchers.IO` / `Dispatchers.Default`; AWT native file dialogs bridge cleanly off Compose UI thread. |
| **VI. Comprehensive Multi-Layer Testing** | PASS | PASS | Adds unit tests for `DesktopSelectionState`, `DesktopWindowStateStore`, `ChangeHistory` coalescing, `SettingsCapabilities`, and `PlatformShortcutFormatter`; expands `:desktopApp:desktopTest` UI workflow tests for sidebar, split pane, shortcuts, popovers, multi-select, and two-pane settings; preserves `:app:testDebugUnitTest` and `:app:verifyRoborazziDebug` zero-regression gates. |
| **VII. Code Health, Formatting & Idiomatic Kotlin** | PASS | PASS | Enforced via `./gradlew ktfmtFormat` / `ktfmtCheck`; targeted exception handling (no silent generic `catch (_: Exception) {}` in new code); Koin 4.x DI wiring preserved. |

**Gate Evaluation**: **ALL 7 GATES PASS** (both pre-design and post-design). Zero violations requiring complexity waivers.

## Project Structure

### Documentation (this feature)

```text
specs/012-desktop-native-ui/
├── plan.md                                  # This file (/speckit-plan output)
├── research.md                              # Phase 0 design decisions & rationale
├── data-model.md                            # Phase 1 state & persistence models
├── quickstart.md                            # Phase 1 automated & manual validation guide
├── checklists/
│   └── requirements.md                      # Spec quality checklist (16/16 passing)
├── contracts/
│   ├── platform-ui-primitives.md            # Tier 1 expect/actual ergonomic primitives
│   └── screen-layout-seams.md               # Tier 2 shared content blocks & platform shells
└── tasks.md                                 # Phase 2 output (/speckit-tasks - NOT created here)
```

### Source Code (repository root)

```text
shared/
└── src/
    └── desktopMain/kotlin/com/philkes/notallyx/core/platform/
        └── DesktopLogger.kt                         # Rotating file logging to PathProvider.getLogsDirectory()

composeApp/
└── src/
    ├── commonMain/
    │   ├── composeResources/values/
    │   │   └── strings.xml                          # Migrated hardcoded strings + new desktop labels/tooltips
    │   └── kotlin/com/philkes/notallyx/
    │       ├── core/ui/
    │       │   ├── components/
    │       │   │   └── BaseNoteCard.kt              # Hover checkbox hook, PlatformContextMenu, localized labels
    │       │   ├── dialog/
    │       │   │   ├── FullScreenDialog.kt          # Delegates to PlatformModalSheetDialog
    │       │   │   ├── TextInputDialog.kt           # Auto-focus, Enter submit, password toggle, localized defaults
    │       │   │   ├── ConfirmDialog.kt             # Localized defaults
    │       │   │   └── ListDialog.kt                # Bounded height + PlatformVerticalScrollContainer
    │       │   └── platform/                        # TIER 1: expect declarations
    │       │       ├── ContextualActionItem.kt
    │       │       ├── PlatformScrollbars.kt
    │       │       ├── PlatformHoverAndTooltips.kt
    │       │       ├── PlatformMenus.kt
    │       │       ├── PlatformModalSheetDialog.kt
    │       │       ├── PlatformInteractions.kt
    │       │       └── PlatformLayoutDefaults.kt
    │       ├── feature/
    │       │   ├── editor/
    │       │   │   ├── history/                     # Moved from androidMain (pure KMP ChangeHistory + deltas)
    │       │   │   └── screens/                     # TIER 2: shared editor content blocks + expect EditScreenScaffold
    │       │   │       ├── EditScreen.kt
    │       │   │       ├── EditScreenScaffold.kt    # expect declaration
    │       │   │       ├── EditNoteScreen.kt
    │       │   │       ├── EditListScreen.kt
    │       │   │       ├── ChecklistItemRow.kt      # Tab/Shift+Tab, ArrowUp/Down, platformDragHandle
    │       │   │       ├── SearchTopAppBar.kt       # Auto-focus, Enter/Shift+Enter, clear button, Esc
    │       │   │       ├── InNoteSearch.kt          # Theme-aware light/dark highlights
    │       │   │       └── EditorDialogs.kt         # Scrollable SelectLabels dialog
    │       │   ├── labels/
    │       │   │   └── LabelsScreen.kt              # Scrollbar, Enter create, platformDragHandle, context menu
    │       │   ├── main/routes/
    │       │   │   └── NotesGridScreen.kt           # Scroll states + scrollbars, bounded columns/width, hover/multi-select hooks
    │       │   ├── settings/
    │       │   │   ├── SettingsModel.kt             # SettingsCapabilities + SettingsCategory
    │       │   │   ├── SettingsScreen.kt            # Orchestrates shared sections via expect SettingsLayout
    │       │   │   ├── SettingsLayout.kt            # expect SettingsLayout + PlatformPreferenceControls
    │       │   │   ├── sections/                    # Shared category section composables
    │       │   │   ├── SeekBarPreferenceRow.kt      # Always-visible numeric readout on desktop
    │       │   │   └── StepperPreferenceRow.kt      # Fixed unit-formatted numeric editing
    │       │   └── sync/
    │       │       └── SyncSettingsScreen.kt        # Bounded width, scrollbar, inline Browse buttons
    │       └── navigation/
    │           └── ListDetailScene.kt               # Resizable divider hook + subtle desktop transitions
    ├── androidMain/kotlin/com/philkes/notallyx/
    │   ├── core/ui/platform/                        # TIER 1: zero-overhead Android actuals
    │   │   ├── PlatformScrollbars.android.kt
    │   │   ├── PlatformHoverAndTooltips.android.kt
    │   │   ├── PlatformMenus.android.kt
    │   │   ├── PlatformModalSheetDialog.android.kt
    │   │   ├── PlatformInteractions.android.kt
    │   │   └── PlatformLayoutDefaults.android.kt
    │   └── feature/
    │       ├── editor/screens/
    │       │   └── EditScreenScaffold.android.kt    # Preserves exact mobile bottom-bar & IME layout
    │       └── settings/
    │           └── SettingsLayout.android.kt        # Preserves exact single-column + dialog-row layout
    ├── desktopMain/kotlin/com/philkes/notallyx/
    │   ├── core/ui/platform/                        # TIER 1: Desktop-native actuals
    │   │   ├── DesktopFilePicker.kt                 # Native OS FileDialog + parent window + MIME filters
    │   │   ├── PlatformScrollbars.desktop.kt        # VerticalScrollbar/HorizontalScrollbar + staggered grid adapter
    │   │   ├── PlatformHoverAndTooltips.desktop.kt  # pointerHoverIcon + TooltipBox with shortcut hints
    │   │   ├── PlatformMenus.desktop.kt             # Anchored Material 3 DropdownMenu + right-click context menu
    │   │   ├── PlatformModalSheetDialog.desktop.kt  # Centered bounded modal dialog card
    │   │   ├── PlatformInteractions.desktop.kt      # Immediate handle drag + Ctrl/Shift pointer modifiers
    │   │   └── PlatformLayoutDefaults.desktop.kt    # Desktop max widths, column caps, macOS/Win/Linux shortcut labels
    │   └── feature/
    │       ├── editor/
    │       │   ├── DesktopEditNoteRoute.kt          # Relocated from commonMain + ChangeHistory + full shortcuts
    │       │   ├── DesktopEditListRoute.kt          # Relocated from commonMain + ListItemCollectionExtensions + ChangeHistory
    │       │   └── screens/
    │       │       └── EditScreenScaffold.desktop.kt # Unified top toolbar + docked formatting row + floating find bar
    │       ├── main/routes/                         # Relocated desktop routes + shared DesktopNotesFolderChrome
    │       │   ├── DesktopNotesFolderChrome.kt      # Toolbar + creation buttons (no FABs) + unified search + bulk bar
    │       │   ├── DesktopSelectionState.kt         # Ctrl/Shift/All selection logic
    │       │   ├── DesktopNotesRoute.kt
    │       │   ├── DesktopDisplayLabelRoute.kt      # Exact getByLabel filtering
    │       │   ├── DesktopSearchRoute.kt
    │       │   ├── DesktopArchivedRoute.kt
    │       │   ├── DesktopDeletedRoute.kt           # Cleans up attachment files on permanent delete
    │       │   ├── DesktopUnlabeledRoute.kt
    │       │   ├── DesktopLabelsRoute.kt
    │       │   └── DesktopRemindersRoute.kt         # Fixes list/grid reminder schedule display
    │       └── settings/
    │           ├── DesktopSettingsRoute.kt          # Capability-filtered + wired local utilities + appVersion
    │           └── SettingsLayout.desktop.kt        # Two-pane categorized layout + inline Switch/Dropdown/Segmented controls
    └── desktopTest/kotlin/com/philkes/notallyx/     # Unit tests for ChangeHistory, DesktopSelectionState, shortcuts, etc.

desktopApp/
└── src/
    ├── desktopMain/kotlin/com/philkes/notallyx/desktop/
    │   ├── Main.kt                                  # Window state restore, native MenuBar, parent window registration, single Theme
    │   ├── DesktopWindowState.kt                    # Serializable state + multi-monitor bounds validation + store
    │   ├── DesktopCommandBus.kt                     # MenuBar ↔ active screen command dispatch
    │   ├── DesktopSidebar.kt                        # Persistent collapsible sidebar with inline labels & quick create
    │   ├── DesktopNavDisplay.kt                     # DesktopShell + resizable 2→3 pane ListDetailScene + layered Escape
    │   └── DesktopPreferencesStore.kt               # Supports startView + resetToDefaults()
    └── desktopTest/kotlin/com/philkes/notallyx/desktop/
        └── test/
            ├── DesktopComposeUiTestBase.kt          # Supports both persistent sidebar & narrow drawer navigation
            ├── DesktopShellAndShortcutsTest.kt      # New: sidebar collapse, narrow fallback, layered Escape, split drag
            ├── DesktopEditorErgonomicsTest.kt       # New: top toolbar, popovers, Ctrl+Z/Y/F/S, Tab/Shift+Tab, handle drag
            ├── DesktopMultiSelectAndContextMenuTest.kt # New: hover checkbox, Ctrl/Shift/A select, right-click menu, exact label
            └── DesktopSettingsAndDialogsTest.kt     # New: two-pane settings, zero dead rows, inline controls, bounded dialogs
```

**Structure Decision**: Retain the existing 5-module KMP workspace (`:shared`, `:composeApp`, `:app`, `:desktopApp`, `:test-lib`) with zero new Gradle modules. Place all cross-platform UI primitives and shared screen building blocks in `:composeApp/src/commonMain`, thin platform actuals and platform layout shells in `:composeApp/src/androidMain` and `:composeApp/src/desktopMain`, and window-level desktop shell/persistence/menu integration in `:desktopApp/src/desktopMain`. This cleanly separates Android and Desktop layout code while keeping ~85–90% of presentation components shared.

## Complexity Tracking

> No Constitution Check violations occurred; no waivers required.
