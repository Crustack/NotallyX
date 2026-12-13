package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.Type

/**
 * Pure formatter and sanitizer for Desktop reminder notifications.
 *
 * Guarantees length bounds, control-character removal, localized untitled fallbacks, checklist
 * preview prioritization, and missed-reminder summary coalescing.
 */
object DesktopNotificationFormatter {

    const val MAX_TITLE_LENGTH = 100
    const val MAX_BODY_LENGTH = 240
    const val MAX_CHECKLIST_ITEMS = 4
    const val MISSED_COALESCE_THRESHOLD = 3
    private const val MAX_SUMMARY_PREVIEW_TITLES = 3
    private const val ELLIPSIS = "…"

    fun formatNoteReminder(
        note: BaseNote,
        reminderId: Long,
        triggerAtMillis: Long,
        strings: DesktopNotificationStrings,
        isMissedCatchUp: Boolean = false,
    ): DesktopNotificationPayload {
        val title = formatTitle(note.title, note.type, strings)
        val body =
            when (note.type) {
                Type.LIST -> formatChecklistBody(note.items)
                Type.NOTE -> formatTextBody(note.body)
            }
        return DesktopNotificationPayload(
            notificationId = "note:${note.id}:reminder:$reminderId:$triggerAtMillis",
            title = title,
            body = body,
            target =
                DesktopReminderNavigationTarget.OpenNote(noteId = note.id, noteType = note.type),
            isMissedCatchUp = isMissedCatchUp,
        )
    }

    fun formatMissedReminders(
        missedPayloads: List<DesktopNotificationPayload>,
        nowMillis: Long,
        strings: DesktopNotificationStrings,
    ): List<DesktopNotificationPayload> {
        if (missedPayloads.isEmpty()) return emptyList()
        if (missedPayloads.size <= MISSED_COALESCE_THRESHOLD) {
            return missedPayloads.map { it.copy(isMissedCatchUp = true) }
        }
        val previewTitles =
            missedPayloads
                .map { it.title }
                .distinct()
                .take(MAX_SUMMARY_PREVIEW_TITLES)
                .joinToString(", ")
        val summaryBody =
            truncate(
                sanitizeMultiline(
                    strings.missedRemindersSummaryFormat(missedPayloads.size, previewTitles)
                ),
                MAX_BODY_LENGTH,
            )
        return listOf(
            DesktopNotificationPayload(
                notificationId = "missed-summary:$nowMillis",
                title =
                    truncate(sanitizeSingleLine(strings.missedRemindersTitle), MAX_TITLE_LENGTH),
                body = summaryBody,
                target = DesktopReminderNavigationTarget.OpenRemindersOverview,
                isMissedCatchUp = true,
            )
        )
    }

    internal fun formatTitle(
        rawTitle: String,
        noteType: Type,
        strings: DesktopNotificationStrings,
    ): String {
        val cleaned = sanitizeSingleLine(rawTitle)
        val effective = cleaned.ifEmpty {
            when (noteType) {
                Type.LIST -> sanitizeSingleLine(strings.untitledListTitle)
                Type.NOTE -> sanitizeSingleLine(strings.untitledNoteTitle)
            }
        }
        return truncate(effective, MAX_TITLE_LENGTH)
    }

    internal fun formatTextBody(rawBody: String): String {
        val cleaned = sanitizeMultiline(rawBody)
        return truncate(cleaned, MAX_BODY_LENGTH)
    }

    internal fun formatChecklistBody(items: List<ListItem>): String {
        if (items.isEmpty()) return ""
        val nonBlankItems = items.mapNotNull { item ->
            val text = sanitizeSingleLine(item.body)
            if (text.isEmpty()) null else item.checked to text
        }
        if (nonBlankItems.isEmpty()) return ""
        val prioritized = nonBlankItems.filter { !it.first } + nonBlankItems.filter { it.first }
        val formatted =
            prioritized.take(MAX_CHECKLIST_ITEMS).joinToString("\n") { (checked, text) ->
                val prefix = if (checked) "☑ " else "☐ "
                prefix + text
            }
        return truncate(formatted, MAX_BODY_LENGTH)
    }

    internal fun sanitizeSingleLine(input: String): String {
        if (input.isEmpty()) return ""
        val stripped = stripControlCharacters(input, allowNewlines = false)
        return stripped.replace(WHITESPACE_REGEX, " ").trim()
    }

    internal fun sanitizeMultiline(input: String): String {
        if (input.isEmpty()) return ""
        val normalizedNewlines = input.replace("\r\n", "\n").replace('\r', '\n')
        val stripped = stripControlCharacters(normalizedNewlines, allowNewlines = true)
        return stripped
            .split('\n')
            .map { line -> line.replace(HORIZONTAL_WHITESPACE_REGEX, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    internal fun truncate(text: String, maxLength: Int): String {
        if (maxLength <= 0) return ""
        if (text.length <= maxLength) return text
        if (maxLength == 1) return ELLIPSIS
        return text.take(maxLength - 1).trimEnd() + ELLIPSIS
    }

    private fun stripControlCharacters(input: String, allowNewlines: Boolean): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val code = ch.code
            when {
                ch == '\n' -> sb.append(if (allowNewlines) '\n' else ' ')
                ch == '\t' -> sb.append(' ')
                code in 0x00..0x1F || code == 0x7F -> {
                    // Drop NUL and ASCII control characters
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val HORIZONTAL_WHITESPACE_REGEX = Regex("[ \\t\\x0B\\f]+")
}
