package com.philkes.notallyx.core.common

import com.philkes.notallyx.data.model.BaseNote
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async

object Cache {

    var list: List<BaseNote> = ArrayList()

    @Volatile private var pendingNote: BaseNote? = null

    @Volatile private var pendingPrefetchId: Long = 0L

    @Volatile private var pendingPrefetch: Deferred<BaseNote?>? = null

    fun putPending(note: BaseNote) {
        pendingNote = note
        if (pendingPrefetchId == note.id) {
            pendingPrefetch?.cancel()
            pendingPrefetch = null
            pendingPrefetchId = 0L
        }
    }

    fun hasPendingOrInFlight(id: Long): Boolean {
        if (id <= 0L) return false
        if (pendingNote?.id == id) return true
        val deferred = pendingPrefetch
        return pendingPrefetchId == id && deferred != null && !deferred.isCancelled
    }

    /**
     * Starts an asynchronous background load for [id] (e.g. a truncated long note) on
     * [Dispatchers.IO] while navigation transitions to the editor. If it completes before the
     * editor mounts, [consumePending] returns it synchronously on frame 1; otherwise [awaitPending]
     * joins the in-flight load without issuing a duplicate DB query.
     */
    fun prefetch(id: Long, scope: CoroutineScope, loader: suspend () -> BaseNote?) {
        if (id <= 0L || hasPendingOrInFlight(id)) return
        pendingPrefetch?.cancel()
        pendingPrefetchId = id
        pendingPrefetch =
            scope.async(Dispatchers.IO) {
                val loaded = runCatching { loader() }.getOrNull()
                if (loaded != null && pendingPrefetchId == id) {
                    pendingNote = loaded
                }
                loaded
            }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun consumePending(id: Long): BaseNote? {
        val note = pendingNote
        if (note != null && note.id == id) {
            pendingNote = null
            if (pendingPrefetchId == id) {
                pendingPrefetch = null
                pendingPrefetchId = 0L
            }
            return note
        }
        val deferred = pendingPrefetch
        if (pendingPrefetchId == id && deferred != null && deferred.isCompleted) {
            pendingPrefetch = null
            pendingPrefetchId = 0L
            if (!deferred.isCancelled) {
                val completed = runCatching { deferred.getCompleted() }.getOrNull()
                if (completed != null) {
                    if (pendingNote?.id == id) pendingNote = null
                    return completed
                }
            }
        }
        return list.find { it.id == id }
    }

    suspend fun awaitPending(id: Long): BaseNote? {
        consumePending(id)?.let {
            return it
        }
        val deferred = pendingPrefetch
        if (pendingPrefetchId == id && deferred != null) {
            val loaded = runCatching { deferred.await() }.getOrNull()
            if (pendingPrefetch === deferred) {
                pendingPrefetch = null
                pendingPrefetchId = 0L
            }
            if (pendingNote?.id == id) {
                pendingNote = null
            }
            if (loaded != null) return loaded
        }
        return null
    }

    fun clearPending(id: Long? = null) {
        if (id == null || pendingNote?.id == id) {
            pendingNote = null
        }
        if (id == null || pendingPrefetchId == id) {
            pendingPrefetch?.cancel()
            pendingPrefetch = null
            pendingPrefetchId = 0L
        }
    }
}
