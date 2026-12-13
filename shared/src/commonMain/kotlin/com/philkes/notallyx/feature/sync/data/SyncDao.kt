package com.philkes.notallyx.feature.sync.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query

@Dao
interface SyncDao {

    @Query("SELECT * FROM NoteSyncState") suspend fun getAllNoteStates(): List<NoteSyncState>

    @Query("SELECT * FROM NoteSyncState WHERE syncId = :syncId")
    suspend fun getNoteStateBySyncId(syncId: String): NoteSyncState?

    @Query("SELECT * FROM NoteSyncState WHERE noteId = :noteId")
    suspend fun getNoteStateByNoteId(noteId: Long): NoteSyncState?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNoteState(state: NoteSyncState)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNoteStates(states: List<NoteSyncState>)

    @Query("DELETE FROM NoteSyncState WHERE syncId = :syncId")
    suspend fun deleteNoteState(syncId: String)

    @Query("DELETE FROM NoteSyncState") suspend fun clearAllNoteStates()

    @Query("SELECT * FROM LabelSyncState") suspend fun getAllLabelStates(): List<LabelSyncState>

    @Query("SELECT * FROM LabelSyncState WHERE syncId = :syncId")
    suspend fun getLabelStateBySyncId(syncId: String): LabelSyncState?

    @Query("SELECT * FROM LabelSyncState WHERE labelValue = :labelValue")
    suspend fun getLabelStateByValue(labelValue: String): LabelSyncState?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLabelState(state: LabelSyncState)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLabelStates(states: List<LabelSyncState>)

    @Query("DELETE FROM LabelSyncState") suspend fun clearAllLabelStates()

    @Query("SELECT value FROM SyncMetadata WHERE `key` = :key")
    suspend fun getMetadata(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadata(metadata: SyncMetadata)

    @Query("DELETE FROM SyncMetadata WHERE `key` = :key") suspend fun deleteMetadata(key: String)

    @Query("DELETE FROM SyncMetadata") suspend fun clearAllMetadata()
}
