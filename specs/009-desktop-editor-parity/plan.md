# Implementation Plan: Desktop Note & Checklist Editor Parity

**Branch**: `009-desktop-editor-parity` | **Date**: 2026-12-11 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/009-desktop-editor-parity/spec.md`

## Summary

Close all Note & Checklist Editor feature gaps between Android and Desktop while maximizing reuse of NotallyX's existing KMP `composeApp/commonMain` screens (`EditNoteScreen`, `EditListScreen`, `ViewImageScreen`, `PlayAudioScreen`, `NoteRemindersScreen`, `ColorPickerDialog`, `LinkOptionsDialog`) and `shared/commonMain` domain models/DAOs. Specifically:

1. **Attachments (Images, Files, Audio)**: Wire image/file/audio rendering, importing (with collision-safe UUID naming and validation via `AttachmentStorageHelper`), full-screen `ViewImageRoute`, OS file opening, safe orphan media cleanup, and built-in Desktop audio playback (`JvmAudioPlayer` using `javax.sound.sampled` + pure-Java `jcodec` MP4/AAC decoder + `mp3spi` + OS default-player fallback; no microphone recording on Desktop).
2. **Web & Note-to-Note Links**: Wire `ShareHandler.openUrl` for external URLs/emails and register a shared `PickNoteRoute` in `DesktopNavDisplay` so users can insert and follow note-to-note links seamlessly across Android and Desktop.
3. **Full Editor Action Parity**: Wire Duplicate, Share (clipboard with toast/snackbar confirmation), bidirectional Text Note ↔ Checklist conversion (`NoteEditorOperations`), and Note Reminders management (`NoteRemindersRoute`) in both `EditNoteRoute` and `EditListRoute`.
4. **Modes, Persistence & Exports**: Implement true `NoteViewMode.READ_ONLY` support in `EditScreen` / `EditNoteScreen` / `EditListScreen` / `ChecklistItemRow` honoring `defaultListNoteViewMode`; add debounced idle auto-save + `DesktopAppLifecycle` window-close flush; persist custom hex colors, default note color, and editor toolbar/text-size preferences in `DesktopPreferencesStore`; and pass local `Images` root + `ImageIO` dimensions into HTML/PDF exports.

## Technical Context

**Language/Version**: Kotlin 2.4.20 (JVM 17 target for Desktop; Android Min SDK 24 / Compile & Target SDK 37)  
**Primary Dependencies**: Compose Multiplatform 1.12.2 (Material 3), Jetpack Navigation 3 (`androidx.navigation3`, `LocalResultEventBus`), Room 3 (`NotallyDatabase` v12, `BundledSQLiteDriver` on Desktop), Koin 4.2.2, Coil 3.6.3, OpenHTMLtoPDF 1.2.4, Jsoup 1.23.2, `kotlinx.serialization-json`, JDK 17 `javax.sound.sampled` + pure-Java `org.jcodec:jcodec:0.2.5` (MP4/AAC decoding) & `com.googlecode.soundlibs:mp3spi:1.9.5.4` (MP3 SPI) for Desktop audio playback  
**Storage**: Existing Room 3 SQLite database (no schema migration required — `BaseNote` already stores `images`, `files`, `audios`, `spans`, `reminders`, `viewMode`, `color`); local private media folders via `PathProvider.getMediaDirectory("Images" | "Files" | "Audios")`; JSON preferences in `DesktopPreferencesStore` (`desktop_preferences.json`, backward-compatible additive fields)  
**Testing**: JUnit 4 + AssertJ + `kotlinx-coroutines-test` (`:shared:desktopTest`, `:shared:testAndroidHostTest`), Compose Multiplatform UI tests (`:composeApp:desktopTest`, `:composeApp:testAndroidHostTest`), Desktop Koin DI + end-to-end Compose integration tests (`:desktopApp:desktopTest`, `:desktopApp:verifyDesktopBuild`), Android unit/regression tests (`:app:testDebugUnitTest`)  
**Target Platform**: Desktop JVM 17 (Windows, macOS, Linux) + shared KMP code preserving 100% compatibility with Android  
**Project Type**: Multi-module KMP application (`:shared`, `:composeApp`, `:desktopApp`, `:app`)  
**Performance Goals**: Attachment import/copy, orphan-reference checks, HTML/PDF generation, and audio decoding offloaded off UI thread (`Dispatchers.IO` / `Dispatchers.Default`); 60 FPS scrolling in editors with images; idle auto-save persists within configured interval + 1s without disrupting focus or typing  
**Constraints**: 100% offline-first; zero native binary bundles (pure-JVM audio decoding + OS fallback); zero silent no-op menu items; zero breaking changes to Android UI or Room schema; zero data loss on abrupt window close or attachment deletion  
**Scale/Scope**: Full feature parity for Desktop Note & Checklist editors (17 functional requirements across 5 user stories)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Pre-Research Status | Post-Design Status | Notes |
| --------- | ------------------- | ------------------ | ----- |
| **I. Compose-First UI & Zero XML** | PASS | PASS | 100% Compose Material 3 (`ViewImageScreen`, `PlayAudioScreen`, `NoteRemindersScreen`, `PickNoteScreen`, `EditNoteScreen`, `EditListScreen`). All new UI strings added to `composeResources/values/strings.xml` (and `shared/androidMain/res/values/strings.xml` where shared) — zero hardcoded user-facing strings. |
| **II. Feature-First MVI & 4-File Feature Quad** | PASS | PASS | Reuses stateless `*Screen` + `*Model` contracts in `composeApp/commonMain` with single `onAction` sinks; adds shared MVI `PickNoteScreen` + `PickNoteRoute` and wires secondary routes via Navigation 3 `LocalResultEventBus`. |
| **III. Data Integrity & Non-Destructive Storage** | PASS | PASS | Zero Room schema drops/changes; safe reference-counted media deletion prevents removing files still referenced by duplicated notes; `DesktopAppLifecycle` flushes active editors before `NotallyDatabase.checkpoint()`. |
| **IV. Privacy-First & Offline-First Security** | PASS | PASS | 100% offline-first; zero telemetry/network calls; imported files copied into private app storage. |
| **V. Strict Thread & Concurrency Discipline** | PASS | PASS | All file I/O, image validation, Room DAO reads/writes, audio decoding, and HTML/PDF export execute on `Dispatchers.IO` / `Dispatchers.Default`; UI state updates remain on Main. |
| **VI. Comprehensive Multi-Layer Testing** | PASS | PASS | Unit tests in `:shared:commonTest` & `:shared:desktopTest`, Compose UI tests in `:composeApp:commonTest`, end-to-end Desktop workflow & DI tests in `:desktopApp:desktopTest`, and Android regression tests. |
| **VII. Code Health, Formatting & Idiomatic Kotlin** | PASS | PASS | Strictly formatted with `./gradlew ktfmtFormat`; targeted exception handling with user-facing error states; Koin DI verified via `DesktopDiVerificationTest`. |

**Gate Evaluation**: **PASS** (zero violations before or after Phase 1 design).

## Project Structure

### Documentation (this feature)

```text
specs/009-desktop-editor-parity/
├── plan.md                                  # This implementation plan
├── research.md                              # Phase 0 technical decisions (audio, storage, links, modes, exports)
├── data-model.md                            # Phase 1 data models, preference extensions, state transitions
├── quickstart.md                            # Phase 1 automated & manual validation guide
├── contracts/
│   └── desktop-editor-contracts.md          # Phase 1 service, audio player, navigation result & lifecycle contracts
├── checklists/
│   └── requirements.md                      # Spec quality checklist (16/16 passed)
└── tasks.md                                 # Phase 2 output (/speckit-tasks — not created by /speckit-plan)
```

### Source Code (repository root)

```text
gradle/
└── libs.versions.toml                                                       # Add jcodec + mp3spi Desktop audio libs

