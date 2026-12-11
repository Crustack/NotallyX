# Feature Specification: Desktop Reminder Notifications

**Feature Branch**: `011-desktop-reminder-notifications`

**Created**: 2026-12-11

**Status**: Draft

**Input**: User description: "support proper Reminders as desktop notifications on desktop. I guess there is no direct equivalent of Pin to status bar for desktop"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Receive Timely Native Desktop Notifications for Due Reminders (Priority: P1)

A user running NotallyX on Desktop (Linux, macOS, or Windows) creates a reminder on a text note or task list for a future date and time. When that scheduled time arrives, the operating system displays a native desktop notification containing the note's title (or a sensible fallback for untitled notes) and a brief preview of its content or checklist items, alerting the user even when the NotallyX window is unfocused or minimized.

**Why this priority**: Delivering real, on-time desktop notifications when reminders become due is the core value of this feature; currently Desktop only stores reminder dates without ever alerting the user.

**Independent Test**: Open NotallyX Desktop, create a note with a reminder set 1 minute in the future, minimize or unfocus the window, wait for the scheduled time, and verify a native desktop notification appears with the note's title and content preview (and an in-app fallback alert appears if OS notifications are unavailable).

**Acceptance Scenarios**:

1. **Given** a text note with a title, body, and an upcoming reminder on Desktop, **When** the scheduled reminder date and time are reached, **Then** a native OS desktop notification is displayed showing the note title and a concise body preview.
2. **Given** a task list note with unchecked items and an upcoming reminder on Desktop, **When** the scheduled reminder time is reached, **Then** a native OS desktop notification is displayed showing the list title and a preview of its checklist items.
3. **Given** an untitled note with a due reminder, **When** the reminder triggers, **Then** the notification displays a clear fallback title (rather than blank text) alongside the content preview.
4. **Given** a reminder triggers on a desktop environment where OS desktop notifications are disabled or unsupported, **When** the scheduled time is reached, **Then** NotallyX falls back gracefully to a non-crashing in-app reminder alert banner/dialog so the user is still notified.

---

### User Story 2 - Repeating Reminders & Full Reminder Lifecycle Synchronization (Priority: P1)

A user configures recurring reminders (minutes, hours, days, weeks, months, or years), edits or deletes reminders, archives or deletes notes, or synchronizes reminder changes from an Android device via WebDAV/Local Folder sync. NotallyX Desktop keeps its active reminder schedule continuously synchronized—automatically scheduling the next occurrence after a repeating reminder fires, cancelling pending alerts when a reminder or note is removed/archived/deleted, and scheduling newly synced reminders without requiring an app restart.

**Why this priority**: Unreliable cancellations (ghost alerts for deleted notes) or broken repeating schedules quickly erode user trust in a reminder system.

**Independent Test**: Schedule a repeating reminder (e.g., every 1 minute), observe it firing twice consecutively; then edit its time, cancel it, archive/delete a note with a reminder, and simulate an incoming synced reminder update—verifying each change immediately updates active scheduled notifications with zero duplicate or orphaned alerts.

**Acceptance Scenarios**:

1. **Given** a note with a repeating reminder (e.g., every 5 minutes, daily, weekly, monthly, or yearly), **When** an occurrence fires on Desktop, **Then** the notification is shown and the next scheduled occurrence is automatically queued without user intervention.
2. **Given** a note with a scheduled upcoming reminder, **When** the user edits the reminder's time or repetition or deletes the reminder, **Then** the previous pending alert is cancelled and (if edited) replaced with the updated schedule.
3. **Given** a note with active reminders, **When** the user moves the note to Deleted or Archived or permanently deletes it, **Then** all pending desktop notifications for that note are immediately cancelled; if the note is restored from Deleted/Archived while reminders are still upcoming, those reminders are rescheduled.
4. **Given** a reminder is added, edited, or deleted on Android and synchronized to Desktop, **When** sync completes on Desktop, **Then** Desktop immediately schedules, updates, or cancels the corresponding desktop notifications without restarting the app.

