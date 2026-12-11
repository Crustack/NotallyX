# Contracts: Desktop Note & Checklist Editor Parity

**Feature**: `009-desktop-editor-parity`  
**Date**: 2026-12-11

## 1. Attachment Storage Contract (`AttachmentStorageHelper` in `:shared:commonMain`)

```kotlin
sealed interface AttachmentImportResult<out T> {
    data class Success<T>(val attachment: T) : AttachmentImportResult<T>
    data class Failure(val fileName: String, val reason: String) : AttachmentImportResult<Nothing>
}

class AttachmentStorageHelper(
    private val pathProvider: PathProvider,
    private val fileStorage: FileStorage,
    private val baseNoteDao: BaseNoteDao,
    private val validateImage: (File) -> Boolean = { true },
    private val probeAudioDurationMs: (File) -> Long? = { null },
) {
    suspend fun importImages(uris: List<PlatformUri>): List<AttachmentImportResult<FileAttachment>>
    suspend fun importFiles(uris: List<PlatformUri>): List<AttachmentImportResult<FileAttachment>>
    suspend fun importAudios(uris: List<PlatformUri>): List<AttachmentImportResult<Audio>>
    suspend fun saveAttachmentCopy(sourceFile: File, targetUri: PlatformUri): Result<Unit>
    suspend fun deleteFileIfUnreferenced(subFolder: String, localName: String): Boolean
}
```

### Invariants
- Every imported file receives a collision-safe UUID filename preserving its extension; `originalName` retains the user-facing name.
- `validateImage` rejects corrupted/non-image files before adding an entry to the note.
- `deleteFileIfUnreferenced` never deletes a file still referenced by any `BaseNote` row (including duplicated notes).

## 2. Desktop Audio Player Contract (`JvmAudioPlayer : AudioPlayer` in `:shared:desktopMain`)

Implements existing `com.philkes.notallyx.feature.media.audio.AudioPlayer`:
- Supports:
  1. Uncompressed PCM / WAV / AIFF / AU via `javax.sound.sampled.AudioSystem`
  2. MP4 / M4A (AAC) via pure-Java `jcodec` MP4 demuxer + AAC decoder → PCM buffer
  3. MP3 via `mp3spi` / `javax.sound.sampled` SPI (when available)
- Emits `errorCode = ERROR_UNSUPPORTED_FORMAT` (`-2`) or `ERROR_FILE_NOT_FOUND` (`-1`) without throwing uncaught exceptions when a file cannot be decoded or is missing.
- `seekTo(positionMs)` clamps to `0L..durationMs.value` and works cleanly in both playing and paused states.
- `release()` stops playback, closes the audio line/clip, and cancels the position-polling coroutine.

## 3. Navigation & Result Contracts (`DesktopNavDisplay`)

All secondary destinations reuse existing `NotallyNavKey` entries and `LocalResultEventBus` result types:

| Destination | Input Key | Result Event | Purpose |
| ----------- | --------- | ------------ | ------- |
| `ViewImageRoute` | `NotallyNavKey.ViewImage(noteId, selectedImageIndex)` | `ImagesDeletedResult(deletedImages)` | Full-screen image gallery, save copy, delete |
| `PlayAudioRoute` | `NotallyNavKey.PlayAudio(audio)` | `AudioDeletedResult(audioName)` | Built-in audio player, save copy, OS fallback, delete |
| `NoteRemindersRoute` | `NotallyNavKey.NoteReminders(noteId)` | `RemindersUpdatedResult(noteId)` | View, add, edit, delete one-time & repeating reminders |
| `PickNoteRoute` | `NotallyNavKey.PickNote(excludeNoteId)` | `PickedNoteResult(noteId, noteTitle, noteType)` | Pick target note/checklist to insert note-to-note link |

## 4. Note Conversion & Duplication Contract (`NoteEditorOperations` in `:shared:commonMain`)

```kotlin
object NoteEditorOperations {
    fun convertNoteToList(note: BaseNote, now: Long): BaseNote
    fun convertListToNote(note: BaseNote, now: Long): BaseNote
    fun createDuplicate(note: BaseNote, now: Long): BaseNote
    fun formatForShare(note: BaseNote): Pair<String, String>
}
```

### Guarantees
- `convertNoteToList`: Splits `note.body` by lines, trims trailing carriage returns, skips empty-only lines (or preserves clean items), creates unchecked `ListItem` entries with sequential IDs/orders, clears `body`/`spans`, sets `type = Type.LIST`, and preserves `title`, `color`, `pinned`, `labels`, `images`, `files`, `audios`, `reminders`, and `folder`.
- `convertListToNote`: Converts checklist items to Markdown `- [ ]` / `- [x]` (indented 4 spaces for child items), clears `items`, sets `type = Type.NOTE`, and preserves all metadata and attachments.
- `createDuplicate`: Resets `id = 0L`, updates `timestamp = now` and `modifiedTimestamp = now`, copies all content, formatting, color, labels, and attachment references into an independent note.

## 5. Window-Close Flush Contract (`DesktopAppLifecycle`)

```kotlin
object DesktopAppLifecycle {
    fun registerPendingFlush(flush: () -> Unit): () -> Unit
    fun flushPendingEditors()
    fun checkpoint(database: NotallyDatabase): Boolean // calls flushPendingEditors() first
    fun shutdown(database: NotallyDatabase, closeDatabase: Boolean = false) // calls flushPendingEditors() first
}
```
