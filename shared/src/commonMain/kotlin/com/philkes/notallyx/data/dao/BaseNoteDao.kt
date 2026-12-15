package com.philkes.notallyx.data.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.RawQuery
import androidx.room3.RoomRawQuery
import androidx.room3.Update
import com.philkes.notallyx.core.common.extensions.charLimit
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.BaseNoteOverview
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.LabelsInBaseNote
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.Reminder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class NoteIdReminder(val id: Long, val reminders: List<Reminder>)

/** Maximum allowed size of a note body in MB (~340,000 characters) */
const val MAX_BODY_SIZE_MB = 1.5

@Dao
interface BaseNoteDao {

    @RawQuery suspend fun query(query: RoomRawQuery): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(baseNote: BaseNote): Long

    private fun BaseNote.truncated(): Pair<Boolean, BaseNote> {
        return if (body.length > MAX_BODY_CHAR_LENGTH) {
            Pair(
                true,
                copy(
                    body = body.take(MAX_BODY_CHAR_LENGTH),
                    spans = spans.filter { it.isInsideBounds() },
                ),
            )
        } else Pair(false, this)
    }

    suspend fun insertSafe(
        baseNote: BaseNote,
        onTruncated: (truncatedLength: Int, originalLength: Int) -> Unit = { _, _ -> },
    ): Long {
        val (truncated, note) = baseNote.truncated()
        if (truncated) {
            AppLogger.e(
                TAG,
                "Note (id: ${note.id}, title: '${note.title}') is too big to insert. Truncating to ${note.body.length} characters (was: ${baseNote.body.length})",
            )
            onTruncated(note.body.length, baseNote.body.length)
        }
        return insert(note)
    }

    @Insert suspend fun insert(baseNotes: List<BaseNote>): List<Long>

    @Update suspend fun updateAll(baseNotes: List<BaseNote>)

    @Update(entity = BaseNote::class) suspend fun update(labelsInBaseNotes: List<LabelsInBaseNote>)

    @Query("SELECT COUNT(*) FROM BaseNote") suspend fun count(): Int

    @Query("DELETE FROM BaseNote WHERE id = :id") suspend fun delete(id: Long)

    @Query("DELETE FROM BaseNote WHERE id IN (:ids)") suspend fun delete(ids: LongArray)

    @Query("DELETE FROM BaseNote WHERE folder = :folder") suspend fun deleteFrom(folder: Folder)

    @Query("SELECT * FROM BaseNote WHERE folder = :folder ORDER BY pinned DESC, timestamp DESC")
    fun getByFolder(folder: Folder): Flow<List<BaseNote>>

    @Query(
        """
        SELECT
            id, type, folder, color, title, pinned, timestamp, modifiedTimestamp,
            labels AS labelsJson,
            CASE WHEN length(body) > 1200 THEN substr(body, 1, 1200) ELSE body END AS bodyPreview,
            length(body) > 1200 AS hasMoreBody,
            spans AS spansJson,
            items AS itemsJson,
            images AS imagesJson,
            files AS filesJson,
            audios AS audiosJson,
            reminders AS remindersJson,
            viewMode,
            isPinnedToStatus
        FROM BaseNote
        WHERE folder = :folder
        ORDER BY pinned DESC, timestamp DESC
        """
    )
    fun getOverviewByFolder(folder: Folder): Flow<List<BaseNoteOverview>>

    @Query("SELECT * FROM BaseNote WHERE folder = 'NOTES' ORDER BY pinned DESC, timestamp DESC")
    suspend fun getAllNotes(): List<BaseNote>

    @Query(
        "SELECT * FROM BaseNote WHERE folder = 'NOTES' AND isPinnedToStatus = 1 ORDER BY timestamp DESC"
    )
    suspend fun getAllPinnedToStatusNotes(): List<BaseNote>

    @Query("SELECT * FROM BaseNote") suspend fun getAll(): List<BaseNote>

    @Query("SELECT * FROM BaseNote WHERE id IN (:ids)")
    suspend fun getByIds(ids: LongArray): List<BaseNote>

    @Query("SELECT B.id FROM BaseNote B") suspend fun getAllIds(): List<Long>

