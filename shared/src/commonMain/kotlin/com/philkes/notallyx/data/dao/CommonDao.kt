package com.philkes.notallyx.data.dao

import androidx.room3.Dao
import androidx.room3.Transaction
import com.philkes.notallyx.core.common.NoteSplitUtils
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.LabelsInBaseNote
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.createNoteUrl
import com.philkes.notallyx.data.model.extensions.getNoteIdFromUrl
import com.philkes.notallyx.data.model.extensions.getNoteTypeFromUrl
import com.philkes.notallyx.data.model.extensions.isNoteUrl
import com.philkes.notallyx.data.model.extensions.toText
import com.philkes.notallyx.feature.migration.imports.ImportResult

@Dao
abstract class CommonDao(private val database: NotallyDatabase) {

    @Transaction
    open suspend fun deleteLabel(value: String) {
        val labelsInBaseNotes =
            database.getBaseNoteDao().getListByLabel(value).map { baseNote ->
                val labels = ArrayList(baseNote.labels)
                labels.remove(value)
                LabelsInBaseNote(baseNote.id, labels)
            }
        database.getBaseNoteDao().update(labelsInBaseNotes)
        database.getLabelDao().delete(value)
    }

    @Transaction
    open suspend fun updateLabel(oldValue: String, newValue: String) {
        val labelsInBaseNotes =
            database.getBaseNoteDao().getListByLabel(oldValue).map { baseNote ->
                val labels = ArrayList(baseNote.labels)
                labels.remove(oldValue)
                labels.add(newValue)
                LabelsInBaseNote(baseNote.id, labels)
            }
        database.getBaseNoteDao().update(labelsInBaseNotes)
        database.getLabelDao().update(oldValue, newValue)
    }

    @Transaction
    open suspend fun importBackup(
        baseNotes: List<BaseNote>,
        labels: List<Label>,
        readCorrupted: Int,
        checkDuplicates: Boolean,
    ): ImportResult {
        val dao = database.getBaseNoteDao()
        // Insert notes, splitting oversized text notes instead of truncating
        var insertedCount = 0
        var duplicates = 0
        baseNotes.forEach { note ->
            // Skip duplicates: same title and same content
            val duplicateId = if (checkDuplicates) findDuplicateId(note) else null
            if (duplicateId == null) {
                if (note.type == Type.NOTE && note.body.length > MAX_BODY_CHAR_LENGTH) {
                    NoteSplitUtils.splitAndInsertForImport(note, dao)
                } else {
                    dao.insert(note.copy(id = 0))
                }
                insertedCount++
            } else {
                duplicates++
            }
        }
        val labelDao = database.getLabelDao()
        val maxOrder = labelDao.getMaxOrder() ?: -1
        val sortedLabels = labels.distinctBy { it.value }.sortedBy { it.value }
        labelDao.insert(
            sortedLabels.mapIndexed { index, label ->
                Label(label.value, maxOrder + sortedLabels.size - index)
            }
        )
        return ImportResult(
            inserted = insertedCount,
            duplicates = duplicates,
            corruptedNotes = readCorrupted,
        )
    }

    /**
     * Import backup with remapping of note links inside spans. Uses a single bulk insert to obtain
     * new IDs, builds an oldId->newId mapping based on [originalIds] order, then rewrites any
     * note:// links in spans to reference the newly created IDs.
     */
    @Transaction
    open suspend fun importBackup(
        baseNotes: List<BaseNote>,
        originalIds: List<Long>,
        labels: List<Label>,
        readCorrupted: Int,
        checkDuplicates: Boolean,
    ): ImportResult {
        val baseNoteDao = database.getBaseNoteDao()

        // 1) Insert notes with splitting; build mapping from original id -> first-part new id
        val idMap = HashMap<Long, Long>(originalIds.size)
        // Keep all inserted note ids with their spans for remapping pass
        val insertedParts = ArrayList<Pair<Long, List<SpanRepresentation>>>()
        var corrupted = readCorrupted
        var insertedCount = 0
        var duplicates = 0
        for (i in baseNotes.indices) {
            val original = baseNotes[i]
            val duplicateId = if (checkDuplicates) findDuplicateId(original) else null
            if (duplicateId != null) {
                // Map the old id to the existing duplicate and do not insert
                val oldId = originalIds.getOrNull(i)
                if (oldId != null) idMap[oldId] = duplicateId
                // No parts to update spans for existing notes
                duplicates++
                continue
            }
            val (firstId, parts) =
                try {
                    if (original.type == Type.NOTE && original.body.length > MAX_BODY_CHAR_LENGTH) {
                        NoteSplitUtils.splitAndInsertForImport(original, baseNoteDao)
                    } else {
                        val newId = baseNoteDao.insert(original.copy(id = 0))
                        Pair(newId, listOf(Pair(newId, original.spans)))
                    }
                } catch (e: Exception) {
                    AppLogger.e(
                        "Import",
                        "Failed to import note ${original.title} (id: ${original.id}), skipping it as corrupted",
                        e,
                    )
                    corrupted++
                    continue
                }
            val oldId = originalIds.getOrNull(i)
            if (oldId != null) idMap[oldId] = firstId
            insertedParts.addAll(parts)
            insertedCount++
        }

        // 2) Remap note links in spans for all inserted notes
        for ((noteId, spans) in insertedParts) {
            var changed = false
            val updated = spans.map { span ->
                if (span.link && span.linkData?.isNoteUrl() == true) {
                    val url = span.linkData!!
                    val oldTargetId = url.getNoteIdFromUrl()
                    val type = url.getNoteTypeFromUrl()
                    val newTargetId = idMap[oldTargetId]
                    if (newTargetId != null) {
                        changed = true
                        span.copy(linkData = newTargetId.createNoteUrl(type))
                    } else span
                } else span
            }
            if (changed) {
                try {
                    baseNoteDao.updateSpans(noteId, updated)
                } catch (e: Exception) {
                    AppLogger.e("Import", "Failed to update spans for noteId: ${noteId})", e)
                }
            }
        }

        val labelDaoForRemap = database.getLabelDao()
        val maxOrderForRemap = labelDaoForRemap.getMaxOrder() ?: -1
        val sortedLabelsForRemap = labels.distinctBy { it.value }.sortedBy { it.value }
        labelDaoForRemap.insert(
            sortedLabelsForRemap.mapIndexed { index, label ->
                Label(label.value, maxOrderForRemap + sortedLabelsForRemap.size - index)
            }
        )
        return ImportResult(
            inserted = insertedCount,
            duplicates = duplicates,
            corruptedNotes = corrupted,
        )
    }

    /**
     * Returns the id of an existing note that has the same title and the same textual content as
     * [note], or null if none found. For text notes, compares the body. For list notes, compares
     * the textual representation of items (including checked state and hierarchy).
     */
    private suspend fun findDuplicateId(note: BaseNote): Long? {
        val dao = database.getBaseNoteDao()
        val titleMatches = dao.getByTitle(note.title)
        if (titleMatches.isEmpty()) return null
        val targetContent = normalizeContent(note)
        return titleMatches
            .firstOrNull { existing ->
                existing.type == note.type && normalizeContent(existing) == targetContent
            }
            ?.id
    }

    private fun normalizeContent(note: BaseNote): String {
        val raw = if (note.type == Type.NOTE) note.body else note.items.toText()
        return raw.replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
            .replace("\n+".toRegex(), "\n")
            .replace("[\t ]+".toRegex(), " ")
    }
}
