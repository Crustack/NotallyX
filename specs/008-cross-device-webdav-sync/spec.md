# Feature Specification: Cross-Device Synchronization (Android & Desktop via WebDAV)

**Feature Branch**: `008-cross-device-webdav-sync`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "a proper synchronization between Android and Desktop app (e.g. via WebDAV). Dont care about import/export currently, just synchronization, so that in the end a single user can use the app on android and on desktop and have the notes synchronized"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Connect Android and Desktop to WebDAV and Perform Initial Sync (Priority: P1)

A single user has NotallyX installed on their Android phone and their Desktop computer (e.g., Windows PC). They open Sync settings on each device, enter their WebDAV server URL, target folder path, username, and password, test the connection to verify credentials and write access, and enable synchronization. On the first sync, all existing notes and labels from the first device are uploaded to the remote WebDAV folder, and when the second device connects to the same remote folder, both devices merge their existing local notes and labels without wiping either device so both show the complete, unified note library.

**Why this priority**: Without connecting both platforms to a shared remote target and completing a safe first-time sync, cross-device synchronization cannot begin.

**Independent Test**: Can be fully tested by configuring the same WebDAV server on one Android device (with pre-existing notes) and one Desktop instance (with different pre-existing notes), running initial sync on both, and verifying both devices display the combined set of notes and labels with zero data loss.

**Acceptance Scenarios**:

1. **Given** a user opens Sync settings on Android or Desktop, **When** they enter a valid WebDAV URL, remote folder path, username, and password and select "Test Connection", **Then** the app confirms the server is reachable, authentication succeeded, and the remote folder is writable (creating the folder if it does not yet exist and the server permits it).
2. **Given** invalid credentials, an unreachable host, or a non-writable path, **When** the user tests the connection, **Then** the app displays a clear, actionable error message indicating the cause (e.g., authentication failed, server unreachable, permission denied) and does not alter local notes.
3. **Given** Android has Notes A and B and Desktop has Note C, **When** Android completes initial sync and then Desktop connects to the same WebDAV folder and completes initial sync, **Then** Desktop contains Notes A, B, and C, and after Android's next sync Android also contains Notes A, B, and C.
4. **Given** a user has not configured synchronization, **When** they use NotallyX on Android or Desktop, **Then** the app continues operating 100% offline with zero background network activity.

---

### User Story 2 - Ongoing Two-Way Synchronization of Note Edits, Organization, and Deletions (Priority: P1)

During everyday use, the user creates text notes with rich-text formatting (bold, italic, strikethrough, monospace, web links, and links to other notes), creates and updates checklists (adding, editing, reordering, indenting, and checking off items), changes note colors, pins or unpins notes, manages labels (adding, renaming, reordering, removing), moves notes between active Notes, Archived, and Deleted (Bin), sets or modifies reminders, and permanently deletes notes on either Android or Desktop. When synchronization runs on the other device, every change—including permanent deletions—is accurately reflected without resurrecting deleted notes or losing formatting.

**Why this priority**: Continuous, faithful two-way propagation of all note types, formatting, organization, and deletions is the core promise of daily multi-device note-taking.

**Independent Test**: Can be fully tested by performing a sequence of creates, rich-text edits, checklist check/uncheck updates, label renames, archive/bin moves, and permanent deletions on Android, syncing to Desktop to verify exact parity, and repeating the reverse flow from Desktop to Android.

**Acceptance Scenarios**:

