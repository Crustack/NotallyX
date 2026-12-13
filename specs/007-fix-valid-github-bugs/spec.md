# Feature Specification: Remediation of All 18 Valid & Partially-Valid GitHub Bug Issues

**Feature Branch**: `007-fix-valid-github-bugs`

**Created**: 2026-12-09

**Status**: Draft

**Input**: User description: "for the still valid issues" — clarified to include **all 18 non-obsolete GitHub bug issues** from the latest 20 open bug reports (`#1154`, `#1157`, `#1162`, `#1163`, `#1168`, `#1169`, `#1170`, `#1171`, `#1172`, `#1173`, `#1174`, `#1179`, `#1181`, `#1183`, `#1189`, `#1190`, `#1192`, `#1194`), with full readable PDF export on Desktop (`#1168`) and import-only alphabetical label ordering (`#1189`).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Reliable Auto-Backup & Manual Backup with Cloud and External Folders (Priority: P1)

As a NotallyX user backing up my notes automatically or manually to a chosen folder (including cloud-synced storage providers such as Google Drive, Nextcloud, WebDAV, or Syncthing), I want backups to overwrite cleanly without storage seek errors, handle temporary offline/cloud-download and delayed read-back verification issues gracefully, and never display false "Auto Backup failed" error alerts when the operating system simply cancels or reschedules a background backup task.

*(Addresses GitHub issues `#1190`, `#1181`, `#1189`, `#1179`, `#1172`, `#1171`, `#1154`.)*

**Why this priority**: Backups are the primary safety net against personal note loss. Seven of the eighteen valid reports are backup failures that block cloud backups, misreport delayed cloud sync verification as corrupted writes, or flood users with false failure notifications.

**Independent Test**: Can be fully tested by triggering manual and automatic backups against both local folders and simulated non-seekable/delayed/offline cloud storage providers, cancelling an active background backup mid-run, and overwriting a larger archive with a smaller archive—verifying valid restorable archives, zero false failure notifications on system cancellation, preserved diagnostic details on real verification failures, and graceful recovery when remote files cannot be immediately read back or downloaded.

**Acceptance Scenarios**:

1. **Given** a user has configured a backup folder backed by a cloud or virtual storage provider whose write stream does not support random-access seeking, **When** a manual or automatic backup creates or overwrites the backup archive, **Then** the backup succeeds completely with valid archive contents and no seek error.
2. **Given** an existing backup archive is overwritten with a smaller backup archive on seekable local or external storage, **When** the overwrite completes, **Then** no trailing stale bytes from the previous archive remain and the resulting archive restores cleanly.
3. **Given** an automatic background backup is running on Android, **When** the operating system preempts, stops, or reschedules the background task (for example due to battery optimization, changed constraints, or updated backup settings), **Then** any partially written temporary or destination archive is cleaned up quietly and **no** "Auto Backup failed" error notification is shown to the user.
4. **Given** a backup archive has just been written to a cloud-synced or slow storage provider, **When** immediate read-back verification encounters transient provider latency or read-back rejection, **Then** the system retries verification after brief delays, preserves the underlying error reason in diagnostics if verification truly fails, explicitly fails if the destination cannot be opened for writing, and falls back to verifying written output integrity when the provider does not support immediate read-back of newly written files.
5. **Given** automatic backup on save points to an existing backup archive on a cloud storage provider, **When** the remote archive is temporarily offline or fails to download while opening it for reading, **Then** the app handles the unavailable remote file gracefully (falling back to writing a fresh full backup when writable, or surfacing a clear transient/offline notice rather than a crash or "Report Bug" prompt).

---

### User Story 2 - Bounded Cache Storage & Automatic Cleanup of Temporary Files (Priority: P1)

As a NotallyX user editing notes with automatic backup on save, importing backups, or exporting notes, I want the application's cache size to stay tightly bounded—never ballooning to gigabytes even after repeated note edits, failed imports, PDF exports, or abrupt app termination mid-backup.

*(Addresses GitHub issue `#1162`.)*

**Why this priority**: Unbounded cache growth up to 8 GB on devices with only a few megabytes of notes exhausts device storage, degrades phone performance, and causes users to uninstall the app.

**Independent Test**: Can be fully tested by placing orphaned backup/export/import temporary files in cache before launching the app, running repeated rapid note-exit backup cycles, forcing an import failure (e.g., wrong password or corrupt archive), and running PDF exports—verifying cache size stays bounded and all orphaned temporary artifacts are automatically cleaned up.

**Acceptance Scenarios**:

