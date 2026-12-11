package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.Type

/** Uniquely identifies a single reminder across all notes on Desktop. */
data class ReminderKey(
    val noteId: Long,
    val reminderId: Long,
) {
    fun toStorageKey(): String = "$noteId:$reminderId"
}

/** Represents an active pending reminder occurrence tracked in memory by Desktop. */
data class ScheduledDesktopReminder(
    val key: ReminderKey,
    val noteType: Type,
    val noteTitle: String,
    val noteBody: String,
    val noteItems: List<ListItem>,
    val triggerAtMillis: Long,
    val isRepeating: Boolean,
)

/** Navigation intent emitted when a user activates an OS notification or in-app alert. */
sealed interface DesktopReminderNavigationTarget {
    data class OpenNote(
        val noteId: Long,
        val noteType: Type,
    ) : DesktopReminderNavigationTarget

    data object OpenRemindersOverview : DesktopReminderNavigationTarget
}

/** Sanitized, localized, length-bounded payload handed to presenters or in-app alerts. */
data class DesktopNotificationPayload(
    val notificationId: String,
    val title: String,
    val body: String,
    val target: DesktopReminderNavigationTarget,
    val isMissedCatchUp: Boolean = false,
)

/** Immutable UI alert rendered when OS notifications are unavailable or failed. */
data class DesktopReminderAlert(
    val id: String,
    val title: String,
    val body: String,
    val target: DesktopReminderNavigationTarget,
    val isMissedCatchUp: Boolean = false,
)

/** Result of attempting to present a native OS desktop notification. */
sealed interface NotificationDeliveryResult {
    data object Delivered : NotificationDeliveryResult

    data class Unavailable(val reason: String) : NotificationDeliveryResult

    data class Failed(val reason: String, val cause: Throwable? = null) : NotificationDeliveryResult
}

/** Local per-device reminder delivery state stored in `desktop_reminder_state.json`. */
data class DesktopReminderDeliveryState(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val lastSessionTimestampMillis: Long? = null,
    val deliveredOccurrences: Map<String, Long> = emptyMap(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
