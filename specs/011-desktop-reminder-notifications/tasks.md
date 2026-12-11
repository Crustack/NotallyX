---

description: "Executable task list for Desktop Reminder Notifications"
---

# Tasks: Desktop Reminder Notifications

**Input**: Design documents from `/specs/011-desktop-reminder-notifications/`

**Prerequisites**: `plan.md` (required), `spec.md` (required for user stories), `research.md`, `data-model.md`, `contracts/desktop-reminder-scheduler-contract.md`, `quickstart.md`

**Tests**: Automated unit, presenter, Koin DI, and Compose Desktop UI tests are included as required by NotallyX Constitution Principle VI and `spec.md` (`SC-004`).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (`US1`, `US2`, `US3`, `US4`, `US5`)
- Exact file paths are included in every task description

## Path Conventions

- `:desktopApp` sources: `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/`
- `:desktopApp` tests: `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/`
- `:composeApp` shared sources/resources: `composeApp/src/commonMain/`
- VitePress docs: `documentation/`

---

## Phase 1: Setup (Shared Resources & Core Primitives)

**Purpose**: Add localized strings and create base Desktop reminder primitives shared across all user stories.

- [X] T001 Add localized Desktop reminder string resources (`reminder_notification_untitled_note`, `reminder_notification_untitled_list`, `reminder_missed_title`, `reminder_missed_summary`, `reminder_note_not_found`) in `composeApp/src/commonMain/composeResources/values/strings.xml`
- [X] T002 [P] Create injectable `DesktopClock` (`fun interface DesktopClock { fun nowMillis(): Long }`) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopClock.kt`
- [X] T003 [P] Create Desktop reminder models (`ReminderKey` with `toStorageKey() = "$noteId:$reminderId"`, `ScheduledDesktopReminder`, `DesktopNotificationPayload`, `DesktopReminderNavigationTarget`, `DesktopReminderAlert`, `NotificationDeliveryResult`, and `@Serializable DesktopReminderDeliveryState` with `CURRENT_SCHEMA_VERSION = 1`, `lastSessionTimestampMillis: Long? = null`, `deliveredOccurrences: Map<String, Long> = emptyMap()`) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderModels.kt`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core formatting, localization, atomic delivery-state persistence, controller contract, and their unit tests that MUST be complete before user story implementation.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T004 [P] Implement `DesktopNotificationStrings` and `ComposeDesktopNotificationStringsProvider` resolving Compose Multiplatform `Res.string.*` resources (reusing `Res.string.open_note` and new `Res.string.reminder_*` strings) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopNotificationStrings.kt`
- [X] T005 [P] Implement `DesktopNotificationFormatter` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopNotificationFormatter.kt` enforcing sanitization and truncation constraints: strip control characters (`\u0000`–`\u001F` except `\n`/`\t`), replace title newlines with spaces, cap title at `100` characters (`…` ellipsis) with non-empty localized fallback (`untitledNoteTitle` / `untitledListTitle`), cap body at `240` characters (`…` ellipsis), format `Type.LIST` up to 4 items (`☐ ` unchecked / `☑ ` checked, prioritizing unchecked items first), generate stable `notificationId` (`"note:${noteId}:reminder:${reminderId}:${triggerAtMillis}"`), and format grouped missed-reminder summaries (`"missed-summary:${timestamp}"`) when count `> 3`
- [X] T006 [P] Implement `DesktopReminderStateStore` and `FileDesktopReminderStateStore` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderStateStore.kt` persisting `DesktopReminderDeliveryState` to `<PathProvider.getDataDirectory()>/desktop_reminder_state.json` on `Dispatchers.IO` via atomic `desktop_reminder_state.json.tmp` write and rename, returning default state on missing or corrupt JSON with explicit `IOException`/`SerializationException` handling
- [X] T007 Define `DesktopReminderController` interface (extending `ReminderScheduler` with `navigationRequests: SharedFlow<DesktopReminderNavigationTarget>`, `inAppAlerts: StateFlow<List<DesktopReminderAlert>>`, `start()`, `onAppForegrounded()`, `dismissAlert(alertId: String)`, `activateAlert(alertId: String)`, `shutdown()`) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderController.kt`
- [X] T008 [P] Write unit tests covering control-char stripping, special characters, `100`-char title and `240`-char body truncation, untitled note/list fallbacks, checklist preview ordering (unchecked first, max 4 items), and `> 3` missed-summary coalescing in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/reminder/DesktopNotificationFormatterTest.kt`
- [X] T009 [P] Write unit tests covering atomic save/load round-trip, missing-file defaults, corrupt-JSON recovery, and state overwrites in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderStateStoreTest.kt`