1. **Given** orphaned temporary backup, export, or import files remain in application cache from a previous abrupt termination or crash, **When** NotallyX starts up, **Then** those stale temporary files and staging directories are automatically swept without interfering with any active backup or export operation.
2. **Given** automatic backup on save is enabled and a user edits and exits notes repeatedly, **When** rapid consecutive note exits trigger backup-on-save requests, **Then** pending backup work is coalesced rather than stacking unbounded duplicate staging directories, and backup staging avoids redundant full-directory duplication on disk.
3. **Given** a user attempts to import a backup archive and the import fails (such as due to an incorrect password or malformed archive), **When** the failure is handled, **Then** all temporary extracted import files and copied archives are removed immediately.
4. **Given** a user exports a note to PDF (whether the export succeeds or fails), **When** the export finishes, **Then** its temporary rendering file is deleted immediately rather than remaining in cache indefinitely.

---

### User Story 3 - Reliable Home Screen Widget Placement & Lock Privacy (Priority: P1)

As an Android user, I want to add a NotallyX note or checklist widget to my home screen from any system or third-party launcher (including OEM launchers such as OPPO ColorOS across all supported Android versions) without encountering "Failed to read the app data" errors, and I want widget setup to respect my app lock so private notes cannot be browsed by unauthorized users.

*(Addresses GitHub issue `#1170`.)*

**Why this priority**: Home screen widgets are completely unusable on affected launchers, failing immediately at placement time with an unrecoverable launcher error. Bypassing app lock during widget setup is also a direct privacy flaw.

**Independent Test**: Can be fully tested by placing a NotallyX widget from an external home screen launcher on Android, verifying that the note-picker opens cleanly, verifying that authentication is required when app lock is enabled, choosing a note, and confirming the widget immediately displays the selected note's content.

**Acceptance Scenarios**:

1. **Given** NotallyX is installed with at least one note on any supported Android device and launcher, **When** the user adds a NotallyX widget from the home screen launcher, **Then** the launcher successfully opens the NotallyX widget configuration screen with zero permission-denied or "Failed to read the app data" errors.
2. **Given** app lock is enabled in NotallyX, **When** someone adds or reconfigures a NotallyX widget from the home screen, **Then** the user must authenticate before viewing or selecting from their list of notes.
3. **Given** the user selects a note or checklist in the widget configuration screen, **When** the configuration completes, **Then** the selected note association is fully persisted and widget refresh completes before the configuration screen closes, so the home screen widget immediately displays that note's content (without flashing an empty "Select note" state or crashing if storage initialization fails).
4. **Given** the widget configuration screen is opened without a valid widget identifier, **When** the screen launches, **Then** it exits cleanly without saving an orphaned widget entry.

---

### User Story 4 - Readable Single & Batch PDF Note Exports on Android and Desktop (Priority: P1)

As a NotallyX user exporting notes or checklists to PDF format on either Android or Desktop to share, print, or archive outside the app, I want every exported PDF—whether exported individually or in a multi-note batch—to be a complete, readable PDF file that opens cleanly in external PDF viewers, with clear error feedback and zero leftover empty files if export fails.

*(Addresses GitHub issue `#1168`.)*

**Why this priority**: Exporting notes to unreadable or 0-byte PDF files breaks a primary portability workflow on both platforms and misleads users into thinking their export succeeded.

**Independent Test**: Can be fully tested on both Android and Desktop by exporting a single text note, a single checklist, and (on Android) a multi-note selection to PDF, validating standard PDF structure and non-zero size, opening produced files in external PDF viewers, and verifying error notification and cleanup when destination writing fails.

**Acceptance Scenarios**:

1. **Given** a text note or checklist with formatting, links, or multiple lines on Android, **When** the user exports that note to PDF, **Then** all output handles are completely flushed and closed before completion, the resulting file is validated as a non-empty readable PDF, and it opens cleanly in external PDF viewers.
2. **Given** multiple notes are selected in the notes overview, **When** the user exports all selected notes to PDF as a batch into a destination folder, **Then** each note is exported to its own valid, readable PDF file without concurrent exports overwriting or corrupting one another.
3. **Given** a text note or checklist on Desktop, **When** the user exports that note to PDF, **Then** Desktop generates and writes a complete, standards-compliant, non-empty PDF file preserving the note's title, body text or checklist items, and formatting that opens cleanly in external PDF viewers.
4. **Given** a PDF export fails for any reason on Android or Desktop (such as inaccessible destination storage or rendering failure), **When** the failure occurs, **Then** the app removes any 0-byte placeholder file where permitted, cleans up temporary files, and displays a clear error message to the user.

---

### User Story 5 - Safe Reminder Editing Without Creating Spurious Empty Notes (Priority: P1)

As a NotallyX user managing reminders on my notes, I want opening or editing a reminder from inside an existing note or checklist to always modify that exact note—never silently creating an unwanted empty note and attaching the new reminder to it.

*(Addresses GitHub issue `#1173`.)*

**Why this priority**: Creating ghost empty notes and silently misassigning reminders causes users to miss important reminders and clutters their note library with unexpected blank notes.

**Independent Test**: Can be fully tested by opening an existing note (including under simulated slow storage loading), tapping the Reminders control immediately upon opening, and also testing what happens if an existing note identifier cannot be found—verifying that reminders always attach to the existing note and no unintended empty note is ever created.

