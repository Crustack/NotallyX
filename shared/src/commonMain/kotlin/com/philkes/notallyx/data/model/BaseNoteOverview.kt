package com.philkes.notallyx.data.model

import com.philkes.notallyx.core.database.Converters

/**
 * Lightweight overview projection of [BaseNote] returned by overview DAO queries.
 *
 * Keeps all 7 JSON columns as raw strings and truncates [bodyPreview] inside SQLite to
 * [OVERVIEW_BODY_PREVIEW_LIMIT] characters so scrolling/loading/re-querying 1,000+ notes does zero
 * eager JSON deserialization and avoids transferring multi-megabyte full note bodies across SQLite
 * cursor windows. Only cards actually composed on screen lazily decode their JSON preview via
 * [previewBaseNote].
 */
data class BaseNoteOverview(
    val id: Long,
    val type: Type,
    val folder: Folder,
    val color: ColorString,
    val title: String,
    val pinned: Boolean,
    val timestamp: Long,
    val modifiedTimestamp: Long,
    val labelsJson: String,
    val bodyPreview: String,
    val hasMoreBody: Boolean,
    val spansJson: String,
    val itemsJson: String,
    val imagesJson: String,
    val filesJson: String,
    val audiosJson: String,
    val remindersJson: String,
    val viewMode: NoteViewMode,
    val isPinnedToStatus: Boolean,
) : Item {

    val labels: List<String> by
        lazy(LazyThreadSafetyMode.PUBLICATION) { Converters.jsonToLabels(labelsJson) }

    /**
     * Lazily constructs a preview-only [BaseNote] for card rendering. Never persist or edit this
     * instance directly; always load the canonical full [BaseNote] by [id] from `BaseNoteDao.get`.
     */
    val previewBaseNote: BaseNote by
        lazy(LazyThreadSafetyMode.PUBLICATION) {
            val decodedSpans = Converters.jsonToSpans(spansJson)
            val safeSpans =
                if (!hasMoreBody || decodedSpans.isEmpty()) {
                    decodedSpans
                } else {
                    val limit = bodyPreview.length
                    decodedSpans.mapNotNull { span ->
                        if (span.start >= limit) {
                            null
                        } else {
                            val clampedEnd = span.end.coerceAtMost(limit)
                            if (clampedEnd > span.start) span.copy(end = clampedEnd) else null
                        }
                    }
                }
            BaseNote(
                id = id,
                type = type,
                folder = folder,
                color = color,
                title = title,
                pinned = pinned,
                timestamp = timestamp,
                modifiedTimestamp = modifiedTimestamp,
                labels = labels,
                body = bodyPreview,
                spans = safeSpans,
                items = Converters.jsonToItems(itemsJson),
                images = Converters.jsonToFiles(imagesJson),
                files = Converters.jsonToFiles(filesJson),
                audios = Converters.jsonToAudios(audiosJson),
                reminders = Converters.jsonToReminders(remindersJson),
                viewMode = viewMode,
                isPinnedToStatus = isPinnedToStatus,
            )
        }

    /**
     * Returns the canonical full [BaseNote] if this overview row was NOT truncated in SQLite
     * (`!hasMoreBody`), or `null` if the caller must load the full body from Room
     * (`BaseNoteDao.get`).
     */
    fun toCanonicalBaseNoteOrNull(): BaseNote? = if (!hasMoreBody) previewBaseNote else null

    companion object {
        /** Max body characters loaded in overview queries (~20+ lines of card preview). */
        const val OVERVIEW_BODY_PREVIEW_LIMIT = 1_200
    }
}
