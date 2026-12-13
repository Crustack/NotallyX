# Contract: Desktop Reminder Scheduler & Notification Delivery

**Feature**: `011-desktop-reminder-notifications` | **Date**: 2026-12-11

Defines the internal module contracts between `:shared`, `:composeApp`, and `:desktopApp` for Desktop reminder scheduling, OS notification delivery, local delivery-state persistence, and UI/window integration.

---

## 1. Shared Contract Implementation (`ReminderScheduler`)

`DesktopReminderScheduler` implements `com.philkes.notallyx.feature.reminder.ReminderScheduler` (defined in `:shared/src/commonMain`) and replaces `NoOpReminderScheduler` in `DesktopModule.kt`:

```kotlin
interface ReminderScheduler {
    fun scheduleReminder(noteId: Long, reminder: Reminder, forceRepetition: Boolean = false)
    fun cancelReminder(noteId: Long, reminderId: Long)
    fun cancelReminders(noteId: Long, reminders: List<Reminder>)
    fun cancelAllReminders(notes: List<BaseNote>)
    fun updateNotifications(noteId: Long)
    fun pinToStatusBar(note: BaseNote)
    fun unpinFromStatusBar(noteId: Long)
    fun refreshStatusBarPin(note: BaseNote)
    fun canScheduleExactAlarms(): Boolean
}
```

### Desktop Implementation Semantics
| Method | Desktop Behavior |
|---|---|
| `scheduleReminder`, `cancelReminder`, `cancelReminders`, `cancelAllReminders`, `updateNotifications` | Signals immediate schedule reconciliation wakeup (primary source of truth remains `BaseNoteDao.getAllWithReminders()`). Never blocks caller thread. |
| `pinToStatusBar`, `unpinFromStatusBar`, `refreshStatusBarPin` | Explicit safe no-op (`FR-013`). |
| `canScheduleExactAlarms()` | Returns `true` (Desktop requires no Android exact-alarm runtime permission). |

---

## 2. Desktop Reminder Engine Contract (`DesktopReminderScheduler`)

Package: `com.philkes.notallyx.desktop.reminder`

```kotlin
interface DesktopReminderController : ReminderScheduler {
    /** Emits navigation requests when the user activates an OS notification or in-app alert. */
    val navigationRequests: SharedFlow<DesktopReminderNavigationTarget>

    /** Active in-app fallback alerts displayed when OS notifications are unavailable/failed. */
    val inAppAlerts: StateFlow<List<DesktopReminderAlert>>

    /** Starts observing Room reminders and running the bounded-tick scheduler loop. Idempotent. */
    fun start()

    /** Wakes the scheduler loop immediately (e.g., on window focus after system sleep). */
    fun onAppForegrounded()

    /** Dismisses a specific in-app fallback alert by id. */
    fun dismissAlert(alertId: String)

    /** Activates an in-app fallback alert (dismisses it and emits its navigation target). */
    fun activateAlert(alertId: String)

    /** Stops observing DB, cancels timers & pending notification listeners, saves lastSessionTimestamp. */
    fun shutdown()
}
```

### Behavioral Guarantees
- **Thread Safety**: All DB access, file I/O, and OS process spawning run strictly on `ioDispatcher` (`Dispatchers.IO`). `inAppAlerts` and `navigationRequests` are safe to collect from `Dispatchers.Main`.
- **Idempotency**: Calling `start()` multiple times is a safe no-op; calling `shutdown()` multiple times is a safe no-op and releases all coroutines within `< 2s`.
- **Graceful Error Handling**: Exceptions during state-store reads, notification process invocation, or formatting are caught explicitly (`IOException`, `SecurityException`, `SerializationException`) and handled cleanly without crashing the scheduler loop or stopping future reminders.

---

## 3. Supporting Collaborator Contracts

### 3.1 `DesktopClock`
```kotlin
fun interface DesktopClock {
    fun nowMillis(): Long
}
```
Default production binding: `DesktopClock { System.currentTimeMillis() }`.

### 3.2 `DesktopNotificationStrings`
Resolves localized strings from Compose Multiplatform `Res.string.*` without coupling domain logic to UI composition:

```kotlin
data class DesktopNotificationStrings(
    val untitledNoteTitle: String,
    val untitledListTitle: String,
    val openNoteActionLabel: String,
    val missedRemindersTitle: String,
    val missedRemindersSummaryFormat: (count: Int, previewTitles: String) -> String,
)

fun interface DesktopNotificationStringsProvider {
    suspend fun load(): DesktopNotificationStrings
}
```