**Acceptance Scenarios**:

1. **Given** a user opens an existing note or checklist, **When** the user taps the Reminders action immediately after opening (even before initial note loading finishes), **Then** the editor waits for loading to complete (or keeps toolbar actions unavailable while loading) and opens reminders for that existing note's identity—never creating a new empty note.
2. **Given** a user opens an existing note whose record cannot be retrieved due to a missing note or transient storage unavailability, **When** loading fails, **Then** the app informs the user and exits the editor safely instead of silently creating a brand-new empty note in its place.
3. **Given** a user modifies the date and time of an existing reminder on an existing note, **When** the user confirms the change, **Then** the updated reminder is saved on the existing note and total note count remains unchanged.

---

### User Story 6 - Unobstructed Note & Checklist Scrolling (Priority: P1)

As a NotallyX user reading or editing long text notes and long checklists, I want to scroll cleanly all the way to the very last line of text, the "Add Item" control, and all checked items without the bottom toolbar, system navigation bar, or on-screen keyboard cutting off content.

*(Addresses GitHub issue `#1194`.)*

**Why this priority**: Content being clipped at the bottom of long notes or checklists makes editing and reviewing long personal notes frustrating and blocks access to checked checklist items and the "Add Item" button.

**Independent Test**: Can be fully tested on Android (including devices with edge-to-edge system navigation bars and open on-screen keyboards) and Desktop by opening a 50+ line text note and a 40+ item checklist containing both unchecked and checked items, scrolling to the bottom while viewing and while editing, and verifying the final text line, "Add Item" button, and final checked item remain completely visible and unobstructed.

**Acceptance Scenarios**:

1. **Given** a long text note (30+ lines) opened for viewing or editing on an Android device with system navigation bars, **When** the user scrolls to the bottom with the on-screen keyboard closed and with the keyboard open, **Then** the bottom editor toolbar sits cleanly above the system navigation bar and above the keyboard, and the final line of text is fully visible and reachable without requiring the user to toggle formatting tools.
2. **Given** a checklist with enough unchecked items to exceed the screen height plus additional checked items below them, **When** the user scrolls down through the checklist on Android or Desktop, **Then** unchecked items, the "Add Item" control, and all checked items scroll smoothly together as a single continuous list so "Add Item" and every checked item remain fully reachable.

---

### User Story 7 - Safe Settings Upgrade Migration & Resilient Settings Import/Export (Priority: P1)

As a NotallyX user upgrading from an older version or restoring my exported settings file on Android or Desktop, I want settings upgrades and imports to never crash the application—even if legacy settings contain whole-number values for decimal text sizes, null fields, unknown options, or out-of-range numbers—and I want Desktop users to be able to export and import settings just like Android users.

*(Addresses GitHub issue `#1169`.)*

**Why this priority**: A failed settings migration or import previously forced users into a permanent startup crash loop requiring full app reinstallation.

**Independent Test**: Can be fully tested by upgrading from legacy preferences containing integer-stored text sizes (`16`), importing settings files containing whole-number text sizes (`16`), `null` entries, unrecognized option values, out-of-range typography/line limits, and previously saved backup folder paths, and exercising settings export/import end to end on both Android and Desktop.

**Acceptance Scenarios**:

1. **Given** a user upgrades from an older Android release whose stored settings already contain whole-number values (e.g., `16`) where decimal settings (such as editor or overview text size) are expected, **When** NotallyX launches and migrates settings on startup, **Then** the values are safely converted to valid numeric preferences and the app starts normally without crashing.
2. **Given** a settings export file containing whole-number values for decimal settings (e.g., `16`), `null` fields, unrecognized option values, or out-of-range numeric values (such as `0` or negative text sizes/line limits), **When** the user imports that file, **Then** valid settings are imported, `null` or unrecognized individual keys are skipped safely instead of aborting the whole import, numeric values are clamped to safe display bounds, and the app remains stable after restart.
3. **Given** a user imports settings on a fresh Android installation where the imported settings reference an external backup folder that has not yet been re-authorized on the device, **When** the import finishes and the app restarts, **Then** the app does not immediately trigger failing backups against an unauthorized folder and prompts the user to re-select or re-authorize the backup folder.
4. **Given** a user opens Settings on Desktop, **When** the user exports settings to a file and later imports that settings file, **Then** Desktop writes a valid settings file on export and restores the saved preferences on import consistently with Android.

---

### User Story 8 - Dependable Audio Recording When External Cache Is Unavailable (Priority: P2)

As an Android user capturing voice memos inside my notes, I want audio recording to start reliably even when shared/external cache storage is unavailable or read-only, to clean up temporary recordings properly on discard, and to report an honest error if recording initialization cannot proceed.

*(Addresses GitHub issue `#1192`.)*

