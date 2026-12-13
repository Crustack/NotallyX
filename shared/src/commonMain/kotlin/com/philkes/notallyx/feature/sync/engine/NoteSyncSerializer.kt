package com.philkes.notallyx.feature.sync.engine

import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.createNoteUrl
import com.philkes.notallyx.data.model.extensions.getNoteIdFromUrl
import com.philkes.notallyx.data.model.extensions.getNoteTypeFromUrl
import com.philkes.notallyx.data.model.extensions.isNoteUrl
import java.security.MessageDigest
import java.util.Date
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object NoteSyncSerializer {

    const val SYNC_NOTE_LINK_PREFIX = "notallyx-sync://"

    private val canonicalJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    fun toPayload(
        note: BaseNote,
        localIdToSyncId: Map<Long, String> = emptyMap(),
    ): SyncedNotePayload {
        val remappedSpans =
            note.spans.map { span ->
                val rawLink = span.linkData
                val mappedLink =
                    if (span.link && rawLink != null && rawLink.isNoteUrl()) {
                        val targetLocalId = runCatching { rawLink.getNoteIdFromUrl() }.getOrNull()
                        val targetType = runCatching { rawLink.getNoteTypeFromUrl() }.getOrNull()
                        val targetSyncId = targetLocalId?.let { localIdToSyncId[it] }
                        if (targetSyncId != null && targetType != null) {
                            "$SYNC_NOTE_LINK_PREFIX$targetSyncId/${targetType.name}"
                        } else {
                            rawLink
                        }
                    } else {
                        rawLink
                    }
                SyncedSpan(
                    start = span.start,
                    end = span.end,
                    bold = span.bold,
                    link = span.link,
                    linkData = mappedLink,
                    italic = span.italic,
                    monospace = span.monospace,
                    strikethrough = span.strikethrough,
                )
            }

        return SyncedNotePayload(
            type = note.type,
            folder = note.folder,
            color = note.color,
            title = note.title,
            pinned = note.pinned,
            timestamp = note.timestamp,
            modifiedTimestamp = note.modifiedTimestamp,
            labels = note.labels,
            body = note.body,
            spans = remappedSpans,
            items =
                note.items.map { item ->
                    SyncedListItem(
                        body = item.body,
                        checked = item.checked,
                        isChild = item.isChild,
                        order = item.order,
                        id = item.id,
                    )
                },
            images =
                note.images.map { img ->
                    SyncedFileAttachment(img.localName, img.originalName, img.mimeType)
                },
            files =
                note.files.map { file ->
                    SyncedFileAttachment(file.localName, file.originalName, file.mimeType)
                },
            audios =
                note.audios.map { audio ->
                    SyncedAudio(audio.name, audio.duration, audio.timestamp)
                },
            reminders =
                note.reminders.map { rem ->
                    SyncedReminder(
                        id = rem.id,
                        dateTimeMillis = rem.dateTime.time,
                        repetition =
                            rem.repetition?.let { rep ->
                                SyncedRepetition(
                                    value = rep.value,
                                    unit = rep.unit,
                                    occurrence = rep.occurrence,
                                    dayOfWeek = rep.dayOfWeek,
                                )
                            },
                        isNotificationVisible = rem.isNotificationVisible,
                    )
                },
            viewMode = note.viewMode,
            isPinnedToStatus = note.isPinnedToStatus,
        )
    }

    fun toBaseNote(
        payload: SyncedNotePayload,
        existingLocalId: Long = 0L,
        syncIdToLocalId: Map<String, Long> = emptyMap(),
    ): BaseNote {
        val mappedSpans =
            payload.spans.map { span ->
                val mappedLink = resolveSyncNoteLink(span.link, span.linkData, syncIdToLocalId)
                SpanRepresentation(
                    start = span.start,
                    end = span.end,
                    bold = span.bold,
                    link = span.link,
                    linkData = mappedLink,
                    italic = span.italic,
                    monospace = span.monospace,
                    strikethrough = span.strikethrough,
                )
            }

        return BaseNote(
            id = existingLocalId,
            type = payload.type,
            folder = payload.folder,
            color = payload.color,
            title = payload.title,
            pinned = payload.pinned,
            timestamp = payload.timestamp,
            modifiedTimestamp = payload.modifiedTimestamp,
            labels = payload.labels,
            body = payload.body,
            spans = mappedSpans,
            items =
                payload.items.map { item ->
                    ListItem(
                        body = item.body,
                        checked = item.checked,
                        isChild = item.isChild,
                        order = item.order,
                        children = mutableListOf(),
                        id = item.id,
                    )
                },
            images =
                payload.images.map { img ->
                    FileAttachment(img.localName, img.originalName, img.mimeType)
                },
            files =
                payload.files.map { file ->
                    FileAttachment(file.localName, file.originalName, file.mimeType)
                },
            audios =
                payload.audios.map { audio -> Audio(audio.name, audio.duration, audio.timestamp) },
            reminders =
                payload.reminders.map { rem ->
                    Reminder(
                        id = rem.id,
                        dateTime = Date(rem.dateTimeMillis),
                        repetition =
                            rem.repetition?.let { rep ->
                                Repetition(
                                    value = rep.value,
                                    unit = rep.unit,
                                    occurrence = rep.occurrence,
                                    dayOfWeek = rep.dayOfWeek,
                                )
                            },
                        isNotificationVisible = rem.isNotificationVisible,
                    )
                },
            viewMode = payload.viewMode,
            isPinnedToStatus = payload.isPinnedToStatus,
        )
    }

    fun remapDownloadedNoteLinks(
        spans: List<SpanRepresentation>,
        syncIdToLocalId: Map<String, Long>,
    ): Pair<Boolean, List<SpanRepresentation>> {
        var changed = false
        val updated = spans.map { span ->
            val resolved = resolveSyncNoteLink(span.link, span.linkData, syncIdToLocalId)
            if (resolved != span.linkData) {
                changed = true
                span.copy(linkData = resolved)
            } else {
                span
            }
        }
        return changed to updated
    }

    private fun resolveSyncNoteLink(
        isLink: Boolean,
        linkData: String?,
        syncIdToLocalId: Map<String, Long>,
    ): String? {
        if (!isLink || linkData == null || !linkData.startsWith(SYNC_NOTE_LINK_PREFIX)) {
            return linkData
        }
        val rest = linkData.removePrefix(SYNC_NOTE_LINK_PREFIX)
        val slash = rest.indexOf('/')
        if (slash <= 0 || slash >= rest.lastIndex) return linkData
        val targetSyncId = rest.substring(0, slash)
        val typeName = rest.substring(slash + 1)
        val localTargetId = syncIdToLocalId[targetSyncId] ?: return linkData
        val type = runCatching { Type.valueOf(typeName) }.getOrDefault(Type.NOTE)
        return localTargetId.createNoteUrl(type)
    }

    /**
     * Deterministic SHA-256 content hash over all synced note fields (excluding `modifiedTimestamp`
     * so identical content produces an identical hash even across clock differences).
     */
    fun computeCanonicalHash(payload: SyncedNotePayload): String {
        val normalized = payload.copy(modifiedTimestamp = 0L)
        val json = canonicalJson.encodeToString(SyncedNotePayload.serializer(), normalized)
        return sha256Hex(json.encodeToByteArray())
    }

    /**
     * Deduplication hash for initial sync matching pre-existing identical notes copied manually
     * before enabling WebDAV sync (ignores timestamps and local-only `isPinnedToStatus`).
     */
    fun computeDeduplicationHash(payload: SyncedNotePayload): String {
        val dedup =
            DeduplicationProjection(
                type = payload.type,
                folder = payload.folder,
                color = payload.color,
                title = payload.title,
                pinned = payload.pinned,
                labels = payload.labels.sorted(),
                body = payload.body,
                items = payload.items.map { "${it.body}|${it.checked}|${it.isChild}|${it.order}" },
            )
        val json = canonicalJson.encodeToString(DeduplicationProjection.serializer(), dedup)
        return sha256Hex(json.encodeToByteArray())
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    @Serializable
    private data class DeduplicationProjection(
        val type: Type,
        val folder: com.philkes.notallyx.data.model.Folder,
        val color: String,
        val title: String,
        val pinned: Boolean,
        val labels: List<String>,
        val body: String,
        val items: List<String>,
    )
}
