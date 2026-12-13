# Feature Specification: Cross-Platform User-Experience E2E Test Suite

**Feature Branch**: `006-cross-platform-e2e-tests`

**Created**: 2026-12-09

**Status**: Draft

**Input**: User description: "Evaluate the existing tests for both android, desktop, shared. I want proper E2E user-experience like tests, so that we can really ensure the app works stable on both android and desktop, with tests that are as close to user tests as possible, with actual use case scenarios being covered — all the recommended steps. Skip CI workflow changes for now"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Eliminate False-Confidence Tests & Enforce Real-User Verification Rules (Priority: P1)

As a product maintainer releasing NotallyX updates on Android and Desktop, I want every existing automated test to genuinely verify user-visible behavior and real application startup wiring—with zero tests that silently pass when features break or bypass the user interface—so that a green test run provides trustworthy release confidence.

**Why this priority**: Tests that pass even when sorting is broken, when an editor fails to close, when settings are mutated behind the scenes, or when a test mutates stored data as a fallback create dangerous false confidence. Cleaning and hardening the existing baseline must happen before expanding coverage.

**Independent Test**: Can be fully tested by executing the remediated test suites across Android, Desktop, and shared core modules, verifying that every remediated test fails when the corresponding user-facing behavior is intentionally broken and passes cleanly without cross-test state contamination.

**Acceptance Scenarios**:

1. **Given** an existing automated test verifying note sorting on either platform, **When** notes are sorted by title in ascending or descending order through the user interface, **Then** the test asserts the exact rendered order of note cards on screen rather than only counting cards.
2. **Given** an existing Desktop shortcut test verifying dismissing an open editor with the Escape key, **When** Escape is pressed while viewing a note in two-pane layout, **Then** the test confirms the editor pane actually closes rather than checking a permanently visible notes list.
3. **Given** an existing settings display test on Desktop or Android, **When** preferences such as display density, text size, retention period, or theme are tested, **Then** changes are made strictly through the Settings user interface (never by mutating internal preference stores mid-scenario) and verified visually on affected screens.
4. **Given** existing system-integration tests on Android (widgets, status-bar pinned notifications, scheduled trash retention, and startup wiring checks), **When** those tests run, **Then** they trigger and verify genuine user-facing flows without manual internal fallbacks that fabricate passing results.
5. **Given** dead, commented-out, empty, or tautological tests that execute no application behavior, **When** the baseline audit is applied, **Then** those dead tests are removed and every remaining test cleans up its own storage, preferences, and temporary files upon completion.

---

### User Story 2 - Durable Cross-Platform Storage, Upgrade & Export Integrity (Priority: P1)

As a user relying on NotallyX for irreplaceable personal notes on both Android and Desktop, I want shared data querying, text/checklist exporting, note repair/splitting, incremental storage upgrades, and bidirectional cross-platform storage compatibility to be verified identically on both Android and Desktop engines so that no data loss, silent corruption, or platform drift can occur.

**Why this priority**: Data durability and non-destructive storage are non-negotiable core guarantees. Catching query defects, export formatting bugs, or schema upgrade drift in the shared layer protects both Android and Desktop users simultaneously.

**Independent Test**: Can be fully tested by running the consolidated shared data verification suite against both Android and Desktop storage engines and verifying query filtering, export outputs, step-by-step schema upgrades across all historical versions, and bidirectional file readability.

**Acceptance Scenarios**:

