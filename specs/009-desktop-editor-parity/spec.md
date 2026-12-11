# Feature Specification: Desktop Note & Checklist Editor Parity

**Feature Branch**: `009-desktop-editor-parity`

**Created**: 2026-12-11

**Status**: Draft

**Input**: User description: "close the Note & Checklist Editor gaps between Android and Desktop"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Manage Image, File & Audio Attachments in Desktop Editors (Priority: P1)

A user opens a text note or checklist on Desktop—either newly created or synchronized from their Android phone—and wants to view existing image, file, and audio attachments, add new images or documents from their computer, inspect images in a full-screen viewer, open attached files in their default desktop applications, and remove unwanted attachments.

**Why this priority**: Attachments are the most visible parity gap between Android and Desktop. Users who attach photos, PDFs, or voice memos on Android currently cannot see or interact with them when opening the note on Desktop, nor attach files while working on their PC.

**Independent Test**: Open a note containing synced image, file, and audio attachments on Desktop, add a new image and PDF from the computer, view an image full-screen, open a PDF externally, delete one attachment, save, and reopen to verify all attachment changes persist cleanly without affecting other notes.

**Acceptance Scenarios**:

1. **Given** a text note or checklist has attached images, **When** the user opens it in the Desktop editor, **Then** all attached images appear in an attachment strip inside the editor and clicking any image opens a full-screen viewer supporting navigation between images, saving a copy to disk, and deleting the image from the note.
2. **Given** a user is editing a note or checklist on Desktop, **When** they choose "Add images" or "Attach files" and pick one or more files from their computer, **Then** the selected files are copied into the application's private media storage, displayed immediately in the editor, and retained even if the original source files are later moved or deleted.
3. **Given** a note or checklist contains attached files (such as PDFs or documents), **When** the user clicks an attached file on Desktop, **Then** the file opens in the operating system's default application for that file type, and the user also has an option to save a copy or detach/delete the file from the note.
4. **Given** a note or checklist contains audio attachments (such as voice memos synced from Android), **When** the user clicks an audio attachment in the Desktop editor, **Then** an in-app audio player opens with play, pause, seek, save-copy, and delete controls, and the user can also attach existing audio files from their computer (with microphone recording omitted on Desktop).
5. **Given** a user removes an attachment from a note or checklist on Desktop, **When** the note is saved, **Then** the attachment is no longer shown on the note and its media file is cleaned up only if no other note references it.

---

### User Story 2 - Open Web Links & Create/Follow Note-to-Note Links (Priority: P1)

A user reading or writing a text note on Desktop clicks a web URL, email address, or link to another note to navigate directly to it, and inserts links to other notes or checklists using an in-app note picker.

**Why this priority**: Links are core to personal knowledge management and cross-referenced notes. Today on Desktop, clicking "Open" on a link silently dismisses the dialog without navigating, and note-to-note links created on Android cannot be followed or created on Desktop.

**Independent Test**: Create Note A and Note B on Desktop, insert a web link and a note link pointing to Note B inside Note A, click the web link to launch the system browser, and click the note link to navigate directly into Note B.

**Acceptance Scenarios**:

1. **Given** a text note contains a web URL or email link, **When** the user clicks the link and selects "Open", **Then** the operating system's default browser or mail client opens the destination.
2. **Given** a user is editing a text note on Desktop, **When** they invoke "Link to note" from the link dialog or formatting menu, **Then** an in-app note picker lists existing notes and checklists (excluding the current note) with search/filter support, and selecting one inserts a clickable link to that target note.
3. **Given** a text note contains a link to another note or checklist (created on Desktop or synced from Android), **When** the user clicks the note link and chooses "Open", **Then** the Desktop app navigates directly to the linked note or checklist editor (preserving unsaved edits in the current note first).
4. **Given** a text note contains a link whose target note was permanently deleted, **When** the user tries to open that link, **Then** the app displays a clear, non-crashing message explaining that the linked note no longer exists.

---

