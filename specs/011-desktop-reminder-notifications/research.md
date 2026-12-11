# Research: Desktop Reminder Notifications

**Feature**: `011-desktop-reminder-notifications` | **Date**: 2026-12-11

This document resolves all architectural and platform integration decisions for native Desktop reminder notifications across Linux, macOS, and Windows in `:desktopApp` and `:composeApp`.

---

## Decision 1: Reactive Room Flow + `DesktopReminderScheduler` Architecture

- **Decision**: Implement a dedicated `DesktopReminderScheduler` (in `desktopApp/.../desktop/reminder/`) that implements shared `ReminderScheduler` AND observes `BaseNoteDao.getAllWithReminders(): Flow<List<BaseNote>>` on `Dispatchers.IO`.
- **Rationale**:
  - `BaseNoteDao.getAllWithReminders()` already exists in `:shared` `commonMain` with SQL `SELECT * FROM BaseNote WHERE reminders IS NOT NULL AND reminders != '[]' AND folder = 'NOTES'`.
  - Observing this reactive `Flow` automatically reconciles the active Desktop schedule on **every** mutation path without wiring manual callbacks across every DAO call site:
    1. Creating, editing, or deleting reminders via `CommonNoteRemindersRoute`.
    2. Archiving, moving to Deleted, permanently deleting, or restoring notes.
    3. Incoming Cross-Device Synchronization (`WebDAV` / `Local Folder`) updates applied by `SyncCoordinator`.
  - Replacing `NoOpReminderScheduler()` with `DesktopReminderScheduler` in `DesktopModule.kt` also keeps explicit `ReminderScheduler` calls (e.g., from shared importers/helpers) working seamlessly and safely keeps `pinToStatusBar` / `unpinFromStatusBar` / `refreshStatusBarPin` as explicit no-ops (FR-013).
  - Mirrors the existing `SyncCoordinator` + `DesktopSyncBackgroundScheduler` lifecycle pattern: started in `Main.kt` right after Koin initialization, stopped cleanly in `DesktopAppLifecycle.shutdown()`.
- **Alternatives Considered**:
  - *Manual imperative calls only via `ReminderScheduler`*: Rejected because Desktop's `CommonNoteRemindersRoute`, archive/delete routes, and `SyncCoordinator` write directly to Room without invoking `ReminderScheduler`, which would require scattering imperative hooks across dozens of call sites and risks missed reconciliations after sync.
  - *Polling `BaseNoteDao.getAllReminders()` on a timer*: Rejected as wasteful and slower than Room's invalidation tracker (`SC-003` requires reconciliation within 2 seconds).

---

## Decision 2: Sleep/Wake-Resilient Bounded-Tick Coroutine Engine with Injectable `Clock`

- **Decision**: Run a single serialized coroutine loop on `Dispatchers.IO` (using a `SupervisorJob` child scope + `Channel` / `MutableStateFlow` wakeup signal) that computes the earliest due reminder timestamp `nextDueAtMillis` and delays in bounded slices (`MAX_SLEEP_SLICE_MS = 15_000L`, or exact remaining delta when `< 15_000L`, with `1_000L` granularity floor), always comparing against an injectable `DesktopClock` (`System.currentTimeMillis()` in production).
- **Rationale**:
  - JVM `delay(longMs)` / `ScheduledExecutorService` relies on monotonic `System.nanoTime()`, which pauses during OS suspend/sleep on macOS and Linux. A 15-second bounded check slice guarantees that when a laptop wakes from sleep after a reminder's wall-clock time has passed, wall-clock comparison (`clock.nowMillis() >= scheduledAtMillis`) detects and fires due reminders within at most 15 seconds (and immediately when window focus is regained via `onAppForegrounded()` wakeup!).
  - Comparing against wall-clock `clock.nowMillis()` also tolerates timezone or manual clock adjustments cleanly.
  - Injecting `DesktopClock` + `CoroutineDispatcher` enables deterministic, millisecond-fast unit and integration tests using `StandardTestDispatcher` / `runTest` with zero real wall-clock `Thread.sleep` flakiness.
  - On shutdown, cancelling the scheduler's `CoroutineScope` terminates the single coroutine immediately (`< 100ms`, well inside `SC-005`'s 2-second limit) with zero lingering non-daemon threads.
