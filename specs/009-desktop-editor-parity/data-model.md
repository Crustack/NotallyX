# Data Model: Desktop Note & Checklist Editor Parity

**Feature**: `009-desktop-editor-parity`  
**Date**: 2026-12-11

No Room database schema changes (stays at `DATABASE_VERSION = 12`). All note fields (`images`, `files`, `audios`, `spans`, `reminders`, `viewMode`, `color`, `items`, `type`) already exist in `BaseNote`.

## 1. Existing Persisted Entities Reused (`BaseNote`)

- **`BaseNote.images: List<FileAttachment>`**:
  - `localName: String` — unique UUID-based filename inside `PathProvider.getMediaDirectory("Images")`
  - `originalName: String` — human-readable filename from user's computer
  - `mimeType: String` — detected image MIME type (e.g., `image/png`, `image/jpeg`, `image/webp`)
- **`BaseNote.files: List<FileAttachment>`**:
  - Stored in `PathProvider.getMediaDirectory("Files")` with same structure.
- **`BaseNote.audios: List<Audio>`**:
  - `name: String` — unique filename inside `PathProvider.getMediaDirectory("Audios")`
  - `duration: Long?` — duration in milliseconds (probed on import when decodable, nullable if unknown)
  - `timestamp: Long` — import/recording timestamp in epoch millis
- **`BaseNote.spans: List<SpanRepresentation>`**:
  - Links use `link = true`, `linkData = url`.
  - Note-to-note links use existing `Long.createNoteUrl(Type)` (`notallyx://note/<id>` / `notallyx://list/<id>`), recognized by `CharSequence?.isNoteUrl()` and parsed via `String.getNoteIdFromUrl()`.
- **`BaseNote.reminders: List<Reminder>`**:
  - `id: Long`, `dateTime: Date`, `repetition: Repetition?` (`value: Int`, `unit: RepetitionTimeUnit`).
- **`BaseNote.viewMode: NoteViewMode`**:
  - `EDIT` or `READ_ONLY`. Persisted per note and consulted when `defaultListNoteViewMode == DefaultListNoteViewMode.LAST_USED`.

## 2. Extended Desktop Preferences (`PreferencesUiModel`)

Additive, backward-compatible `@Serializable` fields with defaults (preserving existing `desktop_preferences.json` files):

| Field | Type | Default | Validation / Constraints |
| ----- | ---- | ------- | ------------------------ |
| `customColors` | `List<String>` | `emptyList()` | Valid `#RRGGBB` / `#AARRGGBB` hex strings, deduplicated |
| `defaultNoteColor` | `String` | `BaseNote.COLOR_DEFAULT` | Must be `COLOR_DEFAULT`, built-in color, or in `customColors` |
| `noteTopActions` | `List<EditAction>` | `[SEARCH, REMINDERS, PIN]` | Max 4 actions, excludes `PIN_TO_STATUS` on Desktop |
| `noteBottomAction` | `EditAction` | `TOGGLE_VIEW_MODE` | Single quick action shown in editor bottom bar |
| `listTopActions` | `List<EditAction>` | `[SEARCH, REMINDERS, PIN]` | Max 4 actions, excludes `PIN_TO_STATUS` on Desktop |
| `listBottomAction` | `EditAction` | `TOGGLE_VIEW_MODE` | Single quick action shown in checklist bottom bar |

## 3. Editor UI & Preference Models

### `EditNotePreferences` (extended in `composeApp/commonMain`)
- Existing: `notesSortBy`, `dateFormat`, `timeFormat`, `topActions`, `bottomAction`
- Added: `textSizeSp: Float = 16f` (clamped `10f..36f`, applied to note title/body and checklist item text)
- Added: `allowRecordAudio: Boolean = true` (set `false` on Desktop so "Record audio" is omitted while "Attach audio" is offered)
- Added: `allowAttachAudio: Boolean = false` (set `true` on Desktop)

### `DesktopAudioPlaybackState` (via existing `AudioPlayer` interface)
- `isPlaying: StateFlow<Boolean>`
- `currentPositionMs: StateFlow<Long>`
- `durationMs: StateFlow<Long>`
- `errorCode: StateFlow<Int?>` (non-null signals undecodable/missing file → UI offers "Open in system player" fallback)

## 4. State Transitions

### Note / Checklist View Mode Initialization
1. Existing note opened:
   - `DefaultListNoteViewMode.READ_ONLY` → `NoteViewMode.READ_ONLY`
   - `DefaultListNoteViewMode.EDIT` → `NoteViewMode.EDIT`
   - `DefaultListNoteViewMode.LAST_USED` → `existingNote.viewMode`
2. Brand-new note (`noteId == 0L`): Always opens in `NoteViewMode.EDIT` with `color = preferences.defaultNoteColor`.

### Idle Auto-Save & Shutdown Flush Lifecycle
1. User edits note/checklist → `hasUnsavedChanges = true`.
2. If `autoSaveAfterIdleTime > 0`, debounce timer restarts for `autoSaveAfterIdleTime` seconds.
3. On timer fire (or back click, or link navigation, or `DesktopAppLifecycle.flushActiveEditors()`):
   - If note is non-empty (`title.isNotBlank() || body.isNotBlank() || items.isNotEmpty() || images.isNotEmpty() || files.isNotEmpty() || audios.isNotEmpty()`), upsert to `BaseNoteDao` on `Dispatchers.IO`, update `existingNote` with assigned `id` (without touching cursor/selection/undo stacks), and mark `hasUnsavedChanges = false`.
   - If note is completely empty and unsaved, skip insert (no empty junk note created).

### Attachment Removal & Safe Media Cleanup
1. Remove attachment entry from open note state and persist note.
2. On `Dispatchers.IO`, check `BaseNoteDao.getAll()` for any remaining references to the removed `localName`/`name`.
3. Only if reference count is `0`, delete the file from `PathProvider.getMediaDirectory(...)`.