**Why this priority**: When external cache storage is unavailable, audio recording silently pretends to record while capturing zero audio, causing users to lose spoken notes they believe were saved.

**Independent Test**: Can be fully tested by recording, saving, and discarding an audio note when external cache storage is unavailable, verifying the recording succeeds using private internal cache storage, discarded temp files are deleted from that same location, and forced recorder initialization failures display an error rather than an active "Recording" indicator.

**Acceptance Scenarios**:

1. **Given** an Android device where external cache storage is unavailable or read-only, **When** the user starts recording an audio attachment in a note, **Then** the app writes its temporary recording into private internal cache storage, records audio normally, and attaches the completed audio file to the note upon saving.
2. **Given** a user records audio and taps Discard instead of Save, **When** the recording is discarded, **Then** the temporary audio file is removed from the exact storage location where it was created, leaving no orphaned temporary audio file.
3. **Given** audio recorder initialization fails due to hardware, permission, or storage failure, **When** the user attempts to start recording, **Then** the app does not enter an active "Recording" state and notifies the user that recording could not start.

---

### User Story 9 - Reliable In-Note Search Navigation & Highlighting (Priority: P2)

As a NotallyX user searching inside a long checklist or text note on Android or Desktop, I want the Next and Previous search navigation arrows to always scroll the matching item into view—even when only a single match exists—and I want checklist search to accurately find, highlight, and scroll to matches across both unchecked and checked items.

*(Addresses GitHub issue `#1183`.)*

**Why this priority**: In-note search is essential for long checklists and reference notes. Failing to scroll to a single match or missing checked items forces users to hunt manually through long lists.

**Independent Test**: Can be fully tested on Android and Desktop by opening a long checklist and a long text note, searching for a term with exactly 1 match located off-screen, scrolling away and tapping Next/Previous arrows, and searching for terms located in checked checklist items as well as across adjacent items.

**Acceptance Scenarios**:

1. **Given** an open checklist or text note containing exactly 1 match for the current search query, **When** the match is off-screen (either initially or after the user manually scrolls away) and the user taps the Next or Previous search arrow, **Then** the view scrolls the single matching item/occurrence back into view.
2. **Given** an open checklist containing matching text inside checked items as well as unchecked items, **When** the user searches and steps through matches using Next and Previous arrows, **Then** the match count accurately reflects all matching occurrences, every match is highlighted, and the list scrolls accurately to both unchecked and checked matching items in on-screen order.
3. **Given** two adjacent checklist items where item 1 ends with "foo" and item 2 starts with "bar", **When** the user searches for "foo bar", **Then** zero matches are reported (search does not falsely match across separate items).
4. **Given** a user opens a checklist on Desktop and activates in-note search, **When** the user types a query and clicks Next, Previous, or Close Search, **Then** in-note search filters, counts, highlights, scrolls, and closes consistently with Android.

---

### User Story 10 - Reliable Editor State Preservation Across Idle & Background Termination (Priority: P2)

As an Android user who frequently switches away from NotallyX mid-edit and returns hours later after the operating system has reclaimed the app in the background, I want my unsaved note and checklist edits to be safely persisted when I leave the app, returning to the exact note I was editing without creating duplicate empty notes or crashing if external storage or internal data connections reset while idle.

*(Addresses GitHub issue `#1163`.)*

**Why this priority**: Losing edits or discovering duplicate blank notes after leaving the app idle undermines everyday reliability for mobile users who multitask between apps.

**Independent Test**: Can be fully tested by editing both an existing note and a brand-new note/checklist, backgrounding the app, simulating OS background termination and relaunch, and verifying edits are preserved, no duplicate note is created, and attachment/duplication actions handle missing storage or data readiness gracefully without null-reference crashes.

**Acceptance Scenarios**:

1. **Given** a user edits a note or checklist (even with idle auto-save disabled or before the idle interval elapses), **When** the user backgrounds the app and the operating system later terminates the idle process, **Then** the user's edits are already saved on disk and appear intact upon returning to the app.
2. **Given** a user creates a brand-new note or checklist, types content into it, and backgrounds the app until the operating system terminates and recreates the app, **When** the user returns to NotallyX, **Then** the editor reopens that exact newly created note with its saved content rather than creating a second empty duplicate note.
3. **Given** external attachment storage becomes unavailable or the data store resets after returning from a long idle period, **When** the user adds attachments or duplicates a note, **Then** the app handles the unavailable resource gracefully with user feedback instead of crashing with a null-reference error.

---

### User Story 11 - Resilient Media Folder Initialization on Fresh Installs & Storage Lookups (Priority: P2)

As an Android user installing NotallyX for the first time or viewing attachments, I want the app to open cleanly without crashing if a stale file or broken link already exists at an external media folder path (such as `Images`), and I want read-only attachment lookups and migrations to private storage to avoid unnecessarily creating external media directories.

*(Addresses GitHub issue `#1157`.)*

