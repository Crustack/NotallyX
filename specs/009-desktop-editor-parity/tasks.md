---

description: "Ordered implementation tasks for Desktop Note & Checklist Editor Parity"
---

# Tasks: Desktop Note & Checklist Editor Parity

**Input**: Design documents from `/specs/009-desktop-editor-parity/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/desktop-editor-contracts.md`, `quickstart.md`

**Tests**: Included per Constitution Principle VI (Comprehensive Multi-Layer Testing across `:shared`, `:composeApp`, `:desktopApp`, and `:app`).

**Organization**: Tasks are grouped by user story in priority order (`US1`..`US5`) so each story is an independently testable increment.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story label (`[US1]`..`[US5]`) — omitted in Setup, Foundational, and Polish phases
- Every task includes exact repository-relative file paths and verbatim constraints from `data-model.md` / `contracts/`

---

## Phase 1: Setup (Shared Infrastructure & Dependencies)

**Purpose**: Add Desktop pure-JVM audio decoding dependencies and localized string resources shared across stories.

- [X] T001 Add `jcodec = "0.2.5"` (`org.jcodec:jcodec`) and `mp3spi = "1.9.5.4"` (`com.googlecode.soundlibs:mp3spi`) to `gradle/libs.versions.toml` and wire them into `desktopMain` dependencies in `shared/build.gradle.kts`
- [X] T002 [P] Add localized string resources (`attach_audio`, `open_externally`, `audio_playback_unsupported`, `link_note_not_found`, `cant_open_link`, `copied_to_clipboard`, `note_duplicated`, `missing_attachment_file`) to `composeApp/src/commonMain/composeResources/values/strings.xml` and `shared/src/androidMain/res/values/strings.xml`
- [X] T003 [P] Add Compose test tags (`VIEW_IMAGE_SCREEN`, `PLAY_AUDIO_SCREEN`, `PLAY_AUDIO_OPEN_EXTERNAL_BUTTON`, `PICK_NOTE_SCREEN`, `PICK_NOTE_SEARCH_INPUT`, `EDITOR_READ_ONLY_BANNER`, `ADD_SHEET_ATTACH_AUDIO`, `ADD_SHEET_RECORD_AUDIO`) to `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/views/TestTags.kt`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core storage, preference, and lifecycle infrastructure required across multiple user stories.

**⚠️ CRITICAL**: Complete before starting User Stories 1–5.

- [X] T004 [P] Extend `PreferencesUiModel` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsModel.kt` with backward-compatible defaults (`customColors: List<String> = emptyList()`, `defaultNoteColor: String = BaseNote.COLOR_DEFAULT`, `noteTopActions`, `noteBottomAction`, `listTopActions`, `listBottomAction`) and sanitize/persist them (valid `#RRGGBB`/`#AARRGGBB` hex colors deduplicated, max 4 top actions excluding `PIN_TO_STATUS` on Desktop) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopPreferencesStore.kt`
- [X] T005 [P] Add `textSizeSp: Float = 16f` (clamped `10f..36f`), `allowRecordAudio: Boolean = true`, and `allowAttachAudio: Boolean = false` to `EditNotePreferences` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditScreenState.kt`
- [X] T006 [P] Add pending-editor flush hook registry (`registerPendingFlush`, `flushPendingEditors`) invoked before `database.checkpoint()` in `checkpoint()` and `shutdown()` inside `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopAppLifecycle.kt`
- [X] T007 Provide `LocalResultEventBus` inside `CompositionLocalProvider` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt` so secondary routes (`ViewImage`, `PlayAudio`, `NoteReminders`, `PickNote`) can deliver typed Navigation 3 results back to `EditNoteRoute` and `EditListRoute`

**Checkpoint**: Foundation ready — user stories can now be implemented cleanly in priority order.

---

## Phase 3: User Story 1 - Manage Image, File & Audio Attachments in Desktop Editors (Priority: P1) 🎯 MVP

**Goal**: Display images, files, and audio clips inside Desktop text note and checklist editors; import images/files/audio with collision-safe storage and validation; view images full-screen; open files externally; play audio clips via built-in Desktop player with OS-player fallback (no microphone recording on Desktop); save copies and safely delete unreferenced media.

**Independent Test**: Open a note containing synced image, file, and audio attachments on Desktop, attach a new image, PDF, and audio clip from disk, open the image in full-screen viewer, open the PDF externally, play/seek the audio clip, delete an attachment without breaking a duplicated note sharing the same file, save, and reopen.

