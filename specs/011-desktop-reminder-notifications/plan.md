# Implementation Plan: Desktop Reminder Notifications

**Branch**: `011-desktop-reminder-notifications` | **Date**: 2026-12-11 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/011-desktop-reminder-notifications/spec.md`

---

## Summary

Deliver native OS desktop reminder notifications on **Linux, macOS, and Windows** for NotallyX Desktop while keeping **Pin Note to Status Bar** strictly Android-only. The solution replaces Desktop's `NoOpReminderScheduler` with a reactive, sleep/wake-resilient `DesktopReminderScheduler` that observes Room's `BaseNoteDao.getAllWithReminders()` Flow on `Dispatchers.IO`, dispatches sanitized/localized notifications via zero-JNI OS-native presenters (`notify-send` on Linux, `osascript` argv on macOS, PowerShell WinRT Toast / transient AWT balloon on Windows), falls back gracefully to an interactive Compose Material 3 in-app reminder alert overlay when native notifications are unavailable, persists lightweight per-device delivery state in `desktop_reminder_state.json` (zero Room migration) for deduplicated missed-reminder catch-up on launch without any background daemon or system-tray footprint, fixes two existing Desktop reminder parity gaps (nth-weekday monthly repetition persistence and hiding `PIN_TO_STATUS` from Desktop overflow menus), and updates the VitePress Reminders documentation page.

---

## Technical Context

**Language/Version**: Kotlin 2.4.20 (JVM Target 17)

**Primary Dependencies**:
- Compose Multiplatform + Material 3 Desktop (`compose.desktop.currentOs`, `libs.compose.material3.desktop`)
- Room 3 (`NotallyDatabase`, `BaseNoteDao.getAllWithReminders()`)
- Kotlin Coroutines (`kotlinx-coroutines-core`, `kotlinx-coroutines-test`) & `kotlinx-serialization-json`
- Koin 4.x (`io.insert-koin`) with Koin Compiler Plugin
- Compose Multiplatform Resources (`Res.string.*`)
- VitePress `^1.6.3` (for `/documentation/features/reminders.md`)
- Zero new third-party JVM/JNI dependencies required

**Storage**:
- Existing Room 3 SQLite database (read-only observation via `BaseNoteDao.getAllWithReminders()` — **zero schema migration**)
- Lightweight local per-device JSON state file (`<PathProvider.getDataDirectory()>/desktop_reminder_state.json`) via atomic temp-file write + rename for missed-reminder catch-up & deduplication

**Testing**:
- JUnit 4 + AssertJ + `kotlinx-coroutines-test` (`StandardTestDispatcher`, injectable `DesktopClock`) in `desktopApp/src/desktopTest/`
- Compose Desktop UI tests (`ui-test-junit4`) for `DesktopReminderAlertOverlay`, navigation-on-click, deleted-note handling, and absence of `PIN_TO_STATUS` in Desktop overflow menus
- Koin DI graph verification (`DesktopDiVerificationTest`)
- Shared/ComposeApp regression tests (`:shared:desktopTest`, `:composeApp:desktopTest`, `:composeApp:testAndroidHostTest`)
- VitePress production build (`cd documentation && npm run docs:build`)

**Target Platform**: Desktop JVM (Linux x64, macOS x64/arm64, Windows x64) with bundled JLink JRE (`Dmg`, `Msi`, `Deb`, `Rpm`) + shared `:composeApp` parity preserved for Android

**Project Type**: Kotlin Multiplatform Desktop & Android application (`:shared`, `:composeApp`, `:desktopApp`, `:app`, `/documentation`)

**Performance Goals**:
- Due reminders fire within `< 5s` of scheduled time (`SC-001`)
- Database / UI / Cross-Device Sync mutations reconcile in active schedule within `< 2s` (`SC-003`)
- Clean application shutdown completes in `< 2s` with zero lingering threads or processes (`SC-005`)
- Zero main-thread blocking during process execution, DB queries, or JSON persistence

**Constraints**:
- Offline-first, zero telemetry, zero external network calls
- App-open delivery (including minimized window) + clean exit on window close — **no persistent system tray icon or background daemon**
- Strict input sanitization & command-injection prevention (`ProcessBuilder` argv arrays / XML escaping / `-EncodedCommand`, never shell interpolation)
- Must pass cleanly in headless CI/test environments without crashing
- **Pin Note to Status Bar** stays Android-only (hidden in Desktop UI, safe no-op)
- All user-visible strings localized via `Res.string.*`

**Scale/Scope**:
- Typical user note sets: tens to several thousand notes with 0–100 active reminders
- Bounded memory footprint: single coroutine scheduler loop + in-memory list of active scheduled reminders + small JSON state file pruned automatically on reconciliation

---

## Constitution Check

*GATE: Evaluated before Phase 0 research and re-checked after Phase 1 design against `.specify/memory/constitution.md` (v1.1.0).*

| Principle | Status | Verification (Pre-Research & Post-Design) |
|---|---|---|
| **I. Compose-First UI & Zero XML** | PASS | In-app fallback alert overlay (`DesktopReminderAlertOverlay`) is 100% Compose Material 3 with Light/Dark `@Preview`s and localized `Res.string.*` resources. Zero XML layouts introduced. |
| **II. Feature-First MVI & 4-File Quad** | PASS | No new destination route is created; existing `RemindersRoute` / `CommonNoteRemindersRoute` and `DesktopNavDisplay` are reused cleanly. Stateless `DesktopReminderAlertOverlay` hoists immutable `List<DesktopReminderAlert>` state and dispatches events cleanly without transient closures. |
| **III. Data Integrity & Non-Destructive Storage** | PASS | Zero Room schema modifications. Local Desktop delivery state is persisted atomically (`*.tmp` + rename) in a separate non-synced file (`desktop_reminder_state.json`), preserving `BaseNote` integrity and avoiding sync churn. `DesktopAppLifecycle.shutdown()` stops the scheduler before `database.checkpoint()`. |
| **IV. Privacy-First & Offline-First Security** | PASS | 100% local on-device scheduling and OS notification delivery. Zero network calls or telemetry. Strict argv/XML sanitization eliminates command-injection risks from untrusted synced note text. |
| **V. Strict Thread & Concurrency Discipline** | PASS | All Room queries, JSON file reads/writes, and OS notification `ProcessBuilder` calls execute strictly on `Dispatchers.IO`. UI state emissions (`StateFlow`, `SharedFlow`) are collected safely on `Dispatchers.Main` in Compose. |
| **VI. Comprehensive Multi-Layer Testing** | PASS | Covers unit tests (formatter, sanitization, state store, scheduler lifecycle, all 6 repeating units + nth-weekday monthly, missed-reminder catch-up & coalescing, sleep/wake drift, clean shutdown), presenter command-building tests, Koin DI verification, and Compose Desktop UI tests. |
| **VII. Code Health, Formatting & Idiomatic Kotlin** | PASS | Koin 4.x DSL bindings in `DesktopModule.kt`, explicit typed exception handling (`IOException`, `SecurityException`, `SerializationException`, `IllegalStateException` — no silent generic catch-alls), formatted with `./gradlew ktfmtFormat`. Docs updated in VitePress `/documentation/features/reminders.md`. |

**Gate Result**: **PASS** (Zero violations; Complexity Tracking table empty).

---

## Project Structure

### Documentation (this feature)

```text
specs/011-desktop-reminder-notifications/
├── plan.md                                      # This file (/speckit-plan output)
├── research.md                                  # Phase 0 architectural & cross-OS decisions
├── data-model.md                                # Phase 1 runtime, payload & local state schemas
├── quickstart.md                                # Phase 1 automated & manual verification runbook
├── contracts/
│   └── desktop-reminder-scheduler-contract.md   # Phase 1 module, DI, presenter & UI contracts
└── tasks.md                                     # Phase 2 output (/speckit-tasks — not created yet)
```

### Source Code (repository root)

```text
composeApp/
└── src/
    └── commonMain/
        ├── composeResources/values/
        │   └── strings.xml                                               # Add localized Desktop reminder fallback/missed strings
        └── kotlin/com/philkes/notallyx/feature/
            ├── editor/
            │   ├── EditNoteRoute.kt                                      # Pass allowPinToStatus = false on Desktop
            │   ├── EditListRoute.kt                                      # Pass allowPinToStatus = false on Desktop
            │   ├── bottomsheet/
            │   │   ├── MoreNoteBottomSheet.kt                            # Support allowPinToStatus flag to hide PIN_TO_STATUS on Desktop
            │   │   └── MoreListBottomSheet.kt                            # Forward allowPinToStatus flag
            │   └── screens/
            │       ├── EditNoteScreen.kt                                 # Forward allowPinToStatus to EditorBottomSheets
            │       ├── EditListScreen.kt                                 # Forward allowPinToStatus to EditorBottomSheets
            │       └── EditorDialogs.kt                                  # Add allowPinToStatus: Boolean = true parameter
            └── reminder/
                └── CommonNoteRemindersRoute.kt                           # Fix MonthlyAdvancedSelected to preserve occurrence & dayOfWeek