- **Alternatives Considered**:
  - *One `Timer` / `ScheduledExecutorService` task per reminder*: Rejected because `ScheduledThreadPoolExecutor` drifts across system sleep, leaks non-daemon threads if not carefully configured, and complicates cancellation/reconciliation when multiple reminders mutate simultaneously.
  - *1-second continuous busy-polling loop*: Unnecessary CPU wakeups while idle; bounded 15s slices + immediate wakeup on DB change / window focus / exact sub-15s delay achieve sub-second due precision (`SC-001` requires `< 5s`) with negligible idle overhead.

---

## Decision 3: Zero-JNI Cross-OS Native Desktop Notification Presenters with Strict Input Safety

- **Decision**: Abstract OS notification delivery behind a `DesktopNotificationPresenter` interface with lightweight, zero-JNI, bundled-JRE-compatible implementations selected by `os.name`, plus an automatic in-app fallback:
  1. **Linux (`LinuxNotifySendPresenter`)**: Invokes `notify-send` via `ProcessBuilder` with explicit argument array (no shell).
     - Arguments: `["notify-send", "--app-name=NotallyX", "--category=reminder", "--urgency=normal", ...optional("--icon", extractedIconPath), "--", sanitizedTitle, sanitizedBody]`.
     - Click-to-open support: Probe `notify-send --help` once lazily (cached) for `--action` support (libnotify `>= 0.8`). When supported, pass `--action=open=<localizedOpenLabel>` and wait asynchronously in a bounded daemon coroutine (`Dispatchers.IO`, timeout e.g. 5 minutes, cancelled on app shutdown); if stdout emits `open`, emit `ReminderNotificationClick(noteId, noteType)`. If `--action` is unsupported or exits non-zero, automatically retry without `--action`.
     - If `notify-send` is missing, exits non-zero, or `DISPLAY`/`WAYLAND_DISPLAY` is absent (headless), return `DeliveryResult.Unavailable` to trigger the in-app fallback.
  2. **macOS (`MacOsNotificationPresenter`)**: Invokes `/usr/bin/osascript` via `ProcessBuilder` passing title and body strictly as `argv` parameters (zero string interpolation into AppleScript):
     ```applescript
     on run argv
       display notification (item 2 of argv) with title (item 1 of argv) subtitle (item 3 of argv)
     end run
     ```
     - Zero AppleScript injection surface because user text never enters script source code.
     - Note on click-to-open on macOS: `osascript display notification` brings Script Editor rather than NotallyX on click unless backed by an app bundle `UNUserNotificationCenter` delegate (which requires ObjC/JNI). Therefore, on macOS we also emit a lightweight, non-blocking in-app alert banner (or tray-free notification history strip) when the user focuses NotallyX if they missed or want to jump directly to the note, and document macOS click behavior transparently while guaranteeing FR-009 via the in-app Open action.
  3. **Windows (`WindowsNotificationPresenter`)**: Uses PowerShell (`powershell.exe -NoProfile -NonInteractive -WindowStyle Hidden -EncodedCommand <utf16leBase64>`) invoking WinRT `Windows.UI.Notifications.ToastNotificationManager` with strictly XML-escaped title/body and `AppUserModelId` (`NotallyX` / PowerShell fallback AUMID).
     - Fallback within Windows if WinRT Toast fails (e.g., restricted PowerShell execution policy or older environment): use `java.awt.SystemTray` transient `TrayIcon.displayMessage(...)` ONLY for the duration of displaying the balloon with an `ActionListener` that triggers click-to-open, removing the transient icon immediately once dismissed/timed out (ensuring zero persistent tray icon on close per Option A / FR-008). If AWT is headless or `SystemTray.isSupported()` is false, return `DeliveryResult.Unavailable` so the Compose in-app fallback alert displays.
  4. **In-App Fallback (`DesktopReminderAlertBanner` in `DesktopNavDisplay`)**:
     - Whenever OS delivery returns `DeliveryResult.Unavailable` or `DeliveryResult.Failed` (or in headless test environments), the scheduler publishes a `DesktopReminderAlert` to `inAppAlerts: StateFlow<List<DesktopReminderAlert>>`.
     - `DesktopNavDisplay` renders a crisp Material 3 elevated reminder alert card at the top-end/bottom-end overlay with localized **Open Note** and **Dismiss** buttons.
     - Clicking **Open Note** brings the window to focus (if minimized/unfocused) and navigates directly to `NotallyNavKey.EditNote(noteId)` or `NotallyNavKey.EditList(noteId)` (handling missing/deleted notes gracefully with a localized snackbar).
