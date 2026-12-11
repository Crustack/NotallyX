# Research & Technical Decisions: Desktop Note & Checklist Editor Parity

**Feature**: `009-desktop-editor-parity`  
**Date**: 2026-12-11

## 1. Built-In Desktop Audio Playback (WAV + M4A/AAC + MP3 + OS Fallback)

- **Decision**: Implement `JvmAudioPlayer : AudioPlayer` in `shared/desktopMain` using JDK 17's built-in `javax.sound.sampled` (`AudioSystem`, `Clip` / `SourceDataLine`) for uncompressed PCM/WAV/AIFF/AU playback, combined with pure-Java `org.jcodec:jcodec:0.2.5` (MP4/M4A demuxer + JAAD AAC decoder) to decode Android's `.m4a` voice recordings into PCM frames, and `com.googlecode.soundlibs:mp3spi:1.9.5.4` (optional SPI for `.mp3`). When a file uses an unsupported codec (e.g., `.opus`, `.flac`, or corrupted container), `JvmAudioPlayer` sets `errorCode` and `PlayAudioRoute` presents a user-friendly "Open in system player" fallback action via `ShareHandler.openFileExternally(...)`.
- **Rationale**:
  - Android's `AudioRecordService` records voice memos in MPEG-4 / AAC (`.m4a`). Standard JDK `javax.sound.sampled` alone cannot decode `.m4a`, so without a pure-JVM MP4+AAC decoder, synced Android voice memos would always fail in-app playback.
  - Pure-Java `jcodec` + `mp3spi` require zero native libraries (no FFmpeg/VLC/JavaFX native bundles per OS/arch), keeping Desktop MSI/DMG/DEB/RPM packaging small and cross-platform.
  - Decoding short voice memos into an in-memory PCM buffer or streaming `SourceDataLine` gives accurate millisecond seek, pause/resume, and duration tracking matching the existing `AudioPlayer` interface (`isPlaying`, `currentPositionMs`, `durationMs`, `errorCode`, `loadAudio`, `play`, `pause`, `seekTo`, `seekBy`, `release`).
- **Alternatives Considered**:
  - *VLCJ / JavaFX Media*: Requires platform-specific native libraries (libVLC or JavaFX native binaries per Windows/macOS/Linux/arm64), bloating installers and complicating CI/headless tests.
  - *JDK `javax.sound.sampled` only*: Cannot play Android's `.m4a` recordings natively; fails SC-001 for synced Android audio.
  - *OS player only*: Rejected by user in Q1 (user chose Option B: built-in playback + attach audio files, no microphone recording).

## 2. Attachment Import, Collision-Safe Storage & Orphan Cleanup

- **Decision**: Create a shared, platform-agnostic `AttachmentStorageHelper` in `shared/commonMain` operating on `PathProvider`, `FileStorage`, and `BaseNoteDao`:
  - **Import**: Copies selected files/images/audio from `PlatformUri` into `pathProvider.getMediaDirectory("Images" | "Files" | "Audios")` under a collision-safe UUID filename (`"${UUID.randomUUID()}.$ext"`), returning `FileAttachment(localName, originalName, mimeType)` or `Audio(name, durationMs, timestamp)` while preserving original display names. Validates readability and image decodability (via `ImageIO.read` on Desktop or stream check) before attaching.
  - **Save Copy**: Uses `FilePicker.createDocument(defaultName, mimeType)` + `FileStorage.openOutputStream(uri)` to export any attached image, file, or audio clip to a user-selected location.
  - **Safe Orphan Cleanup**: When removing an attachment from a note, queries `BaseNoteDao.getAll()` on `Dispatchers.IO` to confirm no other note references the same `localName`/`name` before deleting the file from disk (protecting duplicated notes that share attachment references).
- **Rationale**:
  - Matches Android's exact storage layout (`Images/`, `Files/`, `Audios/`), so existing `AttachmentSyncManager` automatically syncs Desktop-added attachments to Android and vice versa with zero sync protocol changes.
  - Prevents duplicate filename overwrites and protects duplicated notes from losing shared media.
