# Feature Specification: SMB (NAS / Network Share) Synchronization Support

**Feature Branch**: `010-smb-sync-support`

**Created**: 2026-12-12

**Status**: Draft

**Input**: User description: "smb sync support — easy option to synchronize notes to a FRITZ!Box NAS (and other SMB network shares) from Windows 11, Linux, and Android"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Connect Android & Desktop Directly to an SMB Network Share (Priority: P1)

A user with a home router NAS (such as FRITZ!Box FRITZ!NAS), dedicated NAS (Synology, QNAP, TrueNAS), or shared Windows/Linux folder wants to configure synchronization directly inside NotallyX on their Android phone, Windows 11 PC, and Linux PC using the same SMB server details—without installing third-party sync apps or manually mounting network drives.

**Why this priority**: This is the core user goal. FRITZ!NAS and most home network shares expose SMB rather than WebDAV, and Android cannot mount SMB shares natively in the system folder picker.

**Independent Test**: Configure the SMB target (host, share name, subfolder, username, and password) in Synchronization Settings on Android and Desktop, run "Test connection", click "Save & enable", and verify both devices create/access the sync folder on the SMB share and merge notes cleanly.

**Acceptance Scenarios**:

1. **Given** a user opens Synchronization Settings on Android or Desktop, **When** they select the **SMB / NAS** sync option, **Then** the screen displays clear guidance mentioning FRITZ!NAS / Synology / Windows shares and fields for **Server host** (e.g., `fritz.box` or IP address), **Share name** (e.g., `FRITZ.NAS`), **Folder path** (e.g., `/NotallyX`), **Username**, **Password**, and optional **Domain / Workgroup**.
2. **Given** the user enters valid SMB server details and credentials, **When** they tap **Test connection**, **Then** NotallyX connects to the SMB share, verifies read and write access to the target folder, and reports success.
3. **Given** the user enters an unreachable host, wrong share name, wrong password, or read-only folder, **When** they tap **Test connection** or **Save & enable**, **Then** NotallyX reports a clear, actionable error message (authentication failed, share/folder not found, permission denied, or server unreachable) without saving broken configuration or modifying local notes.
4. **Given** a user saves valid SMB credentials, **When** the app stores configuration on Android or Desktop, **Then** the SMB password is stored exclusively in the device's encrypted secret storage and never written in plaintext to regular preferences or logs.

---

### User Story 2 - Two-Way Synchronization of Notes, Checklists, Labels & Attachments Over SMB (Priority: P1)

Once connected to the same SMB folder, a user edits notes, checklists, labels, reminders, and binary attachments (images, files, audio) across Android, Windows 11, and Linux, expecting all changes to synchronize reliably with zero data loss and conflict-copy protection.

**Why this priority**: Synchronization is only valuable if notes, edits, deletions, and attachments stay reliably in sync across all devices using the same safe per-note sync rules already established for WebDAV and Local Folder.

**Independent Test**: Create a text note with an image on Android, sync to the SMB share, sync on Desktop to receive the note and image, edit a checklist on Desktop and a different note on Android simultaneously, sync both devices, and confirm both devices converge with zero lost data.

**Acceptance Scenarios**:

1. **Given** Android and Desktop are configured to the same SMB host, share, and folder, **When** notes, checklists, labels, reminders, or attachments are created, updated, archived, or permanently deleted on one device and synchronized, **Then** the other device receives the exact changes on its next sync.
2. **Given** two devices edit the same note concurrently while disconnected from the SMB share, **When** both devices later synchronize, **Then** neither edit is lost—the newer edit is preserved as the primary note and the competing version is saved as a clearly labeled conflict copy.
3. **Given** an existing user previously synced a FRITZ!NAS folder via Windows drive mapping (**Local Folder**), **When** another device (such as Android or Linux) connects directly to that same folder via **SMB / NAS**, **Then** both devices read and write the exact same sync layout seamlessly and merge without duplicating notes.

---

### User Story 3 - Offline-First Roaming, Automatic Sync & Safe Disconnect (Priority: P2)