shared/
├── build.gradle.kts                                                         # Add jcodec + mp3spi to desktopMain
└── src/
    ├── commonMain/kotlin/com/philkes/notallyx/
    │   └── feature/editor/
    │       ├── AttachmentStorageHelper.kt                                   # Collision-safe import, save-copy, safe orphan cleanup
    │       └── NoteEditorOperations.kt                                      # Note↔List conversion, duplicate, share formatting
    ├── desktopMain/kotlin/com/philkes/notallyx/
    │   └── feature/media/audio/
    │       └── JvmAudioPlayer.kt                                            # Built-in WAV/AIFF/M4A(AAC)/MP3 AudioPlayer impl
    ├── commonTest/kotlin/com/philkes/notallyx/feature/editor/
    │   ├── AttachmentStorageHelperTest.kt                                   # Import, validation, duplicate-safe cleanup tests
    │   └── NoteEditorOperationsTest.kt                                      # Conversion, duplicate, share unit tests
    └── desktopTest/kotlin/com/philkes/notallyx/feature/
        ├── media/audio/JvmAudioPlayerTest.kt                                # WAV/M4A load, seek, error-code, release tests
        └── migration/backup/DesktopPdfExporterImageTest.kt                  # HTML & PDF embedded image export tests

composeApp/
└── src/
    ├── commonMain/
    │   ├── composeResources/values/strings.xml                              # Localized strings (attach_audio, open_externally, link_note_not_found, copied_to_clipboard, note_duplicated)
    │   └── kotlin/com/philkes/notallyx/
    │       ├── feature/
    │       │   ├── editor/
    │       │   │   ├── EditNoteModel.kt                                     # Add AttachAudio, SaveFileCopy, OpenExternalFile actions
    │       │   │   ├── EditListModel.kt                                     # Add AttachAudio, SaveFileCopy, OpenExternalFile actions
    │       │   │   ├── NoteActionHandler.kt                                 # Add attachAudio() callback
    │       │   │   ├── bottomsheet/
    │       │   │   │   ├── AddBottomSheet.kt                                # Support allowRecordAudio / allowAttachAudio flags
    │       │   │   │   └── AddNoteBottomSheet.kt                            # Forward allowRecordAudio / allowAttachAudio flags
    │       │   │   ├── screens/
    │       │   │   │   ├── EditScreenState.kt                               # Add textSizeSp, allowRecordAudio, allowAttachAudio to EditNotePreferences
    │       │   │   │   ├── EditScreen.kt                                    # Enforce readOnly title, apply textSizeSp, wire Add sheet flags
    │       │   │   │   ├── EditNoteScreen.kt                                # Enforce readOnly body (clickable links preserved), apply textSizeSp
    │       │   │   │   ├── EditListScreen.kt                                # Enforce readOnly items (checkboxes stay toggleable), apply textSizeSp
    │       │   │   │   └── ChecklistItemRow.kt                              # Add readOnly & textSizeSp parameters
    │       │   │   ├── EditNoteRoute.kt                                     # Wire attachments, links, PickNote, Duplicate, Share, Convert→List, Reminders, Read-Only, Idle auto-save, Custom colors, Media exports, Preferences
    │       │   │   └── EditListRoute.kt                                     # Wire attachments, Duplicate, Share, Reminders, Read-Only, Idle auto-save, Custom colors, Media exports, List auto-sort, Preferences
    │       │   ├── media/
    │       │   │   ├── image/ViewImageRoute.kt                              # Shared KMP full-screen image gallery route
    │       │   │   └── audio/
    │       │   │       ├── PlayAudioScreen.kt                               # Add optional OS external-player fallback button on error
    │       │   │       └── PlayAudioRoute.kt                                # Shared KMP audio playback route with OS fallback
    │       │   ├── reminder/
    │       │   │   └── NoteRemindersRoute.kt                                # Shared KMP note reminders management route
    │       │   ├── main/routes/picknote/
    │       │   │   ├── PickNoteScreen.kt                                    # Shared KMP searchable note picker screen
    │       │   │   └── PickNoteRoute.kt                                     # Shared KMP note picker route
    │       │   └── settings/
    │       │       └── SettingsModel.kt                                     # Add customColors, defaultNoteColor, note/list toolbar prefs
    │       └── core/ui/views/TestTags.kt                                    # Add test tags for Desktop editor parity UI tests
    └── commonTest/kotlin/com/philkes/notallyx/feature/editor/
        └── DesktopEditorParityUiTest.kt                                     # Compose UI tests for read-only, textSize, Add sheet audio flags, attachments, PlayAudio fallback

