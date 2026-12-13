package com.philkes.notallyx.feature.reminder

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.ui.components.SampleNotes
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.test.fakes.FakeDatabaseDriverFactory
import com.philkes.notallyx.test.fakes.FakePathProvider
import com.philkes.notallyx.test.fakes.FakePermissionChecker
import com.philkes.notallyx.test.fakes.FakeReminderScheduler
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoteRemindersViewModelTest {

    private lateinit var pathProvider: FakePathProvider
    private lateinit var preferences: NotallyXPreferences
    private lateinit var database: NotallyDatabase
    private lateinit var dbFlow: MutableStateFlow<NotallyDatabase?>
    private lateinit var reminderScheduler: FakeReminderScheduler
    private lateinit var permissionChecker: FakePermissionChecker
    private lateinit var viewModel: NoteRemindersViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        pathProvider = FakePathProvider()
        NotallyXPreferences.clearInstance()
        preferences = NotallyXPreferences.createPortable(pathProvider)

        NotallyDatabase.clearInstance()
        database =
            NotallyDatabase.createDatabase(
                driverFactory = FakeDatabaseDriverFactory(pathProvider),
                inMemory = true,
            )
        dbFlow = MutableStateFlow(database)
        reminderScheduler = FakeReminderScheduler()
        permissionChecker = FakePermissionChecker()

        viewModel =
            NoteRemindersViewModel(
                preferences = preferences,
                databaseStateFlow = dbFlow,
                pathProvider = pathProvider,
                reminderScheduler = reminderScheduler,
                permissionChecker = permissionChecker,
            )
    }

    @After
    fun tearDown() {
        database.close()
        NotallyDatabase.clearInstance()
        NotallyXPreferences.clearInstance()
        pathProvider.rootDirectory.deleteRecursively()
        Dispatchers.resetMain()
    }

    private suspend fun <T> Flow<T>.awaitFirst(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    @Test
    fun init_withExistingReminders_loadsReminders() = runTest {
        val reminder1 = Reminder(1L, Date(), null)
        val reminder2 = Reminder(2L, Date(), Repetition(1, RepetitionTimeUnit.DAYS))
        val note =
            SampleNotes.RICH_TEXT_NOTE.copy(
                id = 100L,
                reminders = listOf(reminder1, reminder2),
            )
        database.getBaseNoteDao().insert(note)

        viewModel.onAction(NoteRemindersAction.Init(100L))
        val state = viewModel.uiState.awaitFirst { !it.isLoading && it.reminders.size == 2 }

        assertThat(state.reminders).hasSize(2)
        assertThat(state.reminders[0].id).isEqualTo(1L)
        assertThat(state.reminders[1].id).isEqualTo(2L)
        assertThat(state.isLoading).isFalse()
    }

    @Test
    fun datePicker_transitionsToTimePicker_andBack() = runTest {
        viewModel.onAction(NoteRemindersAction.CheckPermissionsResult(hasPermission = true))
        val datePickerState =
            viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.DatePicker }
        assertThat(datePickerState.activeDialog)
            .isInstanceOf(NoteRemindersDialogState.DatePicker::class.java)

        viewModel.onAction(NoteRemindersAction.DateSelected(2026, 9, 31))
        val timePickerState =
            viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.TimePicker }
        assertThat(timePickerState.activeDialog)
            .isInstanceOf(NoteRemindersDialogState.TimePicker::class.java)

        viewModel.onAction(NoteRemindersAction.TimePickerBack)
        val backState =
            viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.DatePicker }
        assertThat(backState.activeDialog)
            .isInstanceOf(NoteRemindersDialogState.DatePicker::class.java)
    }

    @Test
    fun timeSelected_transitionsToRepetitionDialog() = runTest {
        viewModel.onAction(NoteRemindersAction.CheckPermissionsResult(hasPermission = true))
        viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.DatePicker }

        viewModel.onAction(NoteRemindersAction.DateSelected(2026, 9, 31))
        viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.TimePicker }

        viewModel.onAction(NoteRemindersAction.TimeSelected(14, 30))
        val repetitionState =
            viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.Repetition }
        assertThat(repetitionState.activeDialog)
            .isInstanceOf(NoteRemindersDialogState.Repetition::class.java)
    }

    @Test
    fun repetitionOptionSelected_savesReminderAndDismissesDialog() = runTest {
        val note = SampleNotes.RICH_TEXT_NOTE.copy(id = 200L, reminders = emptyList())
        database.getBaseNoteDao().insert(note)

        viewModel.onAction(NoteRemindersAction.Init(200L))
        viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.DatePicker }

        viewModel.onAction(NoteRemindersAction.DateSelected(2026, 9, 31))
        viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.TimePicker }

        viewModel.onAction(NoteRemindersAction.TimeSelected(10, 0))
        viewModel.uiState.awaitFirst { it.activeDialog is NoteRemindersDialogState.Repetition }

        viewModel.onAction(NoteRemindersAction.RepetitionOptionSelected(RepetitionOption.DAILY))
        val savedState =
            viewModel.uiState.awaitFirst { it.activeDialog == null && it.reminders.isNotEmpty() }
        database.getBaseNoteDao().getAllWithReminders().awaitFirst { notes ->
            notes.any { it.id == 200L && it.reminders.isNotEmpty() }
        }
        val scheduled = reminderScheduler.scheduledRemindersFlow.awaitFirst { it.isNotEmpty() }

        assertThat(savedState.reminders).hasSize(1)
        assertThat(savedState.reminders[0].repetition?.unit).isEqualTo(RepetitionTimeUnit.DAYS)
        assertThat(scheduled).hasSize(1)
    }

    @Test
    fun requestDeleteReminder_andConfirm_deletesReminder() = runTest {
        val reminder = Reminder(1L, Date(), null)
        val note =
            SampleNotes.RICH_TEXT_NOTE.copy(
                id = 300L,
                reminders = listOf(reminder),
            )
        database.getBaseNoteDao().insert(note)

        viewModel.onAction(NoteRemindersAction.Init(300L))
        viewModel.uiState.awaitFirst { it.reminders.isNotEmpty() }

        viewModel.onAction(NoteRemindersAction.RequestDeleteReminder(reminder))
        val confirmState =
            viewModel.uiState.awaitFirst {
                it.activeDialog is NoteRemindersDialogState.ConfirmDelete
            }
        assertThat(confirmState.activeDialog)
            .isInstanceOf(NoteRemindersDialogState.ConfirmDelete::class.java)

        viewModel.onAction(NoteRemindersAction.ConfirmDeleteReminder(reminder))
        val deletedState =
            viewModel.uiState.awaitFirst { it.activeDialog == null && it.reminders.isEmpty() }
        database.getBaseNoteDao().getAllWithReminders().awaitFirst { notes ->
            notes.none { it.id == 300L }
        }

        assertThat(deletedState.reminders).isEmpty()
        assertThat(database.getBaseNoteDao().get(300L)?.reminders).isEmpty()
        assertThat(reminderScheduler.cancelledReminders).containsExactly(300L to 1L)
    }
}
