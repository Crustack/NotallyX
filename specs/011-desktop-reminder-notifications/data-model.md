# Data Model: Desktop Reminder Notifications

**Feature**: `011-desktop-reminder-notifications` | **Date**: 2026-12-11

No Room database schema migration is required. This feature reuses existing `:shared` Room entities (`BaseNote`, `Reminder`, `Repetition`, `RepetitionTimeUnit`, `Folder`, `Type`) and introduces lightweight Desktop-only runtime models and a local JSON delivery-state file.

---

## 1. Existing Shared Entities Reused (Read-Only Reference)

| Entity | Location | Relevant Fields |
|---|---|---|
| `BaseNote` | `shared/.../data/model/BaseNote.kt` | `id: Long`, `type: Type`, `folder: Folder`, `title: String`, `body: String`, `items: List<ListItem>`, `reminders: List<Reminder>` |
| `Reminder` | `shared/.../data/model/Reminder.kt` | `id: Long`, `dateTime: Date`, `repetition: Repetition?`, `isNotificationVisible: Boolean` |
| `Repetition` | `shared/.../data/model/Reminder.kt` | `value: Int`, `unit: RepetitionTimeUnit`, `occurrence: Int?`, `dayOfWeek: Int?` |

Existing shared computation extensions reused from `ReminderModelExtensions.kt`:
- `Reminder.nextNotification(from: Date): Date?`
- `Reminder.lastNotification(before: Date): Date?`
- `Reminder.nextRepetition(from: Date): Date?`

---

## 2. New Desktop Runtime Entities

### `ReminderKey`
Uniquely identifies a single reminder across all notes on Desktop.

```kotlin
data class ReminderKey(
    val noteId: Long,
    val reminderId: Long,
) {
    fun toStorageKey(): String = "$noteId:$reminderId"
}
```

- **Uniqueness**: `(noteId, reminderId)` is unique because `BaseNote.id` is primary key and `Reminder.id` is unique within a note.

---

### `ScheduledDesktopReminder`
Represents an active, pending reminder occurrence held in memory by `DesktopReminderScheduler`.

```kotlin
data class ScheduledDesktopReminder(
    val key: ReminderKey,
    val noteType: Type,
    val noteTitle: String,
    val noteBody: String,
    val noteItems: List<ListItem>,
    val triggerAtMillis: Long,
    val isRepeating: Boolean,
)
```

- **Invariants**:
  - Derived strictly from notes where `note.folder == Folder.NOTES`.
  - `triggerAtMillis` is computed via `Reminder.nextNotification(from)` (for future occurrences) or `reminder.dateTime.time` (for one-time occurrences not yet delivered).
  - Sorted ascending by `triggerAtMillis`, then `(noteId, reminderId)` for deterministic execution when multiple reminders share the same timestamp.

---

### `DesktopNotificationPayload`
Sanitized, localized, length-bounded payload handed to OS notification presenters or the in-app fallback alert host.

```kotlin
data class DesktopNotificationPayload(
    val notificationId: String,
    val title: String,
    val body: String,
    val target: DesktopReminderNavigationTarget,
    val isMissedCatchUp: Boolean = false,
)
```

- **Validation & Sanitization Rules** (`FR-002`, `FR-011`):
  - `title`: Trimmed, control chars stripped, newlines replaced with spaces, max `100` characters (`…` truncated). Non-empty guaranteed via localized fallback (`Res.string.reminder_notification_untitled_note` or `Res.string.reminder_notification_untitled_list`).
  - `body`: Control chars stripped, whitespace normalized, max `240` characters (`…` truncated).
    - Text note: sanitized `note.body` (empty allowed; if empty, uses localized subtitle/date label or empty body cleanly).
    - Task list: up to 4 items formatted with `☐ <body` (unchecked) / `☑ <body>` (checked), prioritizing unchecked items first if list is long.
  - `notificationId`: Stable string `"note:${noteId}:reminder:${reminderId}:${triggerAtMillis}"` or `"missed-summary:${timestamp}"`.

---

### `DesktopReminderNavigationTarget`
Sealed navigation intent emitted when a user clicks a native notification or an in-app alert action.

```kotlin
sealed interface DesktopReminderNavigationTarget {
    data class OpenNote(
        val noteId: Long,
        val noteType: Type,
    ) : DesktopReminderNavigationTarget

    data object OpenRemindersOverview : DesktopReminderNavigationTarget
}
```

---

### `DesktopReminderAlert`
Immutable UI state item rendered by `DesktopReminderAlertHost` when OS notifications are unavailable/failed or require an in-app interactive fallback (`FR-009`, `FR-010`).

