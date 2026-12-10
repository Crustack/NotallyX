package com.philkes.notallyx.feature.sync.engine

import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.data.model.Type
import kotlinx.serialization.Serializable

const val CURRENT_SYNC_FORMAT_VERSION = 1
const val CURRENT_NOTE_SCHEMA_VERSION = 1
const val CURRENT_LABEL_SCHEMA_VERSION = 1

@Serializable
enum class EncryptionMode {
    NONE,
    E2EE_AES256_GCM_PBKDF2_SHA256,
}

@Serializable
data class RemoteManifest(
    val formatVersion: Int = CURRENT_SYNC_FORMAT_VERSION,
    val remoteFolderId: String,
    val createdAt: Long,
    val encryptionMode: EncryptionMode = EncryptionMode.NONE,
    val kdfSalt: String? = null,
    val kdfIterations: Int = 210_000,
    val keyVerifier: EncryptedEnvelope? = null,
)

@Serializable
data class EncryptedEnvelope(
    val v: Int = 1,
    val alg: String = "AES-256-GCM",
    val iv: String,
    val ct: String,
)

@Serializable
data class RemoteNoteRecord(
    val schemaVersion: Int = CURRENT_NOTE_SCHEMA_VERSION,
    val syncId: String,
    val revision: Long,
    val updatedByDeviceId: String,
    val deleted: Boolean = false,
    val deletedAt: Long? = null,
    val note: SyncedNotePayload? = null,
)

@Serializable
data class SyncedNotePayload(
    val type: Type,
    val folder: Folder,
    val color: String,
    val title: String,
    val pinned: Boolean,
    val timestamp: Long,
    val modifiedTimestamp: Long,
    val labels: List<String>,
    val body: String,
    val spans: List<SyncedSpan>,
    val items: List<SyncedListItem>,
    val images: List<SyncedFileAttachment> = emptyList(),
    val files: List<SyncedFileAttachment> = emptyList(),
    val audios: List<SyncedAudio> = emptyList(),
    val reminders: List<SyncedReminder> = emptyList(),
    val viewMode: NoteViewMode = NoteViewMode.EDIT,
    val isPinnedToStatus: Boolean = false,
)

@Serializable
data class SyncedSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val link: Boolean = false,
    val linkData: String? = null,
    val italic: Boolean = false,
    val monospace: Boolean = false,
    val strikethrough: Boolean = false,
)

@Serializable
data class SyncedListItem(
    val body: String,
    val checked: Boolean,
    val isChild: Boolean,
    val order: Int?,
    val id: Int = -1,
)

@Serializable
data class SyncedFileAttachment(
    val localName: String,
    val originalName: String,
    val mimeType: String,
)

@Serializable
data class SyncedAudio(
    val name: String,
    val duration: Long?,
    val timestamp: Long,
)

@Serializable
data class SyncedReminder(
    val id: Long,
    val dateTimeMillis: Long,
    val repetition: SyncedRepetition? = null,
    val isNotificationVisible: Boolean = false,
)

@Serializable
data class SyncedRepetition(
    val value: Int,
    val unit: RepetitionTimeUnit,
    val occurrence: Int? = null,
    val dayOfWeek: Int? = null,
)

@Serializable
data class RemoteLabelCatalog(
    val schemaVersion: Int = CURRENT_LABEL_SCHEMA_VERSION,
    val revision: Long = 0L,
    val updatedAt: Long = 0L,
    val labels: List<SyncedLabelEntry> = emptyList(),
    val deletedLabels: List<DeletedLabelEntry> = emptyList(),
)

@Serializable
data class SyncedLabelEntry(
    val syncId: String,
    val value: String,
    val order: Int,
    val updatedAt: Long,
)

@Serializable
data class DeletedLabelEntry(
    val syncId: String,
    val value: String,
    val deletedAt: Long,
)