### 3.3 `DesktopNotificationPresenter`
```kotlin
interface DesktopNotificationPresenter {
    /**
     * Attempts to display a native OS desktop notification.
     *
     * @param payload Sanitized, length-bounded notification content.
     * @param openActionLabel Localized label for the primary Open action (used where supported, e.g. Linux libnotify).
     * @param onActivated Optional callback invoked asynchronously if the user clicks/activates the native notification.
     * @return [NotificationDeliveryResult.Delivered] on success, or Unavailable/Failed to trigger in-app fallback.
     */
    suspend fun present(
        payload: DesktopNotificationPayload,
        openActionLabel: String,
        onActivated: () -> Unit,
    ): NotificationDeliveryResult

    /** Cancels any lingering async click-listener processes on app shutdown. */
    fun shutdown() {}
}
```

Platform selection factory (`DesktopNotificationPresenterFactory`):
- `os.name` contains `"linux"` → `LinuxNotifySendPresenter`
- `os.name` contains `"mac"` → `MacOsNotificationPresenter`
- `os.name` contains `"windows"` → `WindowsNotificationPresenter`
- Any other / headless environment (`java.awt.headless == true` when no CLI notifier available) → `UnavailableNotificationPresenter` (returns `DeliveryResult.Unavailable`, cleanly activating in-app fallback).

### 3.4 `DesktopReminderStateStore`
```kotlin
interface DesktopReminderStateStore {
    suspend fun load(): DesktopReminderDeliveryState
    suspend fun save(state: DesktopReminderDeliveryState)
}
```
Production implementation: `FileDesktopReminderStateStore(pathProvider: PathProvider, ioDispatcher: CoroutineDispatcher = Dispatchers.IO)`:
- File path: `File(pathProvider.getDataDirectory(), "desktop_reminder_state.json")`.
- Atomic persistence: write to `desktop_reminder_state.json.tmp` then rename/move replacing target.
- Corrupt or unreadable JSON returns default `DesktopReminderDeliveryState()` (never crashes startup).

---

## 4. Koin DI Wiring Contract (`DesktopModule.kt`)

```kotlin
single<DesktopClock> { DesktopClock { System.currentTimeMillis() } }
single<DesktopReminderStateStore> { FileDesktopReminderStateStore(get()) }
single<DesktopNotificationStringsProvider> { ComposeDesktopNotificationStringsProvider() }
single<DesktopNotificationPresenter> { DesktopNotificationPresenterFactory.create(get()) }
single<DesktopReminderScheduler> {
    DesktopReminderScheduler(
        database = get(),
        stateStore = get(),
        presenter = get(),
        stringsProvider = get(),
        clock = get(),
    )
}
single<DesktopReminderController> { get<DesktopReminderScheduler>() }
single<ReminderScheduler> { get<DesktopReminderScheduler>() }
```

Verification: `DesktopDiVerificationTest` validates the complete Koin graph resolves cleanly with zero missing definitions or cycles.

---

## 5. Desktop Lifecycle & UI Wiring Contract

1. **`Main.kt`**:
   - On startup (after `startKoin`): `val reminderController = koin.getOrNull<DesktopReminderController>(); reminderController?.start()`.
   - In `WindowFocusListener.windowGainedFocus`: `reminderController?.onAppForegrounded()`.
   - Passes `onBringWindowToFront` lambda (AWT `SwingUtilities.invokeLater` restoring iconified state, `toFront()`, `requestFocus()`) into `DesktopNavDisplay`.
2. **`DesktopAppLifecycle.kt`**:
   - In `shutdown()`: invokes `GlobalContext.getOrNull()?.getOrNull<DesktopReminderController>()?.shutdown()` alongside `SyncCoordinator.stopObservingDatabase()` and `DesktopSyncBackgroundScheduler.shutdown()`, before `database.checkpoint()` and `stopKoin()`.
3. **`DesktopNavDisplay.kt`**:
   - Collects `reminderController.navigationRequests` in `LaunchedEffect`: brings window to front, checks `noteDao.get(noteId)` on `Dispatchers.IO`, navigates to `EditNote` / `EditList` (or `Reminders` for grouped missed summary), or shows localized `Res.string.reminder_note_not_found` snackbar if note no longer exists.
   - Collects `reminderController.inAppAlerts` and renders stateless `DesktopReminderAlertOverlay` (with Material 3 cards, localized **Open Note** and **Dismiss** actions, and Light/Dark `@Preview`s).
4. **Desktop Editor UI Parity (`EditNoteRoute`, `EditListRoute`, `EditorDialogs`, `MoreNoteBottomSheet`, `MoreListBottomSheet`)**:
   - Pass `allowPinToStatus: Boolean = false` on Desktop so `EditAction.PIN_TO_STATUS` never appears in Desktop top bars, bottom bars, or overflow menus (`FR-013`). Android defaults to `allowPinToStatus = true`.
5. **Monthly Advanced Repetition Fix (`CommonNoteRemindersRoute.kt`)**:
   - Preserve `occurrence = action.which` and `dayOfWeek = action.dayOfWeek` when handling `NoteRemindersAction.MonthlyAdvancedSelected` (`FR-003`).
