# Quickstart Validation Guide: Desktop Note & Checklist Editor Parity

**Feature**: `009-desktop-editor-parity`

## Prerequisites
- JDK 17+ configured for Gradle.
- Repository root: `/home/user/AndroidStudioProjects/NotallyX`.

## Automated Verification Commands

### 1. Shared Logic, Audio Player, Attachment Storage & Operations Unit Tests
```bash
./gradlew :shared:desktopTest :shared:testAndroidHostTest
```
Validates:
- `AttachmentStorageHelper` (collision-safe import, corrupt image rejection, safe orphan cleanup when duplicated notes share media).
- `JvmAudioPlayer` (WAV & M4A/AAC loading, play/pause/seek, unsupported format error code, clean release).
- `NoteEditorOperations` (note↔list conversion preserving metadata & attachments, duplicate independence, share formatting).
- `DesktopPdfExporter` (HTML & PDF export embedding attached PNG/JPEG images).

### 2. Shared Compose UI Tests (`:composeApp`)
```bash
./gradlew :composeApp:desktopTest :composeApp:testAndroidHostTest
```
Validates:
- `EditNoteScreen` & `EditListScreen` rendering attachments (`images`, `files`, `audios`), read-only mode (blocking text input while allowing link click & checkbox toggle), and custom editor text size.
- `AddBottomSheet` / `AddNoteBottomSheet` omitting "Record audio" and showing "Attach audio" when `allowRecordAudio = false, allowAttachAudio = true`.
- `PlayAudioScreen` showing OS-player fallback button when playback fails.

### 3. Desktop End-to-End Integration & Build Verification (`:desktopApp`)
```bash
./gradlew :desktopApp:verifyDesktopBuild
```
Validates:
- Koin DI verification (`DesktopDiVerificationTest`).
- Full Desktop editor workflows: attaching images/files/audio, full-screen image viewer & deletion, audio playback & deletion, inserting & following note-to-note links, opening web links, duplicating, sharing to clipboard, converting note↔list, managing note reminders, toggling read-only mode, idle auto-save & window-close flush, custom hex color persistence & default color inheritance, and HTML/PDF export with embedded images.

### 4. Android Regression & Formatting Gates
```bash
./gradlew ktfmtFormat :app:testDebugUnitTest
```
Validates zero regressions on Android and strict `ktfmt` compliance across all modules.

## Manual Interactive Smoke Test (Desktop App)
Launch Desktop NotallyX:
```bash
./gradlew :desktopApp:run
```
1. Open a note synced from Android with an image, PDF, and voice memo → verify all three appear in the editor; open image full-screen, open PDF in OS viewer, play voice memo with seek slider.
2. Use the `+` sheet → confirm **Add images**, **Attach files**, **Attach audio**, and **Link note** are shown (and **Record audio** is not shown).
3. Attach a local image and link to another note → click the note link to jump directly to the target note; click a web URL to open your browser.
4. From the `⋮` menu → test **Duplicate**, **Share** (paste clipboard), **Convert to list** (and back), **Reminders** (add/edit/delete), **View / Edit mode**, and **Export → PDF/HTML** (confirm image appears in exported file).
5. Create a custom hex color, set it as default, create a new note → verify it inherits the color and survives restart.
6. Type into a note and close the window directly without clicking Back → reopen and verify all edits were saved.