    @Query("SELECT * FROM BaseNote WHERE id = :id") suspend fun get(id: Long): BaseNote?

    @Query("SELECT * FROM BaseNote WHERE title = :title")
    suspend fun getByTitle(title: String): List<BaseNote>

    @Query("SELECT images FROM BaseNote WHERE id = :id") suspend fun getImages(id: Long): String

    @Query("SELECT images FROM BaseNote WHERE id IN (:ids)")
    suspend fun getImages(ids: LongArray): List<String>

    @Query("SELECT files FROM BaseNote WHERE id IN (:ids)")
    suspend fun getFiles(ids: LongArray): List<String>

    @Query("SELECT audios FROM BaseNote WHERE id IN (:ids)")
    suspend fun getAudios(ids: LongArray): List<String>

    @Query("SELECT images FROM BaseNote") suspend fun getAllImages(): List<String>

    @Query("SELECT files FROM BaseNote") suspend fun getAllFiles(): List<String>

    @Query("SELECT audios FROM BaseNote") suspend fun getAllAudios(): List<String>

    @Query("SELECT id, reminders FROM BaseNote WHERE reminders IS NOT NULL AND reminders != '[]'")
    suspend fun getAllReminders(): List<NoteIdReminder>

    @Query(
        "SELECT * FROM BaseNote WHERE folder = 'NOTES' AND ((reminders IS NOT NULL AND reminders != '[]') OR isPinnedToStatus == 1)"
    )
    suspend fun getAllWithRemindersOrPinned(): List<BaseNote>

    @Query("SELECT color FROM BaseNote WHERE id = :id ")
    suspend fun getColorOfNote(id: Long): String?

    @Query(
        "SELECT * FROM BaseNote WHERE reminders IS NOT NULL AND reminders != '[]' AND folder = 'NOTES'"
    )
    fun getAllWithReminders(): Flow<List<BaseNote>>

    @Query("SELECT id FROM BaseNote WHERE folder = 'DELETED'")
    suspend fun getDeletedNoteIds(): LongArray

    @Query("SELECT id FROM BaseNote WHERE folder = 'DELETED' AND modifiedTimestamp < :before")
    suspend fun getDeletedNoteIdsOlderThan(before: Long): LongArray

    @Query("SELECT images FROM BaseNote WHERE folder = 'DELETED'")
    suspend fun getDeletedNoteImages(): List<String>

    @Query("SELECT files FROM BaseNote WHERE folder = 'DELETED'")
    suspend fun getDeletedNoteFiles(): List<String>

    @Query("SELECT audios FROM BaseNote WHERE folder = 'DELETED'")
    suspend fun getDeletedNoteAudios(): List<String>

    @Query("UPDATE BaseNote SET folder = :folder WHERE id IN (:ids)")
    suspend fun move(ids: LongArray, folder: Folder)

    @Query(
        "UPDATE BaseNote SET folder = :folder, modifiedTimestamp = :timestamp WHERE id IN (:ids)"
    )
    suspend fun move(ids: LongArray, folder: Folder, timestamp: Long)

    @Query("SELECT DISTINCT color FROM BaseNote") suspend fun getAllColors(): List<String>

    @Query("UPDATE BaseNote SET color = :color WHERE id IN (:ids)")
    suspend fun updateColor(ids: LongArray, color: String)

    @Query("UPDATE BaseNote SET color = :newColor WHERE color = :oldColor")
    suspend fun updateColor(oldColor: String, newColor: String)

    @Query("UPDATE BaseNote SET pinned = :pinned WHERE id IN (:ids)")
    suspend fun updatePinned(ids: LongArray, pinned: Boolean)

    @Query("UPDATE BaseNote SET isPinnedToStatus = :isPinnedToStatus WHERE id = :id")
    suspend fun updatePinnedToStatus(id: Long, isPinnedToStatus: Boolean)

    @Query("UPDATE BaseNote SET isPinnedToStatus = :isPinnedToStatus WHERE id IN (:ids)")
    suspend fun updatePinnedToStatus(ids: LongArray, isPinnedToStatus: Boolean)