1. **Given** notes and checklists with varied titles, bodies, checklist items, labels, and folders, **When** keyword search, label filtering (including labels whose names are substrings of other labels), unlabeled filtering, folder moves, and retention cutoff queries run on both platforms, **Then** identical and accurate result sets are returned on Android and Desktop.
2. **Given** rich-text notes with overlapping styles, special characters, hyperlinks, embedded images, and nested checklists, **When** notes are exported to HTML, plain text, Markdown, and structured JSON formats, **Then** all exported representations preserve formatting, escaping, checklist hierarchy, and content fidelity without truncation or loss.
3. **Given** a storage file created at any historical application version from the earliest supported schema through the current schema, **When** the storage is upgraded step by step on either Android or Desktop, **Then** all notes, timestamps, colors, labels, and attachments migrate intact using a single shared upgrade definition with zero platform divergence.
4. **Given** notes saved to a shared storage file on Desktop, **When** Android opens that same file (and vice versa when Android writes and Desktop opens it), **Then** both platforms read the exact updated notes without errors or missing writes.
5. **Given** oversized or partially corrupted notes during import or migration, **When** automated repair and note-splitting utilities execute on either platform, **Then** all readable content is preserved without crashing.

---

### User Story 3 - Core End-to-End User Journeys Across Both Android and Desktop (Priority: P1)

As a user taking notes every day on either my Android device or my Desktop computer, I want the complete core user journeys—creating/editing notes, rich-text formatting, checklists, search, labels, bulk organization, archive/trash recovery, and settings—to be verified end to end through the real app interface and across full application restarts so that daily workflows behave reliably on both platforms.

**Why this priority**: Core note-taking, organizing, searching, and configuring settings represent the primary everyday value of NotallyX. Verifying these identical real-user journeys on both Android and Desktop ensures genuine cross-platform stability.

**Independent Test**: Can be fully tested by launching the full application on Android and on Desktop with durable on-disk storage, executing each end-to-end journey exclusively through user actions, closing and relaunching the application, and verifying that both the rendered UI and persisted user data match expectations.

**Acceptance Scenarios**:

1. **Given** a fresh application launch on Android or Desktop, **When** a user creates a text note, enters title and multi-line body, pins it, changes its color, saves, reopens it, edits text, applies undo and redo, saves again, and restarts the application, **Then** the note remains pinned with the chosen color and final text both in the overview and when reopened.
2. **Given** an open text note on Android or Desktop, **When** a user applies bold, italic, strikethrough, and monospace formatting to selected text ranges, clears formatting from a subrange, inserts a hyperlink, saves, and restarts the application, **Then** all formatting spans and the hyperlink persist and display accurately upon reopening.
3. **Given** a new checklist on Android or Desktop, **When** a user adds items, indents and outdents child items, reorders items, toggles completion, runs Check All, Uncheck All, and Delete Checked, deletes a single item (including via Backspace on an empty item), converts between checklist and text note, and restarts the application, **Then** every intermediate visual state and the final converted/persisted state match user expectations.
4. **Given** notes and checklists distributed across Notes, Archive, Trash, and Labels, **When** a user searches globally by title, body, and checklist item text, switches search folder filters, opens a matching note, and uses in-note search to step forward and backward across matches, **Then** only matching items appear and match occurrence indicators update accurately.
5. **Given** the Labels section on Android or Desktop, **When** a user creates labels, renames a label, reorders labels, assigns labels to a note inside the editor, filters by label and by Unlabeled notes, and deletes a label, **Then** note cards reflect renamed/deleted labels immediately and filtered views display exact matching notes.
6. **Given** multiple notes in the overview on Android or Desktop, **When** a user enters multi-select mode to bulk pin, recolor, archive, and delete notes, restores an archived note to Notes, restores a trashed note back to Notes, and permanently empties remaining trash items, **Then** notes move accurately across folders and recovery actions preserve full note content.
7. **Given** the Settings screen opened from navigation on Android or Desktop, **When** a user changes theme, grid/list view, sort order, card line/item limits, overview text size, and date/time format strictly through Settings controls, returns to the notes overview, and restarts the application, **Then** the overview visibly updates to match every chosen setting (including exact card sort order, layout, truncation, typography, and formatted dates) and retains all preferences after restart.

---

### User Story 4 - Desktop-Specific End-to-End Experience Verification (Priority: P2)

