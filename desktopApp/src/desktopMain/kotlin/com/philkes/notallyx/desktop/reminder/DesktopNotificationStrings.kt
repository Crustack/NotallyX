package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.Res
import com.philkes.notallyx.open_note
import com.philkes.notallyx.reminder_missed_summary
import com.philkes.notallyx.reminder_missed_title
import com.philkes.notallyx.reminder_notification_untitled_list
import com.philkes.notallyx.reminder_notification_untitled_note
import org.jetbrains.compose.resources.getString

/** Localized user-visible labels used for Desktop reminder notifications and fallbacks. */
data class DesktopNotificationStrings(
    val untitledNoteTitle: String,
    val untitledListTitle: String,
    val openNoteActionLabel: String,
    val missedRemindersTitle: String,
    val missedRemindersSummaryFormat: (count: Int, previewTitles: String) -> String,
)

/** Loads localized [DesktopNotificationStrings] on demand. */
fun interface DesktopNotificationStringsProvider {
    suspend fun load(): DesktopNotificationStrings
}

/** Resolves localized labels from Compose Multiplatform string resources. */
class ComposeDesktopNotificationStringsProvider : DesktopNotificationStringsProvider {
    override suspend fun load(): DesktopNotificationStrings {
        val untitledNote = getString(Res.string.reminder_notification_untitled_note)
        val untitledList = getString(Res.string.reminder_notification_untitled_list)
        val openNote = getString(Res.string.open_note)
        val missedTitle = getString(Res.string.reminder_missed_title)
        val summaryTemplate = getString(Res.string.reminder_missed_summary, 0, "__PREVIEW__")
        return DesktopNotificationStrings(
            untitledNoteTitle = untitledNote,
            untitledListTitle = untitledList,
            openNoteActionLabel = openNote,
            missedRemindersTitle = missedTitle,
            missedRemindersSummaryFormat = { count, previewTitles ->
                // Re-format safely using localized resource template
                if (summaryTemplate.contains("__PREVIEW__")) {
                    summaryTemplate
                        .replaceFirst("0", count.toString())
                        .replace("__PREVIEW__", previewTitles)
                } else {
                    "$count ($previewTitles)"
                }
            },
        )
    }
}