**Why this priority**: A crash on first launch immediately after installation blocks new users from opening the app until they manually clear data or reinstall.

**Independent Test**: Can be fully tested by placing a conflicting regular file or broken symlink at the external `Images` path before first launch or attachment lookup, launching the app and running migrations/lookups, and verifying startup completes cleanly without crashing.

**Acceptance Scenarios**:

1. **Given** a fresh installation or startup migration moving attachments to private storage when an external media path (`Images`, `Files`, or `Audios`) does not exist or is blocked by a conflicting file, **When** NotallyX starts up, **Then** read-only migration checks do not attempt to create external directories and the app launches without error.
2. **Given** public/external attachment storage is disabled and the user views a note with attachments, **When** the app checks fallback attachment locations, **Then** it performs a read-only existence check without attempting to create external media directories.
3. **Given** the user actively uses external/public media storage and a non-directory file or broken symlink exists at a required media directory path (e.g., `Images`), **When** the app prepares that media directory, **Then** it cleanly removes or renames the conflicting entry out of the way (preserving any user file if deletion is disallowed) before creating the directory, instead of crashing startup.

---

### User Story 12 - Safe Recovery & Transition for Legacy Encrypted Note Libraries (Priority: P2)

As an Android user upgrading from an older version of NotallyX where experimental encrypted storage was previously enabled with biometric lock, I want automatic startup migration to preserve all uncommitted note changes, never trap me in an endless startup crash loop if my legacy encrypted storage is unreadable or corrupted, and support manual lock transitions reliably across all supported Android versions.

*(Addresses GitHub issue `#1174`.)*

**Why this priority**: While new biometric lock setups no longer encrypt the underlying note storage, upgrading users who enabled legacy database encryption still risk data loss or permanent crash loops unless startup decryption, backup-before-recovery, and lock prompts are hardened.

**Independent Test**: Can be fully tested by simulating an upgrade from a legacy encrypted note store (with pending uncommitted journal changes, with a corrupted encrypted file, and with a manual lock disable flow on Android 11+ devices), verifying uncommitted changes survive decryption, corrupted files trigger backup + recoverable error handling instead of a crash loop, and manual biometric unlock flows complete without authentication mismatch or null-key crashes.

**Acceptance Scenarios**:

1. **Given** an upgrading Android user has a legacy encrypted note store with recent uncommitted journal changes, **When** automatic startup decryption runs, **Then** companion journal files are preserved alongside the primary store during decryption so no recent note changes are lost or corrupted.
2. **Given** automatic startup decryption fails because the legacy encrypted store is already corrupted or its unlock key is unavailable, **When** NotallyX starts up, **Then** the app backs up the existing storage files before taking any recovery action and presents a recoverable error/restore path rather than entering an infinite startup crash loop.
3. **Given** an upgrading user still has legacy encrypted storage enabled and disables biometric lock or unlocks the app on Android 11+, **When** biometric or device-credential authentication runs, **Then** the handoff of the unlocked session state succeeds cleanly without losing the unlocked credential context or failing due to incompatible biometric/device-credential authentication modes.

---

### User Story 13 - Accurate Alphabetical Label Ordering After Import (Priority: P3)

As a NotallyX user importing notes or backups containing labels on Android or Desktop, I want my imported labels to appear in natural ascending alphabetical order (`A → Z`) rather than reversed (`Z → A`).

*(Addresses the secondary label-ordering bug reported in GitHub issue `#1189`; manual sort buttons on the Labels management screen are explicitly out of scope.)*

**Why this priority**: Reversing every imported user's label list creates immediate visual confusion after restoring a backup or importing notes, while fixing the import rank assignment is low-risk and preserves existing manual drag-and-drop reordering.

**Independent Test**: Can be fully tested on Android and Desktop by importing a backup or set of notes with labels `Alpha`, `Beta`, and `Gamma` and verifying they display in ascending order (`Alpha`, `Beta`, `Gamma`) in both the navigation drawer and Labels management screen.

**Acceptance Scenarios**:

1. **Given** an empty or existing NotallyX library on Android or Desktop, **When** the user imports notes or a backup containing labels `Alpha`, `Beta`, and `Gamma`, **Then** the newly imported labels appear in ascending alphabetical order (`Alpha`, `Beta`, `Gamma`) rather than descending (`Gamma`, `Beta`, `Alpha`).
2. **Given** a user already has custom-ordered labels before importing additional labels, **When** new labels are imported, **Then** existing labels retain their relative custom order and newly imported labels are ordered ascending (`A → Z`).

---

### Edge Cases