**Checkpoint**: Foundation ready — user story implementation can now proceed.

---

## Phase 3: User Story 1 - Receive Timely Native Desktop Notifications for Due Reminders (Priority: P1) 🎯 MVP

**Goal**: Deliver native OS desktop notifications on Linux, macOS, and Windows when text-note or task-list reminders become due (including while minimized/unfocused), falling back gracefully to a non-crashing Material 3 in-app reminder alert overlay when OS notifications are unavailable.

**Independent Test**: Schedule a future reminder on a text note or task list (or advance `DesktopClock` in tests), verify native OS presenter receives the sanitized title/preview within `< 5s`, and verify `inAppAlerts` + `DesktopReminderAlertOverlay` surface the reminder cleanly when OS delivery returns `Unavailable` or `Failed`.

### Implementation & Tests for User Story 1

- [X] T010 [P] [US1] Implement `DesktopNotificationPresenter` interface, `DesktopNotificationPresenterFactory` (OS detection + headless detection), `LinuxNotifySendPresenter` (`ProcessBuilder` argv array with `--`, cached `--action` probe for libnotify `>= 0.8` with automatic fallback retry without `--action`, extracted app icon, 5s dispatch timeout), `MacOsNotificationPresenter` (`/usr/bin/osascript` passing title/body/subtitle strictly via `on run argv`), `WindowsNotificationPresenter` (PowerShell `-NoProfile -NonInteractive -WindowStyle Hidden -EncodedCommand` WinRT Toast with strict XML escaping + transient AWT `SystemTray` fallback removed immediately after display), and `UnavailableNotificationPresenter` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopNotificationPresenter.kt`
- [X] T011 [P] [US1] Implement stateless Compose Material 3 `DesktopReminderAlertOverlay` rendering active `DesktopReminderAlert` cards (deduplicated by `id`, max 5 visible alerts) with localized **Open Note** (`Res.string.open_note`) and **Dismiss** (`Res.string.sync_dismiss`) buttons and Light/Dark `@Preview`s in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderAlertOverlay.kt`
- [X] T012 [US1] Implement core `DesktopReminderScheduler` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderScheduler.kt` implementing `DesktopReminderController` and `ReminderScheduler`: observe `BaseNoteDao.getAllWithReminders()` on `Dispatchers.IO`, run bounded-tick coroutine loop (`MAX_SLEEP_SLICE_MS = 15_000L`) against `DesktopClock`, dispatch due reminders to `DesktopNotificationPresenter`, route `Unavailable`/`Failed` results into `inAppAlerts` (bounded to max 5 deduplicated entries), keep `pinToStatusBar`/`unpinFromStatusBar`/`refreshStatusBarPin` as explicit no-ops, and return `true` from `canScheduleExactAlarms()`
- [X] T013 [US1] Register `DesktopClock`, `DesktopReminderStateStore`, `DesktopNotificationStringsProvider`, `DesktopNotificationPresenter`, `DesktopReminderScheduler`, `DesktopReminderController`, and `ReminderScheduler` (replacing `NoOpReminderScheduler`) in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/di/DesktopModule.kt`
- [X] T014 [US1] Wire `DesktopReminderController.start()` on startup and `onAppForegrounded()` on window focus gain in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/Main.kt`, and call `DesktopReminderController.shutdown()` before `database.checkpoint()` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopAppLifecycle.kt`
- [X] T015 [P] [US1] Write presenter unit tests verifying safe argv construction (zero shell interpolation / special-char safety), macOS `osascript` argv array, Windows WinRT Toast XML escaping, Linux `--action` fallback, and headless safety in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/reminder/DesktopNotificationPresenterTest.kt`
- [X] T016 [P] [US1] Update Koin DI verification test to assert `DesktopReminderController` and `ReminderScheduler` resolve cleanly to `DesktopReminderScheduler` in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/test/DesktopDiVerificationTest.kt`

**Checkpoint**: User Story 1 (MVP) delivers live native desktop notifications and in-app fallback alerts end-to-end.

---

## Phase 4: User Story 2 - Repeating Reminders & Full Reminder Lifecycle Synchronization (Priority: P1)

**Goal**: Automatically schedule consecutive occurrences for all repeating reminder units (minutes, hours, days, weeks, months including nth-weekday monthly schedules, and years) and reactively reconcile edits, deletions, archive/delete/restore transitions, and Cross-Device Sync updates within `< 2s` without restarting.