### User Story 3 - Complete Editor Actions: Duplicate, Share, Convert & Reminders (Priority: P2)

A user editing a note or checklist on Desktop uses the full set of editor actions available on Android: duplicating the note, copying/sharing its content, converting between a text note and a checklist in either direction, and managing reminders attached to the note.

**Why this priority**: Currently several menu items in the Desktop editor either do nothing or only work in one direction (list-to-note works, note-to-list does not; duplicate, share, and note reminders are unwired), creating broken expectations for users switching between Android and Desktop.

**Independent Test**: Open a text note on Desktop, duplicate it, copy/share it to the clipboard, convert a multi-line text note into a checklist (and convert a checklist back to a text note), and add/edit/delete a reminder on the note, verifying every action persists and reflects accurately in the notes list.

**Acceptance Scenarios**:

1. **Given** a user has a text note or checklist open on Desktop, **When** they select "Duplicate", **Then** a new independent copy is created with identical title, body/items, formatting, color, labels, and attachment references (leaving the original unchanged), and the user receives confirmation.
2. **Given** a user has a text note or checklist open on Desktop, **When** they select "Share", **Then** the formatted plain-text title and body/items are copied to the system clipboard and a brief confirmation message is shown.
3. **Given** a user has a text note with multiple lines of text open on Desktop, **When** they select "Convert to list", **Then** the note converts into a checklist with each non-empty line becoming an unchecked checklist item while preserving title, color, labels, pinned state, reminders, and attachments.
4. **Given** a user has a text note or checklist open on Desktop, **When** they select "Reminders", **Then** they can view all reminders attached to that note, add a new one-time or repeating reminder with date and time, edit an existing reminder, or delete a reminder, and the updated reminders persist and synchronize to Android.

---

### User Story 4 - Read-Only View Mode, Idle Auto-Save & Custom Colors (Priority: P2)

A user on Desktop wants to safely read or check off long notes and checklists in read-only mode without accidentally altering text, rely on automatic saving during long editing sessions, and pick or customize note colors identically to Android.

**Why this priority**: Prevents accidental edits and data loss during extended desktop writing sessions, and ensures color organization and default note styling stay consistent with Android.

**Independent Test**: Configure default view mode to Read-Only and idle auto-save to 5 seconds; open a note and verify text cannot be accidentally typed until switching to Edit mode; type text and pause for 5 seconds without leaving the editor, then confirm the changes are persisted; create a custom hex color, set it as default, and verify a newly created note inherits that custom color.

**Acceptance Scenarios**:

1. **Given** the user's "Default note/list view mode" preference is set to Read-Only (or a note was last left in Read-Only mode when set to Last Used), **When** the user opens a text note or checklist on Desktop, **Then** it opens in read-only mode (links are directly clickable and checklist items remain checkable without opening text editing), and an explicit toggle switches cleanly between Read-Only and Edit modes.
2. **Given** a user has configured an idle auto-save interval (e.g., 5 seconds), **When** they type edits in a note or checklist on Desktop and pause typing for that duration, **Then** the note is saved automatically in the background without disrupting cursor position, selection, or undo history.
3. **Given** a user opens the color picker from a Desktop editor or note list, **When** they add a custom hex color, edit an existing custom color, delete a custom color, or mark a color as the default note color, **Then** the custom palette and default color persist across app restarts, newly created notes automatically use the default color, and deleting a color reassigns notes using it to the chosen replacement color.

---

### User Story 5 - Media-Rich Exports & Editor Preferences (Priority: P3)

A user exporting a note with images from Desktop to HTML or PDF receives an export that includes those images, and sees their configured editor text size, date/time format, and toolbar preferences respected in Desktop editors.

**Why this priority**: Polishes the remaining Desktop editor discrepancies so exported documents match Android output and user settings consistently apply on Desktop.

**Independent Test**: Open a note containing an image on Desktop, adjust editor text size in Settings, verify the editor reflects the chosen text size and configured action bar buttons, and export the note to HTML and PDF confirming the embedded image appears in both outputs.

