package com.philkes.notallyx.core.database

import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomRawQuery
import androidx.room3.migration.Migration
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.dao.CommonDao
import com.philkes.notallyx.data.dao.LabelDao
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.feature.sync.data.LabelSyncState
import com.philkes.notallyx.feature.sync.data.NoteSyncState
import com.philkes.notallyx.feature.sync.data.SyncDao
import com.philkes.notallyx.feature.sync.data.SyncMetadata
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@ColumnTypeConverters(Converters::class)
@Database(
    entities =
        [
            BaseNote::class,
            Label::class,
            NoteSyncState::class,
            LabelSyncState::class,
            SyncMetadata::class,
        ],
    version = NotallyDatabase.DATABASE_VERSION,
)
actual abstract class NotallyDatabase : RoomDatabase() {

    actual abstract fun getLabelDao(): LabelDao

    actual abstract fun getCommonDao(): CommonDao

    actual abstract fun getBaseNoteDao(): BaseNoteDao

    actual abstract fun getSyncDao(): SyncDao

    actual suspend fun checkpoint(): Boolean {
        return try {
            val result = getBaseNoteDao().query(RoomRawQuery("pragma wal_checkpoint(TRUNCATE)"))
            result == 0
        } catch (_: Exception) {
            false
        }
    }

    actual suspend fun ping() = getBaseNoteDao().query(RoomRawQuery("SELECT 1")) == 1

    actual companion object {

        actual const val DATABASE_NAME = "NotallyDatabase"
        actual const val DATABASE_VERSION = 12
        actual const val FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB = false

        actual val ALL_MIGRATIONS: Array<Migration>
            get() = NotallyDatabaseMigrations.ALL_MIGRATIONS

        actual val instance: StateFlow<NotallyDatabase?>
            field = MutableStateFlow(null)
        @Volatile private var replacementInProgress = false

        actual fun getCurrentDatabaseFile(
            pathProvider: PathProvider,
            dataInPublicFolder: Boolean,
        ): File {
            return pathProvider.getDatabaseFile(DATABASE_NAME, dataInPublicFolder)
        }

        actual fun getCurrentDatabaseFiles(
            pathProvider: PathProvider,
            dataInPublicFolder: Boolean,
        ): List<File> {
            return pathProvider.getDatabaseFiles(DATABASE_NAME, dataInPublicFolder)
        }

        actual fun getExternalDatabaseFile(pathProvider: PathProvider): File {
            return pathProvider.getDatabaseFile(DATABASE_NAME, dataInPublicFolder = true)
        }

        actual fun getExternalDatabaseFiles(pathProvider: PathProvider): List<File> {
            return pathProvider.getDatabaseFiles(DATABASE_NAME, dataInPublicFolder = true)
        }

        actual fun getInternalDatabaseFile(pathProvider: PathProvider): File {
            return pathProvider.getDatabaseFile(DATABASE_NAME, dataInPublicFolder = false)
        }

        actual fun getInternalDatabaseFiles(pathProvider: PathProvider): List<File> {
            return pathProvider.getDatabaseFiles(DATABASE_NAME, dataInPublicFolder = false)
        }

        actual fun builder(
            driverFactory: DatabaseDriverFactory,
            dataInPublic: Boolean,
            inMemory: Boolean,
        ): Builder<NotallyDatabase> {
            return driverFactory
                .createBuilder<NotallyDatabase>(DATABASE_NAME, dataInPublic, inMemory)
                .setDriver(driverFactory.createDriver(DATABASE_NAME, dataInPublic))
                .setJournalMode(JournalMode.TRUNCATE)
                .addMigrations(*ALL_MIGRATIONS)
        }

        actual fun createDatabase(
            driverFactory: DatabaseDriverFactory,
            dataInPublic: Boolean,
            inMemory: Boolean,
        ): NotallyDatabase {
            return builder(driverFactory, dataInPublic, inMemory).build()
        }

        actual fun clearInstance() {
            synchronized(this) {
                instance.value?.let { database ->
                    instance.value = null
                    database.close()
                }
            }
        }

        actual fun startReplacement() {
            replacementInProgress = true
        }

        actual fun endReplacement() {
            replacementInProgress = false
        }

        actual fun isBeingReplaced() = replacementInProgress

        actual fun postInstance(notallyDatabase: NotallyDatabase) {
            synchronized(this) {
                instance.value = notallyDatabase
                replacementInProgress = false
            }
        }
    }
}
