package com.philkes.notallyx.feature.sync.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(indices = [Index(value = ["noteId"], unique = true)])
data class NoteSyncState(
    @PrimaryKey val syncId: String,
    val noteId: Long? = null,
    val lastSyncedHash: String = "",
    val lastSyncedEtag: String? = null,
    val lastSyncedRevision: Long = 0L,
    val lastSyncedModifiedAt: Long = 0L,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val pendingTombstoneUpload: Boolean = false,
)
