package com.philkes.notallyx.desktop

import com.philkes.notallyx.core.database.NotallyDatabase
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin

/**
 * Coordinates clean Desktop application shutdown: flushes the Room SQLite WAL to disk via
 * [NotallyDatabase.checkpoint], closes the database handle when requested, and stops Koin.
 */
object DesktopAppLifecycle {

    fun checkpoint(database: NotallyDatabase): Boolean = runBlocking { database.checkpoint() }

    fun shutdown(database: NotallyDatabase, closeDatabase: Boolean = false) {
        runCatching {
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