**Independent Test**: Schedule repeating reminders across all 6 units + nth-weekday monthly, verify consecutive firing with zero duplicates, edit and delete reminders, archive/delete/restore notes, and emit simulated synced Room updates; verify schedule updates immediately in all cases.

### Implementation & Tests for User Story 2

- [X] T017 [P] [US2] Fix `NoteRemindersAction.MonthlyAdvancedSelected` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/reminder/CommonNoteRemindersRoute.kt` to persist `Repetition(value = 1, unit = RepetitionTimeUnit.MONTHS, occurrence = action.which, dayOfWeek = action.dayOfWeek)` so nth-weekday monthly schedules save accurately on Desktop
- [X] T018 [US2] Enhance `DesktopReminderScheduler` reconciliation in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderScheduler.kt` to advance repeating reminders via `Reminder.nextNotification(from)` after each delivery, immediately cancel pending reminders when deleted or when a note leaves `Folder.NOTES`, immediately reschedule when restored to `Folder.NOTES` or updated via sync, re-arm edited reminders whose `dateTime` changed (`newOccurrence != delivered[key]`), handle simultaneous same-minute reminders deterministically (`triggerAtMillis`, `noteId`, `reminderId`), and prune `deliveredOccurrences` keys absent from active notes
- [X] T019 [P] [US2] Write scheduler unit/integration tests covering consecutive firing of all repeating intervals (`MINUTES`, `HOURS`, `DAYS`, `WEEKS`, `MONTHS`, nth-weekday `MONTHS`, `YEARS`), reminder edit re-arming, reminder delete cancellation, note archive/delete cancellation and restore rescheduling, simultaneous same-minute reminders, and reactive Room sync updates in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderSchedulerTest.kt`

**Checkpoint**: User Stories 1 and 2 work together with full repeating & reactive lifecycle fidelity.

---

## Phase 5: User Story 3 - Open the Associated Note from a Reminder Notification (Priority: P2)

**Goal**: Clicking/activating a desktop notification (where supported) or an in-app alert's **Open Note** button restores and focuses the NotallyX Desktop window and navigates directly to the associated text note, task list, or Reminders overview (handling deleted notes gracefully without crashing).

**Independent Test**: Emit `OpenNote(noteId, NOTE)`, `OpenNote(noteId, LIST)`, `OpenRemindersOverview`, and a missing/deleted `OpenNote` via `DesktopReminderController` or click **Open Note** in `DesktopReminderAlertOverlay`; verify window focus callback runs and Navigation 3 routes accurately (or displays localized missing-note snackbar).

### Implementation & Tests for User Story 3

- [X] T020 [US3] Add `onBringWindowToFront` helper in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/Main.kt` (executing via `SwingUtilities.invokeLater` to restore iconified `Frame.ICONIFIED` state, call `window.toFront()`, and call `window.requestFocus()`) and pass it to `DesktopNavDisplay`
- [X] T021 [US3] Wire `DesktopReminderController` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt`: collect `navigationRequests` inside `LaunchedEffect` to invoke `onBringWindowToFront()`, check note existence via `withContext(Dispatchers.IO) { noteDao.get(target.noteId) }`, navigate to `NotallyNavKey.EditNote(note.id)`, `NotallyNavKey.EditList(note.id)`, or `NotallyNavKey.Reminders`, show localized `Res.string.reminder_note_not_found` snackbar if note is deleted/missing, and render `DesktopReminderAlertOverlay` bound to `inAppAlerts`
- [X] T022 [P] [US3] Write Compose Desktop UI tests covering `DesktopReminderAlertOverlay` rendering, **Open Note** activation callback, **Dismiss** removal callback, grouped missed-reminder alert display, and navigation behavior in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderAlertOverlayTest.kt`

**Checkpoint**: Native notification clicks and in-app fallback alerts focus the window and deep-link directly to notes/lists.

---

## Phase 6: User Story 4 - Missed-Reminder Catch-Up & Automatic Restoration Across App Restarts (Priority: P2)

**Goal**: Restore upcoming reminders automatically on launch, surface unnotified reminders missed while Desktop was closed concisely (coalescing `> 3` into a single summary and collapsing multiple missed repeating intervals into at most 1 catch-up), suppress duplicate re-delivery on subsequent restarts, tolerate sleep/wake clock jumps, and shut down cleanly in `< 2s`.