desktopApp/
└── src/
    ├── desktopMain/kotlin/com/philkes/notallyx/desktop/
    │   ├── di/DesktopModule.kt                                              # Bind JvmAudioPlayer, AttachmentStorageHelper
    │   ├── DesktopAppLifecycle.kt                                           # Add pending-editor flush registry before checkpoint/shutdown
    │   ├── DesktopPreferencesStore.kt                                       # Sanitize & persist customColors, defaultNoteColor, editor action bars
    │   └── DesktopNavDisplay.kt                                             # Register ViewImage, PlayAudio, NoteReminders, PickNote + ResultEventBus + pass full dependencies & preferences to EditNoteRoute/EditListRoute
    └── desktopTest/kotlin/com/philkes/notallyx/desktop/test/
        └── DesktopEditorParityIntegrationTest.kt                            # End-to-end Desktop editor parity workflows & shutdown flush tests
```

**Structure Decision**: Multi-module KMP layout placing platform-agnostic storage/operations in `:shared:commonMain`, pure-JVM audio playback in `:shared:desktopMain`, shared stateless/stateful Compose screens and routes in `:composeApp:commonMain`, and Desktop navigation/DI/lifecycle wiring in `:desktopApp:desktopMain`. Android's existing `androidMain` routes and screens remain untouched and backward-compatible.

## Complexity Tracking

No Constitution Check violations. No complexity exemptions needed.