- **Alternatives Considered**:
  - *Referencing original external file paths directly*: Breaks if user moves/deletes the external file and cannot sync cleanly to Android.
  - *Deleting media file unconditionally on attachment removal*: Would break duplicated notes that reference the same attachment file.

## 3. Navigation & Reusable Secondary Screens on Desktop

- **Decision**: Reuse existing `composeApp/commonMain` stateless screens (`ViewImageScreen`, `PlayAudioScreen`, `NoteRemindersScreen`) and add a shared `PickNoteScreen` + common routes (`ViewImageRoute`, `PlayAudioRoute`, `NoteRemindersRoute`, `PickNoteRoute`) registered in `DesktopNavDisplay` under existing `NotallyNavKey` destinations (`ViewImage`, `PlayAudio`, `NoteReminders`, `PickNote`) using Navigation 3's `LocalResultEventBus` (`ImagesDeletedResult`, `AudioDeletedResult`, `RemindersUpdatedResult`, `PickedNoteResult`) — mirroring Android's `NotallyApp.kt`.
- **Rationale**:
  - `ViewImageScreen`, `PlayAudioScreen`, `NoteRemindersScreen`, `NotallyNavKey.*`, and all `NavigationResults` (`ImagesDeletedResult`, `AudioDeletedResult`, `RemindersUpdatedResult`, `PickedNoteResult`) already exist in `composeApp/commonMain`!
  - Wiring them through `LocalResultEventBus` ensures zero architectural divergence between Android and Desktop and makes every flow cleanly testable in Desktop Compose UI tests.
- **Alternatives Considered**:
  - *Inline modal dialogs for image viewer, audio player, reminders, and note picker*: Duplicates existing `commonMain` screens and breaks navigation parity with Android.

## 4. Web Links & Note-to-Note Links on Desktop

- **Decision**:
  - Detect note URLs using existing `String.isNoteUrl()`, `String.getNoteIdFromUrl()`, and `Long.createNoteUrl(type)` in `shared/commonMain/ModelExtensions.kt`.
  - In `EditNoteRoute`:
    - When `LinkClicked` fires on a note URL, show `LinkOptionsDialog(isNoteUrl = true)` where `onOpen` saves current edits, checks if target note exists in `BaseNoteDao`, and navigates to `NotallyNavKey.EditNote` or `NotallyNavKey.EditList` (or displays an informative error dialog/toast if permanently deleted).
    - When `LinkClicked` fires on an external URL/email, `onOpen` invokes `ShareHandler.openUrl(url)` (`DesktopShareHandler` uses `java.awt.Desktop.browse`), surfacing a clear error dialog if the URL is malformed or no browser is registered.
    - When `AddNoteLink` / `UpdateNoteLink` fires, navigate to `NotallyNavKey.PickNote(excludeNoteId)` and insert/update the span upon receiving `PickedNoteResult`.
- **Rationale**: Reuses exact note-link URL encoding (`notallyx://note/<id>` / `notallyx://list/<id>`) that `NoteSyncSerializer` already remaps across Android and Desktop during sync.
- **Alternatives Considered**: None needed — reusing existing URL format is required for cross-device sync compatibility.

## 5. Read-Only View Mode, Idle Auto-Save & Window-Close Flush