    @Query("UPDATE BaseNote SET labels = :labels WHERE id = :id")
    suspend fun updateLabels(id: Long, labels: List<String>)

    @Query("UPDATE BaseNote SET items = :items WHERE id = :id")
    suspend fun updateItems(id: Long, items: List<ListItem>)

    @Query("UPDATE BaseNote SET images = :images WHERE id = :id")
    suspend fun updateImages(id: Long, images: List<FileAttachment>)

    @Query("UPDATE BaseNote SET files = :files WHERE id = :id")
    suspend fun updateFiles(id: Long, files: List<FileAttachment>)

    @Query("UPDATE BaseNote SET audios = :audios WHERE id = :id")
    suspend fun updateAudios(id: Long, audios: List<Audio>)

    @Query("UPDATE BaseNote SET reminders = :reminders WHERE id = :id")
    suspend fun updateReminders(id: Long, reminders: List<Reminder>)

    @Query("UPDATE BaseNote SET spans = :spans WHERE id = :id")
    suspend fun updateSpans(
        id: Long,
        spans: List<com.philkes.notallyx.data.model.SpanRepresentation>,
    )

    // Truncate body at DB level without loading the row, to resolve oversized rows safely
    @Query("UPDATE BaseNote SET body = substr(body, 1, :limit) WHERE id = :id")
    suspend fun truncateBody(id: Long, limit: Int)

    /**
     * Both id and position can be invalid.
     *
     * Example of id being invalid - User adds a widget, then goes to Settings and clears app data.
     * Now the widget refers to a list which doesn't exist.
     *
     * Example of position being invalid - User adds a widget, goes to Settings, clears app data and
     * then imports a backup. Even if the backup contains the same list and it is inserted with the
     * same id, it may not be of the safe size.
     *
     * In this case, an exception will be thrown. It is the caller's responsibility to handle it.
     */
    suspend fun updateChecked(id: Long, position: Int, checked: Boolean) {
        val items =
            requireNotNull(get(id), { "updateChecked: Note with id '$id' does not exist" }).items
        items[position].checked = checked
        updateItems(id, items)
    }

    /** see [updateChecked] */
    suspend fun updateChecked(id: Long, positions: List<Int>, checked: Boolean) {
        val items =
            requireNotNull(get(id), { "updateChecked: Note with id '$id' does not exist" }).items
        positions.forEach { position -> items[position].checked = checked }
        updateItems(id, items)
    }

    /**
     * Since we store the labels as a JSON Array, it is not possible to perform operations on it.
     * Thus, we use the 'Like' query which can return false positives sometimes.
     *
     * For example, a request for all base notes having the label 'Important' will also return base
     * notes with the label 'Unimportant'. To prevent this, we use the extension function `map`
     * directly on the FLow to filter the results accordingly.
     */
    fun getByLabel(label: String): Flow<List<BaseNote>> {
        val result = getByLabel(label, setOf(Folder.NOTES, Folder.ARCHIVED))
        return result.map { list -> list.filter { baseNote -> baseNote.labels.contains(label) } }
    }

    @Query(
        "SELECT * FROM BaseNote WHERE folder IN (:folders) AND labels LIKE '%' || :label || '%' ORDER BY folder DESC, pinned DESC, timestamp DESC"
    )
    fun getByLabel(label: String, folders: Collection<Folder>): Flow<List<BaseNote>>

    @Query(
        "SELECT * FROM BaseNote WHERE folder = :folder AND labels == '[]' ORDER BY pinned DESC, timestamp DESC"
    )
    fun getWithoutLabel(folder: Folder): Flow<List<BaseNote>>

    @Query(
        """
        SELECT
            id, type, folder, color, title, pinned, timestamp, modifiedTimestamp,
            labels AS labelsJson,
            CASE WHEN length(body) > 1200 THEN substr(body, 1, 1200) ELSE body END AS bodyPreview,
            length(body) > 1200 AS hasMoreBody,
            spans AS spansJson,
            items AS itemsJson,
            images AS imagesJson,
            files AS filesJson,
            audios AS audiosJson,
            reminders AS remindersJson,
            viewMode,
            isPinnedToStatus
        FROM BaseNote
        WHERE folder = :folder AND labels == '[]'
        ORDER BY pinned DESC, timestamp DESC
        """
    )
    fun getOverviewWithoutLabel(folder: Folder): Flow<List<BaseNoteOverview>>