1. **Given** Android and Desktop are synced, **When** the user creates a formatted text note with links, labels, color, and pinned state on Android and syncs both devices, **Then** the exact note—with all formatting, metadata, and labels intact—appears on Desktop.
2. **Given** Android and Desktop are synced with a checklist note, **When** the user checks off items, adds a sub-item, and reorders items on Desktop and syncs both devices, **Then** Android reflects the exact updated checklist structure and checked states.
3. **Given** Android and Desktop are synced, **When** the user moves Note X to Archived or Deleted on Android and syncs, **Then** Note X moves to the corresponding folder on Desktop.
4. **Given** Android and Desktop are synced, **When** the user permanently deletes Note X from Deleted on Desktop and syncs, **Then** Note X is permanently removed from Android on its next sync and is not recreated on the server.
5. **Given** Android and Desktop are synced and Note A links to Note B, **When** both notes sync to the other device, **Then** the link inside Note A still opens Note B on the receiving device.
6. **Given** Android and Desktop are synced, **When** the user renames or deletes a label on one device and syncs, **Then** the label list and label assignments on affected notes update consistently on the other device.
7. **Given** Android has notes with reminders configured, **When** those notes sync to Desktop and are edited on Desktop, **Then** reminder data is preserved across syncs and any newly synced reminders on Android are scheduled appropriately for local notifications.

---

### User Story 3 - Automatic Synchronization & Clear Sync Status Visibility (Priority: P2)

A user expects notes to stay up to date automatically without manually tapping a button after every edit, while still being able to trigger an immediate sync on demand and see whether their notes are up to date, currently syncing, offline, or encountering an error. Sync runs automatically when opening or resuming the app, shortly after local edits settle while connected, and on a configurable periodic interval, without interrupting typing or freezing the user interface.

**Why this priority**: Manual-only sync creates friction and increases the chance of stale notes and avoidable conflicts; automatic syncing with transparent status makes cross-device usage seamless.

**Independent Test**: Can be tested independently by enabling automatic sync, editing a note on Android, observing sync status transition from syncing to up-to-date without manual intervention, and opening Desktop to see the updated note appear automatically upon launch/sync.

**Acceptance Scenarios**:

1. **Given** synchronization is enabled and the device is online, **When** the user finishes editing a note, **Then** the app automatically synchronizes the changed note shortly afterward without blocking or interrupting further editing.
2. **Given** synchronization is enabled and the user opens or resumes the app on Desktop or Android, **When** the device is online, **Then** the app automatically checks for and applies remote changes from the WebDAV server.
3. **Given** synchronization is enabled, **When** the user opens the sync status area or triggers "Sync Now", **Then** the app performs an immediate sync and displays clear status feedback: current state (Idle / Syncing / Error / Offline), timestamp of last successful sync, and actionable error details if the last sync failed.
4. **Given** a device is temporarily offline (e.g., airplane mode or away from a local LAN WebDAV server), **When** the user creates and edits notes, **Then** all edits save locally with zero delay or blocking popups, and pending changes automatically synchronize once connectivity to the server is restored.

---

### User Story 4 - Offline Edits & Concurrent Conflict Handling (Priority: P2)

A user edits notes on their Android phone while offline (e.g., commuting) and also edits notes on their Desktop computer before both devices reconnect. When both devices sync:
- Edits to *different* notes merge cleanly with zero conflicts.
- Concurrent edits to the *same* note on both devices are detected reliably and resolved without silent data corruption.
- Editing a note on one device while permanently deleting it on another device while offline does not silently destroy the user's unsynced edit.

**Why this priority**: Offline-first usage is a core pillar of NotallyX; real-world Android + Desktop workflows inevitably involve offline edits on both devices.

**Independent Test**: Can be fully tested by taking both Android and Desktop offline, editing different notes on each plus editing the same note on both, bringing both online to sync, and verifying that non-conflicting notes merge cleanly and the conflicting note is resolved according to the conflict policy with zero corruption.

**Acceptance Scenarios**:

1. **Given** both Android and Desktop are offline after an initial sync, **When** Android edits Note A and Desktop edits Note B, and then both reconnect and sync, **Then** both devices have the updated Note A and the updated Note B with no conflicts.
2. **Given** both Android and Desktop are offline after an initial sync, **When** both devices edit Note C differently and then reconnect and sync, **Then** the conflict is detected, the more recently modified version is kept as the primary Note C, the competing version is saved as a separate clearly labeled conflict copy (preserving its content, formatting, and labels) so zero edits are lost, and sync status informs the user that a conflict copy was created.
3. **Given** Android is offline and permanently deletes Note D while Desktop is offline and edits Note D, **When** both reconnect and sync, **Then** the user's unsynced edit to Note D is preserved rather than silently destroyed.