**Acceptance Scenarios**:

1. **Given** a note or checklist contains attached images, **When** the user exports it to HTML or PDF on Desktop, **Then** the attached images are included in the exported HTML/PDF document rather than omitted.
2. **Given** the user customizes editor text size, note date/time format, or note/list editor toolbar preferences in Settings, **When** they open a note or checklist on Desktop, **Then** the editor renders text at the configured size, formats timestamps accordingly, and displays the configured toolbar actions.

---

### Edge Cases

- **Missing local attachment file**: If a note references an attachment whose file is missing on disk (e.g., before a sync finishes or after manual disk deletion), the Desktop editor displays a clear placeholder/warning state instead of crashing, and still allows editing the rest of the note or removing the broken attachment reference.
- **Unsupported or oversized file attachment**: If a user selects an unreadable file or an image file that cannot be decoded, the editor shows a clear error message and leaves the note intact without adding a broken attachment entry.
- **Duplicate filename on attachment import**: Attaching two different files with the same original filename (e.g., `receipt.pdf` from two folders) stores each under a unique internal filename so neither overwrites the other, while preserving their human-readable display names.
- **Idle auto-save on empty new note**: A brand-new note with blank title, blank body/items, and zero attachments must NOT create an empty junk record on idle auto-save or back navigation.
- **Window close with unsaved edits**: Closing the Desktop window directly while editing a note or checklist flushes pending edits to disk before shutdown so no typed changes are lost.
- **Converting a formatted text note to a checklist**: Converting a text note containing rich-text formatting or blank lines splits meaningful lines cleanly into checklist items without crashing or losing the note's title, labels, color, or attachments.
- **Broken or circular note links**: Linking Note A → Note B → Note A navigates cleanly without infinite recursion or unbounded stack growth, and opening a link to a moved-to-trash note still opens or informs the user predictably.
- **External link with malformed URL**: Clicking a malformed URL or attempting to open a link on a desktop environment without a registered browser shows an informative message instead of throwing an unhandled error.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Desktop text note and checklist editors MUST display all images, files, and audio attachments associated with the open note, including attachments synchronized from Android.
- **FR-002**: Desktop text note and checklist editors MUST allow users to add one or more image attachments and general file attachments from the local filesystem, copying them into private application media storage with collision-safe internal filenames while retaining original display names.
- **FR-003**: Desktop MUST provide a full-screen image viewer accessible by clicking any image in a note or checklist editor, supporting viewing multiple images in sequence, saving a copy to a user-chosen location, and deleting images from the note.
- **FR-004**: Desktop MUST allow users to open any attached file in the operating system's default application, save a copy to a user-chosen location, or remove the attachment from the note.
- **FR-005**: Desktop text note and checklist editors MUST display attached audio clips, provide built-in in-app audio playback (play, pause, seek, elapsed/total duration, save copy, and delete), and allow attaching existing audio files from the local filesystem; microphone recording UI and actions MUST be omitted on Desktop. If an audio format cannot be decoded by the built-in player, the app MUST offer a clear fallback to open the audio file in the operating system's default media player.
- **FR-006**: Removing an attachment from a note or checklist on Desktop MUST delete the underlying media file from local storage only if no other note references that file.
- **FR-007**: Clicking "Open" on a web URL, email address, or external link inside a Desktop text note MUST launch the operating system's default handler (browser or mail client) and handle failures gracefully with a user-visible message.
- **FR-008**: Desktop text note editor MUST allow users to insert links to other existing notes or checklists via an in-app note picker (with search filtering and excluding the current note) and open any note-to-note link directly inside the app after persisting current edits.
- **FR-009**: Desktop text note and checklist editors MUST support duplicating the current note (creating a new independent copy with all text/items, formatting, color, labels, and attachment references).
- **FR-010**: Desktop text note and checklist editors MUST support sharing the current note's content by copying its formatted text representation to the system clipboard with user feedback.
- **FR-011**: Desktop text note editor MUST support converting a text note into a checklist (splitting lines into checklist items while preserving metadata and attachments), matching the existing checklist-to-note conversion in the opposite direction.
- **FR-012**: Desktop text note and checklist editors MUST allow users to open a note-reminders manager to view, add, edit, and delete one-time and repeating reminders attached to the note, persisting changes to the local database.
- **FR-013**: Desktop text note and checklist editors MUST support switching between Edit mode and Read-Only mode, honoring the user's configured default view mode preference (Read-Only, Edit, or Last Used) and persisting per-note view mode when applicable.
- **FR-014**: Desktop text note and checklist editors MUST automatically save non-empty changes after the user's configured idle auto-save interval (when enabled) and upon navigating away or closing the application window, without disrupting active typing, cursor selection, or undo/redo stacks.
- **FR-015**: Desktop note and checklist editors MUST support persistent custom note colors (add, edit, delete with reassignment, and set default note color) so new notes inherit the configured default color and custom colors persist across restarts.
- **FR-016**: Desktop HTML and PDF note exports MUST resolve and include attached images from local media storage when present.
- **FR-017**: Desktop text note and checklist editors MUST apply the user's configured editor text size, note date/time format, list item auto-sorting, and editor toolbar action preferences.