- **Rationale**:
  - `desktopApp/build.gradle.kts` builds JLink native distributions (`Dmg`, `Msi`, `Deb`, `Rpm`) with explicit JDK modules (`java.instrument`, `java.naming`, `java.net.http`, `java.prefs`, `java.sql`, `java.xml`, `jdk.crypto.ec`, `jdk.unsupported` + Compose's `java.desktop`). Pure JVM `ProcessBuilder` requires **zero new native JNI/JNA binaries**, zero JLink module additions, and zero cross-compilation breakage across Linux x64, macOS x64/arm64, and Windows x64.
  - All process launches run on `Dispatchers.IO` with strict timeouts (`5s` for fire-and-forget dispatch) so the UI thread is never blocked.
  - Strict sanitization (`DesktopNotificationFormatter`) strips NUL/control characters, normalizes whitespace/newlines, caps title length (`100 chars`) and preview body (`240 chars`), and avoids shell interpretation entirely (`ProcessBuilder` argv arrays / XML escaping / Base64 `-EncodedCommand`).
- **Alternatives Considered**:
  - *Third-party Java notification libraries (e.g., `dorkbox/Notify`, `libnotify-jna`, `Java-Mac-Notification`)*: Rejected due to unmaintained artifacts, JNA native architecture packaging issues across macOS arm64/x64 + Linux + Windows, and JLink compatibility hazards.
  - *AWT `SystemTray` permanent icon across all OSes*: Explicitly rejected by user decision (Option A: no persistent tray icon or background daemon when window closes) and poor Wayland/GNOME support on Linux.

---

## Decision 4: Local Delivery-State Persistence & Missed-Reminder Catch-Up (Zero DB Migration)

- **Decision**: Persist lightweight per-device delivery state in a JSON file at `PathProvider.getDataDirectory()/desktop_reminder_state.json` via `DesktopReminderStateStore` (atomic temp-file write + rename on `Dispatchers.IO`, using `kotlinx.serialization.json`).
  - Schema:
    - `schemaVersion: Int = 1`
    - `lastSessionTimestampMillis: Long?` (updated cleanly on startup completion and shutdown)
    - `deliveredOccurrences: Map<String, Long>` mapping `"$noteId:$reminderId"` → `deliveredOccurrenceEpochMillis`
- **Rationale**:
  - Avoids any Room schema migration and avoids mutating synced `BaseNote` rows (`modifiedTimestamp`) just because a Desktop device delivered a local notification (which would otherwise trigger unnecessary WebDAV/Local Folder sync uploads and conflict churn with Android!).
  - Cleanly satisfies **User Story 4 / FR-008**:
    1. **One-time reminder**: Due at `reminder.dateTime.time`. Eligible to fire if `dateTime <= now` AND `deliveredOccurrences[key] != dateTime`. Once fired (live or missed catch-up), record `deliveredOccurrences[key] = dateTime`. Subsequent restarts or sync refreshes see `deliveredOccurrences[key] == dateTime` and never re-fire. If the user later **edits** the reminder's `dateTime` to a new timestamp, `newDateTime != recordedDateTime`, so the edited reminder fires again cleanly!
    2. **Repeating reminder**: Compute `latestElapsed = reminder.lastNotification(before = Date(now))` and `nextUpcoming = reminder.nextNotification(from = Date(now))`.
       - On startup catch-up: if `latestElapsed != null` and `(deliveredOccurrences[key] ?: Long.MIN_VALUE) < latestElapsed.time` AND `(lastSessionTimestampMillis == null || latestElapsed.time >= lastSessionTimestampMillis || deliveredOccurrences[key] != null)`: wait — what if this is the user's **very first** Desktop launch after syncing old historical notes from Android?
       - **Important safeguard for first-ever launch / historical synced notes**: If `lastSessionTimestampMillis == null` (brand-new Desktop install with no prior Desktop session), seed `lastSessionTimestampMillis = now` and mark all *already-elapsed* historical occurrences (`<= now`) as baseline-seen WITHOUT firing a storm of months-old Android reminders on first launch! Only schedule genuinely upcoming occurrences (`> now`). On all subsequent launches (`lastSessionTimestampMillis != null`), any reminder occurrence falling in `(max(lastDelivered, lastSessionTimestampMillis), now]` (or an unnotified one-time reminder created on Desktop/synced while Desktop was closed whose `dateTime` is in `(lastSessionTimestampMillis, now]`) is surfaced concisely as a missed-reminder catch-up!
       - Even better: if a repeating reminder missed 10 intervals while Desktop was closed, `latestElapsed` is only the single most recent missed occurrence, so we emit **at most 1** catch-up alert, record `deliveredOccurrences[key] = latestElapsed.time`, and schedule `nextUpcoming`!
    3. **Coalescing**: When `missedReminders.size > MISSED_COALESCE_THRESHOLD` (threshold = `3`), coalesce into a single grouped summary notification/alert (e.g., title: localized `"Missed Reminders"`, body: localized `"X missed reminders (including <title1>, <title2>, ...)"`) whose click/Open action navigates to `NotallyNavKey.Reminders`. For `1..3` missed reminders, emit concise individual notifications so each can open its exact note.
    4. **Pruning**: On reconciliation, prune `deliveredOccurrences` entries whose `(noteId, reminderId)` no longer exists in active notes (keeping the JSON file tiny forever).
- **Alternatives Considered**:
  - *Reusing `Reminder.isNotificationVisible` in Room*: Rejected because `BaseNote` is synced across Android and Desktop; mutating `BaseNote.reminders` on Desktop would overwrite Android's active notification visibility state and bump sync state.
  - *Firing all historical elapsed reminders on first launch*: Rejected because a user syncing 3 years of Android notes to a fresh Desktop install would get flooded with stale reminders.

---

## Decision 5: Notification Payload Formatting, Parity Fixes & Localization

- **Decision**:
  - Create a pure, unit-testable `DesktopNotificationFormatter` matching Android's `RemindersUtils.kt` conventions:
    - **Title**: `note.title.trim().ifEmpty { localizedFallbackTitle }` (reusing existing `Res.string.note` / `Res.string.list` or localized fallback `"Untitled note"` / `"Note"`).
    - **Body preview**:
      - For `Type.NOTE`: collapsed/sanitized `note.body` (newlines normalized to single spaces or limited to 2 lines, max 240 chars with `…` ellipsis).
      - For `Type.LIST`: unchecked items first (or in order matching Android: `☐ item` / `☑ item`, up to 4 items / 240 chars, avoiding heavy emoji rendering glitches on minimalist Linux fonts while staying readable, or matching Android's `✅`/`🔳`? Wait: plain Unicode `☑ ` / `☐ ` or Android's `✅ ` / `☐ ` — `☐ ` / `☑ ` renders cleanly on Linux, macOS, and Windows terminals/notification daemons without color-emoji font dependencies!).
    - **Sanitization**: Strip control characters (`\u0000`–`\u001F` except `\n`/`\t`), collapse excessive whitespace, strip leading `-` on Linux only via `--` argument separator (never mangling user titles like `"- buy milk"`!).
  - **Fix two subtle existing parity gaps discovered during codebase inspection**:
    1. `CommonNoteRemindersRoute.kt` (`MonthlyAdvancedSelected`): Currently drops `action.which` and `action.dayOfWeek`, saving `Repetition(1, RepetitionTimeUnit.MONTHS)` instead of `Repetition(1, RepetitionTimeUnit.MONTHS, occurrence = action.which, dayOfWeek = action.dayOfWeek)`. Fixing this ensures FR-003 (nth-weekday monthly schedules) works end-to-end on Desktop!
    2. `MoreNoteBottomSheet.kt` / `MoreListBottomSheet.kt` / `EditorDialogs.kt` / `EditNoteScreen.kt` / `EditListScreen.kt` (`FR-013`): Currently `EditAction.PIN_TO_STATUS` was excluded from Desktop's top/bottom bars in `DesktopPreferencesStore.kt`, causing it to leak into the `⋮` overflow bottom sheet on Desktop! Adding `allowPinToStatus: Boolean = true` to `EditorBottomSheets` / `MoreNoteBottomSheet` / `MoreListBottomSheet` (passed as `false` in Desktop's `EditNoteRoute` / `EditListRoute`) guarantees **Pin to Status Bar** is completely hidden across all Desktop editor menus while staying untouched on Android.
  - **Localized Strings**: Add only the minimal new Desktop reminder strings to `composeApp/src/commonMain/composeResources/values/strings.xml` (e.g., `reminder_missed_title`, `reminder_missed_summary`, `reminder_note_not_found`, `reminder_notification_untitled_note`, `reminder_notification_untitled_list`) while reusing existing `Res.string.reminders`, `Res.string.open_note`, and `Res.string.sync_dismiss`.