- **Backup provider rejects truncating write mode**: Falls back to standard write mode and attempts stream truncation only when seeking is supported, safely ignoring non-seekable pipe errors.
- **Overwriting a backup archive with a smaller archive**: Truncation on seekable storage removes trailing bytes so the overwritten archive never retains corrupted trailing data.
- **Background backup cancelled mid-write**: Partially written staging directories and destination archives are cleaned up silently with no user error notification.
- **Cloud provider delays visibility of newly written backup**: Verification retries briefly before failing, preserves actual read-back error reasons for logs, and falls back to write-stream integrity checks when immediate read-back is unsupported by a remote provider.
- **Concurrent batch PDF exports with identical or blank note titles**: Each note uses an isolated temporary rendering artifact and unique output filename so exports never collide or clobber one another.
- **Desktop PDF export of long multi-page notes, rich formatting, and nested checklists**: Content wraps and paginates cleanly across pages without clipping text or crashing on special characters/Unicode.
- **Rapid double-tap on Reminders during note opening**: Repeated taps before note loading finishes neither create duplicate notes nor open duplicate reminder screens.
- **Intentionally creating a brand-new empty note and tapping Reminders**: Saves that single new note once and attaches the reminder to it (never creating two notes).
- **Audio recording discarded after permission denial or hardware failure**: Discarding when no temporary recording file exists succeeds cleanly without errors.
- **Checklist search with auto-sort of checked items enabled vs. disabled**: Search count, highlight spans, and scroll targets always align with the exact visual order displayed on screen.
- **Settings file containing negative/zero typography sizes or `null` keys**: Invalid or null individual keys are skipped or clamped to valid minimum/maximum ranges rather than failing the whole import or breaking screen layout.
- **Pre-existing user file named `Images` locked by OS scoped-storage ownership**: Renaming the conflicting file preserves the user's data while unblocking directory creation; if even renaming is disallowed by the OS, startup degrades gracefully without crashing.
- **Upgrading user whose legacy encrypted fallback key cannot be recovered**: Original encrypted files are preserved in a backup before any recovery prompt so user data is never silently destroyed.

## Requirements *(mandatory)*

### Functional Requirements

#### Backup Reliability & Verification (`#1190`, `#1181`, `#1189`, `#1179`, `#1172`, `#1171`, `#1154`)
- **FR-001**: System MUST overwrite existing backup archives cleanly on both seekable local/external storage and non-seekable cloud/virtual storage providers without failing with seek or truncation errors.
- **FR-002**: System MUST leave zero trailing stale bytes when overwriting an existing backup archive with a smaller archive on seekable storage.
- **FR-003**: System MUST treat OS-initiated or app-initiated background backup cancellations as normal cancellations—cleaning up partial files and refraining from displaying "Auto Backup failed" error notifications.
- **FR-004**: System MUST handle unavailable or undownloadable remote backup archives during automatic backup on save without crashing or presenting a "Report Bug" prompt, falling back to writing a fresh full backup when writable or informing the user cleanly of the transient offline/provider error.
- **FR-005**: System MUST fail explicitly if a backup destination cannot be opened for writing, preserve underlying read-back verification error details in diagnostics, retry read-back verification briefly for slow cloud providers, and fall back to verifying written output integrity when a remote provider rejects immediate read-back.

#### Cache Hygiene & Cleanup (`#1162`)
- **FR-006**: System MUST automatically clean up orphaned temporary backup, export, and import staging files on application startup without disrupting active operations.
- **FR-007**: System MUST coalesce/debounce rapid automatic backup-on-save triggers and update incremental backup staging in place without creating redundant full-directory copies of extracted backup data.
- **FR-008**: System MUST delete temporary import files and temporary PDF rendering files in guaranteed cleanup paths on both success and failure.

#### Home Screen Widgets (`#1170`)
- **FR-009**: Android home screen widget components (both widget provider and widget configuration screen) MUST be accessible to external home screen launchers across all supported Android versions so users can place and configure widgets without permission-denied errors.
- **FR-010**: Widget configuration MUST enforce active app lock authentication before revealing or allowing selection of any user notes.
- **FR-011**: Widget configuration MUST persist the selected note association and complete widget refresh before closing, exit safely without saving when invoked with an invalid widget identifier, and guard widget rendering against initial empty flashes or unguarded storage failures.

#### PDF Export (`#1168`)
- **FR-012**: Single-note PDF export on Android MUST flush and close all output handles before signaling completion and MUST verify that the resulting file is a non-empty, valid PDF document readable by external PDF viewers.
- **FR-013**: Multi-note batch PDF export MUST isolate each note's temporary rendering artifacts and serialize or isolate writes so exported PDF files never overwrite or corrupt one another.
- **FR-014**: Desktop PDF export MUST generate and write complete, standards-compliant, non-empty PDF documents for text notes and checklists readable by external PDF viewers (replacing the current silent no-op behavior).
- **FR-015**: Failed PDF exports on Android and Desktop MUST notify the user with a clear error message, clean up temporary files, and remove any empty placeholder output file where permitted.

#### Reminder Editing Safety (`#1173`)
- **FR-016**: Opening the Reminders screen from an existing note or checklist editor MUST wait until initial note loading completes (or keep the action unavailable while loading) so the existing note's identifier is always used and no spurious empty note is created.
- **FR-017**: When an editor is opened for an existing note identifier that cannot be loaded, the system MUST NOT create a replacement empty note; it MUST inform the user and exit safely.

