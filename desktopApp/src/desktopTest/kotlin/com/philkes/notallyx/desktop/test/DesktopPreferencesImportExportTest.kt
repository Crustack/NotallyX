package com.philkes.notallyx.desktop.test

import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.desktop.DesktopPreferencesStore
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopPreferencesImportExportTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun `DesktopPreferencesStore exportToJson and importFromJson round-trip and sanitize edge values`() {
        val dir = tempFolder.newFolder("desktop_prefs_io")
        val pathProvider =
            object : PathProvider {
                override fun getDatabaseFile(databaseName: String, dataInPublicFolder: Boolean) =
                    File(dir, databaseName)

                override fun getDatabaseFiles(databaseName: String, dataInPublicFolder: Boolean) =
                    listOf(File(dir, databaseName))

                override fun getMediaDirectory(subFolder: String?, dataInPublicFolder: Boolean) =
                    File(dir, subFolder ?: "media").apply { mkdirs() }

                override fun resolveAttachmentFile(
                    subFolder: String,
                    localName: String,
                    dataInPublicFolder: Boolean,
                ) = File(File(dir, subFolder), localName)

                override fun getBackupsDirectory() = File(dir, "backups").apply { mkdirs() }

                override fun getCacheDirectory(subFolder: String?, clearIfExisting: Boolean) =
                    File(dir, subFolder ?: "cache").apply { mkdirs() }

                override fun getLogsDirectory() = File(dir, "logs").apply { mkdirs() }

                override fun getPreferencesDirectory() = File(dir, "prefs").apply { mkdirs() }
            }

        val store = DesktopPreferencesStore(pathProvider)
        store.updatePreferences {
            it.copy(theme = Theme.DARK, notesView = NotesView.GRID, maxLines = 12)
        }
        val exported = store.exportToJson()

        val restoredStore = DesktopPreferencesStore(pathProvider)
        val roundTrip = restoredStore.importFromJson(exported)
        assertThat(roundTrip.isSuccess).isTrue()
        assertThat(restoredStore.preferences.value.theme).isEqualTo(Theme.DARK)
        assertThat(restoredStore.preferences.value.notesView).isEqualTo(NotesView.GRID)
        assertThat(restoredStore.preferences.value.maxLines).isEqualTo(12)

        // Import JSON containing integer float values, JsonNull, and out-of-range bounds
        val edgeJson =
            """
            {
                "theme": "LIGHT",
                "textSizeNoteEditor": 16,
                "textSizeOverview": 0,
                "maxTitle": 0,
                "maxLines": -4,
                "unknownField": null,
                "notesView": null
            }
            """
                .trimIndent()
        val edgeResult = restoredStore.importFromJson(edgeJson)
        assertThat(edgeResult.isSuccess).isTrue()
        val finalPrefs = restoredStore.preferences.value
        assertThat(finalPrefs.theme).isEqualTo(Theme.LIGHT)
        assertThat(finalPrefs.textSizeNoteEditor).isEqualTo(16.0f)
        assertThat(finalPrefs.textSizeOverview).isEqualTo(10.0f)
        assertThat(finalPrefs.maxTitle).isEqualTo(1)
        assertThat(finalPrefs.maxLines).isEqualTo(0)
        assertThat(finalPrefs.notesView).isEqualTo(NotesView.GRID)
    }
}
