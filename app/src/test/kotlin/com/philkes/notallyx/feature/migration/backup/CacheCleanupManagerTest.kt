package com.philkes.notallyx.feature.migration.backup

import java.io.File
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CacheCleanupManagerTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun `sweepOrphanedCache removes orphaned backup import and export artifacts while keeping unrelated files`() =
        runTest {
            val cacheDir = tempFolder.newFolder("cache")
            File(cacheDir, "auto_backup_1234").apply {
                mkdirs()
                File(this, "result.zip").writeText("stale")
            }
            File(cacheDir, "export_999.tmp").writeText("stale")
            File(cacheDir, "NotallyDatabase12345").writeText("stale")
            File(cacheDir, "previous123.zip").writeText("stale")
            File(cacheDir, "copy456.zip").writeText("stale")
            File(cacheDir, "backup").apply {
                mkdirs()
                File(this, "TEMP.zip").writeText("stale")
            }
            File(cacheDir, "exported").apply {
                mkdirs()
                File(this, "temp.pdf").writeText("stale")
            }
            val activeAudio =
                File(File(cacheDir, "audio_records").apply { mkdirs() }, "Temp.m4a").apply {
                    writeText("recording")
                }
            val imageCache = File(cacheDir, "image_cache").apply { mkdirs() }

            val deleted =
                CacheCleanupManager.sweepOrphanedCache(
                    cacheDir,
                    isAudioRecordingActive = { true },
                )

            assertThat(deleted).isEqualTo(7)
            assertThat(File(cacheDir, "auto_backup_1234")).doesNotExist()
            assertThat(File(cacheDir, "export_999.tmp")).doesNotExist()
            assertThat(File(cacheDir, "NotallyDatabase12345")).doesNotExist()
            assertThat(File(cacheDir, "backup")).doesNotExist()
            assertThat(File(cacheDir, "exported")).doesNotExist()
            assertThat(activeAudio).exists()
            assertThat(imageCache).exists()
        }

    @Test
    fun `sweepOrphanedCache removes stale audio Temp m4a when recorder is idle`() = runTest {
        val cacheDir = tempFolder.newFolder("cache_idle")
        val staleAudio =
            File(File(cacheDir, "audio_records").apply { mkdirs() }, "Temp.m4a").apply {
                writeText("stale audio")
            }

        CacheCleanupManager.sweepOrphanedCache(cacheDir, isAudioRecordingActive = { false })

        assertThat(staleAudio).doesNotExist()
    }
}