- **Alternatives Considered**:
  - *Hardcoding English notification fallback labels in `:desktopApp`*: Violates Constitution Principle I & FR-015. Resolving localized strings via Compose Multiplatform `org.jetbrains.compose.resources.getString(...)` keeps everything cleanly localized.

---

## Decision 6: Window Focus & Deep-Link Navigation Integration

- **Decision**:
  - Expose two reactive streams from `DesktopReminderScheduler` (injected via Koin):
    - `navigationRequests: SharedFlow<DesktopReminderNavigationTarget>` (emitted when an OS notification is clicked — e.g. `OpenNote(noteId, type)` or `OpenRemindersOverview`).
    - `inAppAlerts: StateFlow<List<DesktopReminderAlert>>` (populated when native OS delivery is unavailable/fails, or optionally dismissed by user).
  - In `Main.kt`:
    - Start `desktopReminderScheduler.start()` after Koin starts.
    - Pass a `bringWindowToFront: () -> Unit` callback into `DesktopNavDisplay` that executes on the AWT EDT (`SwingUtilities.invokeLater`): un-minimizes if `window.extendedState and Frame.ICONIFIED != 0`, calls `window.toFront()`, `window.requestFocus()`.
    - In `WindowFocusListener.windowGainedFocus`, call `desktopReminderScheduler.onAppForegrounded()` to immediately wake the bounded loop after OS sleep/wake.
    - In `DesktopAppLifecycle.shutdown()`, call `desktopReminderScheduler.shutdown()` BEFORE database checkpoint & `stopKoin()`.
  - In `DesktopNavDisplay.kt`:
    - Collect `navigationRequests` inside `LaunchedEffect`: invoke `bringWindowToFront()`, verify the note still exists and is accessible via `withContext(Dispatchers.IO) { noteDao.get(target.noteId) }`, and navigate to `NotallyNavKey.EditNote(note.id)` or `NotallyNavKey.EditList(note.id)` (or show localized snackbar `reminder_note_not_found` if deleted!).
    - Render `DesktopReminderAlertHost` overlay above `NavDisplay` for any active `inAppAlerts` with **Open Note** (triggers same safe navigation + dismisses alert) and **Dismiss** actions.
- **Alternatives Considered**:
  - *Opening a second window for reminded notes*: Rejected; single-window focus + `Navigator.navigate(...)` matches existing NotallyX Desktop UX and Navigation 3 state ownership.

---

## Decision 7: Documentation Update Scope (`documentation/features/reminders.md`)

- **Decision**: Update `documentation/features/reminders.md` to replace the outdated Android-only `AlarmManager` callout with accurate dual-platform documentation:
  - Explain native desktop notifications on **Linux, macOS, and Windows** (while NotallyX Desktop is open/minimized), automatic missed-reminder catch-up on next launch, click-to-open / in-app fallback alert, and live synchronization via Cross-Device Sync.
  - Keep a crisp `::: info Android Only` callout specifically scoped to **Pin Note to Status Bar** (and Android `AlarmManager` background alarms while the app is closed).
- **Rationale**: Directly fulfills User Story 5, FR-016, and SC-006 while keeping the VitePress structure and badge conventions introduced in `010-vitepress-docs-migration`.