---

### User Story 3 - Open the Associated Note from a Reminder Notification (Priority: P2)

When a desktop reminder notification appears (or when an in-app fallback alert is shown), the user clicks or activates the notification to bring the NotallyX Desktop window to the foreground and navigate directly to the corresponding text note or task list so they can act on it immediately.

**Why this priority**: Turning passive notifications into actionable deep links matches Android's reminder experience and eliminates manual searching for the reminded note.

**Independent Test**: Trigger a desktop reminder notification (or fallback alert) while NotallyX Desktop is unfocused or showing a different screen, click the notification/action, and verify the window focuses and opens the exact matching note or checklist.

**Acceptance Scenarios**:

1. **Given** a desktop reminder notification is displayed for a text note while NotallyX is minimized or showing the Notes overview, **When** the user clicks the notification (on platforms supporting notification click callbacks) or clicks the in-app alert's Open action, **Then** the NotallyX window comes to the foreground and opens that text note.
2. **Given** a desktop reminder notification is displayed for a task list, **When** the user activates it, **Then** the NotallyX window comes to the foreground and opens that task list.
3. **Given** the associated note was deleted after the notification appeared, **When** the user activates the notification, **Then** NotallyX handles the missing note gracefully without crashing (e.g., bringing the window to focus and informing the user).

---

### User Story 4 - Missed-Reminder Catch-Up & Automatic Restoration Across App Restarts (Priority: P2)

A user closes or restarts NotallyX Desktop between scheduling a reminder and the reminder's due time. Reminders deliver natively while NotallyX Desktop is open (including when minimized), closing the window exits the app cleanly with zero background tray/daemon footprint, all upcoming reminders are automatically restored on next launch, and any reminders that became due while the app was closed are surfaced concisely on launch without flooding the user or repeating already-delivered alerts.

**Why this priority**: Desktop users expect closing a window to exit cleanly while still being reliably informed of any reminders that became due while the app was closed, without duplicate spam on subsequent restarts.

**Independent Test**: Schedule both an upcoming reminder and a soon-due reminder, close NotallyX Desktop, wait until the first reminder's time passes, relaunch NotallyX Desktop, and verify that the missed reminder is surfaced concisely once on launch, the upcoming reminder is automatically scheduled for its future time, and relaunching a second time does NOT re-trigger the already-surfaced missed reminder.

**Acceptance Scenarios**:

1. **Given** a user has notes with future reminders and restarts NotallyX Desktop, **When** the app launches, **Then** all upcoming reminders across active notes are automatically loaded and scheduled without the user opening each note.
2. **Given** one or more reminders became due while NotallyX Desktop was closed (and have not yet been delivered on Desktop), **When** the user launches NotallyX Desktop, **Then** missed reminders are surfaced concisely (individually for up to a small batch or grouped into a clear summary notification/alert when multiple reminders were missed) without flooding the screen.
3. **Given** a one-time reminder was already delivered (either live or as a missed-reminder catch-up), **When** the user restarts the app or sync runs again, **Then** the same already-delivered occurrence is NOT fired again as a duplicate.
4. **Given** a repeating reminder missed one or more intervals while NotallyX Desktop was closed, **When** the user launches NotallyX Desktop, **Then** the user receives at most one missed-reminder catch-up notification for that reminder and the scheduler advances directly to the next future occurrence (rather than firing a burst of every skipped past interval).

---

### User Story 5 - Clear Desktop Parity & Documentation Alignment (Priority: P3)

A user reading the Reminders documentation or using NotallyX Desktop sees accurate, honest guidance: Desktop supports creating, managing, syncing, and receiving native desktop reminder notifications, while **Pin Note to Status Bar** remains clearly marked as an Android-only feature (with no cluttering or non-functional status-bar pinning UI shown on Desktop).

