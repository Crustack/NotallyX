package com.philkes.notallyx.feature.sync.engine

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.feature.sync.CorruptRemoteFile
import com.philkes.notallyx.feature.sync.SyncConfig
import com.philkes.notallyx.feature.sync.SyncDiagnostics
import com.philkes.notallyx.feature.sync.SyncError
import com.philkes.notallyx.feature.sync.SyncException
import com.philkes.notallyx.feature.sync.SyncPhase
import com.philkes.notallyx.feature.sync.SyncSummary
import com.philkes.notallyx.feature.sync.crypto.SyncCrypto
import com.philkes.notallyx.feature.sync.data.NoteSyncState
import com.philkes.notallyx.feature.sync.data.SyncMetadata
import com.philkes.notallyx.feature.sync.webdav.PutResult
import com.philkes.notallyx.feature.sync.webdav.WebDavClient
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import com.philkes.notallyx.feature.sync.webdav.WebDavXmlParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

class SyncEngine(
    private val database: NotallyDatabase,
    private val webDavClient: WebDavClient,
    private val crypto: SyncCrypto,
    private val pathProvider: PathProvider? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val conflictSuffixProvider: () -> String = { "Conflict" },
    private val kdfIterations: Int = SyncCrypto.DEFAULT_PBKDF2_ITERATIONS,
    private val encryptionFeatureEnabled: Boolean = SyncConfig.FEATURE_FLAG_SYNC_ENCRYPTION,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private data class CachedDerivedKey(
        val remoteFolderId: String,
        val passphrase: String,
        val saltBase64: String,
        val iterations: Int,
        val keyBytes: ByteArray,
    )

    @Volatile private var cachedKey: CachedDerivedKey? = null

    fun clearCachedKey() {
        cachedKey?.keyBytes?.fill(0)
        cachedKey = null
    }

    suspend fun sync(
        config: SyncConfig,
        password: String,
        passphrase: String,
        onProgress: (phase: SyncPhase, completed: Int, total: Int) -> Unit = { _, _, _ -> },
    ): Result<SyncSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val credentials =
                    WebDavCredentials(
                        serverUrl = config.serverUrl,
                        remoteBasePath = config.remoteBasePath,
                        username = config.username,
                        password = password,
                        allowInsecureHttp = config.allowInsecureHttp,
                        backendType = config.backendType,
                        localFolderUri = config.localFolderUri,
                        smbShareName = config.smbShareName,
                        smbDomain = config.smbDomain,
                    )

                val startMs = clock()
                val targetDesc = SyncDiagnostics.describeTarget(config)
                AppLogger.i(TAG, "Starting sync against $targetDesc")

                onProgress(SyncPhase.CONNECTING, 0, 0)
                webDavClient.ensureCollection(credentials, "").getOrThrow()
                webDavClient.ensureCollection(credentials, NOTES_DIR).getOrThrow()

                val deviceId = getOrCreateDeviceId()

                onProgress(SyncPhase.CHECKING_MANIFEST, 0, 0)
                val effectiveEncryption = config.encryptionEnabled && encryptionFeatureEnabled
                val effectivePassphrase = if (encryptionFeatureEnabled) passphrase else ""
                val (manifest, encryptionKey) =
                    handshakeManifest(credentials, effectiveEncryption, effectivePassphrase)
                AppLogger.d(
                    TAG,
                    "Manifest validated: formatVersion=${manifest.formatVersion}, folderId=${manifest.remoteFolderId}, encryption=${manifest.encryptionMode}",
                )

                val corruptFiles = mutableListOf<CorruptRemoteFile>()

                onProgress(SyncPhase.SYNCING_LABELS, 0, 0)
                val labelsUpdated =
                    try {
                        syncLabels(credentials, encryptionKey)
                    } catch (e: CorruptRemoteFileException) {
                        corruptFiles.add(e.corruptFile)
                        false
                    }
                AppLogger.d(TAG, "Label sync complete (labelsUpdated=$labelsUpdated)")

                onProgress(SyncPhase.LISTING_NOTES, 0, 0)
                val rawNoteResources =
                    webDavClient.listResources(credentials, NOTES_DIR).getOrThrow()
                val skippedDotFiles = rawNoteResources.filter {
                    !it.isCollection && it.name.startsWith(".") && it.name.endsWith(".json")
                }
                if (skippedDotFiles.isNotEmpty()) {
                    AppLogger.w(
                        TAG,
                        "Skipping ${skippedDotFiles.size} hidden dotfile(s) in $NOTES_DIR: ${skippedDotFiles.joinToString { it.name }}",
                    )
                }
                val remoteResources =
                    rawNoteResources
                        .filter {
                            !it.isCollection &&
                                !it.name.startsWith(".") &&
                                it.name.endsWith(".json")
                        }
                        .associateBy { it.name.removeSuffix(".json") }
                AppLogger.i(
                    TAG,
                    "Listed ${remoteResources.size} remote note record(s) in $NOTES_DIR (raw entries=${rawNoteResources.size})",
                )

                val syncDao = database.getSyncDao()
                val baseNoteDao = database.getBaseNoteDao()
                val now = clock()

                // Detect permanent local deletions first
                val initialLocalNotes = baseNoteDao.getAll().associateBy { it.id }.toMutableMap()
                val statesBySyncId =
                    syncDao.getAllNoteStates().associateBy { it.syncId }.toMutableMap()

                for ((syncId, state) in statesBySyncId.toMap()) {
                    if (
                        !state.isDeleted &&
                            state.noteId != null &&
                            state.noteId !in initialLocalNotes
                    ) {
                        val tombstoned =
                            state.copy(
                                noteId = null,
                                isDeleted = true,
                                deletedAt = now,
                                pendingTombstoneUpload = true,
                            )
                        syncDao.upsertNoteState(tombstoned)
                        statesBySyncId[syncId] = tombstoned
                    }
                }

                // Maps for note-to-note link remapping
                val localIdToSyncId = mutableMapOf<Long, String>()
                val syncIdToLocalId = mutableMapOf<String, Long>()
                for ((syncId, state) in statesBySyncId) {
                    val nid = state.noteId
                    if (!state.isDeleted && nid != null) {
                        localIdToSyncId[nid] = syncId
                        syncIdToLocalId[syncId] = nid
                    }
                }

                // Deduplication map for unmapped local notes on initial sync / reconnect
                val unmappedLocalByDedupHash = mutableMapOf<String, MutableList<BaseNote>>()
                for (note in initialLocalNotes.values) {
                    if (note.id !in localIdToSyncId) {
                        val dedupHash =
                            NoteSyncSerializer.computeDeduplicationHash(
                                NoteSyncSerializer.toPayload(note)
                            )
                        unmappedLocalByDedupHash.getOrPut(dedupHash) { mutableListOf() }.add(note)
                    }
                }

                var uploadedNotes = 0
                var downloadedNotes = 0
                var deletedNotes = 0
                var conflictsCreated = 0
                val downloadedLocalIds = mutableListOf<Long>()

                val totalWorkEstimate = remoteResources.size + initialLocalNotes.size
                var processedCount = 0

                // Pass 1: Process remote notes (new downloads, updates, remote tombstones,
                // conflicts)
                for ((syncId, remoteRes) in remoteResources) {
                    processedCount++
                    onProgress(SyncPhase.TRANSFERRING_NOTES, processedCount, totalWorkEstimate)

                    val localState = statesBySyncId[syncId]
                    val remoteEtagNorm = WebDavXmlParser.normalizeEtag(remoteRes.etag)
                    val localEtagNorm = WebDavXmlParser.normalizeEtag(localState?.lastSyncedEtag)

                    if (
                        localState != null &&
                            remoteEtagNorm != null &&
                            remoteEtagNorm == localEtagNorm
                    ) {
                        // Remote unchanged since last sync; handled in push pass if locally dirty
                        continue
                    }

                    val remotePath = notePath(syncId)
                    val fetched = webDavClient.get(credentials, remotePath).getOrThrow() ?: continue
                    val record =
                        try {
                            decodeRecord(
                                fetched.bytes,
                                RemoteNoteRecord.serializer(),
                                encryptionKey,
                                remotePath,
                            )
                        } catch (e: CorruptRemoteFileException) {
                            corruptFiles.add(e.corruptFile)
                            continue
                        }
                    val fetchedEtag = fetched.etag ?: remoteRes.etag

                    if (localState == null) {
                        if (record.deleted) {
                            val tombstoneState =
                                NoteSyncState(
                                    syncId = syncId,
                                    noteId = null,
                                    lastSyncedHash = "",
                                    lastSyncedEtag = fetchedEtag,
                                    lastSyncedRevision = record.revision,
                                    lastSyncedModifiedAt = 0L,
                                    isDeleted = true,
                                    deletedAt = record.deletedAt ?: now,
                                    pendingTombstoneUpload = false,
                                )
                            syncDao.upsertNoteState(tombstoneState)
                            statesBySyncId[syncId] = tombstoneState
                        } else if (record.note != null) {
                            val remoteDedupHash =
                                NoteSyncSerializer.computeDeduplicationHash(record.note)
                            val matchedLocal =
                                unmappedLocalByDedupHash[remoteDedupHash]?.removeFirstOrNull()
                            if (matchedLocal != null) {
                                // Bind identical pre-existing local note without duplicating
                                val remoteHash =
                                    NoteSyncSerializer.computeCanonicalHash(record.note)
                                val boundState =
                                    NoteSyncState(
                                        syncId = syncId,
                                        noteId = matchedLocal.id,
                                        lastSyncedHash = remoteHash,
                                        lastSyncedEtag = fetchedEtag,
                                        lastSyncedRevision = record.revision,
                                        lastSyncedModifiedAt = record.note.modifiedTimestamp,
                                        isDeleted = false,
                                        deletedAt = null,
                                        pendingTombstoneUpload = false,
                                    )
                                syncDao.upsertNoteState(boundState)
                                statesBySyncId[syncId] = boundState
                                localIdToSyncId[matchedLocal.id] = syncId
                                syncIdToLocalId[syncId] = matchedLocal.id
                            } else {
                                val newLocal =
                                    NoteSyncSerializer.toBaseNote(
                                        record.note,
                                        existingLocalId = 0L,
                                        syncIdToLocalId = syncIdToLocalId,
                                    )
                                val insertedId = baseNoteDao.insertSafe(newLocal)
                                val insertedNote = newLocal.copy(id = insertedId)
                                initialLocalNotes[insertedId] = insertedNote
                                localIdToSyncId[insertedId] = syncId
                                syncIdToLocalId[syncId] = insertedId
                                downloadedLocalIds.add(insertedId)

                                val canonicalHash =
                                    NoteSyncSerializer.computeCanonicalHash(record.note)
                                val newState =
                                    NoteSyncState(
                                        syncId = syncId,
                                        noteId = insertedId,
                                        lastSyncedHash = canonicalHash,
                                        lastSyncedEtag = fetchedEtag,
                                        lastSyncedRevision = record.revision,
                                        lastSyncedModifiedAt = record.note.modifiedTimestamp,
                                        isDeleted = false,
                                        deletedAt = null,
                                        pendingTombstoneUpload = false,
                                    )
                                syncDao.upsertNoteState(newState)
                                statesBySyncId[syncId] = newState
                                downloadedNotes++
                            }
                        }
                    } else if (localState.isDeleted) {
                        if (record.deleted) {
                            val converged =
                                localState.copy(
                                    lastSyncedEtag = fetchedEtag,
                                    lastSyncedRevision =
                                        maxOf(localState.lastSyncedRevision, record.revision),
                                    pendingTombstoneUpload = false,
                                )
                            syncDao.upsertNoteState(converged)
                            statesBySyncId[syncId] = converged
                        } else if (record.note != null) {
                            // FR-011: Remote has a newer edit vs local permanent delete -> preserve
                            // remote edit
                            val restored =
                                NoteSyncSerializer.toBaseNote(
                                    record.note,
                                    existingLocalId = 0L,
                                    syncIdToLocalId = syncIdToLocalId,
                                )
                            val insertedId = baseNoteDao.insertSafe(restored)
                            val insertedNote = restored.copy(id = insertedId)
                            initialLocalNotes[insertedId] = insertedNote
                            localIdToSyncId[insertedId] = syncId
                            syncIdToLocalId[syncId] = insertedId
                            downloadedLocalIds.add(insertedId)

                            val restoredState =
                                NoteSyncState(
                                    syncId = syncId,
                                    noteId = insertedId,
                                    lastSyncedHash =
                                        NoteSyncSerializer.computeCanonicalHash(record.note),
                                    lastSyncedEtag = fetchedEtag,
                                    lastSyncedRevision = record.revision,
                                    lastSyncedModifiedAt = record.note.modifiedTimestamp,
                                    isDeleted = false,
                                    deletedAt = null,
                                    pendingTombstoneUpload = false,
                                )
                            syncDao.upsertNoteState(restoredState)
                            statesBySyncId[syncId] = restoredState
                            downloadedNotes++
                        }
                    } else {
                        val localNote = localState.noteId?.let { initialLocalNotes[it] } ?: continue
                        val localPayload = NoteSyncSerializer.toPayload(localNote, localIdToSyncId)
                        val localHash = NoteSyncSerializer.computeCanonicalHash(localPayload)
                        val localDirty =
                            localState.lastSyncedHash.isEmpty() ||
                                localHash != localState.lastSyncedHash

                        if (record.deleted) {
                            if (!localDirty) {
                                // Remote tombstone on unmodified local note -> permanently delete
                                // locally
                                baseNoteDao.delete(localNote.id)
                                initialLocalNotes.remove(localNote.id)
                                localIdToSyncId.remove(localNote.id)
                                syncIdToLocalId.remove(syncId)
                                val tomb =
                                    localState.copy(
                                        noteId = null,
                                        lastSyncedHash = "",
                                        lastSyncedEtag = fetchedEtag,
                                        lastSyncedRevision = record.revision,
                                        isDeleted = true,
                                        deletedAt = record.deletedAt ?: now,
                                        pendingTombstoneUpload = false,
                                    )
                                syncDao.upsertNoteState(tomb)
                                statesBySyncId[syncId] = tomb
                                deletedNotes++
                            } else {
                                // FR-011: Local unsynced edit vs remote tombstone -> preserve local
                                // edit
                                val revived =
                                    localState.copy(
                                        lastSyncedEtag = fetchedEtag,
                                        lastSyncedRevision =
                                            maxOf(localState.lastSyncedRevision, record.revision),
                                    )
                                syncDao.upsertNoteState(revived)
                                statesBySyncId[syncId] = revived
                                // Will be pushed in Pass 3 since localHash != lastSyncedHash
                            }
                        } else if (record.note != null) {
                            val remoteHash = NoteSyncSerializer.computeCanonicalHash(record.note)
                            if (!localDirty) {
                                // Clean remote update
                                val updatedLocal =
                                    NoteSyncSerializer.toBaseNote(
                                        record.note,
                                        existingLocalId = localNote.id,
                                        syncIdToLocalId = syncIdToLocalId,
                                    )
                                baseNoteDao.insertSafe(updatedLocal)
                                initialLocalNotes[localNote.id] = updatedLocal
                                downloadedLocalIds.add(localNote.id)
                                val updatedState =
                                    localState.copy(
                                        lastSyncedHash = remoteHash,
                                        lastSyncedEtag = fetchedEtag,
                                        lastSyncedRevision = record.revision,
                                        lastSyncedModifiedAt = record.note.modifiedTimestamp,
                                    )
                                syncDao.upsertNoteState(updatedState)
                                statesBySyncId[syncId] = updatedState
                                downloadedNotes++
                            } else if (localHash == remoteHash) {
                                // Identical concurrent edit -> converge without conflict copy
                                val converged =
                                    localState.copy(
                                        lastSyncedHash = localHash,
                                        lastSyncedEtag = fetchedEtag,
                                        lastSyncedRevision =
                                            maxOf(localState.lastSyncedRevision, record.revision),
                                        lastSyncedModifiedAt =
                                            maxOf(
                                                localNote.modifiedTimestamp,
                                                record.note.modifiedTimestamp,
                                            ),
                                    )
                                syncDao.upsertNoteState(converged)
                                statesBySyncId[syncId] = converged
                            } else {
                                // FR-010 (Option A): Zero-data-loss conflict copy
                                val conflictCopy =
                                    resolveConflictWithCopy(
                                        syncId = syncId,
                                        localNote = localNote,
                                        localState = localState,
                                        remoteRecord = record,
                                        remoteEtag = fetchedEtag,
                                        syncIdToLocalId = syncIdToLocalId,
                                        localIdToSyncId = localIdToSyncId,
                                        initialLocalNotes = initialLocalNotes,
                                        statesBySyncId = statesBySyncId,
                                        downloadedLocalIds = downloadedLocalIds,
                                        now = now,
                                    )
                                if (conflictCopy != null) {
                                    conflictsCreated++
                                }
                            }
                        }
                    }
                }

                // Pass 2: Assign syncIds to all remaining unmapped local notes before pushing
                // (enables link remapping)
                for (note in initialLocalNotes.values.toList()) {
                    if (note.id !in localIdToSyncId) {
                        val newSyncId = UUID.randomUUID().toString()
                        val newState =
                            NoteSyncState(
                                syncId = newSyncId,
                                noteId = note.id,
                                lastSyncedHash = "",
                                lastSyncedEtag = null,
                                lastSyncedRevision = 0L,
                                lastSyncedModifiedAt = 0L,
                                isDeleted = false,
                                deletedAt = null,
                                pendingTombstoneUpload = false,
                            )
                        syncDao.upsertNoteState(newState)
                        statesBySyncId[newSyncId] = newState
                        localIdToSyncId[note.id] = newSyncId
                        syncIdToLocalId[newSyncId] = note.id
                    }
                }

                // Pass 3: Push all locally new, dirty, or pending-tombstone notes (with 412
                // conflict retry)
                val allSyncIdsToCheck = statesBySyncId.keys.toList()
                for (syncId in allSyncIdsToCheck) {
                    val state = statesBySyncId[syncId] ?: continue
                    if (state.isDeleted) {
                        if (state.pendingTombstoneUpload) {
                            val outcome =
                                try {
                                    pushTombstoneWithRetry(
                                        credentials = credentials,
                                        syncId = syncId,
                                        initialState = state,
                                        deviceId = deviceId,
                                        encryptionKey = encryptionKey,
                                        syncIdToLocalId = syncIdToLocalId,
                                        localIdToSyncId = localIdToSyncId,
                                        initialLocalNotes = initialLocalNotes,
                                        statesBySyncId = statesBySyncId,
                                        downloadedLocalIds = downloadedLocalIds,
                                        now = now,
                                    )
                                } catch (e: CorruptRemoteFileException) {
                                    if (
                                        corruptFiles.none {
                                            it.relativePath == e.corruptFile.relativePath
                                        }
                                    ) {
                                        corruptFiles.add(e.corruptFile)
                                    }
                                    null
                                }
                            if (outcome == PushOutcome.DOWNLOADED_INSTEAD) {
                                downloadedNotes++
                            }
                        }
                        continue
                    }

                    val localNote = state.noteId?.let { initialLocalNotes[it] } ?: continue
                    val payload = NoteSyncSerializer.toPayload(localNote, localIdToSyncId)
                    val currentHash = NoteSyncSerializer.computeCanonicalHash(payload)
                    val missingRemotely =
                        state.lastSyncedHash.isNotEmpty() && syncId !in remoteResources
                    if (
                        state.lastSyncedHash.isNotEmpty() &&
                            currentHash == state.lastSyncedHash &&
                            !missingRemotely
                    ) {
                        continue
                    }
                    val pushInitialState =
                        if (missingRemotely) {
                            AppLogger.i(
                                TAG,
                                "Remote file missing for active note $syncId; re-uploading clean copy",
                            )
                            state.copy(lastSyncedEtag = null)
                        } else {
                            state
                        }

                    processedCount++
                    onProgress(SyncPhase.TRANSFERRING_NOTES, processedCount, totalWorkEstimate)

                    val pushResult =
                        try {
                            pushNoteWithRetry(
                                credentials = credentials,
                                syncId = syncId,
                                initialNote = localNote,
                                initialState = pushInitialState,
                                deviceId = deviceId,
                                encryptionKey = encryptionKey,
                                syncIdToLocalId = syncIdToLocalId,
                                localIdToSyncId = localIdToSyncId,
                                initialLocalNotes = initialLocalNotes,
                                statesBySyncId = statesBySyncId,
                                downloadedLocalIds = downloadedLocalIds,
                                now = now,
                            )
                        } catch (e: CorruptRemoteFileException) {
                            if (
                                corruptFiles.none { it.relativePath == e.corruptFile.relativePath }
                            ) {
                                corruptFiles.add(e.corruptFile)
                            }
                            continue
                        }
                    uploadedNotes += pushResult.uploaded
                    downloadedNotes += pushResult.downloaded
                    conflictsCreated += pushResult.conflicts
                }

                // Push any conflict copy notes created during Pass 3
                for ((syncId, state) in statesBySyncId.toMap()) {
                    if (
                        !state.isDeleted && state.lastSyncedHash.isEmpty() && state.noteId != null
                    ) {
                        val conflictNote = initialLocalNotes[state.noteId] ?: continue
                        val pushResult =
                            pushNoteWithRetry(
                                credentials = credentials,
                                syncId = syncId,
                                initialNote = conflictNote,
                                initialState = state,
                                deviceId = deviceId,
                                encryptionKey = encryptionKey,
                                syncIdToLocalId = syncIdToLocalId,
                                localIdToSyncId = localIdToSyncId,
                                initialLocalNotes = initialLocalNotes,
                                statesBySyncId = statesBySyncId,
                                downloadedLocalIds = downloadedLocalIds,
                                now = now,
                            )
                        uploadedNotes += pushResult.uploaded
                    }
                }

                // Pass 4: Second-pass note-to-note link remapping for all downloaded notes
                onProgress(SyncPhase.FINALIZING, totalWorkEstimate, totalWorkEstimate)
                for (localId in downloadedLocalIds.distinct()) {
                    val note = baseNoteDao.get(localId) ?: continue
                    val (changed, remapped) =
                        NoteSyncSerializer.remapDownloadedNoteLinks(note.spans, syncIdToLocalId)
                    if (changed) {
                        baseNoteDao.updateSpans(localId, remapped)
                    }
                }

                // Pass 5: Sync binary attachments (Images, Files, Audios) referenced by active
                // notes
                val attachmentStats =
                    if (pathProvider != null) {
                        AttachmentSyncManager(database, webDavClient, crypto, pathProvider)
                            .syncAttachments(credentials, encryptionKey)
                    } else {
                        AttachmentSyncStats()
                    }

                // Persist remoteFolderId metadata
                syncDao.upsertMetadata(
                    SyncMetadata(SyncMetadata.KEY_REMOTE_FOLDER_ID, manifest.remoteFolderId)
                )

                val summary =
                    SyncSummary(
                        uploadedNotes = uploadedNotes,
                        downloadedNotes = downloadedNotes,
                        deletedNotes = deletedNotes,
                        uploadedAttachments = attachmentStats.uploaded,
                        downloadedAttachments = attachmentStats.downloaded,
                        conflictsCreated = conflictsCreated,
                        labelsUpdated = labelsUpdated,
                        corruptFiles = corruptFiles.toList(),
                        syncedAt = clock(),
                    )
                val elapsedMs = (summary.syncedAt - startMs).coerceAtLeast(0L)
                AppLogger.i(
                    TAG,
                    "Sync finished in ${elapsedMs}ms: uploaded=$uploadedNotes, downloaded=$downloadedNotes, deleted=$deletedNotes, conflicts=$conflictsCreated, labelsUpdated=$labelsUpdated, attachmentsUp=${attachmentStats.uploaded}, attachmentsDown=${attachmentStats.downloaded}, corruptFiles=${corruptFiles.size}",
                )
                summary
            }
        }

    private enum class PushOutcome {
        UPLOADED,
        CONVERGED,
        DOWNLOADED_INSTEAD,
    }

    private data class NotePushStats(
        val uploaded: Int = 0,
        val downloaded: Int = 0,
        val conflicts: Int = 0,
    )

    private suspend fun pushNoteWithRetry(
        credentials: WebDavCredentials,
        syncId: String,
        initialNote: BaseNote,
        initialState: NoteSyncState,
        deviceId: String,
        encryptionKey: ByteArray?,
        syncIdToLocalId: MutableMap<String, Long>,
        localIdToSyncId: MutableMap<Long, String>,
        initialLocalNotes: MutableMap<Long, BaseNote>,
        statesBySyncId: MutableMap<String, NoteSyncState>,
        downloadedLocalIds: MutableList<Long>,
        now: Long,
    ): NotePushStats {
        val syncDao = database.getSyncDao()
        var currentNote = initialNote
        var currentState = initialState
        var conflicts = 0
        var downloaded = 0

        for (attempt in 1..MAX_CONFLICT_RETRIES) {
            val payload = NoteSyncSerializer.toPayload(currentNote, localIdToSyncId)
            val currentHash = NoteSyncSerializer.computeCanonicalHash(payload)
            val nextRevision = currentState.lastSyncedRevision + 1L
            val record =
                RemoteNoteRecord(
                    schemaVersion = CURRENT_NOTE_SCHEMA_VERSION,
                    syncId = syncId,
                    revision = nextRevision,
                    updatedByDeviceId = deviceId,
                    deleted = false,
                    deletedAt = null,
                    note = payload,
                )
            val path = notePath(syncId)
            val bytes = encodeRecord(record, RemoteNoteRecord.serializer(), encryptionKey, path)
            val putRes =
                webDavClient
                    .put(
                        credentials = credentials,
                        relativePath = path,
                        bytes = bytes,
                        ifMatch = currentState.lastSyncedEtag,
                        ifNoneMatchStar = currentState.lastSyncedEtag == null,
                    )
                    .getOrThrow()

            when (putRes) {
                is PutResult.Success -> {
                    val finalEtag =
                        putRes.etag ?: webDavClient.headEtag(credentials, path).getOrNull()
                    val updatedState =
                        currentState.copy(
                            lastSyncedHash = currentHash,
                            lastSyncedEtag = finalEtag,
                            lastSyncedRevision = nextRevision,
                            lastSyncedModifiedAt = currentNote.modifiedTimestamp,
                            isDeleted = false,
                            deletedAt = null,
                            pendingTombstoneUpload = false,
                        )
                    syncDao.upsertNoteState(updatedState)
                    statesBySyncId[syncId] = updatedState
                    return NotePushStats(
                        uploaded = 1,
                        downloaded = downloaded,
                        conflicts = conflicts,
                    )
                }
                is PutResult.PreconditionFailed -> {
                    AppLogger.w(
                        TAG,
                        "PreconditionFailed (412) pushing note $syncId (attempt $attempt/$MAX_CONFLICT_RETRIES); refetching remote",
                    )
                    // Concurrent modification detected by server (412) -> re-fetch and resolve
                    val fetched = webDavClient.get(credentials, path).getOrThrow()
                    if (fetched == null) {
                        currentState = currentState.copy(lastSyncedEtag = null)
                        continue
                    }
                    val remoteRecord =
                        decodeRecord(
                            fetched.bytes,
                            RemoteNoteRecord.serializer(),
                            encryptionKey,
                            path,
                        )
                    val remoteEtag = fetched.etag
                    if (remoteRecord.deleted) {
                        // FR-011: Local unsynced edit wins over remote delete
                        currentState =
                            currentState.copy(
                                lastSyncedEtag = remoteEtag,
                                lastSyncedRevision =
                                    maxOf(currentState.lastSyncedRevision, remoteRecord.revision),
                            )
                    } else if (remoteRecord.note != null) {
                        val remoteHash = NoteSyncSerializer.computeCanonicalHash(remoteRecord.note)
                        if (remoteHash == currentHash) {
                            val converged =
                                currentState.copy(
                                    lastSyncedHash = currentHash,
                                    lastSyncedEtag = remoteEtag,
                                    lastSyncedRevision = remoteRecord.revision,
                                    lastSyncedModifiedAt = remoteRecord.note.modifiedTimestamp,
                                )
                            syncDao.upsertNoteState(converged)
                            statesBySyncId[syncId] = converged
                            return NotePushStats(
                                uploaded = 0,
                                downloaded = downloaded,
                                conflicts = conflicts,
                            )
                        } else {
                            val created =
                                resolveConflictWithCopy(
                                    syncId = syncId,
                                    localNote = currentNote,
                                    localState = currentState,
                                    remoteRecord = remoteRecord,
                                    remoteEtag = remoteEtag,
                                    syncIdToLocalId = syncIdToLocalId,
                                    localIdToSyncId = localIdToSyncId,
                                    initialLocalNotes = initialLocalNotes,
                                    statesBySyncId = statesBySyncId,
                                    downloadedLocalIds = downloadedLocalIds,
                                    now = now,
                                )
                            if (created != null) conflicts++
                            currentState = statesBySyncId[syncId]!!
                            currentNote = initialLocalNotes[currentNote.id] ?: currentNote
                            // If remote won the primary slot, our local copy is now a separate
                            // conflict note
                            if (currentState.lastSyncedHash == remoteHash) {
                                downloaded++
                                return NotePushStats(
                                    uploaded = 0,
                                    downloaded = downloaded,
                                    conflicts = conflicts,
                                )
                            }
                        }
                    }
                }
            }
        }
        throw SyncException(
            SyncError.Unexpected("Exceeded conflict retries while uploading note $syncId")
        )
    }

    private suspend fun pushTombstoneWithRetry(
        credentials: WebDavCredentials,
        syncId: String,
        initialState: NoteSyncState,
        deviceId: String,
        encryptionKey: ByteArray?,
        syncIdToLocalId: MutableMap<String, Long>,
        localIdToSyncId: MutableMap<Long, String>,
        initialLocalNotes: MutableMap<Long, BaseNote>,
        statesBySyncId: MutableMap<String, NoteSyncState>,
        downloadedLocalIds: MutableList<Long>,
        now: Long,
    ): PushOutcome {
        val syncDao = database.getSyncDao()
        val baseNoteDao = database.getBaseNoteDao()
        var currentState = initialState
        val path = notePath(syncId)

        for (attempt in 1..MAX_CONFLICT_RETRIES) {
            val nextRevision = currentState.lastSyncedRevision + 1L
            val tombstone =
                RemoteNoteRecord(
                    schemaVersion = CURRENT_NOTE_SCHEMA_VERSION,
                    syncId = syncId,
                    revision = nextRevision,
                    updatedByDeviceId = deviceId,
                    deleted = true,
                    deletedAt = currentState.deletedAt ?: now,
                    note = null,
                )
            val bytes = encodeRecord(tombstone, RemoteNoteRecord.serializer(), encryptionKey, path)
            val putRes =
                webDavClient
                    .put(
                        credentials = credentials,
                        relativePath = path,
                        bytes = bytes,
                        ifMatch = currentState.lastSyncedEtag,
                        ifNoneMatchStar = currentState.lastSyncedEtag == null,
                    )
                    .getOrThrow()

            when (putRes) {
                is PutResult.Success -> {
                    val finalEtag =
                        putRes.etag ?: webDavClient.headEtag(credentials, path).getOrNull()
                    val done =
                        currentState.copy(
                            lastSyncedEtag = finalEtag,
                            lastSyncedRevision = nextRevision,
                            pendingTombstoneUpload = false,
                        )
                    syncDao.upsertNoteState(done)
                    statesBySyncId[syncId] = done
                    return PushOutcome.UPLOADED
                }
                is PutResult.PreconditionFailed -> {
                    AppLogger.w(
                        TAG,
                        "PreconditionFailed (412) pushing tombstone $syncId (attempt $attempt/$MAX_CONFLICT_RETRIES); refetching remote",
                    )
                    val fetched = webDavClient.get(credentials, path).getOrThrow()
                    if (fetched == null) {
                        currentState = currentState.copy(lastSyncedEtag = null)
                        continue
                    }
                    val remote =
                        decodeRecord(
                            fetched.bytes,
                            RemoteNoteRecord.serializer(),
                            encryptionKey,
                            path,
                        )
                    if (remote.deleted) {
                        val done =
                            currentState.copy(
                                lastSyncedEtag = fetched.etag,
                                lastSyncedRevision =
                                    maxOf(currentState.lastSyncedRevision, remote.revision),
                                pendingTombstoneUpload = false,
                            )
                        syncDao.upsertNoteState(done)
                        statesBySyncId[syncId] = done
                        return PushOutcome.CONVERGED
                    } else if (remote.note != null) {
                        // FR-011: Remote was edited concurrently while local deleted -> restore
                        // remote edit
                        val restored =
                            NoteSyncSerializer.toBaseNote(
                                remote.note,
                                existingLocalId = 0L,
                                syncIdToLocalId = syncIdToLocalId,
                            )
                        val insertedId = baseNoteDao.insertSafe(restored)
                        val insertedNote = restored.copy(id = insertedId)
                        initialLocalNotes[insertedId] = insertedNote
                        localIdToSyncId[insertedId] = syncId
                        syncIdToLocalId[syncId] = insertedId
                        downloadedLocalIds.add(insertedId)
                        val restoredState =
                            NoteSyncState(
                                syncId = syncId,
                                noteId = insertedId,
                                lastSyncedHash =
                                    NoteSyncSerializer.computeCanonicalHash(remote.note),
                                lastSyncedEtag = fetched.etag,
                                lastSyncedRevision = remote.revision,
                                lastSyncedModifiedAt = remote.note.modifiedTimestamp,
                                isDeleted = false,
                                deletedAt = null,
                                pendingTombstoneUpload = false,
                            )
                        syncDao.upsertNoteState(restoredState)
                        statesBySyncId[syncId] = restoredState
                        return PushOutcome.DOWNLOADED_INSTEAD
                    }
                }
            }
        }
        throw SyncException(
            SyncError.Unexpected("Exceeded conflict retries while uploading tombstone $syncId")
        )
    }

    /**
     * Resolves a concurrent edit conflict (FR-010 Option A): keeps the version with the newer
     * `modifiedTimestamp` under [syncId], and creates a separate clearly labeled conflict copy note
     * with a new `syncId` for the competing version so zero user edits are ever lost.
     */
    private suspend fun resolveConflictWithCopy(
        syncId: String,
        localNote: BaseNote,
        localState: NoteSyncState,
        remoteRecord: RemoteNoteRecord,
        remoteEtag: String?,
        syncIdToLocalId: MutableMap<String, Long>,
        localIdToSyncId: MutableMap<Long, String>,
        initialLocalNotes: MutableMap<Long, BaseNote>,
        statesBySyncId: MutableMap<String, NoteSyncState>,
        downloadedLocalIds: MutableList<Long>,
        now: Long,
    ): BaseNote? {
        val remotePayload = remoteRecord.note ?: return null
        val baseNoteDao = database.getBaseNoteDao()
        val syncDao = database.getSyncDao()

        val remoteAsBaseNote =
            NoteSyncSerializer.toBaseNote(
                remotePayload,
                existingLocalId = localNote.id,
                syncIdToLocalId = syncIdToLocalId,
            )
        val localWinsPrimary = localNote.modifiedTimestamp > remotePayload.modifiedTimestamp
        val conflictTag = formatConflictTag(now)
        val conflictSyncId = UUID.randomUUID().toString()

        val loserNote =
            if (localWinsPrimary) {
                // Local wins primary -> save remote version as conflict copy; primary stays dirty
                // for upload
                val conflictTitle = buildConflictTitle(remoteAsBaseNote.title, conflictTag)
                val copyNote = remoteAsBaseNote.copy(id = 0L, title = conflictTitle)
                val copyId = baseNoteDao.insertSafe(copyNote)
                val savedCopy = copyNote.copy(id = copyId)
                initialLocalNotes[copyId] = savedCopy
                downloadedLocalIds.add(copyId)

                val copyState =
                    NoteSyncState(
                        syncId = conflictSyncId,
                        noteId = copyId,
                        lastSyncedHash = "",
                        lastSyncedEtag = null,
                        lastSyncedRevision = 0L,
                        lastSyncedModifiedAt = 0L,
                        isDeleted = false,
                        deletedAt = null,
                        pendingTombstoneUpload = false,
                    )
                syncDao.upsertNoteState(copyState)
                statesBySyncId[conflictSyncId] = copyState
                localIdToSyncId[copyId] = conflictSyncId
                syncIdToLocalId[conflictSyncId] = copyId

                // Update primary state's ETag & revision so Pass 3 pushes localNote cleanly on top
                // of remote
                val updatedPrimary =
                    localState.copy(
                        lastSyncedEtag = remoteEtag,
                        lastSyncedRevision =
                            maxOf(localState.lastSyncedRevision, remoteRecord.revision),
                    )
                syncDao.upsertNoteState(updatedPrimary)
                statesBySyncId[syncId] = updatedPrimary
                savedCopy
            } else {
                // Remote wins primary -> update primary local note to remote, save local edit as
                // conflict copy
                val conflictTitle = buildConflictTitle(localNote.title, conflictTag)
                val copyNote = localNote.copy(id = 0L, title = conflictTitle)
                val copyId = baseNoteDao.insertSafe(copyNote)
                val savedCopy = copyNote.copy(id = copyId)
                initialLocalNotes[copyId] = savedCopy

                val copyState =
                    NoteSyncState(
                        syncId = conflictSyncId,
                        noteId = copyId,
                        lastSyncedHash = "",
                        lastSyncedEtag = null,
                        lastSyncedRevision = 0L,
                        lastSyncedModifiedAt = 0L,
                        isDeleted = false,
                        deletedAt = null,
                        pendingTombstoneUpload = false,
                    )
                syncDao.upsertNoteState(copyState)
                statesBySyncId[conflictSyncId] = copyState
                localIdToSyncId[copyId] = conflictSyncId
                syncIdToLocalId[conflictSyncId] = copyId

                baseNoteDao.insertSafe(remoteAsBaseNote)
                initialLocalNotes[localNote.id] = remoteAsBaseNote
                downloadedLocalIds.add(localNote.id)

                val remoteHash = NoteSyncSerializer.computeCanonicalHash(remotePayload)
                val updatedPrimary =
                    localState.copy(
                        lastSyncedHash = remoteHash,
                        lastSyncedEtag = remoteEtag,
                        lastSyncedRevision = remoteRecord.revision,
                        lastSyncedModifiedAt = remotePayload.modifiedTimestamp,
                    )
                syncDao.upsertNoteState(updatedPrimary)
                statesBySyncId[syncId] = updatedPrimary
                savedCopy
            }
        return loserNote
    }

    private fun buildConflictTitle(originalTitle: String, conflictTag: String): String {
        val base = originalTitle.trim()
        return if (base.isEmpty()) conflictTag else "$base ($conflictTag)"
    }

    private fun formatConflictTag(timestamp: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return "${conflictSuffixProvider()} ${fmt.format(Date(timestamp))}"
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun handshakeManifest(
        credentials: WebDavCredentials,
        encryptionEnabled: Boolean,
        passphrase: String,
    ): Pair<RemoteManifest, ByteArray?> {
        val existingBytes = webDavClient.get(credentials, MANIFEST_PATH).getOrThrow()
        if (existingBytes != null) {
            return validateManifest(existingBytes.bytes, encryptionEnabled, passphrase)
        }

        // Initialize new remote folder manifest
        val folderId = UUID.randomUUID().toString()
        val (manifest, key) =
            if (encryptionEnabled) {
                if (passphrase.isBlank()) {
                    throw SyncException(SyncError.PassphraseRequired)
                }
                val salt = crypto.generateSalt()
                val saltBase64 = Base64.encode(salt)
                val derived = crypto.deriveKey(passphrase, salt, kdfIterations)
                val verifier = crypto.createVerifier(derived)
                cachedKey =
                    CachedDerivedKey(folderId, passphrase, saltBase64, kdfIterations, derived)
                RemoteManifest(
                    formatVersion = CURRENT_SYNC_FORMAT_VERSION,
                    remoteFolderId = folderId,
                    createdAt = clock(),
                    encryptionMode = EncryptionMode.E2EE_AES256_GCM_PBKDF2_SHA256,
                    kdfSalt = saltBase64,
                    kdfIterations = kdfIterations,
                    keyVerifier = verifier,
                ) to derived
            } else {
                RemoteManifest(
                    formatVersion = CURRENT_SYNC_FORMAT_VERSION,
                    remoteFolderId = folderId,
                    createdAt = clock(),
                    encryptionMode = EncryptionMode.NONE,
                ) to null
            }

        val manifestBytes =
            json.encodeToString(RemoteManifest.serializer(), manifest).encodeToByteArray()
        val putResult =
            webDavClient
                .put(
                    credentials = credentials,
                    relativePath = MANIFEST_PATH,
                    bytes = manifestBytes,
                    ifNoneMatchStar = true,
                )
                .getOrThrow()
        return when (putResult) {
            is PutResult.Success -> manifest to key
            is PutResult.PreconditionFailed -> {
                // Another device initialized manifest simultaneously -> re-GET and validate
                val raced =
                    webDavClient.get(credentials, MANIFEST_PATH).getOrThrow()
                        ?: throw SyncException(SyncError.Unexpected("Manifest disappeared on race"))
                validateManifest(raced.bytes, encryptionEnabled, passphrase)
            }
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun validateManifest(
        bytes: ByteArray,
        localEncryptionEnabled: Boolean,
        passphrase: String,
    ): Pair<RemoteManifest, ByteArray?> {
        val manifest = runCatching {
            json.decodeFromString(RemoteManifest.serializer(), bytes.decodeToString())
        }
            .getOrElse {
                val headHex = bytes.take(16).joinToString(" ") { b -> "%02x".format(b) }
                val reason = "Invalid remote manifest: ${it.message}"
                AppLogger.e(
                    TAG,
                    "Invalid remote manifest at '$MANIFEST_PATH' (${bytes.size} bytes, headHex=[$headHex]): ${it.message}",
                    it,
                )
                throw SyncException(
                    SyncError.CorruptRemoteFiles(
                        listOf(
                            CorruptRemoteFile(
                                relativePath = MANIFEST_PATH,
                                reason = reason,
                                details = it.stackTraceToString().trim(),
                            )
                        )
                    ),
                    message = reason,
                    cause = it,
                )
            }

        if (manifest.formatVersion > CURRENT_SYNC_FORMAT_VERSION) {
            throw SyncException(SyncError.UnsupportedRemoteFormat(manifest.formatVersion))
        }

        return when (manifest.encryptionMode) {
            EncryptionMode.NONE -> {
                if (localEncryptionEnabled) {
                    throw SyncException(SyncError.EncryptionModeMismatch(remoteEncrypted = false))
                }
                clearCachedKey()
                manifest to null
            }
            EncryptionMode.E2EE_AES256_GCM_PBKDF2_SHA256 -> {
                if (!encryptionFeatureEnabled) {
                    throw SyncException(SyncError.EncryptionModeMismatch(remoteEncrypted = true))
                }
                if (passphrase.isBlank()) {
                    throw SyncException(SyncError.PassphraseRequired)
                }
                val saltB64 =
                    manifest.kdfSalt
                        ?: throw SyncException(
                            SyncError.Unexpected("Encrypted manifest missing KDF salt")
                        )
                val verifier =
                    manifest.keyVerifier
                        ?: throw SyncException(
                            SyncError.Unexpected("Encrypted manifest missing key verifier")
                        )

                val cached = cachedKey
                val key =
                    if (
                        cached != null &&
                            cached.remoteFolderId == manifest.remoteFolderId &&
                            cached.passphrase == passphrase &&
                            cached.saltBase64 == saltB64 &&
                            cached.iterations == manifest.kdfIterations
                    ) {
                        cached.keyBytes
                    } else {
                        val salt = Base64.decode(saltB64)
                        val derived = crypto.deriveKey(passphrase, salt, manifest.kdfIterations)
                        if (!crypto.verifyKey(verifier, derived)) {
                            derived.fill(0)
                            throw SyncException(SyncError.InvalidPassphrase)
                        }
                        clearCachedKey()
                        cachedKey =
                            CachedDerivedKey(
                                manifest.remoteFolderId,
                                passphrase,
                                saltB64,
                                manifest.kdfIterations,
                                derived,
                            )
                        derived
                    }
                manifest to key
            }
        }
    }

    private suspend fun syncLabels(
        credentials: WebDavCredentials,
        encryptionKey: ByteArray?,
    ): Boolean {
        val syncDao = database.getSyncDao()
        val lastLabelsEtag = syncDao.getMetadata(SyncMetadata.KEY_LABELS_ETAG)
        val merger = LabelSyncMerger(database)

        for (attempt in 1..MAX_CONFLICT_RETRIES) {
            val conditionalGet =
                if (attempt == 1 && lastLabelsEtag != null) {
                    webDavClient
                        .get(credentials, LABELS_PATH, ifNoneMatch = lastLabelsEtag)
                        .getOrThrow()
                } else {
                    webDavClient.get(credentials, LABELS_PATH).getOrThrow()
                }

            val remoteCatalog: RemoteLabelCatalog?
            val remoteEtag: String?

            if (attempt == 1 && lastLabelsEtag != null && conditionalGet == null) {
                // Either 304 Not Modified or 404. Check if local labels changed before skipping.
                val headEtag = webDavClient.headEtag(credentials, LABELS_PATH).getOrNull()
                if (
                    headEtag != null &&
                        WebDavXmlParser.normalizeEtag(headEtag) ==
                            WebDavXmlParser.normalizeEtag(lastLabelsEtag)
                ) {
                    val localLabels = database.getLabelDao().getAll()
                    val states = syncDao.getAllLabelStates()
                    val localHash = computeLocalLabelsHash(syncDao)
                    val lastHash = syncDao.getMetadata(SyncMetadata.KEY_LABELS_HASH)
                    if (lastHash != null && localHash == lastHash && states.isNotEmpty()) {
                        return false
                    }
                    // Local labels changed -> fetch full remote catalog before merging & pushing
                    val full = webDavClient.get(credentials, LABELS_PATH).getOrThrow()
                    remoteCatalog = full?.let {
                        decodeRecord(
                            it.bytes,
                            RemoteLabelCatalog.serializer(),
                            encryptionKey,
                            LABELS_PATH,
                        )
                    }
                    remoteEtag = full?.etag
                } else {
                    remoteCatalog = null
                    remoteEtag = null
                }
            } else {
                remoteCatalog = conditionalGet?.let {
                    decodeRecord(
                        it.bytes,
                        RemoteLabelCatalog.serializer(),
                        encryptionKey,
                        LABELS_PATH,
                    )
                }
                remoteEtag = conditionalGet?.etag
            }

            val merge = merger.mergeAndApply(remoteCatalog, now = clock())
            if (!merge.remoteNeedsUpload) {
                if (remoteEtag != null) {
                    syncDao.upsertMetadata(SyncMetadata(SyncMetadata.KEY_LABELS_ETAG, remoteEtag))
                }
                syncDao.upsertMetadata(
                    SyncMetadata(SyncMetadata.KEY_LABELS_HASH, computeLocalLabelsHash(syncDao))
                )
                return merge.localUpdated
            }

            val bytes =
                encodeRecord(
                    merge.mergedCatalog,
                    RemoteLabelCatalog.serializer(),
                    encryptionKey,
                    LABELS_PATH,
                )
            val putRes =
                webDavClient
                    .put(
                        credentials = credentials,
                        relativePath = LABELS_PATH,
                        bytes = bytes,
                        ifMatch = remoteEtag,
                        ifNoneMatchStar = remoteEtag == null,
                    )
                    .getOrThrow()

            when (putRes) {
                is PutResult.Success -> {
                    val newEtag =
                        putRes.etag ?: webDavClient.headEtag(credentials, LABELS_PATH).getOrNull()
                    if (newEtag != null) {
                        syncDao.upsertMetadata(SyncMetadata(SyncMetadata.KEY_LABELS_ETAG, newEtag))
                    }
                    syncDao.upsertMetadata(
                        SyncMetadata(SyncMetadata.KEY_LABELS_HASH, computeLocalLabelsHash(syncDao))
                    )
                    return true
                }
                is PutResult.PreconditionFailed -> continue
            }
        }
        return false
    }

    private suspend fun computeLocalLabelsHash(
        syncDao: com.philkes.notallyx.feature.sync.data.SyncDao
    ): String {
        val sb = StringBuilder()
        val labels = database.getLabelDao().getArrayOfAll()
        labels.forEach { sb.append(it).append('|') }
        syncDao
            .getAllLabelStates()
            .sortedBy { it.syncId }
            .forEach {
                sb.append(it.syncId)
                    .append(':')
                    .append(it.labelValue)
                    .append(':')
                    .append(it.lastSyncedOrder)
                    .append(':')
                    .append(it.isDeleted)
                    .append(';')
            }
        return NoteSyncSerializer.sha256Hex(sb.toString().encodeToByteArray())
    }

    private suspend fun getOrCreateDeviceId(): String {
        val syncDao = database.getSyncDao()
        return syncDao.getMetadata(SyncMetadata.KEY_DEVICE_ID)
            ?: UUID.randomUUID().toString().also { id ->
                syncDao.upsertMetadata(SyncMetadata(SyncMetadata.KEY_DEVICE_ID, id))
            }
    }

    private suspend fun <T> encodeRecord(
        value: T,
        serializer: KSerializer<T>,
        key: ByteArray?,
        relativePath: String,
    ): ByteArray {
        val plainBytes = json.encodeToString(serializer, value).encodeToByteArray()
        return if (key != null) {
            val env = crypto.encrypt(plainBytes, key, aad = relativePath)
            json.encodeToString(EncryptedEnvelope.serializer(), env).encodeToByteArray()
        } else {
            plainBytes
        }
    }

    private class CorruptRemoteFileException(
        val corruptFile: CorruptRemoteFile,
        cause: Throwable,
    ) : Exception("${corruptFile.relativePath}: ${corruptFile.reason}", cause)

    private suspend fun <T> decodeRecord(
        bytes: ByteArray,
        serializer: KSerializer<T>,
        key: ByteArray?,
        relativePath: String,
    ): T {
        val plainBytes =
            if (key != null) {
                val env = runCatching {
                    json.decodeFromString(
                        EncryptedEnvelope.serializer(),
                        bytes.decodeToString(),
                    )
                }
                    .getOrElse {
                        val headHex = bytes.take(16).joinToString(" ") { b -> "%02x".format(b) }
                        val reason =
                            "Malformed encrypted record (${bytes.size} bytes, headHex=[$headHex]): ${it.message}"
                        AppLogger.e(TAG, "Failed to parse '$relativePath': $reason", it)
                        throw CorruptRemoteFileException(
                            CorruptRemoteFile(
                                relativePath = relativePath,
                                reason = reason,
                                details = it.stackTraceToString().trim(),
                            ),
                            cause = it,
                        )
                    }
                runCatching { crypto.decrypt(env, key, aad = relativePath) }
                    .getOrElse {
                        AppLogger.e(
                            TAG,
                            "Failed to decrypt record at '$relativePath': ${it.message}",
                            it,
                        )
                        throw SyncException(SyncError.InvalidPassphrase, cause = it)
                    }
            } else {
                bytes
            }
        return runCatching { json.decodeFromString(serializer, plainBytes.decodeToString()) }
            .getOrElse { e ->
                val headHex = plainBytes.take(16).joinToString(" ") { b -> "%02x".format(b) }
                val reason = "${e.message} (${plainBytes.size} bytes, headHex=[$headHex])"
                val detailMessage = "Failed to parse remote file '$relativePath': $reason"
                AppLogger.e(TAG, detailMessage, e)
                throw CorruptRemoteFileException(
                    CorruptRemoteFile(
                        relativePath = relativePath,
                        reason = reason,
                        details = e.stackTraceToString().trim(),
                    ),
                    cause = e,
                )
            }
    }

    companion object {
        private const val TAG = "SyncEngine"
        const val MANIFEST_PATH = "manifest.json"
        const val LABELS_PATH = "labels.json"
        const val NOTES_DIR = "notes"
        const val MAX_CONFLICT_RETRIES = 3

        fun notePath(syncId: String): String = "$NOTES_DIR/$syncId.json"
    }
}