- **Decision**:
  - **Read-Only Mode**: Add `readOnly: Boolean` handling to `EditScreen` (title `BasicTextField`), `EditNoteScreen` (body `BasicTextField` — keeping links directly clickable via pointer handler even when read-only), and `EditListScreen` / `ChecklistItemRow` (disable text editing, drag handles, delete buttons, and "Add item" row in `READ_ONLY` mode while keeping checkboxes interactive!). Compute initial `viewMode` from `PreferencesUiModel.defaultListNoteViewMode` (`READ_ONLY`, `EDIT`, or `LAST_USED` falling back to `existingNote.viewMode`), persist `viewMode` on `BaseNote`, and wire `EditAction.TOGGLE_VIEW_MODE` in both `EditNoteRoute` and `EditListRoute`.
  - **Idle Auto-Save**: Run a debounced `LaunchedEffect` keyed on mutable editor state (`title`, `bodyValue`/`items`, `color`, `pinned`, `labels`, `images`, `files`, `audios`, `viewMode`) that waits `autoSaveAfterIdleTime * 1000L` ms (when `> 0`) and invokes `saveNoteSuspend()` / `saveListSuspend()` on `Dispatchers.IO` without resetting selection, focus, or undo/redo stacks.
  - **Window-Close Flush**: Add a thread-safe flush callback registry on `DesktopAppLifecycle` (`registerActiveEditorFlush` returning an unregister handle, invoked via `flushActiveEditors()` inside `checkpoint()` and `shutdown()` before `database.checkpoint()`). Both `EditNoteRoute` and `EditListRoute` register/unregister in `DisposableEffect`, guaranteeing 0% lost edits on direct window close.
- **Rationale**: Solves both long-session crash safety and abrupt window close without interfering with user typing or undo stacks.
- **Alternatives Considered**:
  - *Saving on every keystroke*: Causes excessive SQLite writes and triggers sync invalidation storms.

## 6. Custom Colors, Default Note Color & Editor Preferences on Desktop

- **Decision**: Extend `PreferencesUiModel` (backward-compatibly with default values so existing `desktop_preferences.json` deserializes cleanly) with:
  - `customColors: List<String> = emptyList()` (or full persisted palette override)
  - `defaultNoteColor: String = BaseNote.COLOR_DEFAULT`
  - `editNoteTopActions: List<EditAction>` / `editNoteBottomAction: EditAction` / `editListTopActions: List<EditAction>` / `editListBottomAction: EditAction` (defaulting to standard NotallyX sets)
  - Wire `ColorPickerDialog` callbacks (`onColorSelected`, `onColorChanged`, `onColorDeleted`, `onSetDefaultColor`) in `EditNoteRoute`, `EditListRoute`, and `NotesRoute` so adding/editing/deleting custom hex colors updates `DesktopPreferencesStore` and reassigns affected notes via `BaseNoteDao.changeColor(oldColor, newColor)`.
  - Pass `textSizeNoteEditor`, `dateFormatNoteView`, `timeFormatNoteView`, `listItemSorting`, and configured `topActions`/`bottomAction` from `DesktopPreferencesStore` into `EditNotePreferences` and apply `textSizeSp` in `EditScreen`, `EditNoteScreen`, and `ChecklistItemRow`.
- **Rationale**: Keeps Desktop preferences self-contained in `desktop_preferences.json` with zero Room schema changes (no DB migration required!).
- **Alternatives Considered**:
  - *Adding a Room table for custom colors*: Unnecessary schema churn; Android stores custom colors and default note color in DataStore preferences too.

## 7. Media-Rich HTML & PDF Exports on Desktop

- **Decision**: Pass `imagesRootFolder = pathProvider.getMediaDirectory("Images")` and a JVM `ImageIO`-based `decodeImageDimensions` callback into `BaseNote.toHtml(...)` inside `EditNoteRoute` and `EditListRoute` for both `ExportMimeType.HTML` and `ExportMimeType.PDF`. Ensure `DesktopPdfExporter` allows embedded `data:image/...;base64,...` URIs cleanly (OpenHTMLtoPDF supports Base64 data URIs natively in `<img src="data:image/..."/>` once XHTML is normalized!).
- **Rationale**: `BaseNote.toHtml(...)` in `shared/commonMain` already Base64-encodes images from `imagesRootFolder` — Desktop was simply passing `imagesRootFolder = null`!
- **Alternatives Considered**: Writing relative external image files next to exported HTML (less portable than self-contained Base64 HTML/PDF).
