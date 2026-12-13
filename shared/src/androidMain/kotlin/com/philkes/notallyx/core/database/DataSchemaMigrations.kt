package com.philkes.notallyx.core.database

import android.app.Application
import android.content.ContextWrapper
import androidx.sqlite.SQLiteException
import com.philkes.notallyx.core.common.NoteRepairUtils.truncateBodyAndFixSpans
import com.philkes.notallyx.core.common.NoteSplitUtils.splitOversizedExistingNoteForMigration
import com.philkes.notallyx.core.common.extensions.migrateAllAttachments
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.security.isEncryptedDatabase
import com.philkes.notallyx.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.philkes.notallyx.data.model.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "DataSchemaMigrations"

const val LATEST_DATA_SCHEMA = 3

class MigrationResult(val didWork: Boolean, val showBiometricWarning: Boolean = false)

/**
 * Runs pending data schema migrations synchronously and reports progress via [onProgressTitle].
 * Returns [MigrationResult] indicating if any migration work was executed and if a biometric
 * warning should be shown.
 */
suspend fun Application.runMigrations(onProgressTitle: (Int) -> Unit = {}): MigrationResult {
    val preferences = NotallyXPreferences.getInstance(this)
    val dataSchemaId = preferences.dataSchemaId.value
    var newDataSchemaId = dataSchemaId
    var didWork = false
    var showBiometricWarning = false

    withContext(Dispatchers.IO) {
        if (dataSchemaId < 1) {
            onProgressTitle(com.philkes.notallyx.R.string.migration_moving_attachments)
            moveAttachments(preferences)
            newDataSchemaId = 1
            didWork = true
        }
        if (newDataSchemaId < 2) {
            onProgressTitle(com.philkes.notallyx.R.string.migration_splitting_notes)
            splitOversizedNotes()
            newDataSchemaId = 2
            didWork = true
        }
        if (newDataSchemaId < 3) {
            val dbFile = NotallyDatabase.getCurrentDatabaseFile(this@runMigrations)
            if (preferences.isLockEnabled && dbFile.isEncryptedDatabase(this@runMigrations)) {
                if (NotallyDatabase.FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB) {
                    preferences.biometricLockEncryptsDb.save(true)
                    showBiometricWarning = true
                } else {
                    val decrypted =
                        NotallyDatabase.decryptDatabaseOnStartupIfNeeded(
                            this@runMigrations,
                            preferences,
                        )
                    preferences.biometricLockEncryptsDb.save(false)
                    if (!decrypted) {
                        showBiometricWarning = true
                    } else {
                        NotallyDatabase.postNewInstance(this@runMigrations)
                    }
                }
            }
            newDataSchemaId = 3
            didWork = true
        }
        if (didWork) {
            preferences.setDataSchemaId(newDataSchemaId)
        }
    }
    return MigrationResult(didWork, showBiometricWarning)
}

private fun Application.moveAttachments(preferences: NotallyXPreferences) {
    val toPrivate = !preferences.dataInPublicFolder.value
    val destination = if (toPrivate) "private" else "public"
    AppLogger.d(TAG, "Running migration 1: Moving attachments to $destination folder")
    try {
        val (moved, failed) = migrateAllAttachments(toPrivate)
        AppLogger.d(
            TAG,
            "Migration 1 finished. Moved $moved notes to $destination folder. Failed to move $failed notes.",
        )
    } catch (e: Exception) {
        if (toPrivate) {
            AppLogger.w(
                TAG,
                "Migration 1 encountered non-fatal external media issue while migrating to private storage: ${e.message}",
            )
        } else {
            throw e
        }
    }
}

/**
 * Migration 2 Split existing notes whose body exceeds the newly introduced MAX_BODY_SIZE_MB limit.
 * If a note is too long, create additional notes with the remaining text and append a link at the
 * end of each truncated note that points to the next note. The link text is included in the body
 * and must also fit within the size limit.
 */
suspend fun Application.splitOversizedNotes() {
    val db = NotallyDatabase.getDatabase(this@splitOversizedNotes as ContextWrapper).value ?: return
    splitOversizedNotes(db)
}

suspend fun splitOversizedNotes(db: NotallyDatabase) {
    AppLogger.d(
        TAG,
        "Running migration 2: Splitting notes exceeding the body size limit (limit: $MAX_BODY_CHAR_LENGTH characters)",
    )

    val dao = db.getBaseNoteDao()

    // ID-first to avoid loading huge rows into a single cursor; repair per-row if needed
    val ids = dao.getAllIds()
    var affected = 0
    var repaired = 0
    ids.forEach { id ->
        val original =
            try {
                dao.get(id)
            } catch (e: Exception) {
                if (e is SQLiteException || e.javaClass.simpleName == "SQLiteBlobTooBigException") {
                    // Repair the single offending row, then retry
                    AppLogger.e(
                        TAG,
                        "Note (id: $id) threw exception (${e.javaClass.simpleName}) since body is too large or corrupted to load. Repairing...",
                        e,
                    )
                    repaired += 1
                    try {
                        truncateBodyAndFixSpans(dao, id)
                        dao.get(id)
                    } catch (e2: Exception) {
                        AppLogger.e(TAG, "Note (id: $id) could not be repaired. Deleting...", e2)
                        try {
                            dao.delete(id)
                        } catch (_: Exception) {}
                        null
                    }
                } else {
                    throw e
                }
            }
        if (original == null) return@forEach
        if (original.type != Type.NOTE) return@forEach
        val bodyLen = original.body.length
        if (bodyLen <= MAX_BODY_CHAR_LENGTH) return@forEach

        affected += 1
        val created = splitOversizedExistingNoteForMigration(original, dao)
        AppLogger.d(
            TAG,
            "Note (id: ${original.id}, title: '${original.title}') split into ${created+1} notes (was: $bodyLen characters).",
        )
    }

    AppLogger.d(
        TAG,
        "Migration 2 finished. Processed $affected oversized notes. Repaired rows: $repaired",
    )
}