**Independent Test**: Verify first-launch baseline seeding (no storm of historical synced notes), restart after one-time and repeating reminders elapse offline (verify single catch-up, `> 3` coalescing, and zero repeat on second restart), simulate sleep/wake clock jump, and confirm clean `< 2s` shutdown.

### Implementation & Tests for User Story 4

- [X] T023 [US4] Implement startup restoration, first-launch baseline seeding (`lastSessionTimestampMillis == null` marks elapsed historical reminders `<= now` as baseline-seen without firing), offline missed-reminder detection (`(max(lastDelivered, lastSessionTimestampMillis), now]`), repeating missed-interval collapse (at most 1 catch-up via `lastNotification(now)` + schedule `nextNotification(now)`), `> 3` missed-reminder summary coalescing (`MISSED_COALESCE_THRESHOLD = 3`), sleep/wake recovery on bounded-tick and `onAppForegrounded()`, and `lastSessionTimestampMillis` persistence on startup completion and `shutdown()` in `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderScheduler.kt`
- [X] T024 [P] [US4] Add scheduler tests covering startup restoration of future reminders, first-launch baseline safeguard (zero historical storm), missed one-time catch-up and deduplication across second restart, missed repeating reminder single catch-up + next occurrence advancement, `> 3` missed-reminder coalescing into 1 grouped summary, sleep/wake clock-jump detection, and clean `< 2s` shutdown cancellation in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderSchedulerTest.kt`

**Checkpoint**: Restarts, offline missed catch-up, sleep/wake recovery, and clean exit all operate reliably with zero duplicate spam.

---

## Phase 7: User Story 5 - Clear Desktop Parity & Documentation Alignment (Priority: P3)

**Goal**: Keep **Pin Note to Status Bar** strictly Android-only (hidden across all Desktop editor menus and overflow sheets, safe no-op in scheduler) and update the VitePress Reminders documentation page to accurately document native Desktop notifications across Linux, macOS, and Windows.

**Independent Test**: Verify Desktop note/list overflow actions omit `EditAction.PIN_TO_STATUS` while Android keeps it, verify `pinToStatusBar`/`unpinFromStatusBar`/`refreshStatusBarPin` are safe no-ops on Desktop, and verify `cd documentation && npm run docs:build` passes with accurate Desktop + Android-only callouts.

### Implementation & Tests for User Story 5

- [X] T025 [P] [US5] Add `allowPinToStatus: Boolean = true` parameter to `MoreNoteBottomSheet` / `createMoreNoteActions` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/bottomsheet/MoreNoteBottomSheet.kt` and `MoreListBottomSheet` / `createMoreListActions` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/bottomsheet/MoreListBottomSheet.kt` so `EditAction.PIN_TO_STATUS` is excluded when `allowPinToStatus == false`
- [X] T026 [US5] Thread `allowPinToStatus: Boolean = true` through `EditorBottomSheets` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditorDialogs.kt`, `EditNoteScreen` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditNoteScreen.kt`, and `EditListScreen` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditListScreen.kt`, and pass `allowPinToStatus = false` from Desktop's `EditNoteRoute` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditNoteRoute.kt` and `EditListRoute` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/EditListRoute.kt`
- [X] T027 [P] [US5] Update `documentation/features/reminders.md` to document native Desktop reminder notifications on Linux, macOS, and Windows (app-open delivery, missed-reminder catch-up on launch, click-to-open / in-app fallback, live Cross-Device Sync) while keeping **Pin Note to Status Bar** (and Android `AlarmManager` closed-app alarms) clearly noted as Android-only
- [X] T028 [P] [US5] Add parity tests verifying `createMoreNoteActions` and `createMoreListActions` exclude `EditAction.PIN_TO_STATUS` when `allowPinToStatus = false` and retain it when `allowPinToStatus = true`, plus safe no-op checks for `pinToStatusBar`/`unpinFromStatusBar`/`refreshStatusBarPin` in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/reminder/DesktopReminderAlertOverlayTest.kt`

**Checkpoint**: All 5 user stories are independently complete, tested, and aligned with documentation.

---

## Phase 8: Polish & Cross-Cutting Verification

**Purpose**: Enforce formatting, run full cross-module test suites and Desktop build verification, and validate VitePress documentation build per `quickstart.md`.

- [X] T029 Run `./gradlew ktfmtFormat ktfmtCheck` across modified Kotlin files in `desktopApp/` and `composeApp/`
- [X] T030 Run full automated verification suite (`./gradlew :desktopApp:desktopTest :shared:desktopTest :composeApp:desktopTest :composeApp:testAndroidHostTest :desktopApp:verifyDesktopBuild`) and confirm 100% pass in headless mode
- [X] T031 Run VitePress documentation build (`cd documentation && npm run docs:build`) and verify zero broken links or build errors per `specs/011-desktop-reminder-notifications/quickstart.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately (`T002` and `T003` run in parallel with `T001`).
- **Foundational (Phase 2)**: Depends on Phase 1 (`T001`–`T003`). BLOCKS all user stories (`T004`, `T005`, `T006` run in parallel; `T008` and `T009` run in parallel once `T005`/`T006` exist).
- **User Story 1 (Phase 3 — P1 MVP)**: Depends on Phase 2. Establishes presenter, alert overlay, core `DesktopReminderScheduler`, Koin DI wiring, and `Main.kt`/`DesktopAppLifecycle.kt` hooks.
- **User Story 2 (Phase 4 — P1)**: Depends on `T012` (core `DesktopReminderScheduler`) for `T018`–`T019`; `T017` (`CommonNoteRemindersRoute.kt`) can run in parallel immediately after Phase 2.
- **User Story 3 (Phase 5 — P2)**: Depends on `T011` (`DesktopReminderAlertOverlay`) and `T014` (`Main.kt` wiring).
- **User Story 4 (Phase 6 — P2)**: Depends on `T012`/`T018` (`DesktopReminderScheduler.kt`).
- **User Story 5 (Phase 7 — P3)**: Fully independent of Phases 3–6 (`T025`–`T028` can run in parallel with any user story after Phase 1).
- **Polish (Phase 8)**: Depends on all desired user stories being complete.