### Key Entities *(include if feature involves data)*

- **Note Attachment (Image / File / Audio)**: A media reference attached to a note or checklist consisting of a unique internal filename, original display name, media type (and duration/timestamp for audio), backed by a file in local private media storage.
- **Note Link**: A formatted text span inside a text note pointing either to an external URL/URI or to another NotallyX note/checklist by identifier and type.
- **Note Reminder**: A scheduled date/time entry attached to a note or checklist, optionally with a recurring repetition rule (interval and unit).
- **Custom Color Palette & Default Color**: User-defined custom hex colors and a preferred default note color persisted in Desktop preferences alongside existing display/editor settings.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of note and checklist attachment types synchronized from Android (images, files, and audio clips) are visible and accessible inside Desktop editors with zero data loss or broken references.
- **SC-002**: Users can attach an image or file from their computer to a note or checklist on Desktop, view/open it, and verify it persists across an app restart in under 30 seconds.
- **SC-003**: 100% of editor menu actions displayed in the Desktop text note and checklist editors perform their expected action with zero silent no-op buttons.
- **SC-004**: Users can insert a note-to-note link and navigate to the linked note (or open an external web link) in 2 clicks or fewer, with unsaved edits preserved 100% of the time.
- **SC-005**: With idle auto-save enabled, edits typed into a Desktop note or checklist are automatically persisted within the configured idle threshold plus 1 second, and closing the Desktop window mid-edit results in 0% lost text.
- **SC-006**: Exporting a note containing images to HTML or PDF on Desktop produces a valid output document containing 100% of its available attached images.

## Assumptions

- **Existing Sync Compatibility**: Attachments added or deleted on Desktop reuse the existing internal media storage layout so cross-device synchronization automatically propagates Desktop attachment changes to Android without protocol changes.
- **Out of Scope — Microphone Recording & Standalone Plain-Text Files**: Microphone audio recording on Desktop and opening/editing standalone external plain-text files outside the NotallyX database are intentionally excluded so Desktop remains focused on NotallyX notes, checklists, and synced media.
- **Desktop Reminder OS Notifications**: This specification covers managing (viewing, adding, editing, deleting) reminders inside Desktop note and checklist editors and persisting them for sync with Android; native OS desktop alarm notifications/daemons remain out of scope for this feature and can be addressed separately under the Reminders & Background Tasks track.
- **Non-Editor Overview Gaps**: Overview/navigation gaps outside the Note & Checklist Editor (such as dynamic sidebar labels, backup/import settings, and multi-select bulk actions on secondary lists) are out of scope for this specification and tracked separately.
- **Offline-First Operation**: All Desktop editor features (attachments, note links, conversion, duplication, reminders editing, custom colors, exports) function fully offline without requiring network access.
