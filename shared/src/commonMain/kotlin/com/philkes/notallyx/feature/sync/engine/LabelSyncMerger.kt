package com.philkes.notallyx.feature.sync.engine

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.feature.sync.data.LabelSyncState
import com.philkes.notallyx.feature.sync.data.SyncMetadata
import java.util.UUID
import kotlinx.coroutines.flow.first

data class LabelMergeResult(
    val mergedCatalog: RemoteLabelCatalog,
    val remoteNeedsUpload: Boolean,
    val localUpdated: Boolean,
)

/**
 * Merges the synchronized [RemoteLabelCatalog] with local Room [Label] and [LabelSyncState] rows.
 * Handles label additions, display order changes, label renames (propagating to local notes), and
 * label deletion tombstones.
 */
class LabelSyncMerger(private val database: NotallyDatabase) {

    suspend fun mergeAndApply(
        remoteCatalog: RemoteLabelCatalog?,
        now: Long = System.currentTimeMillis(),
    ): LabelMergeResult {
        val labelDao = database.getLabelDao()
        val commonDao = database.getCommonDao()
        val syncDao = database.getSyncDao()

        val localLabels = labelDao.getAll().first()
        val localByValue = localLabels.associateBy { it.value }
        val existingStates = syncDao.getAllLabelStates().toMutableList()
        val statesByValue =
            existingStates
                .filter { !it.isDeleted && it.labelValue != null }
                .associateBy { it.labelValue!! }

        // 1. Detect local permanent deletions of previously synced labels
        val updatedStates = mutableMapOf<String, LabelSyncState>()
        for (state in existingStates) {
            if (!state.isDeleted && state.labelValue != null && state.labelValue !in localByValue) {
                updatedStates[state.syncId] =
                    state.copy(labelValue = null, isDeleted = true, deletedAt = now)
            } else {
                updatedStates[state.syncId] = state
            }
        }

        // 2. Ensure every local label has a LabelSyncState
        val remoteActiveByValue = remoteCatalog?.labels?.associateBy { it.value }.orEmpty()
        for (local in localLabels) {
            if (local.value !in statesByValue) {
                val matchingRemote = remoteActiveByValue[local.value]
                val syncId = matchingRemote?.syncId ?: UUID.randomUUID().toString()
                if (syncId !in updatedStates) {
                    updatedStates[syncId] =
                        LabelSyncState(
                            syncId = syncId,
                            labelValue = local.value,
                            lastSyncedValue = local.value,
                            lastSyncedOrder = local.order,
                            isDeleted = false,
                            deletedAt = null,
                        )
                }
            }
        }

        val remoteActiveById = remoteCatalog?.labels?.associateBy { it.syncId }.orEmpty()
        val remoteDeletedById = remoteCatalog?.deletedLabels?.associateBy { it.syncId }.orEmpty()
        val remoteDeletedByValue = remoteCatalog?.deletedLabels?.associateBy { it.value }.orEmpty()

        val mergedActive = linkedMapOf<String, SyncedLabelEntry>()
        val mergedDeleted = linkedMapOf<String, DeletedLabelEntry>()
        var localUpdated = false

        val allIds = (updatedStates.keys + remoteActiveById.keys + remoteDeletedById.keys).toSet()

        for (syncId in allIds) {
            val localState = updatedStates[syncId]
            val localRow = localState?.labelValue?.let { localByValue[it] }
            val remoteEntry = remoteActiveById[syncId]
            val remoteDel = remoteDeletedById[syncId]

            when {
                // Locally deleted
                localState != null && localState.isDeleted -> {
                    val localDelAt = localState.deletedAt ?: now
                    if (remoteEntry != null && remoteEntry.updatedAt > localDelAt) {
                        // Remote was re-created/updated more recently than local delete
                        labelDao.insert(Label(remoteEntry.value, remoteEntry.order))
                        updatedStates[syncId] =
                            LabelSyncState(
                                syncId = syncId,
                                labelValue = remoteEntry.value,
                                lastSyncedValue = remoteEntry.value,
                                lastSyncedOrder = remoteEntry.order,
                                isDeleted = false,
                                deletedAt = null,
                            )
                        mergedActive[syncId] = remoteEntry
                        localUpdated = true
                    } else {
                        mergedDeleted[syncId] =
                            DeletedLabelEntry(
                                syncId = syncId,
                                value = localState.lastSyncedValue,
                                deletedAt = maxOf(localDelAt, remoteDel?.deletedAt ?: 0L),
                            )
                    }
                }
                // Remotely deleted
                remoteDel != null -> {
                    if (localRow != null) {
                        commonDao.deleteLabel(localRow.value)
                        localUpdated = true
                    }
                    updatedStates[syncId] =
                        LabelSyncState(
                            syncId = syncId,
                            labelValue = null,
                            lastSyncedValue = remoteDel.value,
                            lastSyncedOrder = localState?.lastSyncedOrder ?: 0,
                            isDeleted = true,
                            deletedAt = remoteDel.deletedAt,
                        )
                    mergedDeleted[syncId] = remoteDel
                }
                // Exists both locally and remotely (active)
                localRow != null && remoteEntry != null -> {
                    val localOrderChanged = localRow.order != localState.lastSyncedOrder
                    if (remoteEntry.value != localRow.value) {
                        // Remote renamed this label
                        commonDao.updateLabel(localRow.value, remoteEntry.value)
                        labelDao.update(Label(remoteEntry.value, remoteEntry.order))
                        localUpdated = true
                        updatedStates[syncId] =
                            localState.copy(
                                labelValue = remoteEntry.value,
                                lastSyncedValue = remoteEntry.value,
                                lastSyncedOrder = remoteEntry.order,
                            )
                        mergedActive[syncId] = remoteEntry
                    } else if (localOrderChanged) {
                        mergedActive[syncId] =
                            remoteEntry.copy(order = localRow.order, updatedAt = now)
                        updatedStates[syncId] = localState.copy(lastSyncedOrder = localRow.order)
                    } else if (remoteEntry.order != localRow.order) {
                        labelDao.update(Label(localRow.value, remoteEntry.order))
                        localUpdated = true
                        updatedStates[syncId] = localState.copy(lastSyncedOrder = remoteEntry.order)
                        mergedActive[syncId] = remoteEntry
                    } else {
                        mergedActive[syncId] = remoteEntry
                    }
                }
                // Only exists remotely (new remote label)
                remoteEntry != null -> {
                    val existingLocalSameName = localByValue[remoteEntry.value]
                    if (existingLocalSameName == null) {
                        labelDao.insert(Label(remoteEntry.value, remoteEntry.order))
                        localUpdated = true
                    } else if (existingLocalSameName.order != remoteEntry.order) {
                        labelDao.update(Label(remoteEntry.value, remoteEntry.order))
                        localUpdated = true
                    }
                    updatedStates[syncId] =
                        LabelSyncState(
                            syncId = syncId,
                            labelValue = remoteEntry.value,
                            lastSyncedValue = remoteEntry.value,
                            lastSyncedOrder = remoteEntry.order,
                            isDeleted = false,
                            deletedAt = null,
                        )
                    mergedActive[syncId] = remoteEntry
                }
                // Only exists locally (brand new local label)
                localRow != null -> {
                    // Check if remote previously deleted a label with this exact value before now
                    val prevDel = remoteDeletedByValue[localRow.value]
                    if (prevDel != null && prevDel.syncId == syncId) {
                        mergedDeleted[syncId] = prevDel
                    } else {
                        mergedActive[syncId] =
                            SyncedLabelEntry(
                                syncId = syncId,
                                value = localRow.value,
                                order = localRow.order,
                                updatedAt = now,
                            )
                    }
                }
            }
        }

        // Deduplicate mergedActive by label value (preferring highest updatedAt)
        val dedupedActive =
            mergedActive.values
                .groupBy { it.value }
                .values
                .map { group -> group.maxBy { it.updatedAt } }
                .sortedWith(compareByDescending<SyncedLabelEntry> { it.order }.thenBy { it.value })
        val sortedDeleted = mergedDeleted.values.sortedBy { it.syncId }

        syncDao.upsertLabelStates(updatedStates.values.toList())

        val remoteComparable = remoteCatalog?.let {
            it.labels.map { l -> Triple(l.syncId, l.value, l.order) } to
                it.deletedLabels.map { d -> Triple(d.syncId, d.value, d.deletedAt) }
        }
        val mergedComparable =
            dedupedActive.map { Triple(it.syncId, it.value, it.order) } to
                sortedDeleted.map { Triple(it.syncId, it.value, it.deletedAt) }

        val remoteNeedsUpload = remoteCatalog == null || remoteComparable != mergedComparable
        val nextRevision =
            if (remoteNeedsUpload) (remoteCatalog?.revision ?: 0L) + 1L else remoteCatalog.revision

        val finalCatalog =
            RemoteLabelCatalog(
                schemaVersion = CURRENT_LABEL_SCHEMA_VERSION,
                revision = nextRevision,
                updatedAt = if (remoteNeedsUpload) now else remoteCatalog.updatedAt,
                labels = dedupedActive,
                deletedLabels = sortedDeleted,
            )

        syncDao.upsertMetadata(
            SyncMetadata(SyncMetadata.KEY_LABELS_REVISION, finalCatalog.revision.toString())
        )

        return LabelMergeResult(
            mergedCatalog = finalCatalog,
            remoteNeedsUpload = remoteNeedsUpload,
            localUpdated = localUpdated,
        )
    }
}