As a Desktop user working with a resizable window, keyboard shortcuts, and multi-pane workflows, I want Desktop-specific behaviors—durable disk checkpointing on application exit, two-pane note switching and compact window resizing, keyboard navigation, and every navigation drawer destination—verified end to end so that the Desktop application feels dependable and responsive.

**Why this priority**: Desktop users rely on keyboard speed, multi-pane productivity, and safe file-backed shutdown behavior that do not apply identically on mobile phones.

**Independent Test**: Can be fully tested by launching the Desktop application against on-disk temporary storage, exercising multi-pane switching, window resizing, keyboard shortcuts, drawer routes, and application exit/restart cycles, and asserting live visual state and disk durability.

**Acceptance Scenarios**:

1. **Given** notes, checklists, labels, and settings edited in the Desktop application using on-disk storage, **When** the application closes cleanly and is relaunched from the same storage directory, **Then** all pending changes are flushed to disk and every note, formatting span, checklist item, label, and preference reappears identically.
2. **Given** the Desktop application in an expanded two-pane layout with multiple notes, **When** the user opens Note A, edits it, switches directly to Note B in the list pane, and resizes the window down to a compact single-pane width, **Then** Note A's edits are preserved, Note B displays cleanly, and the compact layout provides working back navigation.
3. **Given** the Desktop application focused on the main window, **When** the user presses the new-note shortcut, types content, presses the save shortcut, opens the note, presses Escape to close the editor, opens the navigation drawer, and presses Escape again, **Then** each shortcut performs its intended action and Escape visibly closes both the editor pane and the drawer.
4. **Given** the Desktop navigation drawer, **When** the user navigates to Notes, Search, Labels (including clicking a label to filter), Reminders, Archive, Trash, Settings, and Unlabeled views, **Then** every destination opens without error and displays accurate data.

---

### User Story 5 - Android-Specific End-to-End Experience Verification (Priority: P2)

As an Android user relying on deep system integrations, I want Android-specific workflows—internal note-to-note links, external Share-To intents and launcher shortcuts, password-protected backup and third-party imports through Settings UI, read-only viewing mode, adaptive tablet two-pane layout, and genuine widget/notification/reminder integrations—verified end to end so that mobile-specific features work reliably in real usage.

**Why this priority**: Android's rich ecosystem integrations (sharing from other apps, home-screen widgets, status-bar pinned notes, backup archives, and tablet layouts) are major differentiators that currently lack complete end-to-end verification.

**Independent Test**: Can be fully tested by executing each Android-specific scenario end to end through the application UI and system entry points, verifying user-visible outcomes and persisted state without shortcutting through internal state mutations.

**Acceptance Scenarios**:

1. **Given** two existing notes on Android, **When** the user inserts an internal link to Note B while editing Note A, saves, and taps the inserted link, **Then** the application navigates directly to Note B.
2. **Given** external content shared to NotallyX (plain text, URL, single attachment, or multiple attachments) or a launcher shortcut invocation, **When** NotallyX opens (both from cold start and while another note is already open), **Then** the editor opens pre-populated with the shared content without losing prior unsaved edits.
3. **Given** notes in NotallyX on Android, **When** the user configures a backup folder and backup password through Settings UI, exports a backup, clears app data, attempts restore with an incorrect password, and then restores with the correct password, **Then** the wrong password is rejected with clear feedback and the correct password restores all notes; likewise, importing Evernote, Quillpad, Google Keep, and plain-text files through the import UI creates accurate notes.
4. **Given** a note or checklist opened on Android, **When** the user toggles Read-Only / View mode, **Then** text cannot be accidentally edited while checklist items remain checkable according to user preferences.
5. **Given** notes pinned to the status bar, configured on home-screen widgets, or scheduled for automatic trash cleanup on Android, **When** the application launches, edits a widget-linked note in the editor, or runs scheduled trash cleanup, **Then** pinned notifications restore automatically on startup, widgets reflect editor updates without manual refresh shortcuts, and expired trashed notes are removed with their attachments.
6. **Given** NotallyX running on a wide/tablet screen layout on Android, **When** the user browses and opens notes, **Then** the list and detail panes display side by side and allow switching notes seamlessly.

