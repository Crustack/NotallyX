package com.philkes.notallyx.feature.migration.backup

import android.content.Context
import android.content.ContextWrapper
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.preference.NotallyXPreferences.Companion.EMPTY_PATH
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coalesced WorkManager worker for automatic backup on note save. Enqueued with
 * [androidx.work.ExistingWorkPolicy.REPLACE] so rapid note edits collapse into a single durable
 * background backup cycle instead of stacking concurrent staging directories.
 */
class AutoBackupOnSaveWorker(private val context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val wrapper = context.applicationContext as? ContextWrapper ?: ContextWrapper(context)
        val preferences = NotallyXPreferences.getInstance(wrapper)
        if (!preferences.backupOnSave.value) return Result.success()
        val backupPath = preferences.backupsFolder.value
        if (backupPath == EMPTY_PATH) return Result.success()

        val noteId = inputData.getLong(KEY_NOTE_ID, NO_NOTE_ID)
        val forceFullBackup = inputData.getBoolean(KEY_FORCE_FULL_BACKUP, false)
        val savedNote =
            if (!forceFullBackup && noteId > 0L) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        NotallyDatabase.getDatabase(wrapper).value?.getBaseNoteDao()?.get(noteId)
                    }
                        .getOrNull()
                }
            } else {
                null
            }

        withContext(Dispatchers.IO) {
            wrapper.autoBackupOnSave(backupPath, preferences.backupPassword.value, savedNote)
        }
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "com.philkes.notallyx.AutoBackupOnSaveWork"
        const val KEY_NOTE_ID = "note_id"
        const val KEY_FORCE_FULL_BACKUP = "force_full_backup"
        const val NO_NOTE_ID = -1L
    }
}
