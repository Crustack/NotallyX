package com.philkes.notallyx.desktop

import com.philkes.notallyx.core.database.NotallyDatabase
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin

/**
 * Coordinates clean Desktop application shutdown: flushes any active editor unsaved changes,
 * flushes the Room SQLite WAL to disk via [NotallyDatabase.checkpoint], closes the database handle
 * when requested, and stops Koin.
 */
object DesktopAppLifecycle {

    private val pendingFlushCallbacks = CopyOnWriteArrayList<() -> Unit>()

    fun registerPendingFlush(flush: () -> Unit): () -> Unit {
        pendingFlushCallbacks.add(flush)
        return { pendingFlushCallbacks.remove(flush) }
    }

    fun flushPendingEditors() {
        for (callback in pendingFlushCallbacks) {
            runCatching { callback() }
        }
    }

    fun checkpoint(database: NotallyDatabase): Boolean {
        flushPendingEditors()
        return runBlocking { database.checkpoint() }
    }

    fun shutdown(database: NotallyDatabase, closeDatabase: Boolean = false) {
        flushPendingEditors()
        runCatching {
            GlobalContext.getOrNull()
                ?.getOrNull<com.philkes.notallyx.desktop.reminder.DesktopReminderController>()
                ?.shutdown()
            GlobalContext.getOrNull()
                ?.getOrNull<com.philkes.notallyx.feature.sync.SyncCoordinator>()
                ?.stopObservingDatabase()
            GlobalContext.getOrNull()
                ?.getOrNull<com.philkes.notallyx.desktop.sync.DesktopSyncBackgroundScheduler>()
                ?.shutdown()
        }
        runBlocking { database.checkpoint() }
        if (closeDatabase) {
            runCatching { database.close() }
            NotallyDatabase.clearInstance()
        }
        if (GlobalContext.getOrNull() != null) {
            stopKoin()
        }
    }
}
