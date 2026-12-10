package com.philkes.notallyx.feature.sync.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(indices = [Index(value = ["labelValue"], unique = true)])
data class LabelSyncState(
    @PrimaryKey val syncId: String,
    val labelValue: String? = null,
    val lastSyncedValue: String,
    val lastSyncedOrder: Int = 0,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
)