A user leaves home Wi-Fi with their Android phone (making the local FRITZ!Box NAS unreachable unless VPN is active), continues taking and editing notes offline, and expects sync to resume automatically when they return to home Wi-Fi or turn on their VPN—and to be able to pause or disconnect cleanly at any time.

**Why this priority**: Home NAS shares are frequently unreachable when roaming outside the LAN. Offline transitions must feel seamless and never disrupt note-taking or surface alarming crashes.

**Independent Test**: Disconnect from the SMB network, edit notes locally, trigger sync to verify a clean Offline status without errors, reconnect to the network/VPN, and confirm pending edits upload automatically; then pause sync and disconnect to confirm credentials are wiped while local notes remain intact.

**Acceptance Scenarios**:

1. **Given** SMB sync is enabled and the user's device is outside the home network (SMB host unreachable) or has no network connectivity, **When** automatic or manual sync runs, **Then** NotallyX transitions cleanly to an Offline / Server unreachable state without blocking editing or losing local edits.
2. **Given** the user edited notes offline and later reconnects to home Wi-Fi or activates their VPN (e.g., FRITZ!Box WireGuard VPN), **When** the app returns to foreground, periodic sync triggers, or the user taps **Sync now**, **Then** all pending changes synchronize automatically.
3. **Given** the user pauses synchronization or taps **Disconnect**, **When** confirmed, **Then** background SMB sync stops immediately, disconnecting erases the saved SMB password and server settings, and 100% of local notes, labels, and attachments remain untouched.

---

### Edge Cases

