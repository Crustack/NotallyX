package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.data.model.extensions.lastNotification
import com.philkes.notallyx.data.model.extensions.nextNotification
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reactive, sleep/wake-resilient Desktop reminder scheduler.
 *
 * Observes Room's `BaseNoteDao.getAllWithReminders()` (`folder = 'NOTES'`) on [ioDispatcher],
 * delivers due reminders via [DesktopNotificationPresenter] (falling back to [inAppAlerts] when OS
 * notifications are unavailable), tracks per-device delivery state in [DesktopReminderStateStore]
 * for deduplicated missed-reminder catch-up on launch, and keeps Android-only status-bar pinning as
 * explicit safe no-ops.
 */
class DesktopReminderScheduler
internal constructor(
    private val remindersFlowProvider: () -> Flow<List<BaseNote>>,
    private val stateStore: DesktopReminderStateStore,
    private val presenter: DesktopNotificationPresenter,
    private val stringsProvider: DesktopNotificationStringsProvider,
    private val clock: DesktopClock = DesktopClock { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxSleepSliceMs: Long = MAX_SLEEP_SLICE_MS,
) : DesktopReminderController {

    constructor(
        database: NotallyDatabase,
        stateStore: DesktopReminderStateStore,
        presenter: DesktopNotificationPresenter,
        stringsProvider: DesktopNotificationStringsProvider,
        clock: DesktopClock = DesktopClock { System.currentTimeMillis() },
    ) : this(
        remindersFlowProvider = { database.getBaseNoteDao().getAllWithReminders() },
        stateStore = stateStore,
        presenter = presenter,
        stringsProvider = stringsProvider,
        clock = clock,
        ioDispatcher = Dispatchers.IO,
    )

    private val started = AtomicBoolean(false)
    private var scope: CoroutineScope? = null

    private val latestNotes = MutableStateFlow<List<BaseNote>?>(null)
    private val wakeupChannel = Channel<Unit>(Channel.CONFLATED)

    private val _navigationRequests =
        MutableSharedFlow<DesktopReminderNavigationTarget>(
            extraBufferCapacity = 16,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    override val navigationRequests: SharedFlow<DesktopReminderNavigationTarget> =
        _navigationRequests.asSharedFlow()

    private val _inAppAlerts = MutableStateFlow<List<DesktopReminderAlert>>(emptyList())
    override val inAppAlerts: StateFlow<List<DesktopReminderAlert>> = _inAppAlerts.asStateFlow()

    @Volatile private var lastKnownState: DesktopReminderDeliveryState? = null

    private val _scheduledSnapshot = MutableStateFlow<List<ScheduledDesktopReminder>>(emptyList())

    /** Exposed internally for deterministic schedule verification in unit tests. */
    internal val scheduledReminders: StateFlow<List<ScheduledDesktopReminder>> =
        _scheduledSnapshot.asStateFlow()

    override fun start() {
        if (!started.compareAndSet(false, true)) return
        val newScope = CoroutineScope(SupervisorJob() + ioDispatcher)
        scope = newScope

        newScope.launch {
            remindersFlowProvider().collect { notes ->
                latestNotes.value = notes
                wakeupChannel.trySend(Unit)
            }
        }

        newScope.launch { runSchedulerLoop() }
    }

    override fun onAppForegrounded() {
        wakeupChannel.trySend(Unit)
    }

    override fun dismissAlert(alertId: String) {
        _inAppAlerts.update { current -> current.filterNot { it.id == alertId } }
    }

    override fun activateAlert(alertId: String) {
        val alert = _inAppAlerts.value.firstOrNull { it.id == alertId } ?: return
        dismissAlert(alertId)
        _navigationRequests.tryEmit(alert.target)
    }

    override fun shutdown() {
        if (!started.compareAndSet(true, false)) return
        val activeScope = scope
        scope = null
        activeScope?.cancel()
        presenter.shutdown()
        val stateToPersist = lastKnownState
        if (stateToPersist != null) {
            runBlocking {
                withTimeoutOrNull(SHUTDOWN_SAVE_TIMEOUT_MS) {
                    stateStore.save(
                        stateToPersist.copy(lastSessionTimestampMillis = clock.nowMillis())
                    )
                }
            }
        }
        latestNotes.value = null
        _scheduledSnapshot.value = emptyList()
    }

    internal suspend fun shutdownAsync() {
        if (!started.compareAndSet(true, false)) return
        val activeScope = scope
        scope = null
        activeScope?.cancel()
        presenter.shutdown()
        val stateToPersist = lastKnownState
        if (stateToPersist != null) {
            withTimeoutOrNull(SHUTDOWN_SAVE_TIMEOUT_MS) {
                stateStore.save(stateToPersist.copy(lastSessionTimestampMillis = clock.nowMillis()))
            }
        }
        latestNotes.value = null
        _scheduledSnapshot.value = emptyList()
    }

    // --- Shared ReminderScheduler contract ---

    override fun scheduleReminder(noteId: Long, reminder: Reminder, forceRepetition: Boolean) {
        wakeupChannel.trySend(Unit)
    }

    override fun cancelReminder(noteId: Long, reminderId: Long) {
        wakeupChannel.trySend(Unit)
    }

    override fun cancelAllRemindersForNote(noteId: Long, reminders: List<Reminder>) {
        wakeupChannel.trySend(Unit)
    }

    override fun cancelAllRemindersForNotes(notes: Collection<BaseNote>) {
        wakeupChannel.trySend(Unit)
    }

    override fun rescheduleAll(notesWithReminders: List<BaseNote>) {
        wakeupChannel.trySend(Unit)
    }

    override fun pinNoteToNotificationBar(note: BaseNote) {
        // Android-only feature; explicit safe no-op on Desktop (FR-013).
    }

    override fun unpinNoteFromNotificationBar(noteId: Long) {
        // Android-only feature; explicit safe no-op on Desktop (FR-013).
    }

    override fun canScheduleExactAlarms(): Boolean = true

    // --- Core serialized scheduler loop ---

    private suspend fun runSchedulerLoop() {
        var deliveryState = stateStore.load()
        lastKnownState = deliveryState
        val strings = stringsProvider.load()

        // Wait for the initial Room snapshot
        while (latestNotes.value == null) {
            wakeupChannel.receive()
        }

        var isStartupPass = true
        var sessionBaselineCutoffMillis = deliveryState.lastSessionTimestampMillis

        while (scope?.isActive == true) {
            val activeNotes =
                (latestNotes.value ?: emptyList())
                    .filter { it.folder == Folder.NOTES && it.reminders.isNotEmpty() }
                    .sortedBy { it.id }
            val now = clock.nowMillis()

            // 1. Prune delivered keys whose (noteId, reminderId) no longer exist in active notes
            val activeKeys =
                activeNotes
                    .flatMap { note ->
                        note.reminders.map { ReminderKey(note.id, it.id).toStorageKey() }
                    }
                    .toSet()
            val prunedDelivered =
                deliveryState.deliveredOccurrences.filterKeys { it in activeKeys }.toMutableMap()
            var stateDirty = prunedDelivered.size != deliveryState.deliveredOccurrences.size

            // 2. First-ever launch safeguard: baseline already-elapsed reminders without storming
            if (isStartupPass && sessionBaselineCutoffMillis == null) {
                for (note in activeNotes) {
                    for (reminder in note.reminders.sortedBy { it.id }) {
                        val key = ReminderKey(note.id, reminder.id).toStorageKey()
                        val elapsed = latestOccurrenceAtOrBefore(reminder, now)
                        if (elapsed != null) {
                            prunedDelivered[key] = elapsed
                        }
                    }
                }
                sessionBaselineCutoffMillis = now
                deliveryState =
                    deliveryState.copy(
                        lastSessionTimestampMillis = now,
                        deliveredOccurrences = prunedDelivered.toMap(),
                    )
                lastKnownState = deliveryState
                stateStore.save(deliveryState)
                isStartupPass = false

                val upcoming = computeUpcomingReminders(activeNotes, now)
                _scheduledSnapshot.value = upcoming
                awaitNextTriggerOrWakeup(upcoming.firstOrNull()?.triggerAtMillis)
                continue
            }

            val baselineCutoff = sessionBaselineCutoffMillis ?: now
            val dueItems = mutableListOf<DueReminderOccurrence>()
            val upcoming = mutableListOf<ScheduledDesktopReminder>()

            for (note in activeNotes) {
                for (reminder in note.reminders.sortedBy { it.id }) {
                    val key = ReminderKey(note.id, reminder.id)
                    val storageKey = key.toStorageKey()
                    val lastDelivered = prunedDelivered[storageKey]

                    val latestElapsed = latestOccurrenceAtOrBefore(reminder, now)
                    if (latestElapsed != null) {
                        val isUnnotified =
                            if (reminder.repetition == null) {
                                lastDelivered != latestElapsed
                            } else {
                                lastDelivered == null || latestElapsed > lastDelivered
                            }
                        val withinSessionWindow =
                            latestElapsed >= baselineCutoff ||
                                (lastDelivered != null && latestElapsed > lastDelivered)

                        if (isUnnotified && withinSessionWindow) {
                            dueItems.add(
                                DueReminderOccurrence(
                                    note = note,
                                    reminder = reminder,
                                    key = key,
                                    occurrenceMillis = latestElapsed,
                                )
                            )
                        }
                    }

                    val nextTrigger = nextOccurrenceAfter(reminder, now)
                    if (nextTrigger != null) {
                        upcoming.add(
                            ScheduledDesktopReminder(
                                key = key,
                                noteType = note.type,
                                noteTitle = note.title,
                                noteBody = note.body,
                                noteItems = note.items,
                                triggerAtMillis = nextTrigger,
                                isRepeating = reminder.repetition != null,
                            )
                        )
                    }
                }
            }

            // Deterministic ordering: trigger time, then noteId, then reminderId
            dueItems.sortWith(
                compareBy<DueReminderOccurrence> { it.occurrenceMillis }
                    .thenBy { it.key.noteId }
                    .thenBy { it.key.reminderId }
            )
            upcoming.sortWith(
                compareBy<ScheduledDesktopReminder> { it.triggerAtMillis }
                    .thenBy { it.key.noteId }
                    .thenBy { it.key.reminderId }
            )
            _scheduledSnapshot.value = upcoming

            if (dueItems.isNotEmpty()) {
                for (item in dueItems) {
                    prunedDelivered[item.key.toStorageKey()] = item.occurrenceMillis
                }
                stateDirty = true
            }

            if (isStartupPass || stateDirty) {
                deliveryState =
                    deliveryState.copy(
                        lastSessionTimestampMillis = now,
                        deliveredOccurrences = prunedDelivered.toMap(),
                    )
                lastKnownState = deliveryState
                stateStore.save(deliveryState)
            }

            if (dueItems.isNotEmpty()) {
                val rawPayloads = dueItems.map { item ->
                    DesktopNotificationFormatter.formatNoteReminder(
                        note = item.note,
                        reminderId = item.reminder.id,
                        triggerAtMillis = item.occurrenceMillis,
                        strings = strings,
                        isMissedCatchUp = isStartupPass,
                    )
                }
                val payloadsToDeliver =
                    if (isStartupPass) {
                        DesktopNotificationFormatter.formatMissedReminders(
                            missedPayloads = rawPayloads,
                            nowMillis = now,
                            strings = strings,
                        )
                    } else {
                        rawPayloads
                    }
                for (payload in payloadsToDeliver) {
                    deliverPayload(payload, strings.openNoteActionLabel)
                }
            }

            isStartupPass = false
            awaitNextTriggerOrWakeup(upcoming.firstOrNull()?.triggerAtMillis)
        }
    }

    private suspend fun deliverPayload(
        payload: DesktopNotificationPayload,
        openActionLabel: String,
    ) {
        val result =
            try {
                presenter.present(
                    payload = payload,
                    openActionLabel = openActionLabel,
                    onActivated = { _navigationRequests.tryEmit(payload.target) },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                NotificationDeliveryResult.Failed(e.message ?: "Unexpected presenter error", e)
            }

        if (result !is NotificationDeliveryResult.Delivered) {
            enqueueInAppAlert(payload)
        }
    }

    private fun enqueueInAppAlert(payload: DesktopNotificationPayload) {
        val alert =
            DesktopReminderAlert(
                id = payload.notificationId,
                title = payload.title,
                body = payload.body,
                target = payload.target,
                isMissedCatchUp = payload.isMissedCatchUp,
            )
        _inAppAlerts.update { current ->
            val deduplicated = current.filterNot { it.id == alert.id } + alert
            if (deduplicated.size > MAX_VISIBLE_ALERTS) {
                deduplicated.takeLast(MAX_VISIBLE_ALERTS)
            } else {
                deduplicated
            }
        }
    }

    private suspend fun awaitNextTriggerOrWakeup(nextTriggerMillis: Long?) {
        if (nextTriggerMillis == null) {
            wakeupChannel.receive()
            return
        }
        val remaining = (nextTriggerMillis - clock.nowMillis()).coerceAtLeast(0L)
        if (remaining == 0L) {
            return
        }
        val sleepMs = remaining.coerceAtMost(maxSleepSliceMs)
        val timerJob = scope?.launch { delay(sleepMs) } ?: return
        try {
            select<Unit> {
                wakeupChannel.onReceive {}
                timerJob.onJoin {}
            }
        } finally {
            timerJob.cancel()
        }
    }

    private fun computeUpcomingReminders(
        activeNotes: List<BaseNote>,
        nowMillis: Long,
    ): List<ScheduledDesktopReminder> {
        val upcoming = mutableListOf<ScheduledDesktopReminder>()
        for (note in activeNotes) {
            for (reminder in note.reminders) {
                val nextTrigger = nextOccurrenceAfter(reminder, nowMillis) ?: continue
                upcoming.add(
                    ScheduledDesktopReminder(
                        key = ReminderKey(note.id, reminder.id),
                        noteType = note.type,
                        noteTitle = note.title,
                        noteBody = note.body,
                        noteItems = note.items,
                        triggerAtMillis = nextTrigger,
                        isRepeating = reminder.repetition != null,
                    )
                )
            }
        }
        upcoming.sortWith(
            compareBy<ScheduledDesktopReminder> { it.triggerAtMillis }
                .thenBy { it.key.noteId }
                .thenBy { it.key.reminderId }
        )
        return upcoming
    }

    private data class DueReminderOccurrence(
        val note: BaseNote,
        val reminder: Reminder,
        val key: ReminderKey,
        val occurrenceMillis: Long,
    )

    companion object {
        const val MAX_SLEEP_SLICE_MS = 15_000L
        private const val SHUTDOWN_SAVE_TIMEOUT_MS = 1_000L

        /**
         * Computes the latest occurrence timestamp `<= atMillis`, handling exact equality and
         * nth-weekday monthly schedules cleanly.
         */
        internal fun latestOccurrenceAtOrBefore(reminder: Reminder, atMillis: Long): Long? {
            if (atMillis < reminder.dateTime.time) return null
            val rep = reminder.repetition ?: return reminder.dateTime.time
            if (rep.value <= 0) return reminder.dateTime.time

            if (
                rep.unit == RepetitionTimeUnit.MONTHS &&
                    rep.occurrence != null &&
                    rep.dayOfWeek != null
            ) {
                var latest: Long? = null
                var cursor = reminder.dateTime.time - 1L
                var safetyCounter = 0
                while (safetyCounter++ < MAX_NTH_MONTH_STEPS) {
                    val candidate = reminder.nextNotification(from = Date(cursor))?.time ?: break
                    if (candidate > atMillis) break
                    latest = candidate
                    cursor = candidate
                }
                return latest ?: reminder.dateTime.time
            }

            return reminder.lastNotification(before = Date(atMillis + 1L))?.time
        }

        /** Computes the earliest occurrence strictly `> afterMillis`. */
        internal fun nextOccurrenceAfter(reminder: Reminder, afterMillis: Long): Long? {
            return reminder.nextNotification(from = Date(afterMillis))?.time
        }

        private const val MAX_NTH_MONTH_STEPS = 2400
    }
}
