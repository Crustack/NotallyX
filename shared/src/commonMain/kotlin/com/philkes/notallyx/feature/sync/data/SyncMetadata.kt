package com.philkes.notallyx.feature.sync.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity
data class SyncMetadata(
    @PrimaryKey val key: String,
    val value: String,
) {
    companion object {
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_LABELS_ETAG = "labels_etag"
        const val KEY_LABELS_REVISION = "labels_revision"
        const val KEY_LABELS_HASH = "labels_hash"
        const val KEY_REMOTE_FOLDER_ID = "remote_folder_id"
    }
}