### Parallel Opportunities

- **Phase 1**: `T001`, `T002`, `T003` touch distinct files → all 3 in parallel.
- **Phase 2**: `T004`, `T005`, `T006`, `T007` touch distinct files → run in parallel, followed by `T008` and `T009` in parallel.
- **Phase 3 (US1)**: `T010` (presenters) and `T011` (Compose overlay) run in parallel; `T015` (presenter tests) and `T016` (DI test) run in parallel after `T010`/`T013`.
- **Phase 4 (US2)**: `T017` (`CommonNoteRemindersRoute.kt` fix) runs in parallel with `T018` (`DesktopReminderScheduler.kt`).
- **Phase 7 (US5)**: `T025` (`MoreNoteBottomSheet` / `MoreListBottomSheet`) and `T027` (`documentation/features/reminders.md`) run in parallel.

---

## Parallel Example: User Story 1 (MVP)

```bash
# Step 1: Launch independent US1 components in parallel:
Task T010: "Implement DesktopNotificationPresenter & Linux/macOS/Windows/Unavailable presenters in desktopApp/.../reminder/DesktopNotificationPresenter.kt"
Task T011: "Implement DesktopReminderAlertOverlay in desktopApp/.../reminder/DesktopReminderAlertOverlay.kt"

# Step 2: Implement core scheduler & DI/lifecycle wiring sequentially:
Task T012 -> Task T013 -> Task T014

# Step 3: Launch independent US1 verification tests in parallel:
Task T015: "Write presenter unit tests in desktopApp/.../reminder/DesktopNotificationPresenterTest.kt"
Task T016: "Update DesktopDiVerificationTest in desktopApp/.../test/DesktopDiVerificationTest.kt"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (Setup: `T001`–`T003`)
2. Complete Phase 2 (Foundational: `T004`–`T009`)
3. Complete Phase 3 (User Story 1: `T010`–`T016`)
4. **STOP and VALIDATE**: Run `./gradlew :desktopApp:desktopTest` and live 1-minute reminder smoke test.

### Incremental Delivery

1. Setup + Foundational (`T001`–`T009`) → Core formatting, localization & state persistence tested
2. User Story 1 (`T010`–`T016`) → Live native OS desktop notifications + Material 3 fallback (MVP)
3. User Story 2 (`T017`–`T019`) → All repeating schedules + real-time edit/archive/delete/sync reconciliation
4. User Story 3 (`T020`–`T022`) → Window focus & click-to-open note deep-linking
5. User Story 4 (`T023`–`T024`) → Startup restoration, missed-reminder catch-up/coalescing & sleep/wake recovery
6. User Story 5 (`T025`–`T028`) → Hide Android-only Pin to Status Bar on Desktop + VitePress docs update
7. Polish (`T029`–`T031`) → `ktfmtCheck`, full cross-module tests, Desktop build & VitePress docs build