---

### Edge Cases

- What happens when a user saves a completely empty note or cancels note creation? Empty notes MUST be discarded without cluttering the overview or leaving orphan entries.
- What happens when two tests run consecutively without full external process reset? Every test MUST leave storage, preferences, temporary files, and authentication overrides completely clean so execution order never affects outcomes.
- What happens when a user searches for special characters, whitespace-only queries, or a label name that is a substring of another label (e.g., "Work" vs "Homework")? Search and label filtering MUST return exact, non-false-positive matches on both platforms.
- What happens when a user triggers an asynchronous save (e.g., pressing Save/Back or closing the app immediately after typing)? Automated verification MUST synchronize deterministically on actual completion rather than fixed time delays, and user edits MUST not be lost.
- What happens when Desktop behavioral gaps conflict with Android user expectations during cross-platform E2E test authoring (for example, deleting a note from the Desktop editor permanently removing it instead of moving it to Trash, Archive's unarchive action unarchiving the first note instead of a selected note, or sort order not persisting across restarts)? Those product defects MUST be fixed so Desktop matches expected cross-platform user behavior (see FR-013).

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: All existing false-confidence tests across Android, Desktop, and shared UI suites MUST be remediated so they assert exact user-visible outcomes (including rendered sort order, editor/dialog dismissal, intermediate bulk states, and persisted state) rather than superficial counts or always-visible elements.
- **FR-002**: All UI end-to-end tests MUST interact exclusively through user-facing controls and inputs; tests MUST NOT mutate internal preference stores, application lock flags, or database records mid-workflow to simulate user actions (initial precondition seeding before launching a scenario is permitted).
- **FR-003**: Dead, commented-out, empty, and tautological tests that execute no real application behavior MUST be removed, and startup dependency-wiring checks MUST genuinely validate resolution of all application components on both Android and Desktop.
- **FR-004**: Both Android and Desktop E2E test harnesses MUST provide complete hermetic teardown after every test—closing open storage handles, clearing test storage and preferences, removing temporary files, and resetting any test doubles—and MUST use deterministic condition waiting instead of fixed sleep delays.
- **FR-005**: The Desktop E2E test harness MUST support durable on-disk storage and full application close-and-relaunch cycles so tests verify real disk persistence, storage flush on exit, and preference reload across restarts.
- **FR-006**: Shared data verification tests MUST execute identically against both Android and Desktop storage engines and cover note/label querying (keyword search, label exact matching, unlabeled filtering, folder moves, retention cutoffs), note repair and splitting, export formatting (HTML, plain text, Markdown, JSON), and backup import deduplication.
- **FR-007**: Storage schema upgrade definitions MUST be maintained from a single shared source across Android and Desktop, and step-by-step schema upgrades across all historical versions MUST be verified automatically on both platforms along with bidirectional Android-to-Desktop and Desktop-to-Android storage readability.
- **FR-008**: All seven core cross-platform user journeys—Note Lifecycle & Restart (J1), Rich-Text Formatting & Links (J2), Checklist Management & Hierarchy (J3), Global & In-Note Search (J4), Labels Organization (J5), Bulk Actions / Archive / Trash & Restore (J6), and Settings UI → Live Display → Restart (J7)—MUST have full end-to-end automated coverage on both Android and Desktop.
- **FR-009**: Desktop E2E coverage MUST verify durable exit checkpointing and cold restart (D1), adaptive two-pane note switching and compact window resizing (D2), keyboard shortcuts including Escape dismissing editors and drawers (D3), and all navigation drawer destinations including Search, Labels, Reminders, Archive, Trash, Settings, and Unlabeled (D4).
- **FR-010**: Android E2E coverage MUST verify internal note-to-note links (A1), external Share-To intents, deep-link switching, and launcher shortcuts (A2), Settings UI backup/password/clear-data/restore and multi-source imports (A3), Read-Only / View mode, adaptive two-pane layout, Undo recovery snackbars, and real startup pinned-notification, widget, and scheduled trash-cleanup integrations (A4).
- **FR-011**: All UI end-to-end tests MUST reference localized text resources or stable semantic identifiers rather than hardcoded English display text so tests remain resilient to localization and copy changes.
- **FR-012**: Continuous Integration (CI) workflow files MUST NOT be modified or added as part of this feature.
- **FR-013**: Product defects uncovered during cross-platform E2E and storage-upgrade verification—including Desktop behavioral divergences from Android (editor delete moving notes to Trash rather than permanent deletion, Archive unarchiving the user-selected note, sort order persisting across restarts, and accurate Reminders screen accessibility/navigation tagging) as well as the historical storage-upgrade timestamp default defect—MUST be fixed as part of this feature so E2E tests assert unified, user-expected behavior across both Android and Desktop.

### Key Entities *(include if feature involves data)*

- **User Journey Suite**: A complete, independent end-to-end user scenario representing a realistic multi-step task from app entry through user interactions, visual verification, storage persistence, and (where applicable) application restart.
- **Cross-Platform Parity Journey**: A User Journey Suite that defines identical user-visible expectations executed independently on both Android and Desktop applications.
- **Durable Test Session**: An isolated execution environment backed by temporary on-disk storage and preferences that supports closing and relaunching the application within a single test scenario and fully cleans itself up on completion.
- **Shared Storage Contract**: The set of query, export, repair, upgrade, and cross-platform readability invariants verified identically against both Android and Desktop storage engines.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of the 7 core cross-platform user journeys (J1–J7) pass end-to-end through the real application interface on both Android and Desktop, including surviving a full application restart where persistence applies.
- **SC-002**: 100% of identified false-confidence, tautological, and UI-bypassing tests are either remediated to verify real user behavior or removed, with zero remaining mid-scenario internal state mutations or bogus pass-through fallbacks.
- **SC-003**: 100% of Desktop navigation destinations (Notes, Search, Labels, Reminders, Archive, Trash, Settings, Unlabeled) and 100% of Android primary user workflows (including Search, Rich-Text, Undo/Redo, Pinning, Bulk Actions, Internal Links, Share-To, Read-Only, Adaptive Two-Pane, and Backup/Import) have active end-to-end test coverage.
- **SC-004**: 100% of historical storage schema versions (from earliest supported version through current) are verified step-by-step on both Android and Desktop storage engines, and bidirectional Android↔Desktop storage readability passes in both directions.
- **SC-005**: Running the full local test suites for shared, presentation, Desktop, and Android modules executes deterministically with zero cross-test order dependencies (verified by passing consecutively without residual state leaks).
- **SC-006**: Zero changes are introduced to automated CI pipeline workflow definitions.

## Assumptions

- **CI Exclusion**: Adding or modifying Continuous Integration (CI) pipeline configurations is explicitly out of scope for this specification per user request and will be handled in a separate effort.
- **Sunset Database Encryption**: Legacy database-encryption tests that are currently disabled due to the sunset database-encryption feature flag remain excluded; biometric app-access locking remains in scope for Android.
- **Desktop Feature Boundaries**: Capabilities that are intentionally Android-only (such as home-screen widgets, status-bar pinned notifications, biometric hardware lock, and Android Share-To intents) are scoped to Android E2E journeys, while shared capabilities (notes, checklists, rich text, search, labels, archive, trash, settings, reminders view, storage durability) apply to both platforms.
- **Local Verification Availability**: Desktop and shared tests run locally on any developer workstation; Android on-device end-to-end journeys are designed to run on standard Android emulators or devices (and any headless execution strategy will be decided during technical planning).