**Why this priority**: Keeps user expectations and documentation aligned with actual product capabilities.

**Independent Test**: Verify that Desktop's note editor and overflow menus do not expose a non-functional "Pin to status bar" action, and inspect the Reminders documentation page to confirm Desktop notification behavior is accurately documented while Pin to Status Bar remains marked Android-only.

**Acceptance Scenarios**:

1. **Given** a user opens a note or list on NotallyX Desktop, **When** they inspect editor actions and menus, **Then** Reminders actions are available and functional, while Android-only **Pin to Status Bar** remains hidden.
2. **Given** a user opens the Reminders documentation page (or clicks the `?` help button from Reminders on Desktop), **When** they read the page, **Then** it clearly documents native desktop notification support on Windows, macOS, and Linux, and notes that **Pin Note to Status Bar** is Android-only.

---

### Edge Cases

- **System clock / sleep-wake drift**: If the user's laptop sleeps across a reminder's due time and wakes up later while NotallyX is open, the scheduler MUST detect elapsed due reminders promptly upon wake rather than staying stuck on a stale pre-sleep timer.
- **Multiple reminders due simultaneously**: If two or more reminders trigger at the same minute (or upon wake/launch), each reminder MUST be processed cleanly without losing notifications or blocking the UI thread.
- **Long note bodies or special characters**: Note titles or bodies containing quotes, newlines, shell metacharacters, emojis, or very long text MUST be safely truncated and escaped so native OS notifications display cleanly without formatting corruption or command-injection risk.
- **Headless / unsupported notification environments**: In headless test runs or minimalist Linux desktop environments without a running notification daemon, attempting to show a native notification MUST fail safely and never crash the app or block background scheduling.
- **No "Pin to Status Bar" on Desktop**: Attempting to invoke status-bar pinning on Desktop remains a safe no-op and is not exposed in Desktop UI.
- **Graceful shutdown**: When NotallyX Desktop exits cleanly, all background reminder timers MUST be cancelled cleanly so the process exits promptly without dangling background threads.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: NotallyX Desktop MUST schedule and deliver native operating-system desktop notifications for due note and task-list reminders across Linux, macOS, and Windows.
- **FR-002**: Each desktop reminder notification MUST display the note's title (or a localized fallback title when untitled) and a clean, length-bounded preview of the note's body text or checklist items.
- **FR-003**: NotallyX Desktop MUST support both one-time reminders and all existing NotallyX repeating reminder intervals (minutes, hours, days, weeks, months including nth-weekday monthly schedules, and years), automatically scheduling the next occurrence whenever a repeating reminder triggers.
- **FR-004**: On startup, NotallyX Desktop MUST automatically load all active (non-archived, non-deleted) notes with reminders and schedule all upcoming reminders without user action.
- **FR-005**: Adding, editing, or deleting a reminder on Desktop MUST immediately schedule, reschedule, or cancel the corresponding pending desktop notification.
- **FR-006**: Archiving, moving to Deleted, or permanently deleting a note MUST immediately cancel all pending desktop notifications for that note; restoring a note back to active Notes MUST reschedule any remaining upcoming reminders.
- **FR-007**: Reminder additions, edits, or removals arriving via Cross-Device Synchronization (WebDAV or Local Folder) MUST automatically reconcile active desktop reminder schedules without restarting the app.
- **FR-008**: Reminder notifications MUST fire while NotallyX Desktop is open (including when minimized); closing the Desktop window MUST exit the application cleanly without running a persistent system-tray icon or background daemon. On startup, NotallyX Desktop MUST detect any unnotified reminders that became due since the previous session, surface them concisely (coalescing into a summary notification/alert when many reminders were missed at once, and collapsing multiple missed intervals of a repeating reminder into a single catch-up alert), record them as delivered so subsequent restarts do not repeat them, and schedule the next future occurrence for repeating reminders.
- **FR-009**: Activating/clicking a desktop reminder notification (where supported by the operating system) or its in-app fallback alert MUST bring the NotallyX Desktop window to focus and navigate directly to the corresponding note or task list (handling deleted notes gracefully).
- **FR-010**: If native OS notification delivery fails or is unavailable in the user's desktop environment, NotallyX Desktop MUST fall back gracefully to an unobtrusive, non-crashing in-app reminder alert (with an action to open the note) rather than silently dropping the reminder or crashing.
- **FR-011**: Special characters, newlines, and long text in note titles and previews MUST be safely sanitized/escaped and length-bounded before handing off to OS notification facilities.
- **FR-012**: Reminder scheduling MUST tolerate system sleep/wake transitions and clock changes without missing due reminders or firing duplicate notifications for already-delivered one-time occurrences.
- **FR-013**: **Pin Note to Status Bar** MUST remain Android-only (hidden in Desktop UI and a safe no-op on Desktop).
- **FR-014**: Closing/exiting NotallyX Desktop MUST cleanly stop all active reminder timers without delaying shutdown or leaving lingering background processes.
- **FR-015**: All new user-facing notification labels, fallback titles, alert actions, and settings (if any) MUST use localized string resources rather than hardcoded strings.
- **FR-016**: The Reminders documentation page MUST be updated to accurately describe Desktop notification delivery across Linux, macOS, and Windows while continuing to note that **Pin Note to Status Bar** is Android-only.

