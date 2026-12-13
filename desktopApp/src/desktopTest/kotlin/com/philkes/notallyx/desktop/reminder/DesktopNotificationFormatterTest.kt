package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.Type
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class DesktopNotificationFormatterTest {

    private val strings =
        DesktopNotificationStrings(
            untitledNoteTitle = "Untitled note",
            untitledListTitle = "Untitled list",
            openNoteActionLabel = "Open Note",
            missedRemindersTitle = "Missed Reminders",
            missedRemindersSummaryFormat = { count, titles -> "$count missed reminders ($titles)" },
        )

    private fun sampleNote(
        id: Long = 42L,
        type: Type = Type.NOTE,
        title: String = "Dentist Appointment",
        body: String = "Bring insurance card",
        items: List<ListItem> = emptyList(),
    ): BaseNote =
        BaseNote(
            id = id,
            type = type,
            folder = Folder.NOTES,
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
            reminders = emptyList(),
            viewMode = com.philkes.notallyx.data.model.NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun formatNoteReminder_formatsTextNoteCleanly() {
        val payload =
            DesktopNotificationFormatter.formatNoteReminder(
                note = sampleNote(),
                reminderId = 7L,
                triggerAtMillis = 123_456L,
                strings = strings,
            )

        assertThat(payload.notificationId).isEqualTo("note:42:reminder:7:123456")
        assertThat(payload.title).isEqualTo("Dentist Appointment")
        assertThat(payload.body).isEqualTo("Bring insurance card")
        assertThat(payload.target)
            .isEqualTo(DesktopReminderNavigationTarget.OpenNote(noteId = 42L, noteType = Type.NOTE))
        assertThat(payload.isMissedCatchUp).isFalse()
    }

    @Test
    fun formatNoteReminder_usesLocalizedUntitledFallbackForBlankTitles() {
        val notePayload =
            DesktopNotificationFormatter.formatNoteReminder(
                note = sampleNote(type = Type.NOTE, title = "   \n\t  "),
                reminderId = 1L,
                triggerAtMillis = 100L,
                strings = strings,
            )
        val listPayload =
            DesktopNotificationFormatter.formatNoteReminder(
                note = sampleNote(type = Type.LIST, title = ""),
                reminderId = 2L,
                triggerAtMillis = 200L,
                strings = strings,
            )

        assertThat(notePayload.title).isEqualTo("Untitled note")
        assertThat(listPayload.title).isEqualTo("Untitled list")
    }

    @Test
    fun formatNoteReminder_stripsControlCharactersAndNormalizesNewlines() {
        val trickyTitle = "Hello\u0000\u0007\nWorld\t\"$(rm -rf /)\"  `echo hi`"
        val trickyBody = "Line 1\u0000\u001B[31m\r\n\r\n   Line 2\t\twith tabs  \u007F"

        val payload =
            DesktopNotificationFormatter.formatNoteReminder(
                note = sampleNote(title = trickyTitle, body = trickyBody),
                reminderId = 1L,
                triggerAtMillis = 100L,
                strings = strings,
            )

        assertThat(payload.title).doesNotContain("\u0000", "\u0007", "\n")
        assertThat(payload.title).isEqualTo("Hello World \"$(rm -rf /)\" `echo hi`")
        assertThat(payload.body).doesNotContain("\u0000", "\u001B", "\u007F", "\r")
        assertThat(payload.body).isEqualTo("Line 1[31m\nLine 2 with tabs")
    }

    @Test
    fun formatNoteReminder_truncatesLongTitleAt100AndBodyAt240Chars() {
        val longTitle = "A".repeat(150)
        val longBody = "B".repeat(300)

        val payload =
            DesktopNotificationFormatter.formatNoteReminder(
                note = sampleNote(title = longTitle, body = longBody),
                reminderId = 1L,
                triggerAtMillis = 100L,
                strings = strings,
            )

        assertThat(payload.title).hasSize(DesktopNotificationFormatter.MAX_TITLE_LENGTH)
        assertThat(payload.title).endsWith("…")
        assertThat(payload.body).hasSize(DesktopNotificationFormatter.MAX_BODY_LENGTH)
        assertThat(payload.body).endsWith("…")
    }

    @Test
    fun formatNoteReminder_formatsChecklistWithUncheckedPrioritizedMax4Items() {
        val items =
            listOf(
                ListItem(
                    body = "Done 1",
                    checked = true,
                    isChild = false,
                    order = 0,
                    children = mutableListOf(),
                ),
                ListItem(
                    body = "Buy milk",
                    checked = false,
                    isChild = false,
                    order = 1,
                    children = mutableListOf(),
                ),
                ListItem(
                    body = "   ",
                    checked = false,
                    isChild = false,
                    order = 2,
                    children = mutableListOf(),
                ),
                ListItem(
                    body = "Call dentist",
                    checked = false,
                    isChild = false,
                    order = 3,
                    children = mutableListOf(),
                ),
                ListItem(
                    body = "Pay rent",
                    checked = false,
                    isChild = false,
                    order = 4,
                    children = mutableListOf(),
                ),
                ListItem(
                    body = "Done 2",
                    checked = true,
                    isChild = false,
                    order = 5,
                    children = mutableListOf(),
                ),
            )

        val payload =
            DesktopNotificationFormatter.formatNoteReminder(
                note = sampleNote(type = Type.LIST, title = "Errands", items = items),
                reminderId = 3L,
                triggerAtMillis = 300L,
                strings = strings,
            )

        assertThat(payload.body).isEqualTo("☐ Buy milk\n☐ Call dentist\n☐ Pay rent\n☑ Done 1")
    }

    @Test
    fun formatMissedReminders_keepsUpTo3IndividualAndCoalescesMoreThan3() {
        val threePayloads =
            (1L..3L).map { idx ->
                DesktopNotificationFormatter.formatNoteReminder(
                    note = sampleNote(id = idx, title = "Note $idx"),
                    reminderId = idx,
                    triggerAtMillis = idx * 1000L,
                    strings = strings,
                )
            }
        val kept = DesktopNotificationFormatter.formatMissedReminders(threePayloads, 9999L, strings)
        assertThat(kept).hasSize(3)
        assertThat(kept).allSatisfy { assertThat(it.isMissedCatchUp).isTrue() }

        val fourPayloads =
            threePayloads +
                DesktopNotificationFormatter.formatNoteReminder(
                    note = sampleNote(id = 4L, title = "Note 4"),
                    reminderId = 4L,
                    triggerAtMillis = 4000L,
                    strings = strings,
                )
        val coalesced =
            DesktopNotificationFormatter.formatMissedReminders(fourPayloads, 9999L, strings)
        assertThat(coalesced).hasSize(1)
        assertThat(coalesced.first().notificationId).isEqualTo("missed-summary:9999")
        assertThat(coalesced.first().title).isEqualTo("Missed Reminders")
        assertThat(coalesced.first().body).isEqualTo("4 missed reminders (Note 1, Note 2, Note 3)")
        assertThat(coalesced.first().target)
            .isEqualTo(DesktopReminderNavigationTarget.OpenRemindersOverview)
        assertThat(coalesced.first().isMissedCatchUp).isTrue()
    }
}
