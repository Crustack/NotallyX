package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.feature.reminder.ReminderScheduler
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Desktop lifecycle and UI coordination contract for native and fallback reminder notifications.
 */
interface DesktopReminderController : ReminderScheduler {
    /** Emits navigation requests when the user activates an OS notification or in-app alert. */
    val navigationRequests: SharedFlow<DesktopReminderNavigationTarget>

    /** Active in-app fallback alerts shown when OS notifications are unavailable or failed. */
    val inAppAlerts: StateFlow<List<DesktopReminderAlert>>

    /** Starts observing Room reminders and running the bounded-tick scheduler loop. Idempotent. */
    fun start()

    /** Wakes the scheduler loop immediately (e.g., on window focus after system sleep). */
    fun onAppForegrounded()

    /** Dismisses a specific in-app fallback alert by id. */
    fun dismissAlert(alertId: String)

    /** Activates an in-app fallback alert (dismisses it and emits its navigation target). */
    fun activateAlert(alertId: String)

    /** Stops observing DB, cancels timers & notification listeners, saves session timestamp. */
    fun shutdown()
}