#### Editor Scrolling & Insets (`#1194`)
- **FR-018**: Note and checklist editor screens on Android MUST position their default bottom toolbar and scrollable content cleanly above both the system navigation bar and the on-screen keyboard so the final lines of long notes are never clipped.
- **FR-019**: Checklist editing on Android and Desktop MUST render unchecked items, the "Add Item" control, and checked items within a single unified scrollable container so long unchecked lists never push "Add Item" or checked items off-screen.

#### Settings Migration & Import/Export (`#1169`)
- **FR-020**: Upgrading from legacy stored preferences on Android MUST read numeric and boolean preference values type-safely (converting whole-number values for decimal settings cleanly) so legacy malformed settings never cause startup crashes.
- **FR-021**: Settings file import MUST gracefully skip `null` fields and unrecognized option values per key without aborting the entire import, clamp imported numeric preferences (text sizes, card line/item/label limits) to safe display bounds, and remove dead buggy legacy import helpers.
- **FR-022**: Importing settings on Android MUST read the freshly persisted backup folder setting accurately and handle ungranted external backup folder paths gracefully after restart by prompting the user to re-authorize the folder rather than triggering immediate backup failures.
- **FR-023**: Desktop Settings MUST support exporting current preferences to a settings file and importing preferences from a settings file consistently with Android.

#### Audio Recording Storage (`#1192`)
- **FR-024**: Audio recording MUST store temporary in-progress recordings in reliable private internal cache storage rather than depending on nullable external cache storage.
- **FR-025**: Discarding an in-progress audio recording MUST delete the temporary file from the exact same storage path used during recording.
- **FR-026**: If audio recorder initialization fails, the system MUST NOT display an active recording state and MUST inform the user that recording could not begin.

#### In-Note Search (`#1183`)
- **FR-027**: Stepping forward or backward via in-note search arrows MUST scroll the active match into view even when there is only 1 matching occurrence (including after manual user scrolling).
- **FR-028**: Checklist in-note search MUST count, highlight, and scroll to matches across both unchecked and checked items in exact on-screen display order, and MUST NOT match queries spanning across boundaries of two separate items.
- **FR-029**: Desktop checklist editing MUST support the full in-note search flow (activate, query, highlight, next/previous scroll, and close) consistently with Android.

#### Idle & Background Termination Resilience (`#1163`)
- **FR-030**: Android note and checklist editors MUST persist pending edits automatically when the app moves to the background, not solely when the screen is explicitly destroyed.
- **FR-031**: Android note and checklist editors MUST retain the persisted identity of a newly created note across background process termination and recreation so returning to the app reopens that exact note instead of creating a duplicate empty note.
- **FR-032**: Editor attachment and note-duplication operations MUST safely handle missing external storage or momentarily unready data access without throwing null-reference crashes.

#### Media Storage Directory Resilience (`#1157`)
- **FR-033**: Read-only attachment lookups and migrations moving attachments into private storage MUST check for existing external media folders without attempting to create missing external directories.
- **FR-034**: Preparing a required media directory MUST detect both regular files and broken symlinks occupying the target path, remove or rename the conflicting entry safely, and avoid crashing application startup if an external storage conflict cannot be resolved by the OS.

#### Legacy Encrypted Storage Upgrade Recovery (`#1174`)
- **FR-035**: Automatic startup decryption of legacy encrypted Android note stores MUST include companion journal files alongside the primary store so uncommitted changes are preserved.
- **FR-036**: If legacy encrypted startup decryption fails due to corruption or missing keys, the system MUST back up the existing storage files and present a recoverable error path rather than entering a startup crash loop.
- **FR-037**: Legacy encrypted lock transition flows MUST pass unlocked credential context through a single unified state holder, avoid unsafe null unwraps on fallback keys, and avoid combining incompatible biometric-crypto and device-credential authentication modes.

#### Label Import Ordering (`#1189` comment)
- **FR-038**: Importing labels from backups or external note imports MUST preserve ascending alphabetical display order (`A → Z`) rather than reversing them into descending order (`Z → A`). (Adding a manual A→Z / Z→A sort button on the Labels screen is explicitly out of scope.)

### Key Entities

