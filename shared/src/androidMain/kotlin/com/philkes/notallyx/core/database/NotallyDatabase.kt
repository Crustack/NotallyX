package com.philkes.notallyx.core.database

import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.VisibleForTesting
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.RoomRawQuery
import androidx.room3.migration.Migration
import com.philkes.notallyx.core.common.extensions.copyToLarge
import com.philkes.notallyx.core.common.extensions.migrateAllAttachments
import com.philkes.notallyx.core.platform.AndroidPathProvider
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.preference.BiometricLock
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.security.decryptDatabase
import com.philkes.notallyx.core.security.getInitializedCipherForDecryption
import com.philkes.notallyx.core.security.isEncryptedDatabase
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.dao.CommonDao
import com.philkes.notallyx.data.dao.LabelDao
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.feature.migration.backup.backupDatabaseFiles
import com.philkes.notallyx.feature.sync.data.LabelSyncState
import com.philkes.notallyx.feature.sync.data.NoteSyncState
import com.philkes.notallyx.feature.sync.data.SyncDao
import com.philkes.notallyx.feature.sync.data.SyncMetadata
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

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
        const val FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER = false

        actual val ALL_MIGRATIONS: Array<Migration>
            get() = NotallyDatabaseMigrations.ALL_MIGRATIONS

        actual val instance: StateFlow<NotallyDatabase?>
            field = MutableStateFlow(null)

        val startupDecryptionError: StateFlow<String?>
            field = MutableStateFlow(null)

        fun clearStartupDecryptionError() {
            startupDecryptionError.value = null
        }

        @Volatile private var replacementInProgress = false

        private fun isTestRunner(): Boolean =
            android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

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

        fun getCurrentDatabaseFile(context: ContextWrapper): File {
            val dataInPublic = NotallyXPreferences.getInstance(context).dataInPublicFolder.value
            return getCurrentDatabaseFile(AndroidPathProvider(context), dataInPublic)
        }

        fun getCurrentDatabaseFiles(context: ContextWrapper): List<File> {
            val dataInPublic = NotallyXPreferences.getInstance(context).dataInPublicFolder.value
            return getCurrentDatabaseFiles(AndroidPathProvider(context), dataInPublic)
        }

        fun getExternalDatabaseFile(context: ContextWrapper): File {
            return getExternalDatabaseFile(AndroidPathProvider(context))
        }

        fun getExternalDatabaseFiles(context: ContextWrapper): List<File> {
            return getExternalDatabaseFiles(AndroidPathProvider(context))
        }

        fun getInternalDatabaseFile(context: Context): File {
            return getInternalDatabaseFile(AndroidPathProvider(context))
        }

        fun getInternalDatabaseFiles(context: ContextWrapper): List<File> {
            return getInternalDatabaseFiles(AndroidPathProvider(context))
        }

        private fun getCurrentDatabaseName(
            pathProvider: PathProvider,
            dataInPublicFolder: Boolean,
        ): String {
            return if (dataInPublicFolder) {
                getExternalDatabaseFile(pathProvider).absolutePath
            } else {
                DATABASE_NAME
            }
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

        fun getDatabase(context: ContextWrapper): StateFlow<NotallyDatabase?> {
            if (instance.value == null && !replacementInProgress) {
                synchronized(this) {
                    if (instance.value == null) {
                        if (isTestRunner()) {
                            instance.value = getTestDatabase(context)
                        } else {
                            val preferences = NotallyXPreferences.getInstance(context)
                            instance.value = createInstance(context, preferences)
                        }
                    }
                }
            }
            return instance
        }

        actual fun clearInstance() {
            synchronized(this) {
                instance.value?.let { database ->
                    instance.value = null
                    database.close()
                }
                testInstance?.let { database ->
                    database.close()
                    testInstance = null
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

        private var testInstance: NotallyDatabase? = null

        private fun getTestDatabase(context: ContextWrapper): NotallyDatabase {
            return testInstance
                ?: synchronized(this) {
                    testInstance =
                        Room.inMemoryDatabaseBuilder(context, NotallyDatabase::class.java)
                            .allowMainThreadQueries()
                            .build()
                    return testInstance!!
                }
        }

        fun getFreshDatabase(
            context: ContextWrapper,
            dataInPublic: Boolean,
            biometricLock: BiometricLock,
        ): NotallyDatabase {
            return if (isTestRunner()) {
                getTestDatabase(context)
            } else {
                createInstance(
                    context,
                    NotallyXPreferences.getInstance(context),
                    dataInPublic = dataInPublic,
                    biometricLock = biometricLock,
                )
            }
        }

        private fun createInstance(
            context: ContextWrapper,
            preferences: NotallyXPreferences,
            dataInPublic: Boolean = preferences.dataInPublicFolder.value,
            biometricLock: BiometricLock = preferences.biometricLock.value,
        ): NotallyDatabase {
            val effectiveDataInPublic =
                if (!FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER && dataInPublic) {
                    val migrated =
                        migratePublicDataToInternalOnStartupIfNeeded(context, preferences)
                    if (migrated) false else dataInPublic
                } else {
                    dataInPublic
                }
            AppLogger.d(
                DATABASE_NAME,
                "Creating database instance with dataInPublic: '$effectiveDataInPublic' and biometric lock: '$biometricLock' (experimental encryption: ${preferences.biometricLockEncryptsDb.value})",
            )
            clearInstance()
            val instanceBuilder =
                builder(context, effectiveDataInPublic)
                    .setDriver(BackupSQLiteDriver(context, BackupOpenHelperFactory(context)))
                    .setupEncryption(context, preferences, biometricLock, effectiveDataInPublic)
            return instanceBuilder.build()
        }

        /**
         * One-time, non-destructive startup migration that moves legacy `dataInPublicFolder` SQLite
         * files and media attachments from `Android/media/<pkg>/` back to app-private internal
         * storage when [FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER] is `false`.
         */
        fun migratePublicDataToInternalOnStartupIfNeeded(
            context: ContextWrapper,
            preferences: NotallyXPreferences,
        ): Boolean {
            if (FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER) return false
            if (!preferences.dataInPublicFolder.value) return false
            val pathProvider = AndroidPathProvider(context)
            val externalDbFile = getExternalDatabaseFile(pathProvider)
            val internalDbFile = getInternalDatabaseFile(pathProvider)
            if (!externalDbFile.exists() || externalDbFile.length() <= 0L) {
                preferences.dataInPublicFolder.save(false)
                return true
            }
            return try {
                val targetDir = internalDbFile.parentFile ?: context.filesDir
                if (!targetDir.exists()) targetDir.mkdirs()

                // Safety backup of any existing internal DB files before overwriting
                val backupDir =
                    File(targetDir, "pre-public-migration-backup-${System.currentTimeMillis()}")
                val existingInternalFiles = getInternalDatabaseFiles(pathProvider)
                if (existingInternalFiles.isNotEmpty()) {
                    backupDir.mkdirs()
                    existingInternalFiles.forEach { file ->
                        file.copyToLarge(File(backupDir, file.name), overwrite = true)
                    }
                }

                // Remove stale internal sidecar files (-wal/-shm/-journal) before copying external
                // DB
                existingInternalFiles.forEach { runCatching { it.delete() } }

                val externalFiles = getExternalDatabaseFiles(pathProvider)
                externalFiles.forEach { file ->
                    file.copyToLarge(File(targetDir, file.name), overwrite = true)
                }

                if (!internalDbFile.exists() || internalDbFile.length() <= 0L) {
                    // Restore safety backup if copy unexpectedly failed
                    if (backupDir.exists()) {
                        backupDir.listFiles()?.forEach { file ->
                            file.copyToLarge(File(targetDir, file.name), overwrite = true)
                        }
                    }
                    return false
                }

                runCatching { context.migrateAllAttachments(toPrivate = true) }
                runCatching { backupDir.deleteRecursively() }
                preferences.dataInPublicFolder.save(false)
                AppLogger.d(
                    DATABASE_NAME,
                    "Migrated legacy public-folder database and attachments back to internal storage",
                )
                true
            } catch (e: Exception) {
                AppLogger.e(
                    DATABASE_NAME,
                    "Public-to-internal startup migration failed; keeping external database active",
                    e,
                )
                false
            }
        }

        internal fun builder(
            context: ContextWrapper,
            dataInPublic: Boolean,
        ): Builder<NotallyDatabase> {
            val pathProvider = AndroidPathProvider(context)
            return Room.databaseBuilder(
                    context,
                    NotallyDatabase::class.java,
                    getCurrentDatabaseName(pathProvider, dataInPublic),
                )
                .setDriver(
                    BackupSQLiteDriver(
                        context,
                        androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory(),
                    )
                )
                .setJournalMode(JournalMode.TRUNCATE)
                .addMigrations(*ALL_MIGRATIONS)
        }

        @VisibleForTesting
        internal fun Builder<NotallyDatabase>.setupEncryption(
            context: ContextWrapper,
            preferences: NotallyXPreferences,
            biometricLock: BiometricLock = preferences.biometricLock.value,
            dataInPublic: Boolean = preferences.dataInPublicFolder.value,
        ): Builder<NotallyDatabase> {
            return this.apply {
                val pathProvider = AndroidPathProvider(context)
                val dbFile = getCurrentDatabaseFile(pathProvider, dataInPublic)
                if (
                    preferences.biometricLockEncryptsDb.value ||
                        (biometricLock == BiometricLock.ENABLED &&
                            dbFile.isEncryptedDatabase(context))
                ) {
                    if (dbFile.isEncryptedDatabase(context)) {
                        if (!FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB) {
                            val decrypted =
                                decryptDatabaseOnStartupIfNeeded(context, preferences, dataInPublic)
                            if (!decrypted) {
                                val fallbackOpened = runCatching {
                                    initializeDecryption(context, preferences, this)
                                }
                                    .isSuccess
                                if (!fallbackOpened) {
                                    val backupDir = context.backupDatabaseFiles()
                                    getCurrentDatabaseFiles(pathProvider, dataInPublic).forEach {
                                        runCatching { it.delete() }
                                    }
                                    preferences.biometricLockEncryptsDb.save(false)
                                    startupDecryptionError.value =
                                        backupDir?.absolutePath
                                            ?: dbFile.parentFile?.absolutePath
                                            ?: ""
                                }
                            }
                        } else {
                            initializeDecryption(context, preferences, this)
                        }
                    } else {
                        AppLogger.w(
                            DATABASE_NAME,
                            "Database is not encrypted even though biometric lock encryption was set, clearing biometricLockEncryptsDb",
                        )
                        preferences.biometricLockEncryptsDb.save(false)
                        if (FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB) {
                            preferences.biometricLock.save(BiometricLock.DISABLED)
                        }
                    }
                }
            }
        }

        /**
         * Performs a one-time non-destructive decryption migration on startup when
         * [FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB] is `false` and the database on disk is still
         * encrypted with SQLCipher. Preserves [BiometricLock.ENABLED] while resetting
         * `biometricLockEncryptsDb` to `false`.
         */
        fun decryptDatabaseOnStartupIfNeeded(
            context: ContextWrapper,
            preferences: NotallyXPreferences,
            dataInPublic: Boolean = preferences.dataInPublicFolder.value,
        ): Boolean {
            if (FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB) return false
            val pathProvider = AndroidPathProvider(context)
            val dbFile = getCurrentDatabaseFile(pathProvider, dataInPublic)
            if (!dbFile.exists() || !dbFile.isEncryptedDatabase(context)) {
                if (preferences.biometricLockEncryptsDb.value) {
                    preferences.biometricLockEncryptsDb.save(false)
                }
                return false
            }
            return try {
                val passphrase = resolveDecryptionPassphrase(preferences)
                val parentDir = dbFile.parentFile ?: context.filesDir
                val tempCopy = File(parentDir, "${dbFile.name}-startup-decrypt")
                val backupCopy = File(parentDir, "${dbFile.name}-startup-decrypt-backup")
                val walFile = File(parentDir, "${dbFile.name}-wal")
                val shmFile = File(parentDir, "${dbFile.name}-shm")
                val tempWal = File(parentDir, "${tempCopy.name}-wal")
                val tempShm = File(parentDir, "${tempCopy.name}-shm")
                dbFile.copyToLarge(tempCopy, overwrite = true)
                dbFile.copyToLarge(backupCopy, overwrite = true)
                if (walFile.exists()) walFile.copyToLarge(tempWal, overwrite = true)
                if (shmFile.exists()) shmFile.copyToLarge(tempShm, overwrite = true)
                try {
                    decryptDatabase(context, tempCopy, passphrase)
                    getCurrentDatabaseFiles(pathProvider, dataInPublic).forEach { it.delete() }
                    tempCopy.copyToLarge(dbFile, overwrite = true, deleteSourceFile = true)
                    if (dbFile.isEncryptedDatabase(context)) {
                        backupCopy.copyToLarge(dbFile, overwrite = true, deleteSourceFile = true)
                        false
                    } else {
                        backupCopy.delete()
                        preferences.biometricLockEncryptsDb.save(false)
                        true
                    }
                } finally {
                    runCatching { tempWal.delete() }
                    runCatching { tempShm.delete() }
                    runCatching { if (tempCopy.exists()) tempCopy.delete() }
                }
            } catch (e: Exception) {
                AppLogger.e(
                    DATABASE_NAME,
                    "Startup decryption migration failed, preserving backup copy",
                    e,
                )
                runCatching { context.backupDatabaseFiles() }
                false
            }
        }

        private fun resolveDecryptionPassphrase(preferences: NotallyXPreferences): ByteArray {
            val fallback = preferences.fallbackDatabaseEncryptionKey.value
            if (fallback != null && fallback.isNotEmpty()) {
                return fallback
            }
            val initializationVector =
                requireNotNull(preferences.iv.value) {
                    "IV cannot be null when initializing database decryption"
                }
            val cipher = getInitializedCipherForDecryption(iv = initializationVector)
            val encryptedPassphrase = preferences.databaseEncryptionKey.value
            require(encryptedPassphrase.isNotEmpty()) {
                "Encrypted passphrase is empty when initializing database decryption"
            }
            return cipher.doFinal(encryptedPassphrase)
        }

        private fun initializeDecryption(
            context: ContextWrapper,
            preferences: NotallyXPreferences,
            instanceBuilder: Builder<NotallyDatabase>,
        ) {
            System.loadLibrary("sqlcipher")
            val passphrase = resolveDecryptionPassphrase(preferences)
            val factory = BackupOpenHelperFactory(context, SupportOpenHelperFactory(passphrase))
            instanceBuilder.setDriver(BackupSQLiteDriver(context, factory))
        }

        fun postNewInstance(
            context: ContextWrapper,
            dataInPublic: Boolean? = null,
            biometricLock: BiometricLock? = null,
        ) {
            val preferences = NotallyXPreferences.getInstance(context)
            val notallyDatabase =
                getFreshDatabase(
                    context,
                    dataInPublic ?: preferences.dataInPublicFolder.value,
                    biometricLock ?: preferences.biometricLock.value,
                )
            postInstance(notallyDatabase)
        }

        actual fun postInstance(notallyDatabase: NotallyDatabase) {
            synchronized(this) {
                instance.value = notallyDatabase
                replacementInProgress = false
            }
        }
    }
}
