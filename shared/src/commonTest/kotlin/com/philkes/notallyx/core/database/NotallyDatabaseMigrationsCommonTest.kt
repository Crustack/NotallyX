package com.philkes.notallyx.core.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.toColorString
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contract S2 migration tests verifying step-by-step schema upgrades v1 -> v2 -> ... -> v11 on
 * file-backed SQLite via [BundledSQLiteDriver] and [DesktopDatabaseDriverFactory]. Runs identically
 * on Android Host JVM and Desktop JVM.
 */
class NotallyDatabaseMigrationsCommonTest {

    private lateinit var tempDir: File
    private lateinit var pathProvider: DesktopPathProvider
    private lateinit var driverFactory: DesktopDatabaseDriverFactory
    private var db: NotallyDatabase? = null

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-migrations-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
        pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        driverFactory = DesktopDatabaseDriverFactory(pathProvider)
    }

    @After
    fun tearDown() {
        db?.close()
        db = null
        tempDir.deleteRecursively()
    }

    private fun createV1Schema(conn: SQLiteConnection) {
        conn.execSQL(
            "CREATE TABLE IF NOT EXISTS `BaseNote` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `folder` TEXT NOT NULL, `title` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `labels` TEXT NOT NULL, `body` TEXT NOT NULL, `spans` TEXT NOT NULL, `items` TEXT NOT NULL)"
        )
        conn.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_BaseNote_id_folder_pinned_timestamp_labels` ON `BaseNote` (`id`, `folder`, `pinned`, `timestamp`, `labels`)"
        )
        conn.execSQL(
            "CREATE TABLE IF NOT EXISTS `Label` (`value` TEXT NOT NULL, PRIMARY KEY(`value`))"
        )
        conn.execSQL(
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)"
        )
        conn.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '561523a76ccf21fe0a7ff6c1fef657a9')"
        )
    }

    private fun querySingleText(conn: SQLiteConnection, sql: String): String {
        return conn.prepare(sql).use { stmt ->
            assertTrue("Expected a row for query: $sql", stmt.step())
            stmt.getText(0)
        }
    }

    private fun querySingleLong(conn: SQLiteConnection, sql: String): Long {
        return conn.prepare(sql).use { stmt ->
            assertTrue("Expected a row for query: $sql", stmt.step())
            stmt.getLong(0)
        }
    }

    @Test
    fun stepByStepMigrations_v1ThroughV11_upgradeSchemaAndPreserveDataAtEveryVersion() = runTest {
        val dbFile = pathProvider.getDatabaseFile(NotallyDatabase.DATABASE_NAME)
        BundledSQLiteDriver().open(dbFile.absolutePath).use { conn ->
            createV1Schema(conn)
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `title`, `pinned`, `timestamp`, `labels`, `body`, `spans`, `items`) VALUES (1, 'NOTE', 'NOTES', 'Note One', 1, 1600000001000, '[\"Alpha\"]', 'Body 1', '[]', '[]')"
            )
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `title`, `pinned`, `timestamp`, `labels`, `body`, `spans`, `items`) VALUES (2, 'NOTE', 'NOTES', 'Note Two', 0, 1600000002000, '[]', 'Body 2', '[]', '[]')"
            )
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('Alpha')")
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('Middle')")
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('Zebra')")

            // v1 -> v2
            NotallyDatabaseMigrations.Migration2.migrate(conn)
            assertEquals(
                "DEFAULT",
                querySingleText(conn, "SELECT color FROM BaseNote WHERE id = 1"),
            )
            // Assign legacy enum color to note 2 so Migration8 exercises enum->hex conversion
            conn.execSQL("UPDATE BaseNote SET color = 'CORAL' WHERE id = 2")

            // v2 -> v3
            NotallyDatabaseMigrations.Migration3.migrate(conn)
            assertEquals("[]", querySingleText(conn, "SELECT images FROM BaseNote WHERE id = 1"))

            // v3 -> v4
            NotallyDatabaseMigrations.Migration4.migrate(conn)
            assertEquals("[]", querySingleText(conn, "SELECT audios FROM BaseNote WHERE id = 1"))

            // v4 -> v5
            NotallyDatabaseMigrations.Migration5.migrate(conn)
            assertEquals("[]", querySingleText(conn, "SELECT files FROM BaseNote WHERE id = 1"))

            // v5 -> v6: modifiedTimestamp must be integer equal to timestamp (not 0 or 'timestamp')
            NotallyDatabaseMigrations.Migration6.migrate(conn)
            assertEquals(
                "integer",
                querySingleText(
                    conn,
                    "SELECT typeof(modifiedTimestamp) FROM BaseNote WHERE id = 1",
                ),
            )
            assertEquals(
                1600000001000L,
                querySingleLong(conn, "SELECT modifiedTimestamp FROM BaseNote WHERE id = 1"),
            )
            assertEquals(
                1600000002000L,
                querySingleLong(conn, "SELECT modifiedTimestamp FROM BaseNote WHERE id = 2"),
            )

            // v6 -> v7
            NotallyDatabaseMigrations.Migration7.migrate(conn)
            assertEquals("[]", querySingleText(conn, "SELECT reminders FROM BaseNote WHERE id = 1"))

            // v7 -> v8: legacy enum names converted to hex / DEFAULT
            NotallyDatabaseMigrations.Migration8.migrate(conn)
            assertEquals(
                BaseNote.COLOR_DEFAULT,
                querySingleText(conn, "SELECT color FROM BaseNote WHERE id = 1"),
            )
            assertEquals(
                Color.CORAL.toColorString(),
                querySingleText(conn, "SELECT color FROM BaseNote WHERE id = 2"),
            )

            // v8 -> v9
            NotallyDatabaseMigrations.Migration9.migrate(conn)
            assertEquals(
                NoteViewMode.EDIT.name,
                querySingleText(conn, "SELECT viewMode FROM BaseNote WHERE id = 1"),
            )

            // v9 -> v10
            NotallyDatabaseMigrations.Migration10.migrate(conn)
            assertEquals(
                0L,
                querySingleLong(conn, "SELECT isPinnedToStatus FROM BaseNote WHERE id = 1"),
            )

            // v10 -> v11: sequential Label.order assigned ordered by value DESC
            NotallyDatabaseMigrations.Migration11.migrate(conn)
            assertEquals(
                0L,
                querySingleLong(conn, "SELECT `order` FROM Label WHERE value = 'Zebra'"),
            )
            assertEquals(
                1L,
                querySingleLong(conn, "SELECT `order` FROM Label WHERE value = 'Middle'"),
            )
            assertEquals(
                2L,
                querySingleLong(conn, "SELECT `order` FROM Label WHERE value = 'Alpha'"),
            )
        }
    }

    @Test
    fun roomOpen_migratesV1ToV11FullChainEndToEnd() = runTest {
        val dbFile = pathProvider.getDatabaseFile(NotallyDatabase.DATABASE_NAME)
        BundledSQLiteDriver().open(dbFile.absolutePath).use { conn ->
            createV1Schema(conn)
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `title`, `pinned`, `timestamp`, `labels`, `body`, `spans`, `items`) VALUES (1, 'NOTE', 'NOTES', 'Full Chain Note', 1, 1612345678000, '[\"work\"]', 'Chain body', '[]', '[]')"
            )
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('work')")
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('archive')")
            conn.execSQL("PRAGMA user_version = 1")
        }

        val database =
            NotallyDatabase.createDatabase(driverFactory, inMemory = false).also { db = it }
        val migrated = database.getBaseNoteDao().get(1L)
        assertNotNull(migrated)
        assertEquals("Full Chain Note", migrated!!.title)
        assertEquals("Chain body", migrated.body)
        assertEquals(1612345678000L, migrated.timestamp)
        assertEquals(1612345678000L, migrated.modifiedTimestamp)
        assertEquals(BaseNote.COLOR_DEFAULT, migrated.color)
        assertEquals(NoteViewMode.EDIT, migrated.viewMode)
        assertEquals(false, migrated.isPinnedToStatus)
        assertTrue(migrated.images.isEmpty())
        assertTrue(migrated.audios.isEmpty())
        assertTrue(migrated.files.isEmpty())
        assertTrue(migrated.reminders.isEmpty())

        val labels = database.getLabelDao().getAll().first()
        assertEquals(listOf("archive", "work"), labels.map { it.value })
        assertEquals(listOf(1, 0), labels.map { it.order })

        // Verify v12 sync tables are created and usable
        database
            .getSyncDao()
            .upsertMetadata(
                com.philkes.notallyx.feature.sync.data.SyncMetadata(
                    com.philkes.notallyx.feature.sync.data.SyncMetadata.KEY_DEVICE_ID,
                    "test-device",
                )
            )
        assertEquals(
            "test-device",
            database
                .getSyncDao()
                .getMetadata(com.philkes.notallyx.feature.sync.data.SyncMetadata.KEY_DEVICE_ID),
        )
    }

    @Test
    fun migration11To12_createsSyncTablesAndPreservesNotesAndLabels() = runTest {
        val dbFile = pathProvider.getDatabaseFile(NotallyDatabase.DATABASE_NAME)
        BundledSQLiteDriver().open(dbFile.absolutePath).use { conn ->
            createV1Schema(conn)
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `title`, `pinned`, `timestamp`, `labels`, `body`, `spans`, `items`) VALUES (5, 'NOTE', 'NOTES', 'V11 Note', 0, 1700000000000, '[\"Work\"]', 'Keep me', '[]', '[]')"
            )
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('Work')")
            NotallyDatabaseMigrations.Migration2.migrate(conn)
            NotallyDatabaseMigrations.Migration3.migrate(conn)
            NotallyDatabaseMigrations.Migration4.migrate(conn)
            NotallyDatabaseMigrations.Migration5.migrate(conn)
            NotallyDatabaseMigrations.Migration6.migrate(conn)
            NotallyDatabaseMigrations.Migration7.migrate(conn)
            NotallyDatabaseMigrations.Migration8.migrate(conn)
            NotallyDatabaseMigrations.Migration9.migrate(conn)
            NotallyDatabaseMigrations.Migration10.migrate(conn)
            NotallyDatabaseMigrations.Migration11.migrate(conn)
            conn.execSQL("PRAGMA user_version = 11")
        }

        val database =
            NotallyDatabase.createDatabase(driverFactory, inMemory = false).also { db = it }
        val note = database.getBaseNoteDao().get(5L)
        assertNotNull(note)
        assertEquals("V11 Note", note!!.title)
        assertEquals("Keep me", note.body)
        assertEquals(listOf("Work"), database.getLabelDao().getAll().first().map { it.value })

        val syncDao = database.getSyncDao()
        assertTrue(syncDao.getAllNoteStates().isEmpty())
        assertTrue(syncDao.getAllLabelStates().isEmpty())
        syncDao.upsertNoteState(
            com.philkes.notallyx.feature.sync.data.NoteSyncState(
                syncId = "sync-5",
                noteId = 5L,
                lastSyncedHash = "abc",
                lastSyncedEtag = "\"e1\"",
                lastSyncedRevision = 1L,
            )
        )
        assertEquals(5L, syncDao.getNoteStateBySyncId("sync-5")?.noteId)
    }

    @Test
    fun migration6_copiesTimestampToModifiedTimestampAsInteger() = runTest {
        val dbFile = pathProvider.getDatabaseFile(NotallyDatabase.DATABASE_NAME)
        val ts1 = 1555555555123L
        val ts2 = 1711111111999L
        BundledSQLiteDriver().open(dbFile.absolutePath).use { conn ->
            createV1Schema(conn)
            NotallyDatabaseMigrations.Migration2.migrate(conn)
            NotallyDatabaseMigrations.Migration3.migrate(conn)
            NotallyDatabaseMigrations.Migration4.migrate(conn)
            NotallyDatabaseMigrations.Migration5.migrate(conn)
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `color`, `title`, `pinned`, `timestamp`, `labels`, `body`, `spans`, `items`, `images`, `audios`, `files`) VALUES (1, 'NOTE', 'NOTES', 'DEFAULT', 'First v5', 0, $ts1, '[]', 'Body 1', '[]', '[]', '[]', '[]', '[]')"
            )
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `color`, `title`, `pinned`, `timestamp`, `labels`, `body`, `spans`, `items`, `images`, `audios`, `files`) VALUES (2, 'NOTE', 'NOTES', 'DEFAULT', 'Second v5', 1, $ts2, '[]', 'Body 2', '[]', '[]', '[]', '[]', '[]')"
            )
            conn.execSQL("PRAGMA user_version = 5")
        }

        val database =
            NotallyDatabase.createDatabase(driverFactory, inMemory = false).also { db = it }
        val note1 = database.getBaseNoteDao().get(1L)!!
        val note2 = database.getBaseNoteDao().get(2L)!!
        assertEquals(ts1, note1.modifiedTimestamp)
        assertEquals(ts2, note2.modifiedTimestamp)
        assertNotEquals(0L, note1.modifiedTimestamp)
        assertNotEquals(0L, note2.modifiedTimestamp)
        assertTrue(database.checkpoint())
        database.close()
        db = null

        BundledSQLiteDriver().open(dbFile.absolutePath).use { conn ->
            assertEquals(
                "integer",
                querySingleText(
                    conn,
                    "SELECT typeof(modifiedTimestamp) FROM BaseNote WHERE id = 1",
                ),
            )
            assertNotEquals(
                "timestamp",
                querySingleText(
                    conn,
                    "SELECT CAST(modifiedTimestamp AS TEXT) FROM BaseNote WHERE id = 1",
                ),
            )
        }
    }

    @Test
    fun migration8_convertsLegacyColorEnumsToHexAndDefault() = runTest {
        val dbFile = pathProvider.getDatabaseFile(NotallyDatabase.DATABASE_NAME)
        BundledSQLiteDriver().open(dbFile.absolutePath).use { conn ->
            createV1Schema(conn)
            NotallyDatabaseMigrations.Migration2.migrate(conn)
            NotallyDatabaseMigrations.Migration3.migrate(conn)
            NotallyDatabaseMigrations.Migration4.migrate(conn)
            NotallyDatabaseMigrations.Migration5.migrate(conn)
            NotallyDatabaseMigrations.Migration6.migrate(conn)
            NotallyDatabaseMigrations.Migration7.migrate(conn)
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `color`, `title`, `pinned`, `timestamp`, `modifiedTimestamp`, `labels`, `body`, `spans`, `items`, `images`, `audios`, `files`, `reminders`) VALUES (1, 'NOTE', 'NOTES', 'CORAL', 'Coral Note', 0, 1000, 1000, '[]', 'Body', '[]', '[]', '[]', '[]', '[]', '[]')"
            )
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `color`, `title`, `pinned`, `timestamp`, `modifiedTimestamp`, `labels`, `body`, `spans`, `items`, `images`, `audios`, `files`, `reminders`) VALUES (2, 'NOTE', 'NOTES', 'DEFAULT', 'Default Note', 0, 1000, 1000, '[]', 'Body', '[]', '[]', '[]', '[]', '[]', '[]')"
            )
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `color`, `title`, `pinned`, `timestamp`, `modifiedTimestamp`, `labels`, `body`, `spans`, `items`, `images`, `audios`, `files`, `reminders`) VALUES (3, 'NOTE', 'NOTES', 'SAGE', 'Sage Note', 0, 1000, 1000, '[]', 'Body', '[]', '[]', '[]', '[]', '[]', '[]')"
            )
            conn.execSQL(
                "INSERT INTO `BaseNote` (`id`, `type`, `folder`, `color`, `title`, `pinned`, `timestamp`, `modifiedTimestamp`, `labels`, `body`, `spans`, `items`, `images`, `audios`, `files`, `reminders`) VALUES (4, 'NOTE', 'NOTES', 'UNKNOWN_LEGACY', 'Unknown Color Note', 0, 1000, 1000, '[]', 'Body', '[]', '[]', '[]', '[]', '[]', '[]')"
            )
            conn.execSQL("PRAGMA user_version = 7")
        }

        val database =
            NotallyDatabase.createDatabase(driverFactory, inMemory = false).also { db = it }
        assertEquals(Color.CORAL.toColorString(), database.getBaseNoteDao().get(1L)!!.color)
        assertEquals(BaseNote.COLOR_DEFAULT, database.getBaseNoteDao().get(2L)!!.color)
        assertEquals(Color.SAGE.toColorString(), database.getBaseNoteDao().get(3L)!!.color)
        assertEquals(BaseNote.COLOR_DEFAULT, database.getBaseNoteDao().get(4L)!!.color)
    }

    @Test
    fun migration11_populatesSequentialLabelOrder() = runTest {
        val dbFile = pathProvider.getDatabaseFile(NotallyDatabase.DATABASE_NAME)
        BundledSQLiteDriver().open(dbFile.absolutePath).use { conn ->
            createV1Schema(conn)
            NotallyDatabaseMigrations.Migration2.migrate(conn)
            NotallyDatabaseMigrations.Migration3.migrate(conn)
            NotallyDatabaseMigrations.Migration4.migrate(conn)
            NotallyDatabaseMigrations.Migration5.migrate(conn)
            NotallyDatabaseMigrations.Migration6.migrate(conn)
            NotallyDatabaseMigrations.Migration7.migrate(conn)
            NotallyDatabaseMigrations.Migration8.migrate(conn)
            NotallyDatabaseMigrations.Migration9.migrate(conn)
            NotallyDatabaseMigrations.Migration10.migrate(conn)
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('Work')")
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('Archive')")
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('Personal')")
            conn.execSQL("INSERT INTO `Label` (`value`) VALUES ('Ideas')")
            conn.execSQL("PRAGMA user_version = 10")
        }

        val database =
            NotallyDatabase.createDatabase(driverFactory, inMemory = false).also { db = it }
        val labels = database.getLabelDao().getAll().first()
        // Migration11 assigns 0..N-1 in value DESC order; LabelDao.getAll orders by order DESC,
        // value ASC
        assertEquals(listOf("Archive", "Ideas", "Personal", "Work"), labels.map { it.value })
        assertEquals(listOf(3, 2, 1, 0), labels.map { it.order })
    }
}
