package com.philkes.notallyx.core.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.toColorString

/**
 * Single source of truth for Room 3 schema migrations shared across Android and Desktop targets.
 */
object NotallyDatabaseMigrations {

    object Migration2 : Migration(1, 2) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `BaseNote` ADD COLUMN `color` TEXT NOT NULL DEFAULT 'DEFAULT'"
            )
        }
    }

    object Migration3 : Migration(2, 3) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `BaseNote` ADD COLUMN `images` TEXT NOT NULL DEFAULT `[]`"
            )
        }
    }

    object Migration4 : Migration(3, 4) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `BaseNote` ADD COLUMN `audios` TEXT NOT NULL DEFAULT `[]`"
            )
        }
    }

    object Migration5 : Migration(4, 5) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `BaseNote` ADD COLUMN `files` TEXT NOT NULL DEFAULT `[]`"
            )
        }
    }

    object Migration6 : Migration(5, 6) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `BaseNote` ADD COLUMN `modifiedTimestamp` INTEGER NOT NULL DEFAULT 0"
            )
            connection.execSQL("UPDATE `BaseNote` SET `modifiedTimestamp` = `timestamp`")
        }
    }

    object Migration7 : Migration(6, 7) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `BaseNote` ADD COLUMN `reminders` TEXT NOT NULL DEFAULT `[]`"
            )
        }
    }

    object Migration8 : Migration(7, 8) {
        override suspend fun migrate(connection: SQLiteConnection) {
            val updates = mutableListOf<Pair<String, Long>>()
            connection.prepare("SELECT id, color FROM BaseNote").use { stmt ->
                while (stmt.step()) {
                    val id = stmt.getLong(0)
                    val colorString = if (stmt.isNull(1)) "" else stmt.getText(1)
                    val color = Color.valueOfOrDefault(colorString)
                    val hexColor = color.toColorString()
                    updates.add(Pair(hexColor, id))
                }
            }
            connection.prepare("UPDATE BaseNote SET color = ? WHERE id = ?").use { stmt ->
                for ((hexColor, id) in updates) {
                    stmt.bindText(1, hexColor)
                    stmt.bindLong(2, id)
                    stmt.step()
                    stmt.reset()
                }
            }
        }
    }

    object Migration9 : Migration(8, 9) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `BaseNote` ADD COLUMN `viewMode` TEXT NOT NULL DEFAULT '${NoteViewMode.EDIT.name}'"
            )
        }
    }

    object Migration10 : Migration(9, 10) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `BaseNote` ADD COLUMN `isPinnedToStatus` INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    object Migration11 : Migration(10, 11) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `Label` ADD COLUMN `order` INTEGER NOT NULL DEFAULT 0")
            val values = mutableListOf<String>()
            connection.prepare("SELECT value FROM Label ORDER BY value DESC").use { stmt ->
                while (stmt.step()) {
                    values.add(stmt.getText(0))
                }
            }
            connection.prepare("UPDATE Label SET `order` = ? WHERE value = ?").use { stmt ->
                values.forEachIndexed { order, value ->
                    stmt.bindLong(1, order.toLong())
                    stmt.bindText(2, value)
                    stmt.step()
                    stmt.reset()
                }
            }
        }
    }

    val ALL_MIGRATIONS: Array<Migration> =
        arrayOf(
            Migration2,
            Migration3,
            Migration4,
            Migration5,
            Migration6,
            Migration7,
            Migration8,
            Migration9,
            Migration10,
            Migration11,
        )
}