### Key Entities

- **Reminder**: An existing scheduled alert attached to a note, defined by its unique identifier within the note, scheduled date/time, optional repetition rule (interval value, time unit, and optional monthly weekday occurrence), and visibility/delivery state.
- **Scheduled Desktop Notification**: An active pending alert tracked by the Desktop reminder scheduler for a specific `(noteId, reminderId)` pair and next trigger timestamp.
- **Desktop Notification Payload**: The sanitized, display-ready representation sent to the OS notification system or in-app fallback, consisting of target `noteId`, note type (text note vs. task list), title, truncated content preview, and reminder identifier.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Due reminders on Desktop trigger a native desktop notification (or in-app fallback when OS notifications are unavailable) within 5 seconds of their scheduled time while the scheduler is active.
- **SC-002**: 100% of supported repeating reminder types (minutes, hours, days, weeks, months, nth-weekday months, years) automatically compute and deliver consecutive occurrences accurately without duplicate triggers.
- **SC-003**: 100% of reminder lifecycle mutations (create, edit, delete, note archive/delete/restore, and cross-device sync updates) reflect in the active Desktop reminder schedule within 2 seconds without restarting the app.
- **SC-004**: 100% of automated scheduler, notification-formatting, sleep/wake recovery, and lifecycle unit/integration tests pass across Desktop verification runs with zero crashes in headless environments.
- **SC-005**: Application exit completes cleanly within 2 seconds with zero lingering background reminder timers or daemon threads.
- **SC-006**: The updated Reminders documentation page builds cleanly with zero broken links and accurately distinguishes Desktop notification support from Android-only status-bar pinning.

## Assumptions

- **Existing UI & data model reused**: Desktop already provides full UI for viewing, filtering, creating, editing, and deleting reminders (`Reminders` overview and per-note reminders editor) and stores reminders in the shared local database; no database schema migration is required unless tracking last-delivered state needs lightweight local metadata.
- **Offline-first & zero telemetry**: All reminder scheduling and notification delivery happen strictly locally on the user's machine with zero external services or background network calls.
- **Cross-OS native notifications**: Linux, macOS, and Windows each have standard OS-native notification mechanisms, and an in-app fallback ensures reminders still surface reliably even on minimal desktop environments or headless setups.
- **No Pin-to-Status-Bar equivalent on Desktop**: Per user guidance, persistent Android status-bar pinning has no direct cross-platform desktop equivalent and remains Android-only.