---

### User Story 5 - Manage Sync Settings, Credentials, and Safe Disconnection (Priority: P3)

A user can inspect their configured WebDAV connection, update their server password or sync interval, pause synchronization temporarily, or disconnect/unlink synchronization completely. Disconnecting removes stored sync credentials and stops network activity while leaving all locally stored notes completely intact.

**Why this priority**: Users change passwords, migrate self-hosted servers, or disable sync on secondary machines and must be able to manage configuration safely without risking local notes.

**Independent Test**: Can be tested by updating a password, pausing sync, making local edits (verifying no network traffic occurs), and disconnecting sync while verifying all local notes remain intact and editable.

**Acceptance Scenarios**:

1. **Given** sync is configured, **When** the user updates their WebDAV password or server URL in Sync settings, **Then** the new credentials are validated before being saved and subsequent syncs use the updated configuration.
2. **Given** sync is enabled, **When** the user disables or disconnects sync on a device, **Then** all local notes and labels remain intact and editable on that device, stored credentials are cleared upon disconnect, and no further network sync requests are sent.
3. **Given** a user previously disconnected a device and later reconnects it to the same WebDAV folder, **When** they re-enable sync, **Then** local and remote notes are safely reconciled without duplicating unchanged notes or wiping data.

---

### Edge Cases

- **Network interruption mid-sync**: If connectivity drops partway through uploading or downloading changes, neither local nor remote notes are left partially written or corrupted; the next sync resumes and completes cleanly.
- **Device clock skew**: If the Android phone and Desktop PC have slightly skewed system clocks (e.g., off by several minutes or timezones), sync still accurately detects which changes are new or conflicting instead of blindly discarding newer edits.
- **Unencrypted HTTP URLs**: If a user enters an unencrypted `http://` WebDAV URL instead of `https://`, the app clearly warns them about unencrypted transmission and requires explicit confirmation (to support trusted local-network self-hosted servers without silently risking credential exposure).
- **Server errors & quotas**: If the WebDAV server reports authentication failures, permission denials, missing remote folders, rate limiting, insufficient storage quota, or temporary server unavailability, the app pauses retries gracefully and presents a clear, non-intrusive error message in sync status.
- **Concurrent sync triggers**: If an automatic sync and a manual "Sync Now" occur simultaneously, or if two devices sync at the exact same moment, operations are serialized safely without duplicating notes or corrupting remote state.
- **App closed or backgrounded mid-sync**: Closing the Desktop window or swiping away the Android app during an active sync leaves local data consistent; any unsynced local changes remain queued for the next sync cycle.
- **Pre-existing identical notes on both devices**: If a user previously transferred notes manually between Android and Desktop before enabling WebDAV sync, initial sync avoids creating unnecessary duplicates for identical notes where possible, while always erring on the side of preserving data when notes differ.
- **Large note libraries**: Users with hundreds of notes experience incremental synchronization after initial sync—only notes and labels that changed since the last sync are transferred, avoiding full re-uploads on every edit.
- **Unconfigured / empty remote folder vs already-initialized remote folder**: Connecting to an empty WebDAV folder initializes sync metadata cleanly; connecting a second device to an already-initialized folder recognizes existing remote sync data and merges rather than overwriting it.
- **Encryption passphrase mismatch**: If a remote WebDAV folder already contains end-to-end encrypted sync data and a second device connects without a passphrase or with an incorrect passphrase, sync halts safely before modifying remote data and prompts the user to enter the correct sync passphrase. Similarly, if the remote folder contains unencrypted sync data and a device attempts to connect with encryption enabled, the user is informed clearly rather than mixing encrypted and unencrypted records silently.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The system MUST allow a user on both Android and Desktop to configure synchronization with any standard WebDAV server by specifying server URL, remote base folder path, username, and password.
- **FR-002**: The system MUST provide a connection test in Sync settings that validates server reachability, authentication, and read/write permissions before activating synchronization.
- **FR-003**: The system MUST store WebDAV credentials securely on each device (never in plain-text logs, error reports, or unencrypted preference exports) and MUST NOT perform any network activity unless the user has explicitly enabled synchronization.
- **FR-004**: The system MUST synchronize each note independently using a stable cross-device identifier rather than replacing a single monolithic local storage file, so that edits to different notes on Android and Desktop never conflict with each other.
- **FR-005**: The system MUST synchronize all core note data bidirectionally between Android and Desktop, including:
  - Text notes (title, body, rich-text formatting spans, web links, and note-to-note links)
  - Checklists (title, list items, checked states, nesting/hierarchy, and item ordering)
  - Note organization and metadata (folder: Notes/Archived/Deleted, pinned status, note color, assigned labels, creation date, modification date, and view mode)
  - Reminders metadata (scheduled date/time and repetition rules)
  - Labels (label names, additions, renames, deletions, and display order)