- **Custom SMB port**: Users hosting SMB behind a non-standard port (e.g., `myserver.local:4445`) can specify `host:port` (defaulting to standard port 445 when omitted).
- **Guest / anonymous SMB shares**: If a user leaves username and password blank for a public/guest LAN share, the client attempts guest/anonymous authentication cleanly instead of rejecting the form outright.
- **Leading/trailing slashes or backslashes in paths**: Users pasting Windows-style paths (e.g., `\\fritz.box\FRITZ.NAS\NotallyX` or `\NotallyX\`) have path separators normalized automatically without failing.
- **Nested target folders not yet created**: If the target subfolder (e.g., `/Backups/NotallyX`) does not yet exist on the SMB share, NotallyX creates missing intermediate directories automatically on connect/sync.
- **Concurrent writes & partial writes**: Writing a note or attachment to the SMB share writes to a temporary file and atomically replaces the target so another device syncing simultaneously never reads a half-written file.
- **Network drop mid-sync**: If Wi-Fi or VPN drops mid-sync, the partial cycle aborts cleanly without corrupting local database state or leaving permanent lock files on the SMB share, and resumes cleanly on the next sync.
- **Special characters or spaces in share/folder names**: Share names and subfolders containing spaces or Unicode characters (e.g., `My Notes`, `FRITZ.NAS/USB-Stick 1`) are handled without escaping errors.
- **SMBv1-only legacy servers**: Modern SMBv2 and SMBv3 are supported (with SMBv3 encryption negotiated when supported by the server); insecure SMBv1-only servers are rejected with a clear error message advising users to enable SMBv2/v3.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Synchronization Settings on Android and Desktop (Windows, Linux, macOS) MUST offer **SMB / NAS** as a first-class sync target alongside **WebDAV / Nextcloud** and **Local Folder**, with helper guidance citing FRITZ!NAS, Synology, QNAP, and Windows/Linux network shares.
- **FR-002**: The SMB configuration form MUST accept **Server host** (hostname or IP, with optional `:port` defaulting to 445), **Share name**, **Folder path** (defaulting to `/NotallyX`), **Username** (optional for guest shares), **Password** (masked with visibility toggle), and optional **Domain / Workgroup**.
- **FR-003**: Path inputs MUST normalize Windows backslashes and redundant slashes automatically (and accept pasting a full UNC path like `\\fritz.box\FRITZ.NAS\NotallyX` gracefully if entered, or clean host/share/path fields without crashing).
- **FR-004**: **Test connection** MUST authenticate to the configured SMB host and share using SMBv2/SMBv3, verify read/write access by creating or checking the target folder, and surface distinct user-friendly errors for invalid host/port, unreachable server, authentication failure, missing share, permission denied, or unsupported SMBv1-only server.
- **FR-005**: SMB credentials (password) MUST be stored exclusively in encrypted secure storage on both Android and Desktop, never written to plaintext config files, exports, or application logs, and wiped completely upon **Disconnect**.
- **FR-006**: SMB synchronization MUST use the exact same per-note sync directory layout, manifest, label catalog, binary attachment layout, conflict-copy resolution, and edit-wins-over-delete semantics as **WebDAV / Nextcloud** and **Local Folder**—enabling seamless cross-backend interoperability (e.g., Windows **Local Folder** on a mapped drive + Android **SMB / NAS** on the same share).
- **FR-007**: File writes over SMB MUST write to a temporary file and replace the target file atomically (or safely overwrite when rename is constrained by the SMB server), cleaning up temporary files on failure so peers never observe corrupted partial files.
- **FR-008**: SMB sync MUST support conditional concurrency detection (detecting remote file changes between read and write via file metadata/version fingerprints) so concurrent edits from two devices trigger zero-data-loss conflict copies instead of silent overwrites.
- **FR-009**: SMB sync MUST check network availability before connecting, gracefully enter the Offline state when the device is offline or the SMB server is unreachable on the current network, and automatically resume syncing via debounced on-edit triggers, foreground resume, and periodic background schedules when connectivity returns.
- **FR-010**: SMB sync MUST support all binary attachment types (images, files, audio) referenced by notes and checklists, transferring only missing files to minimize LAN/VPN bandwidth.
- **FR-011**: SMB sync MUST respect the global Sync Encryption feature flag identically to WebDAV and Local Folder (plaintext when disabled; full E2EE if enabled in the future).

### Key Entities *(include if feature involves data)*

- **SMB Sync Configuration**: Stored in existing sync configuration alongside WebDAV and Local Folder fields: backend type (`SMB`), server host (with optional port), share name, remote folder path, username, and optional domain/workgroup.
- **SMB Password Secret**: Stored in existing encrypted secure storage (reusing the sync password secret slot, never duplicated in plaintext).
- **Remote Sync Resource (SMB File/Directory)**: Represents a file or directory on the SMB share with relative path, filename, directory flag, byte size, last-modified timestamp, and change-detection fingerprint (derived from last-modified time and size).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A user with a FRITZ!Box NAS (or any SMBv2/v3 share) can configure and complete their first sync on Android, Windows 11, and Linux in under 2 minutes using the exact same host, share, folder, and credentials on all three devices, with zero third-party sync apps or OS drive mounts required.
- **SC-002**: 100% of note content (text, rich-text formatting, checklists, labels, colors, pins, reminders, note links, and image/file/audio attachments) synchronizes bidirectionally across Android and Desktop over SMB with zero data loss.
- **SC-003**: Concurrent offline edits to the same note on two devices synchronized over SMB result in 0% silent overwrites (100% preserved via conflict copies).
- **SC-004**: Roaming off the home LAN / VPN causes 0 crashes and 0 lost local edits; pending edits sync automatically within 10 seconds of returning to the app once back on home Wi-Fi or VPN.
- **SC-005**: Disconnecting removes 100% of stored SMB credentials from the device while preserving 100% of local notes and attachments.

## Assumptions

- **SMBv2/SMBv3 Standard**: Modern FRITZ!OS (7.x/8.x), Windows 10/11, Linux Samba, Synology, and QNAP all support SMBv2/SMBv3 out of the box. Insecure SMBv1 is intentionally not supported.
- **Remote Access via VPN**: SMB is designed for local networks and VPNs (such as FRITZ!Box's built-in WireGuard VPN). Direct internet exposure of port 445 is neither required nor recommended.
- **No Automatic LAN Discovery in v1**: Users enter the SMB host (e.g., `fritz.box` or `192.168.178.1`) and share name (e.g., `FRITZ.NAS`) directly, ensuring reliable configuration over both local Wi-Fi and WireGuard VPN (where broadcast discovery does not traverse subnets).
- **Single Active Sync Target**: Like WebDAV and Local Folder, a user configures one active sync target at a time per device; switching backends is supported via Synchronization Settings.