- **Backup Archive**: A compressed backup package containing notes, labels, reminders, and attachments written to a local, external, or cloud-synced folder, verified for integrity on write.
- **Temporary Cache Workspace**: Short-lived staging files and directories created for incremental backups, imports, PDF rendering, and in-progress audio recordings that must be bounded in size and reclaimed reliably.
- **Home Screen Widget Binding**: The persisted association between an Android home screen widget instance and a specific note or checklist, protected by app lock rules during configuration.
- **Exported PDF Document**: A standalone, standards-compliant PDF file generated from a single note or checklist on Android or Desktop, individually or in a batch.
- **Note Reminder Association**: Scheduled reminder entries bound strictly to the persisted identity of an existing note or checklist.
- **User Preference Profile**: Persisted application settings supporting type-safe legacy upgrades, resilient file export/import across Android and Desktop, and bounded display parameters.
- **In-Note Search Session**: Active query, total match count, current match index, and explicit scroll-navigation trigger across a text note or unified checklist (unchecked and checked items).
- **Editor Session Identity**: The persisted note identifier and pending content state preserved across backgrounding and OS process termination.
- **Media Attachment Directory**: A private or optional public attachment folder (`Images`, `Files`, `Audios`) distinguishing read-only lookup checks from write-time creation.
- **Legacy Encrypted Store Snapshot**: An upgrading Android user's pre-migration encrypted note store and companion journal files preserved safely prior to decryption or recovery.
- **Label Display Rank**: The explicit display order assigned to each label, initialized in ascending alphabetical display order during imports while preserving user-defined manual order.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of manual and automatic backup attempts against both seekable local folders and simulated non-seekable or slow cloud storage providers complete with valid, restorable archives and zero seek errors.
- **SC-002**: 0 false "Auto Backup failed" notifications are displayed when background backup tasks are cancelled or rescheduled by the operating system.
- **SC-003**: Application cache size remains bounded (returning to baseline within 1 startup cycle after simulated crashes mid-backup, failed imports, or PDF exports) with 0 accumulated orphaned backup/import/PDF temp files across 10 consecutive edit-and-backup cycles.
- **SC-004**: Users can place and configure a home screen widget from an external launcher on supported Android devices with 100% success rate, displaying the chosen note immediately after selection and requiring authentication whenever app lock is enabled.
- **SC-005**: 100% of single-note PDF exports on both Android and Desktop, and 100% of multi-note batch PDF exports (5+ notes), produce non-empty, valid PDF documents that open cleanly in standard PDF viewers, with 0 leftover temporary or 0-byte failed output files.
- **SC-006**: 0 unintended empty notes are created when opening or modifying reminders from an existing note editor under immediate taps, slow storage loading, or missing-note error conditions.
- **SC-007**: 100% of lines in a 50-line text note (with keyboard closed and open) and 100% of unchecked items, the "Add Item" control, and checked items in a 40-item checklist are fully scrollable and unobstructed on screen.
- **SC-008**: 100% of legacy preference upgrades containing integer-typed decimal fields and 100% of settings imports containing whole-number decimals, `null` keys, unknown options, or out-of-range numeric values succeed without crashing, and Desktop settings export/import round-trips 100% of supported preferences.
- **SC-009**: 100% of audio recording attempts succeed when external cache storage is unavailable or read-only, 100% of discarded recordings leave zero orphaned temp audio files, and 100% of forced recorder failures notify the user without entering a fake "Recording" state.
- **SC-010**: In-note search on both Android and Desktop scrolls the target match into view on 100% of Next/Previous arrow presses—including when only 1 match exists and when matches reside in checked checklist items—with 0 false cross-item matches.
- **SC-011**: 100% of edits made prior to backgrounding survive OS background termination and relaunch with 0 duplicate empty notes created for newly authored notes.
- **SC-012**: 100% of fresh installations and startups succeed without crashing when a conflicting regular file or broken symlink occupies an external media subfolder path.
- **SC-013**: 100% of simulated legacy encrypted-store upgrades preserve uncommitted journal edits on valid keys, and 100% of simulated corrupted/unreadable legacy encrypted stores back up original files and surface a recoverable error without crash-looping.
- **SC-014**: 100% of multi-label backup and note imports display newly imported labels in ascending alphabetical order (`A → Z`).

## Assumptions

- **Target platforms**: Fixes apply to all supported Android versions and, where features exist on Desktop (PDF export, unified checklist scrolling, settings export/import, in-note checklist search, label import ordering), to Desktop as well.
- **Offline-first & privacy**: All fixes preserve NotallyX's offline-first design with zero telemetry and uphold app lock privacy guarantees across entry points including home screen widgets.
- **Explicit exclusions**:
  - `#1196` (legacy tablet hover crash) and `#1195` (legacy "Uncheck all items" sub-item bug) are already resolved in the current cross-platform application and are excluded from this specification.
  - Adding a new manual A→Z / Z→A sort button to the Labels management screen is explicitly excluded per user scope decision; only imported label alphabetical ordering (`#1189`) is addressed.
- **Legacy encrypted-store fallback key policy (`#1174`)**: Automatic decryption relies on the device's standard secure key storage alongside preserving companion journal files and safe backup-before-recovery when decryption fails, without reintroducing deprecated legacy encryption libraries unless explicitly requested during planning.
- **Automated regression coverage**: Every remediated defect will be accompanied by automated regression tests verifying the restored user behavior on affected platforms.
