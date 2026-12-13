package com.philkes.notallyx.feature.editor

import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.toTxt

/**
 * Pure, platform-agnostic note & checklist transformation helpers shared across Android and Desktop
 * editors.
 */
object NoteEditorOperations {

    /**
     * Converts a text [BaseNote] ([Type.NOTE]) into a checklist ([Type.LIST]), splitting lines of
     * [BaseNote.body] into unchecked [ListItem] entries while preserving title, color, labels,
     * pinned state, reminders, folder, and all attachments.
     */
    fun convertNoteToList(note: BaseNote, now: Long = System.currentTimeMillis()): BaseNote {
        val normalizedBody = note.body.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalizedBody.split('\n').map { it.trimEnd() }.filter { it.isNotBlank() }

        val listItems = lines.mapIndexed { index, rawLine ->
            val isIndented = rawLine.startsWith("    ") || rawLine.startsWith("\t")
            val strippedIndent = rawLine.trimStart()
            val (checked, cleanedBody) =
                when {
                    strippedIndent.startsWith("- [x] ", ignoreCase = true) ->
                        true to strippedIndent.substring(6)
                    strippedIndent.startsWith("- [ ] ") -> false to strippedIndent.substring(6)
                    strippedIndent.startsWith("[x] ", ignoreCase = true) ->
                        true to strippedIndent.substring(4)
                    strippedIndent.startsWith("[ ] ") -> false to strippedIndent.substring(4)
                    else -> false to strippedIndent
                }
            ListItem(
                body = cleanedBody,
                checked = checked,
                isChild = isIndented && index > 0,
                order = index,
                children = mutableListOf(),
                id = index,
            )
        }

        return note.copy(
            type = Type.LIST,
            body = "",
            spans = emptyList(),
            items = listItems,
            modifiedTimestamp = now,
        )
    }

    /**
     * Converts a checklist [BaseNote] ([Type.LIST]) into a text note ([Type.NOTE]), formatting
     * items as Markdown checkboxes while preserving title, color, labels, pinned state, reminders,
     * folder, and all attachments.
     */
    fun convertListToNote(note: BaseNote, now: Long = System.currentTimeMillis()): BaseNote {
        val markdown =
            note.items.joinToString("\n") { item ->
                val prefix = if (item.isChild) "    " else ""
                val check = if (item.checked) "x" else " "
                "$prefix- [$check] ${item.body}"
            }
        return note.copy(
            type = Type.NOTE,
            body = markdown,
            spans = emptyList(),
            items = emptyList(),
            modifiedTimestamp = now,
        )
    }

    /**
     * Creates an independent duplicate of [note] ready for insertion (`id = 0L`) with fresh
     * creation/modification timestamps while retaining all content, formatting, color, labels,
     * reminders, and attachment references.
     */
    fun createDuplicate(note: BaseNote, now: Long = System.currentTimeMillis()): BaseNote =
        note.copy(
            id = 0L,
            timestamp = now,
            modifiedTimestamp = now,
            isPinnedToStatus = false,
        )

    /** Returns `(title, bodyText)` suitable for copying to the clipboard or system share target. */
    fun formatForShare(note: BaseNote): Pair<String, String> {
        val body =
            when (note.type) {
                Type.NOTE -> note.body
                Type.LIST -> note.toTxt(includeTitle = false)
            }
        return note.title to body
    }
}
