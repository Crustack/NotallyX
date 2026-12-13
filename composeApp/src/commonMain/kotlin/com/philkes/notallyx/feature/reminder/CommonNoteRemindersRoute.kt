package com.philkes.notallyx.feature.reminder

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CommonNoteRemindersRoute(
    noteId: Long,
    noteDao: BaseNoteDao,
    dateFormat: DateFormat,
    timeFormat: TimeFormat,
    onRemindersUpdated: (Long) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val reminders = remember(noteId) { mutableStateListOf<Reminder>() }
    var activeDialog by remember(noteId) { mutableStateOf<NoteRemindersDialogState?>(null) }

    LaunchedEffect(noteId) {
        if (noteId > 0L) {
            val note = withContext(Dispatchers.IO) { noteDao.get(noteId) }
            reminders.clear()
            if (note != null) {
                reminders.addAll(note.reminders.sortedBy { it.dateTime.time })
            }
        }
    }

    fun persistReminders(updatedList: List<Reminder>) {
        val sorted = updatedList.sortedBy { it.dateTime.time }
        reminders.clear()
        reminders.addAll(sorted)
        scope.launch {
            withContext(Dispatchers.IO) { noteDao.updateReminders(noteId, sorted) }
            onRemindersUpdated(noteId)
        }
    }

    fun saveReminder(existing: Reminder?, dateTime: Date, repetition: Repetition?) {
        val updated = reminders.toMutableList()
        if (existing != null) {
            val idx = updated.indexOfFirst { it.id == existing.id }
            val replacement = existing.copy(dateTime = dateTime, repetition = repetition)
            if (idx >= 0) updated[idx] = replacement else updated.add(replacement)
        } else {
            val nextId = (updated.maxOfOrNull { it.id } ?: 0L) + 1L
            updated.add(Reminder(id = nextId, dateTime = dateTime, repetition = repetition))
        }
        persistReminders(updated)
    }

    fun toInitialRepetitionOption(repetition: Repetition?): RepetitionOption =
        when {
            repetition == null -> RepetitionOption.NONE
            repetition.value == 1 && repetition.unit == RepetitionTimeUnit.DAYS ->
                RepetitionOption.DAILY
            repetition.value == 1 && repetition.unit == RepetitionTimeUnit.WEEKS ->
                RepetitionOption.WEEKLY
            repetition.value == 1 && repetition.unit == RepetitionTimeUnit.MONTHS ->
                RepetitionOption.MONTHLY
            repetition.value == 1 && repetition.unit == RepetitionTimeUnit.YEARS ->
                RepetitionOption.YEARLY
            else -> RepetitionOption.CUSTOM
        }

    fun TimeUnit.toRepetitionTimeUnit(): RepetitionTimeUnit =
        when (this) {
            TimeUnit.MINUTES -> RepetitionTimeUnit.MINUTES
            TimeUnit.HOURS -> RepetitionTimeUnit.HOURS
            TimeUnit.DAYS -> RepetitionTimeUnit.DAYS
            TimeUnit.WEEKS -> RepetitionTimeUnit.WEEKS
            TimeUnit.MONTHS -> RepetitionTimeUnit.MONTHS
            TimeUnit.YEARS -> RepetitionTimeUnit.YEARS
        }

    fun RepetitionTimeUnit.toDialogTimeUnit(): TimeUnit =
        when (this) {
            RepetitionTimeUnit.MINUTES -> TimeUnit.MINUTES
            RepetitionTimeUnit.HOURS -> TimeUnit.HOURS
            RepetitionTimeUnit.DAYS -> TimeUnit.DAYS
            RepetitionTimeUnit.WEEKS -> TimeUnit.WEEKS
            RepetitionTimeUnit.MONTHS -> TimeUnit.MONTHS
            RepetitionTimeUnit.YEARS -> TimeUnit.YEARS
        }

    val state =
        NoteRemindersUiState(
            reminders = reminders.toList(),
            dateFormat = dateFormat,
            timeFormat = timeFormat,
            activeDialog = activeDialog,
        )

    NoteRemindersScreen(
        state = state,
        onAction = { action ->
            when (action) {
                is NoteRemindersAction.AddReminderClicked -> {
                    val cal =
                        Calendar.getInstance().apply {
                            add(Calendar.HOUR_OF_DAY, 1)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                    activeDialog =
                        NoteRemindersDialogState.DatePicker(
                            reminder = null,
                            calendar = cal,
                            initialDateMillis = cal.timeInMillis,
                        )
                }
                is NoteRemindersAction.EditReminderClicked -> {
                    val cal = Calendar.getInstance().apply { time = action.reminder.dateTime }
                    activeDialog =
                        NoteRemindersDialogState.DatePicker(
                            reminder = action.reminder,
                            calendar = cal,
                            initialDateMillis = cal.timeInMillis,
                        )
                }
                is NoteRemindersAction.DateSelected -> {
                    val cal =
                        (action.calendar?.clone() as? Calendar ?: Calendar.getInstance()).apply {
                            set(Calendar.YEAR, action.year)
                            set(Calendar.MONTH, action.month)
                            set(Calendar.DAY_OF_MONTH, action.day)
                        }
                    activeDialog =
                        NoteRemindersDialogState.TimePicker(
                            reminder = action.reminder,
                            calendar = cal,
                        )
                }
                is NoteRemindersAction.TimePickerBack -> {
                    val current = activeDialog as? NoteRemindersDialogState.TimePicker
                    if (current != null) {
                        activeDialog =
                            NoteRemindersDialogState.DatePicker(
                                reminder = current.reminder,
                                calendar = current.calendar,
                                initialDateMillis = current.calendar.timeInMillis,
                            )
                    } else {
                        activeDialog = null
                    }
                }
                is NoteRemindersAction.TimeSelected -> {
                    val cal =
                        (action.calendar?.clone() as? Calendar ?: Calendar.getInstance()).apply {
                            set(Calendar.HOUR_OF_DAY, action.hour)
                            set(Calendar.MINUTE, action.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                    activeDialog =
                        NoteRemindersDialogState.Repetition(
                            reminder = action.reminder,
                            calendar = cal,
                            initialOption = toInitialRepetitionOption(action.reminder?.repetition),
                        )
                }
                is NoteRemindersAction.RepetitionOptionSelected -> {
                    val cal = action.calendar ?: Calendar.getInstance()
                    when (action.option) {
                        RepetitionOption.NONE -> {
                            activeDialog = null
                            saveReminder(action.reminder, cal.time, null)
                        }
                        RepetitionOption.DAILY -> {
                            activeDialog = null
                            saveReminder(
                                action.reminder,
                                cal.time,
                                Repetition(1, RepetitionTimeUnit.DAYS),
                            )
                        }
                        RepetitionOption.WEEKLY -> {
                            activeDialog = null
                            saveReminder(
                                action.reminder,
                                cal.time,
                                Repetition(1, RepetitionTimeUnit.WEEKS),
                            )
                        }
                        RepetitionOption.MONTHLY -> {
                            activeDialog = null
                            saveReminder(
                                action.reminder,
                                cal.time,
                                Repetition(1, RepetitionTimeUnit.MONTHS),
                            )
                        }
                        RepetitionOption.YEARLY -> {
                            activeDialog = null
                            saveReminder(
                                action.reminder,
                                cal.time,
                                Repetition(1, RepetitionTimeUnit.YEARS),
                            )
                        }
                        RepetitionOption.CUSTOM -> {
                            val existingRep = action.reminder?.repetition
                            activeDialog =
                                NoteRemindersDialogState.CustomRepetition(
                                    reminder = action.reminder,
                                    calendar = cal,
                                    initialValue = (existingRep?.value ?: 1).toString(),
                                    initialUnit =
                                        existingRep?.unit?.toDialogTimeUnit() ?: TimeUnit.DAYS,
                                )
                        }
                    }
                }
                is NoteRemindersAction.CustomRepetitionSelected -> {
                    val cal = action.calendar ?: Calendar.getInstance()
                    activeDialog = null
                    saveReminder(
                        action.reminder,
                        cal.time,
                        Repetition(
                            value = action.value.coerceAtLeast(1),
                            unit = action.timeUnit.toRepetitionTimeUnit(),
                        ),
                    )
                }
                is NoteRemindersAction.MonthlyAdvancedSelected -> {
                    val cal = action.calendar ?: Calendar.getInstance()
                    activeDialog = null
                    saveReminder(
                        action.reminder,
                        cal.time,
                        Repetition(
                            value = 1,
                            unit = RepetitionTimeUnit.MONTHS,
                            occurrence = action.which,
                            dayOfWeek = action.dayOfWeek,
                        ),
                    )
                }
                is NoteRemindersAction.RequestDeleteReminder -> {
                    activeDialog =
                        NoteRemindersDialogState.ConfirmDelete(
                            reminder = action.reminder,
                            formattedDateTime = "",
                            repetitionText = "",
                        )
                }
                is NoteRemindersAction.ConfirmDeleteReminder -> {
                    val target =
                        action.reminder
                            ?: (activeDialog as? NoteRemindersDialogState.ConfirmDelete)?.reminder
                    activeDialog = null
                    if (target != null) {
                        persistReminders(reminders.filterNot { it.id == target.id })
                    }
                }
                is NoteRemindersAction.DismissDialog -> {
                    activeDialog = null
                }
                else -> {}
            }
        },
        onBackClick = onBackClick,
        onHelpClick = onOpenUrl?.let { open -> { open(DocsLinks.reminders) } },
        modifier = modifier,
    )
}