desktopApp/
└── src/
    ├── desktopMain/kotlin/com/philkes/notallyx/desktop/
    │   ├── Main.kt                                                       # Start reminder controller, wake on window focus, pass bringWindowToFront
    │   ├── DesktopAppLifecycle.kt                                        # Shutdown DesktopReminderController cleanly before DB checkpoint
    │   ├── DesktopNavDisplay.kt                                          # Collect navigationRequests & render DesktopReminderAlertOverlay
    │   ├── di/
    │   │   └── DesktopModule.kt                                          # Replace NoOpReminderScheduler with DesktopReminderScheduler + collaborators
    │   └── reminder/
    │       ├── DesktopReminderModels.kt                                  # ReminderKey, ScheduledDesktopReminder, Payload, Alert, NavigationTarget, DeliveryResult
    │       ├── DesktopClock.kt                                           # Injectable wall-clock abstraction for deterministic testing
    │       ├── DesktopNotificationFormatter.kt                           # Sanitization, length bounding, checklist preview, missed-reminder coalescing
    │       ├── DesktopNotificationStrings.kt                             # Localized string provider backed by Compose Res.string.*
    │       ├── DesktopReminderStateStore.kt                              # Atomic JSON persistence in desktop_reminder_state.json
    │       ├── DesktopNotificationPresenter.kt                           # Presenter interface, OS factory, Linux/macOS/Windows/Unavailable presenters
    │       ├── DesktopReminderScheduler.kt                               # Reactive Room Flow observer + bounded-tick coroutine loop + ReminderScheduler impl
    │       └── DesktopReminderAlertOverlay.kt                            # Stateless Compose Material 3 in-app fallback alert overlay + Light/Dark Previews
    └── desktopTest/kotlin/com/philkes/notallyx/desktop/
        ├── reminder/
        │   ├── DesktopNotificationFormatterTest.kt                       # Sanitization, truncation, untitled fallback, checklist preview, coalescing
        │   ├── DesktopReminderStateStoreTest.kt                          # Atomic save/load, corrupt JSON recovery, pruning
        │   ├── DesktopNotificationPresenterTest.kt                       # OS argv/script escaping, headless safety, fallback routing
        │   ├── DesktopReminderSchedulerTest.kt                           # Live fire, all repeating intervals, edit/cancel/archive/delete/restore/sync, sleep/wake, missed catch-up, shutdown
        │   └── DesktopReminderAlertOverlayTest.kt                        # Compose UI test for Open/Dismiss actions & overflow menu hiding PIN_TO_STATUS
        └── test/
            └── DesktopDiVerificationTest.kt                              # Verify DesktopReminderController & ReminderScheduler DI resolution

documentation/
└── features/
    └── reminders.md                                                      # Update to document Desktop native notifications (Linux/macOS/Windows) + Android-only Pin to Status Bar
```

**Structure Decision**: All Desktop-specific scheduling, local JSON delivery-state storage, OS notification presenters, and window/overlay wiring live in `:desktopApp` (`com.philkes.notallyx.desktop.reminder`), mirroring `:desktopApp`'s existing `sync/` package (`DesktopSyncBackgroundScheduler`). Minimal shared changes in `:composeApp` `commonMain` are strictly scoped to localized resources, fixing the shared `CommonNoteRemindersRoute` monthly-advanced persistence bug, and hiding `PIN_TO_STATUS` from Desktop editor overflow sheets while preserving default Android behavior.

---

## Complexity Tracking

> No Constitution violations were identified; no waivers or extra architectural abstractions are required.
