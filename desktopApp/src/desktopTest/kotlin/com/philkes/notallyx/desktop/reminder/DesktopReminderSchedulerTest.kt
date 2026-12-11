package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.data.model.Type
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopReminderSchedulerTest {

    private class FakeClock(var currentMillis: Long) : DesktopClock {
        override fun nowMillis(): Long = currentMillis
    }

    private class InMemoryStateStore(
        initialState: DesktopReminderDeliveryState = DesktopReminderDeliveryState()
    ) : DesktopReminderStateStore {
        var state: DesktopReminderDeliveryState = initialState
        var saveCount: Int = 0

        override suspend fun load(): DesktopReminderDeliveryState = state

        override suspend fun save(state: DesktopReminderDeliveryState) {
            this.state = state
            saveCount++
        }
    }

    private class RecordingPresenter(
        var result: NotificationDeliveryResult = NotificationDeliveryResult.Delivered
    ) : DesktopNotificationPresenter {
        data class Delivery(
            val payload: DesktopNotificationPayload,
            val openLabel: String,
            val onActivated: () -> Unit,
        )

        val deliveries = mutableListOf<Delivery>()
        var shutdownCalled = false

        override suspend fun present(
            payload: DesktopNotificationPayload,
            openActionLabel: String,
            onActivated: () -> Unit,
        ): NotificationDeliveryResult {
            deliveries.add(Delivery(payload, openActionLabel, onActivated))
            return result
        }

        override fun shutdown() {
            shutdownCalled = true
        }
    }

    private val testStrings =
        DesktopNotificationStrings(
            untitledNoteTitle = "Untitled note",
            untitledListTitle = "Untitled list",
            openNoteActionLabel = "Open Note",
            missedRemindersTitle = "Missed Reminders",
            missedRemindersSummaryFormat = { count, titles -> "$count missed reminders ($titles)" },
        )

    private fun noteWithReminders(
        id: Long,
        title: String = "Note $id",
        body: String = "Body $id",
        type: Type = Type.NOTE,
        folder: Folder = Folder.NOTES,
        items: List<ListItem> = emptyList(),
        reminders: List<Reminder>,
    ): BaseNote =
        BaseNote(
            id = id,
            type = type,
            folder = folder,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000L,
            modifiedTimestamp = 1_000L,
            labels = emptyList(),
            body = body,
            spans = emptyList(),
            items = items,
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = reminders,
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    private fun TestScope.createScheduler(
        notesFlow: MutableStateFlow<List<BaseNote>>,
        clock: FakeClock,
        stateStore: InMemoryStateStore = InMemoryStateStore(),
        presenter: RecordingPresenter = RecordingPresenter(),
        maxSleepSliceMs: Long = 15_000L,
    ): DesktopReminderScheduler =
        DesktopReminderScheduler(
            remindersFlowProvider = { notesFlow },
            stateStore = stateStore,
            presenter = presenter,
            stringsProvider = { testStrings },
            clock = clock,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            maxSleepSliceMs = maxSleepSliceMs,
        )

    private fun epochMillis(year: Int, month: Int, day: Int, hour: Int = 9, minute: Int = 0): Long =
        Calendar.getInstance()
            .apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            .timeInMillis

    @Test
    fun firesOneTimeNoteAndListRemindersOnTimeWithoutDuplicates() = runTest {
        val baseTime = 1_700_000_000_000L
        val clock = FakeClock(baseTime)
        val presenter = RecordingPresenter()
        val stateStore = InMemoryStateStore()
        val notesFlow =
            MutableStateFlow(
                listOf(
                    noteWithReminders(
                        id = 1L,
                        title = "Standup",
                        body = "Share sprint status",
                        reminders =
                            listOf(
                                Reminder(
                                    id = 1L,
                                    dateTime = Date(baseTime + 5_000L),
                                    repetition = null,
                                )
                            ),
                    ),
                    noteWithReminders(
                        id = 2L,
                        title = "",
                        type = Type.LIST,
                        items =
                            listOf(
                                ListItem("Buy milk", false, false, 0, mutableListOf()),
                                ListItem("Paid bill", true, false, 1, mutableListOf()),
                            ),
                        reminders =
                            listOf(
                                Reminder(
                                    id = 1L,
                                    dateTime = Date(baseTime + 5_000L),
                                    repetition = null,
                                )
                            ),
                    ),
                )
            )

        val scheduler = createScheduler(notesFlow, clock, stateStore, presenter)
        scheduler.start()
        runCurrent()

        assertThat(presenter.deliveries).isEmpty()
        assertThat(scheduler.scheduledReminders.value).hasSize(2)

        clock.currentMillis = baseTime + 5_000L
        advanceTimeBy(5_000L)
        runCurrent()

        assertThat(presenter.deliveries).hasSize(2)
        assertThat(presenter.deliveries[0].payload.title).isEqualTo("Standup")
        assertThat(presenter.deliveries[0].payload.body).isEqualTo("Share sprint status")
        assertThat(presenter.deliveries[1].payload.title).isEqualTo("Untitled list")
        assertThat(presenter.deliveries[1].payload.body).isEqualTo("☐ Buy milk\n☑ Paid bill")

        // Advance further: one-time reminders MUST NOT fire again
        clock.currentMillis = baseTime + 20_000L
        advanceTimeBy(15_000L)
        runCurrent()
        assertThat(presenter.deliveries).hasSize(2)

        scheduler.shutdownAsync()
    }

    @Test
    fun unavailableOsPresenter_fallsBackToInAppAlertsAndNavigatesOnActivate() = runTest {
        val baseTime = 1_700_000_000_000L
        val clock = FakeClock(baseTime)
        val presenter = RecordingPresenter(NotificationDeliveryResult.Unavailable("No daemon"))
        val notesFlow =
            MutableStateFlow(
                listOf(
                    noteWithReminders(
                        id = 9L,
                        title = "Fallback Alert",
                        reminders = listOf(Reminder(1L, Date(baseTime + 2_000L), null)),
                    )
                )
            )
        val scheduler = createScheduler(notesFlow, clock, presenter = presenter)
        val receivedTargets = mutableListOf<DesktopReminderNavigationTarget>()
        val navJob = launch { scheduler.navigationRequests.collect { receivedTargets.add(it) } }

        scheduler.start()
        runCurrent()

        clock.currentMillis = baseTime + 2_000L
        advanceTimeBy(2_000L)
        runCurrent()

        assertThat(scheduler.inAppAlerts.value).hasSize(1)
        val alert = scheduler.inAppAlerts.value.first()
        assertThat(alert.title).isEqualTo("Fallback Alert")

        scheduler.activateAlert(alert.id)
        runCurrent()

        assertThat(scheduler.inAppAlerts.value).isEmpty()
        assertThat(receivedTargets)
            .containsExactly(DesktopReminderNavigationTarget.OpenNote(9L, Type.NOTE))

        navJob.cancel()
        scheduler.shutdownAsync()
    }

    @Test
    fun repeatingReminders_fireConsecutivelyAcrossAllSupportedUnitsIncludingNthWeekdayMonthly() =
        runTest {
            val unitsAndSteps =
                listOf(
                    Triple(
                        Repetition(1, RepetitionTimeUnit.MINUTES),
                        epochMillis(2026, Calendar.MAY, 10, 9, 0),
                        epochMillis(2026, Calendar.MAY, 10, 9, 1),
                    ),
                    Triple(
                        Repetition(1, RepetitionTimeUnit.HOURS),
                        epochMillis(2026, Calendar.MAY, 10, 9, 0),
                        epochMillis(2026, Calendar.MAY, 10, 10, 0),
                    ),
                    Triple(
                        Repetition(1, RepetitionTimeUnit.DAYS),
                        epochMillis(2026, Calendar.MAY, 10, 9, 0),
                        epochMillis(2026, Calendar.MAY, 11, 9, 0),
                    ),
                    Triple(
                        Repetition(1, RepetitionTimeUnit.WEEKS),
                        epochMillis(2026, Calendar.MAY, 10, 9, 0),
                        epochMillis(2026, Calendar.MAY, 17, 9, 0),
                    ),
                    Triple(
                        Repetition(1, RepetitionTimeUnit.MONTHS),
                        epochMillis(2026, Calendar.MAY, 10, 9, 0),
                        epochMillis(2026, Calendar.JUNE, 10, 9, 0),
                    ),
                    // 2nd Monday of the month: May 2026 -> May 11; June 2026 -> June 8
                    Triple(
                        Repetition(
                            value = 1,
                            unit = RepetitionTimeUnit.MONTHS,
                            occurrence = 2,
                            dayOfWeek = Calendar.MONDAY,
                        ),
                        epochMillis(2026, Calendar.MAY, 11, 9, 0),
                        epochMillis(2026, Calendar.JUNE, 8, 9, 0),
                    ),
                    Triple(
                        Repetition(1, RepetitionTimeUnit.YEARS),
                        epochMillis(2026, Calendar.MAY, 10, 9, 0),
                        epochMillis(2027, Calendar.MAY, 10, 9, 0),
                    ),
                )

            for ((rep, firstOccurrence, expectedSecondOccurrence) in unitsAndSteps) {
                val clock = FakeClock(firstOccurrence - 1_000L)
                val presenter = RecordingPresenter()
                val notesFlow =
                    MutableStateFlow(
                        listOf(
                            noteWithReminders(
                                id = 1L,
                                title = "Rep ${rep.unit}",
                                reminders = listOf(Reminder(1L, Date(firstOccurrence), rep)),
                            )
                        )
                    )
                val scheduler = createScheduler(notesFlow, clock, presenter = presenter)
                scheduler.start()
                runCurrent()

                // First occurrence
                clock.currentMillis = firstOccurrence
                advanceTimeBy(1_000L)
                runCurrent()
                assertThat(presenter.deliveries).describedAs("First occurrence for $rep").hasSize(1)
                assertThat(scheduler.scheduledReminders.value.first().triggerAtMillis)
                    .describedAs("Next scheduled occurrence for $rep")
                    .isEqualTo(expectedSecondOccurrence)

                // Jump to second occurrence and wake
                clock.currentMillis = expectedSecondOccurrence
                scheduler.onAppForegrounded()
                runCurrent()
                assertThat(presenter.deliveries)
                    .describedAs("Second occurrence for $rep")
                    .hasSize(2)

                scheduler.shutdownAsync()
            }
        }

    @Test
    fun reactiveLifecycle_handlesEditDeleteArchiveRestoreAndSyncUpdatesImmediately() = runTest {
        val baseTime = 1_700_000_000_000L
        val clock = FakeClock(baseTime)
        val presenter = RecordingPresenter()
        val stateStore = InMemoryStateStore()
        val notesFlow =
            MutableStateFlow(
                listOf(
                    noteWithReminders(
                        id = 1L,
                        title = "Editable Note",
                        reminders = listOf(Reminder(1L, Date(baseTime + 5_000L), null)),
                    )
                )
            )
        val scheduler = createScheduler(notesFlow, clock, stateStore, presenter)
        scheduler.start()
        runCurrent()

        // 1. Edit reminder time forward to +10s
        notesFlow.value =
            listOf(
                noteWithReminders(
                    id = 1L,
                    title = "Editable Note",
                    reminders = listOf(Reminder(1L, Date(baseTime + 10_000L), null)),
                )
            )
        runCurrent()
        clock.currentMillis = baseTime + 5_000L
        advanceTimeBy(5_000L)
        runCurrent()
        assertThat(presenter.deliveries).isEmpty() // Old +5s cancelled

        // 2. Archive note (Room's getAllWithReminders drops non-NOTES rows)
        notesFlow.value = emptyList()
        runCurrent()
        clock.currentMillis = baseTime + 10_000L
        advanceTimeBy(5_000L)
        runCurrent()
        assertThat(presenter.deliveries).isEmpty() // Cancelled when archived/deleted
        assertThat(stateStore.state.deliveredOccurrences).isEmpty() // Pruned

        // 3. Restore note with upcoming reminder at +15s
        notesFlow.value =
            listOf(
                noteWithReminders(
                    id = 1L,
                    title = "Restored Note",
                    reminders = listOf(Reminder(1L, Date(baseTime + 15_000L), null)),
                )
            )
        runCurrent()
        assertThat(scheduler.scheduledReminders.value).hasSize(1)

        // 4. Incoming Cross-Device Sync adds Note 2 due at +15s too
        notesFlow.value =
            notesFlow.value +
                noteWithReminders(
                    id = 2L,
                    title = "Synced Note",
                    reminders = listOf(Reminder(1L, Date(baseTime + 15_000L), null)),
                )
        runCurrent()
        assertThat(scheduler.scheduledReminders.value).hasSize(2)

        clock.currentMillis = baseTime + 15_000L
        advanceTimeBy(5_000L)
        runCurrent()
        assertThat(presenter.deliveries.map { it.payload.title })
            .containsExactly("Restored Note", "Synced Note")

        // 5. Edit already-delivered reminder to a new future time +20s -> re-arms!
        notesFlow.value =
            listOf(
                noteWithReminders(
                    id = 1L,
                    title = "Restored Note",
                    reminders = listOf(Reminder(1L, Date(baseTime + 20_000L), null)),
                )
            )
        runCurrent()
        clock.currentMillis = baseTime + 20_000L
        advanceTimeBy(5_000L)
        runCurrent()
        assertThat(presenter.deliveries).hasSize(3)
        assertThat(presenter.deliveries.last().payload.title).isEqualTo("Restored Note")

        scheduler.shutdownAsync()
    }

    @Test
    fun firstLaunchBaseline_doesNotStormOldElapsedRemindersAndSchedulesUpcoming() = runTest {
        val now = 1_700_000_100_000L
        val clock = FakeClock(now)
        val presenter = RecordingPresenter()
        val stateStore = InMemoryStateStore() // lastSessionTimestampMillis == null (first launch)
        val notesFlow =
            MutableStateFlow(
                listOf(
                    noteWithReminders(
                        id = 1L,
                        title = "Old Historical Reminder",
                        reminders = listOf(Reminder(1L, Date(now - 86_400_000L), null)),
                    ),
                    noteWithReminders(
                        id = 2L,
                        title = "Upcoming Reminder",
                        reminders = listOf(Reminder(1L, Date(now + 4_000L), null)),
                    ),
                )
            )
        val scheduler = createScheduler(notesFlow, clock, stateStore, presenter)
        scheduler.start()
        runCurrent()

        assertThat(presenter.deliveries).isEmpty()
        assertThat(stateStore.state.lastSessionTimestampMillis).isEqualTo(now)
        assertThat(stateStore.state.deliveredOccurrences).containsKey("1:1")
        assertThat(scheduler.scheduledReminders.value).hasSize(1)

        clock.currentMillis = now + 4_000L
        advanceTimeBy(4_000L)
        runCurrent()
        assertThat(presenter.deliveries.map { it.payload.title })
            .containsExactly("Upcoming Reminder")

        scheduler.shutdownAsync()
    }

    @Test
    fun restartMissedCatchUp_firesOnceWithoutRepeatingAndCollapsesMissedRepeatingIntervals() =
        runTest {
            val closedAt = 1_700_000_000_000L
            val relaunchedAt = closedAt + 5 * 60_000L + 10_000L // 5 min 10 sec later
            val stateStore =
                InMemoryStateStore(
                    DesktopReminderDeliveryState(
                        lastSessionTimestampMillis = closedAt,
                        deliveredOccurrences = mapOf("3:1" to (closedAt - 60_000L)),
                    )
                )
            val notes =
                listOf(
                    // Missed one-time reminder while closed
                    noteWithReminders(
                        id = 1L,
                        title = "Missed One-Time",
                        reminders = listOf(Reminder(1L, Date(closedAt + 60_000L), null)),
                    ),
                    // Repeating every 1 minute (missed 5 intervals while closed -> max 1 catch-up)
                    noteWithReminders(
                        id = 2L,
                        title = "Missed Repeating",
                        reminders =
                            listOf(
                                Reminder(
                                    1L,
                                    Date(closedAt + 60_000L),
                                    Repetition(1, RepetitionTimeUnit.MINUTES),
                                )
                            ),
                    ),
                    // Already delivered before close -> MUST NOT fire again
                    noteWithReminders(
                        id = 3L,
                        title = "Already Delivered",
                        reminders = listOf(Reminder(1L, Date(closedAt - 60_000L), null)),
                    ),
                    // Future reminder -> scheduled, not fired yet
                    noteWithReminders(
                        id = 4L,
                        title = "Still Future",
                        reminders = listOf(Reminder(1L, Date(relaunchedAt + 60_000L), null)),
                    ),
                )

            // First relaunch
            val clock1 = FakeClock(relaunchedAt)
            val presenter1 = RecordingPresenter()
            val scheduler1 =
                createScheduler(MutableStateFlow(notes), clock1, stateStore, presenter1)
            scheduler1.start()
            runCurrent()

            assertThat(presenter1.deliveries.map { it.payload.title })
                .containsExactly("Missed One-Time", "Missed Repeating")
            assertThat(presenter1.deliveries).allSatisfy {
                assertThat(it.payload.isMissedCatchUp).isTrue()
            }
            // Repeating reminder advances straight to next future occurrence (+6 min from closedAt)
            val repeatingScheduled =
                scheduler1.scheduledReminders.value.first { it.key == ReminderKey(2L, 1L) }
            assertThat(repeatingScheduled.triggerAtMillis).isEqualTo(closedAt + 6 * 60_000L)

            scheduler1.shutdownAsync()

            // Second relaunch 5 seconds later: neither missed reminder should repeat!
            val clock2 = FakeClock(relaunchedAt + 5_000L)
            val presenter2 = RecordingPresenter()
            val scheduler2 =
                createScheduler(MutableStateFlow(notes), clock2, stateStore, presenter2)
            scheduler2.start()
            runCurrent()

            assertThat(presenter2.deliveries).isEmpty()
            scheduler2.shutdownAsync()
        }

    @Test
    fun restartMissedCatchUp_coalescesMoreThan3MissedRemindersIntoSingleSummary() = runTest {
        val closedAt = 1_700_000_000_000L
        val relaunchedAt = closedAt + 600_000L
        val stateStore =
            InMemoryStateStore(DesktopReminderDeliveryState(lastSessionTimestampMillis = closedAt))
        val notes =
            (1L..4L).map { id ->
                noteWithReminders(
                    id = id,
                    title = "Task $id",
                    reminders = listOf(Reminder(1L, Date(closedAt + id * 60_000L), null)),
                )
            }

        val presenter = RecordingPresenter()
        val scheduler =
            createScheduler(MutableStateFlow(notes), FakeClock(relaunchedAt), stateStore, presenter)
        scheduler.start()
        runCurrent()

        assertThat(presenter.deliveries).hasSize(1)
        val summary = presenter.deliveries.first().payload
        assertThat(summary.title).isEqualTo("Missed Reminders")
        assertThat(summary.body).isEqualTo("4 missed reminders (Task 1, Task 2, Task 3)")
        assertThat(summary.target).isEqualTo(DesktopReminderNavigationTarget.OpenRemindersOverview)

        scheduler.shutdownAsync()
    }

    @Test
    fun sleepWakeClockJump_detectedWithinSingleBoundedSlice() = runTest {
        val baseTime = 1_700_000_000_000L
        val clock = FakeClock(baseTime)
        val presenter = RecordingPresenter()
        val notesFlow =
            MutableStateFlow(
                listOf(
                    noteWithReminders(
                        id = 1L,
                        title = "Post-Sleep Reminder",
                        reminders = listOf(Reminder(1L, Date(baseTime + 3_600_000L), null)),
                    )
                )
            )
        val scheduler =
            createScheduler(notesFlow, clock, presenter = presenter, maxSleepSliceMs = 15_000L)
        scheduler.start()
        runCurrent()

        // Simulate laptop sleeping 2 hours while coroutine monotonic clock only advances 15s
        clock.currentMillis = baseTime + 7_200_000L
        advanceTimeBy(15_000L)
        runCurrent()

        assertThat(presenter.deliveries.map { it.payload.title })
            .containsExactly("Post-Sleep Reminder")

        scheduler.shutdownAsync()
        assertThat(presenter.shutdownCalled).isTrue()
    }

    @Test
    fun statusBarPinMethods_areSafeNoOpsAndExactAlarmsAllowed() = runTest {
        val scheduler =
            createScheduler(
                MutableStateFlow(emptyList()),
                FakeClock(1_000L),
            )
        val sampleNote = noteWithReminders(id = 1L, reminders = emptyList())

        assertThat(scheduler.canScheduleExactAlarms()).isTrue()
        scheduler.pinNoteToNotificationBar(sampleNote)
        scheduler.unpinNoteFromNotificationBar(sampleNote.id)
        assertThat(scheduler.inAppAlerts.value).isEmpty()
    }
}