### Core Services & Audio Player for User Story 1

- [X] T008 [P] [US1] Implement `AttachmentStorageHelper` (`importImages`, `importFiles`, `importAudios`, `saveAttachmentCopy`, `deleteFileIfUnreferenced` with collision-safe UUID filenames, display-name preservation, corrupt image validation, and DB reference check before disk deletion) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/AttachmentStorageHelper.kt`
- [X] T009 [P] [US1] Implement `JvmAudioPlayer : AudioPlayer` (supporting WAV/AIFF/AU via `javax.sound.sampled`, MP4/M4A AAC via `org.jcodec`, MP3 via `mp3spi`, accurate millisecond seek/pause/resume, and clean `ERROR_UNSUPPORTED_FORMAT` / `ERROR_FILE_NOT_FOUND` emission) in `shared/src/desktopMain/kotlin/com/philkes/notallyx/feature/media/audio/JvmAudioPlayer.kt`
- [X] T010 [US1] Bind `JvmAudioPlayer` for `AudioPlayer` and register `AttachmentStorageHelper` (with `ImageIO` image validator and audio duration prober) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt`

### Shared Editor & Media UI Components for User Story 1

- [X] T011 [P] [US1] Add `AttachAudio` action to `EditNoteModel.kt` and `EditListModel.kt`, add `attachAudio()` to `NoteActionHandler.kt`, and update `AddBottomSheet.kt` / `AddNoteBottomSheet.kt` / `EditorDialogs.kt` / `EditScreen.kt` so `allowRecordAudio = false` omits "Record audio" and `allowAttachAudio = true` shows "Attach audio" in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/`
- [X] T012 [P] [US1] Add an optional "Open in system player" fallback button (`onOpenExternalClick`) on playback error in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/media/audio/PlayAudioScreen.kt`
- [X] T013 [P] [US1] Create shared KMP `ViewImageRoute` (full-screen image gallery, share/open externally, save copy via `FilePicker`, delete confirmation with `ImagesDeletedResult`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/media/image/ViewImageRoute.kt`
- [X] T014 [P] [US1] Create shared KMP `PlayAudioRoute` (loads `Audio` from `PathProvider.getMediaDirectory("Audios")`, drives `AudioPlayer` play/pause/seek, offers OS external player fallback on error, save copy, delete confirmation with `AudioDeletedResult`, releases player on dispose) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/media/audio/PlayAudioRoute.kt`

### Editor Route & Desktop Navigation Wiring for User Story 1

- [X] T015 [US1] Wire `images`, `files`, `audios`, `mediaRoot`, `AddNote` bottom sheet (`AddImages`, `AttachFiles`, `AttachAudio`), `ImageClicked` → `ViewImage`, `FileClicked` (open externally / save copy / delete dialog), `FileDelete` (with safe orphan cleanup), `AudioClicked` → `PlayAudio`, `ImagesDeletedResult` / `AudioDeletedResult` handling, and missing/corrupt file error dialogs in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteRoute.kt`
- [X] T016 [US1] Wire `images`, `files`, `audios`, `mediaRoot`, `Add` bottom sheet (`AddImages`, `AttachFiles`, `AttachAudio`), `ImageClicked`, `FileClicked`, `FileDelete`, `AudioClicked`, and result handling identically in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditListRoute.kt`
- [X] T017 [US1] Register `NotallyNavKey.ViewImage` and `NotallyNavKey.PlayAudio` entries in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt` and pass `pathProvider`, `attachmentStorageHelper`, `shareHandler`, and navigation callbacks into `EditNoteRoute` and `EditListRoute`

### Tests for User Story 1

- [X] T018 [P] [US1] Add unit tests for `AttachmentStorageHelper` (collision-safe UUID import, corrupt image rejection, save copy, and reference-counted orphan deletion preserving files referenced by duplicated notes) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/editor/AttachmentStorageHelperTest.kt`
- [X] T019 [P] [US1] Add unit tests for `JvmAudioPlayer` (WAV loading, duration/seek clamping, unsupported format error code, missing file error code, clean release) in `shared/src/desktopTest/kotlin/com/philkes/notallyx/feature/media/audio/JvmAudioPlayerTest.kt`

**Checkpoint**: User Story 1 complete — Desktop editors fully support viewing, adding, playing, saving, and deleting images, files, and audio clips (MVP!).

---

## Phase 4: User Story 2 - Open Web Links & Create/Follow Note-to-Note Links (Priority: P1)

**Goal**: Open external web/email links in the OS browser/mail client and allow inserting and navigating note-to-note links via a searchable in-app note picker (preserving unsaved edits and handling deleted targets cleanly).

**Independent Test**: Create Note A and Note B on Desktop, insert a web URL and a link to Note B inside Note A, click the web URL to invoke `ShareHandler.openUrl`, click the note link to save Note A and navigate directly to Note B, and verify a link to a permanently deleted note shows a clear non-crashing error message.

### Implementation for User Story 2

- [X] T020 [P] [US2] Create shared KMP searchable `PickNoteScreen` and `PickNoteRoute` (filtering out `excludeNoteId`, supporting text search over notes/checklists, displaying note cards, and dispatching picked note via `PickedNoteResult`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/main/routes/picknote/PickNoteScreen.kt` and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/main/routes/picknote/PickNoteRoute.kt`
- [X] T021 [US2] Wire `LinkClicked` (detecting `isNoteUrl()` vs external URL/email, opening external URLs via `ShareHandler.openUrl` with graceful error dialog on failure, opening note links after flushing current note edits with non-crashing missing-note feedback if target was deleted) and `AddNoteLink` / `UpdateNoteLink` + `PickedNoteResult` insertion in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteRoute.kt`
- [X] T022 [US2] Register `NotallyNavKey.PickNote` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt` and wire note-link navigation callbacks (`onOpenLinkedNote`, `onPickNote`) into `EditNoteRoute`

**Checkpoint**: User Stories 1 and 2 both work independently — Desktop editors support full media attachments plus external & cross-note links.

---

## Phase 5: User Story 3 - Complete Editor Actions: Duplicate, Share, Convert & Reminders (Priority: P2)

**Goal**: Eliminate every remaining no-op action in Desktop note & checklist editors by wiring Duplicate, Share (clipboard with user feedback), bidirectional Text Note ↔ Checklist conversion, and full Note Reminders management.

**Independent Test**: Open a text note on Desktop, duplicate it, share/copy it to clipboard, convert a multi-line text note into a checklist (and convert a checklist back to a text note preserving metadata/attachments), and open Reminders to add, edit, and delete one-time and repeating reminders.

### Implementation for User Story 3

- [X] T023 [P] [US3] Implement `NoteEditorOperations` (`convertNoteToList`, `convertListToNote`, `createDuplicate`, `formatForShare` preserving title, color, labels, pinned state, reminders, folder, and attachment references) in `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/NoteEditorOperations.kt`
- [X] T024 [P] [US3] Create shared KMP `NoteRemindersRoute` (wrapping `NoteRemindersScreen`, managing date/time/repetition/monthly-advanced/custom-repetition/delete dialog transitions, persisting updated `Reminder` lists to `BaseNoteDao`, and emitting `RemindersUpdatedResult`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/reminder/NoteRemindersRoute.kt`
- [X] T025 [US3] Wire `EditAction.DUPLICATE`, `EditAction.SHARE` (via `ShareHandler.shareText` with snackbar/status feedback), `EditAction.CONVERT` (text note → checklist via `NoteEditorOperations.convertNoteToList`), `EditAction.REMINDERS` / `ReminderClicked` → `NotallyNavKey.NoteReminders`, and `RemindersUpdatedResult` refresh in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteRoute.kt`
- [X] T026 [US3] Wire `EditAction.DUPLICATE`, `EditAction.SHARE`, `EditAction.CONVERT` (using `NoteEditorOperations.convertListToNote`), `EditAction.REMINDERS` / `ReminderClicked` → `NotallyNavKey.NoteReminders`, and `RemindersUpdatedResult` refresh in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditListRoute.kt`
- [X] T027 [US3] Register `NotallyNavKey.NoteReminders` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt` and pass reminder navigation and `snackbar`/feedback callbacks to `EditNoteRoute` and `EditListRoute`

### Tests for User Story 3

- [X] T028 [P] [US3] Add unit tests for `NoteEditorOperations` (multi-line note→list conversion with blank lines/CRLF, list→note with checked & indented sub-items, duplicate independence with attachment references preserved, share formatting) in `shared/src/commonTest/kotlin/com/philkes/notallyx/feature/editor/NoteEditorOperationsTest.kt`

**Checkpoint**: User Story 3 complete — zero silent no-op menu items remain in Desktop editors.

---

## Phase 6: User Story 4 - Read-Only View Mode, Idle Auto-Save & Custom Colors (Priority: P2)

**Goal**: Support true Read-Only view mode (honoring `defaultListNoteViewMode`), debounced idle auto-save + synchronous window-close flush, and persistent custom hex note colors with default note color inheritance.

**Independent Test**: Set default view mode to Read-Only and idle auto-save to 1s; open a note and verify text cannot be typed while links remain clickable and checklist checkboxes remain toggleable; switch to Edit mode, type text, wait 1.5s and verify persistence without disrupting selection/undo; close window mid-edit and verify 0% lost text; add/edit/delete a custom hex color, set default color, create a new note and confirm it inherits that color across restarts.

### Implementation for User Story 4

- [X] T029 [P] [US4] Enforce `readOnly = noteState.viewMode == NoteViewMode.READ_ONLY` and apply `preferences.textSizeSp` in `EditScreen.kt` (title `BasicTextField`), `EditNoteScreen.kt` (body `BasicTextField` keeping links directly clickable in read-only mode), `EditListScreen.kt` (hide add-item row & disable drag/swipe in read-only mode while keeping checkboxes interactive), and `ChecklistItemRow.kt` (`readOnly` & `textSizeSp` parameters) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/`
- [X] T030 [US4] Implement initial `viewMode` resolution from `defaultListNoteViewMode`, `EditAction.TOGGLE_VIEW_MODE` persistence, debounced idle auto-save (`autoSaveAfterIdleTime` seconds without disturbing cursor/selection/undo stacks, skipping empty new notes), `DesktopAppLifecycle.registerPendingFlush` window-close flush, and persistent custom color callbacks (`onColorChanged`, `onColorDeleted` reassigning notes via `BaseNoteDao`, `onSetDefaultColor`) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteRoute.kt`
- [X] T031 [US4] Implement matching initial `viewMode` resolution, `EditAction.TOGGLE_VIEW_MODE`, debounced idle auto-save, `DesktopAppLifecycle.registerPendingFlush` window-close flush, `listItemSorting` auto-sort behavior, and persistent custom color callbacks in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditListRoute.kt`
- [X] T032 [US4] Wire persistent custom color palette, `defaultNoteColor`, and color change/delete/default callbacks into `NotesRoute` and `DesktopNavDisplay.kt` so newly created notes inherit `defaultNoteColor` and custom colors persist across restarts in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/main/routes/notes/NotesRoute.kt` and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`

**Checkpoint**: User Story 4 complete — Read-Only mode, idle auto-save, window-close flush, and custom colors work seamlessly.

---

## Phase 7: User Story 5 - Media-Rich Exports & Editor Preferences (Priority: P3)

**Goal**: Embed attached images into Desktop HTML and PDF exports and honor configured editor text size, date/time format, and top/bottom toolbar action preferences inside Desktop note & checklist editors.

**Independent Test**: Configure editor text size and note date/time format in Settings, customize editor top/bottom bar actions, open a note with an attached PNG image, verify editor renders at configured text size with customized toolbar actions, and export to HTML and PDF confirming the embedded image appears in both outputs.

### Implementation for User Story 5

- [X] T033 [P] [US5] Pass `imagesRootFolder = pathProvider.getMediaDirectory("Images")` and a JVM `ImageIO` dimension decoder into `BaseNote.toHtml(...)` for `ExportMimeType.HTML` and `ExportMimeType.PDF` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteRoute.kt` and `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditListRoute.kt`, and verify `DesktopPdfExporter.toWellFormedXhtml` preserves Base64 `data:image/...` tags cleanly in `shared/src/desktopMain/kotlin/com/philkes/notallyx/feature/migration/backup/DesktopPdfExporter.kt`
- [X] T034 [US5] Wire `PreferencesUiModel` fields (`textSizeNoteEditor`, `dateFormatNoteView`, `timeFormatNoteView`, `notesSort`, `listItemSorting`, `noteTopActions`, `noteBottomAction`, `listTopActions`, `listBottomAction`) plus `ActionLongClicked` toolbar customization (`ActionSelectionBottomSheet` persisting back to `DesktopPreferencesStore`) in `EditNoteRoute.kt`, `EditListRoute.kt`, and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`
- [X] T035 [P] [US5] Add unit tests verifying HTML and PDF export with an attached PNG image produces Base64-embedded image data and valid PDF output in `shared/src/desktopTest/kotlin/com/philkes/notallyx/feature/migration/backup/DesktopPdfExporterImageTest.kt`

**Checkpoint**: All 5 user stories implemented and independently testable.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Multi-layer UI & integration tests, Koin DI verification, Android regression checks, formatting, and quickstart validation.

- [X] T036 [P] Add shared Compose UI tests covering read-only mode (note & checklist), custom `textSizeSp`, `AddBottomSheet` / `AddNoteBottomSheet` audio flags (`allowRecordAudio = false`, `allowAttachAudio = true`), attachment rendering, and `PlayAudioScreen` OS-player fallback button in `composeApp/src/commonTest/kotlin/com/philkes/notallyx/feature/editor/DesktopEditorParityUiTest.kt`
- [X] T037 [P] Add end-to-end Desktop integration tests covering attachment import/view/delete, note-to-note link insertion & navigation, duplicate/share/convert/reminders flows, idle auto-save + `DesktopAppLifecycle.flushPendingEditors()` shutdown flush, and custom color persistence in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopEditorParityIntegrationTest.kt`
- [X] T038 Run full verification suite (`./gradlew ktfmtFormat :shared:desktopTest :shared:testAndroidHostTest :composeApp:desktopTest :composeApp:testAndroidHostTest :desktopApp:verifyDesktopBuild :app:testDebugUnitTest`) and verify every test & build gate passes with zero regressions

---

## Dependencies & Execution Order

### Phase Dependencies
- **Phase 1 (Setup)**: No dependencies — start immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 — **blocks all User Stories**.
- **Phase 3 (US1 — Attachments, P1 🎯 MVP)**: Depends on Phase 2.
- **Phase 4 (US2 — Web & Note Links, P1)**: Depends on Phase 2 (integrates smoothly after US1 edits to `EditNoteRoute` / `DesktopNavDisplay`).
- **Phase 5 (US3 — Editor Actions & Reminders, P2)**: Depends on Phase 2.
- **Phase 6 (US4 — Read-Only, Idle Auto-Save & Custom Colors, P2)**: Depends on Phase 2.
- **Phase 7 (US5 — Media-Rich Exports & Preferences, P3)**: Depends on Phase 2 + US1 (`pathProvider` media root) + US4 (`DesktopPreferencesStore` extensions).
- **Phase 8 (Polish)**: Depends on all User Stories (US1–US5).

### Parallel Opportunities
- **Phase 1**: `T002` and `T003` can run in parallel with `T001`.
- **Phase 2**: `T004`, `T005`, and `T006` touch independent files and can run in parallel.
- **US1**: `T008`, `T009`, `T011`, `T012`, `T013`, `T014` all target separate files and can be built in parallel before wiring `T015`–`T017`.
- **US3**: `T023` (`NoteEditorOperations`) and `T024` (`NoteRemindersRoute`) can run in parallel.
- **Polish**: `T036` (`:composeApp` UI tests) and `T037` (`:desktopApp` integration tests) can run in parallel before `T038`.

## Parallel Example: User Story 1

```bash
# Build independent US1 components in parallel:
Task T008: AttachmentStorageHelper in shared/src/commonMain/.../AttachmentStorageHelper.kt
Task T009: JvmAudioPlayer in shared/src/desktopMain/.../JvmAudioPlayer.kt
Task T011: AddBottomSheet / AddNoteBottomSheet audio flags in composeApp/src/commonMain/.../
Task T012: PlayAudioScreen OS-fallback button in composeApp/src/commonMain/.../PlayAudioScreen.kt
Task T013: ViewImageRoute in composeApp/src/commonMain/.../ViewImageRoute.kt
Task T014: PlayAudioRoute in composeApp/src/commonMain/.../PlayAudioRoute.kt
```

## Implementation Strategy

### MVP First (User Story 1 Only)
1. Complete Phase 1 (Setup) + Phase 2 (Foundational).
2. Complete Phase 3 (User Story 1 — Attachments: Images, Files, Audio playback + attach).
3. Validate independently via `AttachmentStorageHelperTest` + `JvmAudioPlayerTest` + Desktop run.

### Incremental Delivery
1. Setup + Foundational → Core foundation ready.
2. **US1 (P1)** → Attachments + full-screen image viewer + built-in audio player.
3. **US2 (P1)** → Web links + PickNote + note-to-note navigation.
4. **US3 (P2)** → Duplicate, Share, Convert Note→List, Note Reminders.
5. **US4 (P2)** → Read-Only mode, Idle Auto-Save + Window-Close flush, Custom Colors.
6. **US5 (P3)** → Embedded-image HTML/PDF exports + full editor preferences.
7. **Polish** → Cross-platform Compose UI tests, Desktop E2E integration tests, `ktfmtFormat`, full build & Android regression verification.