- **FR-006**: In v1, the system MUST preserve attachment references (images, attached files, and audio recordings) intact on synced notes so editing a note on Desktop or another device never strips or corrupts existing attachment metadata; transferring binary attachment files themselves is deferred to a future iteration.
- **FR-007**: The system MUST support optional client-side end-to-end encryption for synced data on the WebDAV server: users MAY configure a sync passphrase so note contents and labels are encrypted on-device before upload and decrypted only on devices with the matching passphrase (the passphrase MUST never be transmitted to the server), or leave end-to-end encryption disabled and rely on HTTPS transport and their own server's security.
- **FR-008**: The system MUST preserve note-to-note links across devices so that a link created to another note on Android opens the corresponding synced note on Desktop, and vice versa.
- **FR-009**: The system MUST propagate permanent deletions accurately across devices by recording deletion tombstones so permanently deleted notes do not reappear from another device's older local state.
- **FR-010**: When concurrent conflicting edits to the same note are detected across devices, the system MUST preserve both versions with zero data loss by keeping the more recently modified version as the primary note, saving the competing version as a separate clearly labeled conflict copy, and surfacing a non-blocking notice in sync status.
- **FR-011**: The system MUST preserve unsynced local edits if a note was permanently deleted on another device while offline, ensuring user work is not silently destroyed.
- **FR-012**: The system MUST remain strictly offline-first: creating, reading, editing, searching, and organizing notes MUST work identically with zero latency or blocking prompts when offline or when the WebDAV server is unreachable.
- **FR-013**: The system MUST perform incremental synchronization after initial sync so that only notes and labels modified or deleted since the previous sync are uploaded or downloaded.
- **FR-014**: The system MUST support both manual synchronization ("Sync Now") and automatic synchronization (on app launch/resume, debounced shortly after local changes when online, and on a configurable periodic interval with an option to disable automatic sync).
- **FR-015**: The system MUST display clear, localized sync status feedback on both Android and Desktop—including current sync state (Idle, Syncing, Offline, Error), timestamp of the last successful sync, and actionable error messages when a sync fails.
- **FR-016**: The system MUST warn the user and require explicit confirmation before saving an unencrypted `http://` WebDAV server URL.
- **FR-017**: The system MUST allow the user to pause/disable synchronization or disconnect from the WebDAV server at any time without deleting or altering any locally stored notes or labels, and MUST clear stored credentials on disconnect.
- **FR-018**: The system MUST ensure atomic/safe remote writes and local updates so that an interrupted sync (network drop, power loss, app termination) cannot corrupt existing local or remote notes.
- **FR-019**: Existing standalone backup/import/export workflows MUST remain unaffected and are explicitly out of scope for this synchronization feature.

### Key Entities