    fun getOverviewByLabel(label: String): Flow<List<BaseNoteOverview>> {
        val result = getOverviewByLabel(label, setOf(Folder.NOTES, Folder.ARCHIVED))
        return result.map { list -> list.filter { overview -> overview.labels.contains(label) } }
    }

    @Query(
        """
        SELECT
            id, type, folder, color, title, pinned, timestamp, modifiedTimestamp,
            labels AS labelsJson,
            CASE WHEN length(body) > 1200 THEN substr(body, 1, 1200) ELSE body END AS bodyPreview,
            length(body) > 1200 AS hasMoreBody,
            spans AS spansJson,
            items AS itemsJson,
            images AS imagesJson,
            files AS filesJson,
            audios AS audiosJson,
            reminders AS remindersJson,
            viewMode,
            isPinnedToStatus
        FROM BaseNote
        WHERE folder IN (:folders) AND labels LIKE '%' || :label || '%'
        ORDER BY folder DESC, pinned DESC, timestamp DESC
        """
    )
    fun getOverviewByLabel(label: String, folders: Collection<Folder>): Flow<List<BaseNoteOverview>>

    suspend fun getListByLabel(label: String): List<BaseNote> {
        val result = getListByLabelImpl(label)
        return result.filter { baseNote -> baseNote.labels.contains(label) }
    }

    @Query("SELECT * FROM BaseNote WHERE labels LIKE '%' || :label || '%'")
    suspend fun getListByLabelImpl(label: String): List<BaseNote>

    fun getByKeyword(
        keyword: String,
        folder: Folder,
        label: String?,
    ): Flow<List<BaseNote>> {
        val result =
            when (label) {
                null -> getByKeywordUnlabeledImpl(keyword, folder)
                "" -> getByKeywordImpl(keyword, folder)
                else -> getByKeywordImpl(keyword, folder, label)
            }
        return result.map { list -> list.filter { baseNote -> matchesKeyword(baseNote, keyword) } }
    }

    @Query(
        "SELECT * FROM BaseNote WHERE folder = :folder AND labels LIKE '%' || :label || '%' AND (title LIKE '%' || :keyword || '%' OR body LIKE '%' || :keyword || '%' OR items LIKE '%' || :keyword || '%') ORDER BY pinned DESC, timestamp DESC"
    )
    fun getByKeywordImpl(
        keyword: String,
        folder: Folder,
        label: String,
    ): Flow<List<BaseNote>>

    @Query(
        "SELECT * FROM BaseNote WHERE folder = :folder AND (title LIKE '%' || :keyword || '%' OR body LIKE '%' || :keyword || '%' OR items LIKE '%' || :keyword || '%' OR labels LIKE '%' || :keyword || '%') ORDER BY pinned DESC, timestamp DESC"
    )
    fun getByKeywordImpl(keyword: String, folder: Folder): Flow<List<BaseNote>>

    @Query(
        "SELECT * FROM BaseNote WHERE folder = :folder AND labels == '[]' AND (title LIKE '%' || :keyword || '%' OR body LIKE '%' || :keyword || '%' OR items LIKE '%' || :keyword || '%') ORDER BY pinned DESC, timestamp DESC"
    )
    fun getByKeywordUnlabeledImpl(keyword: String, folder: Folder): Flow<List<BaseNote>>

    private fun matchesKeyword(baseNote: BaseNote, keyword: String): Boolean {
        if (baseNote.title.contains(keyword, true)) {
            return true
        }
        if (baseNote.body.contains(keyword, true)) {
            return true
        }
        for (label in baseNote.labels) {
            if (label.contains(keyword, true)) {
                return true
            }
        }
        for (item in baseNote.items) {
            if (item.body.contains(keyword, true)) {
                return true
            }
        }
        return false
    }

    companion object {
        private const val TAG = "BaseNoteDao"

        val MAX_BODY_CHAR_LENGTH = MAX_BODY_SIZE_MB.charLimit()
    }
}
