package com.philkes.notallyx.feature.migration.backup

import android.util.Log
import java.io.File
import kotlinx.coroutines.sync.withLock

private const val TAG = "CacheCleanupManager"

/**
 * Sweeps orphaned temporary backup, import, and export files left in [cacheDir] after abrupt
 * process kills or crashes, coordinated with active backup mutexes so live work is never deleted.
 */
object CacheCleanupManager {

    private val orphanFilePrefixes =
        listOf("export", "NotallyDatabase", "previous", "copy", "import_")
    private val orphanDirPrefixes = listOf("auto_backup_", "import_")
    private val orphanDirectoryNames = setOf("backup", "exported")

    suspend fun sweepOrphanedCache(
        cacheDir: File,
        isAudioRecordingActive: () -> Boolean = { false },
    ): Int {
        if (!cacheDir.exists() || !cacheDir.isDirectory) return 0
        return periodicBackupMutex.withLock {
            autoBackupOnSaveMutex.withLock { sweepUnlocked(cacheDir, isAudioRecordingActive) }
        }
    }

    internal fun sweepUnlocked(
        cacheDir: File,
        isAudioRecordingActive: () -> Boolean = { false },
    ): Int {
        var deletedCount = 0
        val children = cacheDir.listFiles() ?: return 0
        for (entry in children) {
            val name = entry.name
            val shouldDelete =
                when {
                    name == "audio_records" -> false
                    entry.isDirectory &&
                        (name in orphanDirectoryNames ||
                            orphanDirPrefixes.any { name.startsWith(it) }) -> true
                    entry.isFile && isOrphanFile(name) -> true
                    else -> false
                }
            if (shouldDelete) {
                val deleted = runCatching {
                    if (entry.isDirectory) entry.deleteRecursively() else entry.delete()
                }
                    .getOrDefault(false)
                if (deleted) {
                    deletedCount++
                } else {
                    runCatching {
                        Log.w(TAG, "Could not delete orphaned cache entry: ${entry.name}")
                    }
                }
            }
        }
        if (!isAudioRecordingActive()) {
            val staleAudio = File(File(cacheDir, "audio_records"), "Temp.m4a")
            if (staleAudio.exists() && runCatching { staleAudio.delete() }.getOrDefault(false)) {
                deletedCount++
            }
        }
        if (deletedCount > 0) {
            runCatching {
                Log.d(
                    TAG,
                    "Swept $deletedCount orphaned cache entries from ${cacheDir.absolutePath}",
                )
            }
        }
        return deletedCount
    }

    private fun isOrphanFile(name: String): Boolean {
        if (name.startsWith("export") && name.endsWith(".tmp")) return true
        if (name.startsWith("NotallyDatabase")) return true
        if ((name.startsWith("previous") || name.startsWith("copy")) && name.endsWith(".zip")) {
            return true
        }
        if (orphanFilePrefixes.any { name.startsWith(it) } && name.endsWith(".tmp")) return true
        return false
    }
}