- **Sync Account Configuration**: User-provided connection details for the WebDAV target (server URL, remote folder path, username, securely stored password, sync enabled toggle, automatic sync cadence/triggers, and encryption configuration if applicable). Stored locally per device and never synced as a note.
- **Synced Note Record**: A platform-agnostic representation of a single note identified by a stable cross-device unique identifier, containing all note content (text + formatting or checklist items), metadata (folder, color, pin, labels, reminders, timestamps, view mode), and a sync version/revision token used to detect changes and conflicts.
- **Deletion Tombstone**: A lightweight record tied to a note's or label's cross-device identifier recording that the item was permanently deleted at a given revision/time, enabling other devices to apply the deletion without resurrecting the item.
- **Label Catalog**: The synchronized collection of user labels (names, stable identities or canonical names, display order, and deletion/rename tracking) kept consistent across devices.
- **Local Sync State**: Per-device tracking metadata mapping each local item to its cross-device identifier, last synced revision/checksum, dirty/pending-upload flag, and last successful sync timestamp.
- **Sync Status**: User-facing representation of synchronization health (Idle, Syncing with progress, Offline/Waiting, or Error with human-readable cause and last successful sync time).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A user with an existing WebDAV account can configure synchronization on both Android and Desktop and complete their first full sync in under 3 minutes.
- **SC-002**: After initial sync, a typical single-note edit made on Android appears on an online Desktop instance (and vice versa) within 15 seconds of completing the edit (or immediately upon triggering manual sync), with zero perceived UI lag during typing.
- **SC-003**: 100% of note content and metadata in scope (text, rich-text formatting, note links, checklists with hierarchy and checked states, colors, pins, folders, labels, and reminders) round-trips between Android and Desktop with zero data loss or formatting degradation.
- **SC-004**: Concurrent edits made offline to different notes across Android and Desktop merge with a 100% success rate and zero conflicts or lost notes across repeated test cycles; concurrent edits to the same note result in 0 lost user edits (100% of competing edits are preserved via conflict copies).
- **SC-005**: Interruption of synchronization (simulated network drop mid-sync) results in 0 corrupted notes locally or remotely, and 100% of pending changes converge cleanly on the next successful sync once connectivity is restored.
- **SC-006**: After initial sync of a 500-note library, an incremental sync after editing 1 note completes in under 5 seconds on a standard broadband/mobile connection and transfers only the modified item(s) rather than re-uploading all 500 notes.
- **SC-007**: Users with synchronization disabled experience zero network requests initiated by the sync feature and zero regressions in offline note creation, editing, or startup time.

## Assumptions

- **Single-user scope**: Synchronization is designed for one user syncing their own personal devices (one or more Android devices and Desktop computers—Windows, macOS, Linux) against a WebDAV folder they control. Real-time multi-user collaborative editing is out of scope.
- **User-provided WebDAV server**: Users bring their own standard WebDAV-compatible server (e.g., Nextcloud, ownCloud, Synology, Koofr, Hetzner Storage Box, or a self-hosted WebDAV server). NotallyX does not host or operate any cloud server.
- **Device-local settings**: UI preferences (theme, font size, grid/list layout, biometric app lock, local backup folder) remain local to each device and are not synchronized in v1.
- **Reminders on Desktop**: Reminder dates and repetition rules are synchronized as part of note data so edits on Desktop never strip reminders created on Android; however, delivering native OS reminder notifications on Desktop remains outside the scope of this sync feature (Android continues scheduling notifications for synced reminders).
- **Binary attachments deferred in v1**: Note attachment references (images, files, audio) are preserved across syncs so notes created with attachments on Android do not lose their references when edited on Desktop, while binary attachment upload/download and Desktop media viewing are deferred to a follow-up feature.
- **Optional end-to-end encryption responsibility**: When users opt into client-side end-to-end encryption, they are responsible for remembering their sync passphrase; if lost, encrypted data on the WebDAV server cannot be decrypted by NotallyX (local unencrypted notes on already-synced devices remain unaffected).
- **Import/Export out of scope**: Manual ZIP backup/restore, auto-backups, and third-party note imports (Google Keep, Evernote, Quillpad) are excluded from this feature per user instruction.
- **Standard authentication**: Standard WebDAV username and password (or app-specific password) authentication over HTTPS is assumed as the primary authentication mechanism for v1.
