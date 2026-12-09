package com.philkes.notallyx.data

import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.data.model.Label
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LabelImportOrderTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun `CommonDao importBackup inserts imported labels in ascending alphabetical display order`() =
        runTest {
            val dir = tempFolder.newFolder("db_labels_order")
            val pathProvider =
                object : PathProvider {
                    override fun getDatabaseFile(
                        databaseName: String,
                        dataInPublicFolder: Boolean,
                    ) = File(dir, databaseName)

                    override fun getDatabaseFiles(
                        databaseName: String,
                        dataInPublicFolder: Boolean,
                    ) = listOf(File(dir, databaseName))

                    override fun getMediaDirectory(
                        subFolder: String?,
                        dataInPublicFolder: Boolean,
                    ) = File(dir, subFolder ?: "media").apply { mkdirs() }

                    override fun resolveAttachmentFile(
                        subFolder: String,
                        localName: String,
                        dataInPublicFolder: Boolean,
                    ) = File(File(dir, subFolder), localName)

                    override fun getBackupsDirectory() = File(dir, "backups").apply { mkdirs() }

                    override fun getCacheDirectory(
                        subFolder: String?,
                        clearIfExisting: Boolean,
                    ) = File(dir, subFolder ?: "cache").apply { mkdirs() }

                    override fun getLogsDirectory() = File(dir, "logs").apply { mkdirs() }

                    override fun getPreferencesDirectory() = File(dir, "prefs").apply { mkdirs() }
                }

            val db = NotallyDatabase.createDatabase(DesktopDatabaseDriverFactory(pathProvider))
            try {
                db.getCommonDao()
                    .importBackup(
                        baseNotes = emptyList(),
                        labels = listOf(Label("Gamma", 0), Label("Alpha", 0), Label("Beta", 0)),
                        readCorrupted = 0,
                        checkDuplicates = false,
                    )

                val displayed = db.getLabelDao().getAll().first().map { it.value }
                assertThat(displayed).containsExactly("Alpha", "Beta", "Gamma")
            } finally {
                db.close()
            }
        }
}