```kotlin
data class DesktopReminderAlert(
    val id: String,
    val title: String,
    val body: String,
    val target: DesktopReminderNavigationTarget,
    val isMissedCatchUp: Boolean = false,
)
```

- **Deduplication**: Replacing/deduplicating by `id` prevents duplicate stacked alerts for the same occurrence. Maximum visible queue bounded (e.g., max 5 active alerts, oldest evicted if exceeded).

---

### `NotificationDeliveryResult`
Result of attempting native OS notification delivery.

```kotlin
sealed interface NotificationDeliveryResult {
    data object Delivered : NotificationDeliveryResult
    data class Unavailable(val reason: String) : NotificationDeliveryResult
    data class Failed(val reason: String, val cause: Throwable? = null) : NotificationDeliveryResult
}
```

- `Unavailable` or `Failed` ALWAYS routes the payload into `inAppAlerts` so no due reminder is silently lost.

---

## 3. Local Persistence Entity (`desktop_reminder_state.json`)

Stored at `<PathProvider.getDataDirectory()>/desktop_reminder_state.json`. Never synced to WebDAV / Local Folder.

```kotlin
@Serializable
data class DesktopReminderDeliveryState(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val lastSessionTimestampMillis: Long? = null,
    val deliveredOccurrences: Map<String, Long> = emptyMap(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
```

### Example JSON on Disk
```json
{
  "schemaVersion": 1,
  "lastSessionTimestampMillis": 1796997600000,
  "deliveredOccurrences": {
    "42:1": 1796997000000,
    "17:2": 1796994000000
  }
}
```

---

## 4. State Transitions & Reconciliation Rules

```text
[Room DB Emission: List<BaseNote> (folder == NOTES)]
        │
        ▼
┌──────────────────────────────────────────────────────────┐
│ 1. Prune deliveredOccurrences keys absent from active DB │
└──────────────────────────┬───────────────────────────────┘
                           │
        ┌──────────────────┴───────────────────┐
        ▼ (First launch: lastSession == null)  ▼ (Subsequent run / live update)
  Seed baseline:                         Evaluate each (note, reminder):
  - Mark all elapsed <= now              - One-time:
    as delivered (no storm)                * If dateTime <= now:
  - Set lastSession = now                    - If delivered[key] != dateTime:
  - Queue upcoming (> now)                     -> DUE (live or missed)
                                           * Else (dateTime > now):
                                             -> SCHEDULE at dateTime
                                         - Repeating:
                                           * latest = lastNotification(now)
                                           * If latest != null &&
                                             latest > (delivered[key] ?: -Inf) &&
                                             latest > baselineCutoff:
                                             -> DUE (at most 1 catch-up)
                                           * next = nextNotification(now)
                                           * If next != null:
                                             -> SCHEDULE at next
        │                                      │
        └──────────────────┬───────────────────┘
                           ▼
┌──────────────────────────────────────────────────────────┐
│ 2. Deliver Due / Missed Reminders                        │
│    - Record delivered[key] = occurrenceMillis atomically │
│    - If startup catch-up && count > 3:                   │
│        coalesce into 1 grouped summary payload           │
│    - Else:                                               │
│        deliver individual payloads via OS presenter      │
│        (fallback to inAppAlerts on Unavailable/Failed)   │
└──────────────────────────┬───────────────────────────────┘
                           ▼
┌──────────────────────────────────────────────────────────┐
│ 3. Arm Bounded-Tick Sleep Until Earliest Upcoming        │
│    - delay(min(earliest - now, 15_000L))                 │
│    - Wake immediately on: DB change, explicit trigger,   │
│      or window focus (sleep/wake recovery)               │
└──────────────────────────────────────────────────────────┘
```

### Key Invariants
1. **No duplicate delivery**: A `(noteId, reminderId, occurrenceMillis)` triple is marked delivered in memory and persisted to `desktop_reminder_state.json` before/upon dispatch; re-emitting the same Room snapshot never re-fires it.
2. **Edited reminder re-arms**: Editing a reminder's `dateTime` changes its occurrence timestamp, so `newOccurrence != delivered[key]`, automatically re-arming it.
3. **Deleted/Archived notes cancel immediately**: Because `BaseNoteDao.getAllWithReminders()` filters `folder = 'NOTES'`, archived/deleted notes vanish from the next snapshot, dropping them from the in-memory schedule immediately.
4. **Restored notes reschedule**: Restoring a note back to `Folder.NOTES` re-emits it in `getAllWithReminders()`, automatically rescheduling any upcoming occurrences.
5. **Repeating reminders never burst on catch-up**: Only `lastNotification(now)` is ever considered for catch-up, collapsing any number of skipped offline intervals into at most 1 notification and advancing straight to `nextNotification(now)`.
