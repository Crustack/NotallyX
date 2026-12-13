package com.philkes.notallyx.core.common.extensions

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.file.Files
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class MediaDirectoryResilienceTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun `getExternalMediaDirectoryIfExists returns null without creating missing directory`() {
        val mediaRoot = tempFolder.newFolder("external_media")
        val base = ApplicationProvider.getApplicationContext<Context>()
        val wrapper =
            object : ContextWrapper(base) {
                @Suppress("DEPRECATION")
                override fun getExternalMediaDirs(): Array<File> = arrayOf(mediaRoot)
            }

        val result = wrapper.getExternalMediaDirectoryIfExists(SUBFOLDER_IMAGES)

        assertThat(result).isNull()
        assertThat(File(mediaRoot, SUBFOLDER_IMAGES)).doesNotExist()
    }

    @Test
    fun `getDirectory replaces conflicting regular file with directory`() {
        val mediaRoot = tempFolder.newFolder("media_conflict_file")
        val conflictingFile = File(mediaRoot, SUBFOLDER_IMAGES).apply { writeText("not a dir") }
        assertThat(conflictingFile.isFile).isTrue()

        val dir = getDirectory(mediaRoot, SUBFOLDER_IMAGES)

        assertThat(dir.exists()).isTrue()
        assertThat(dir.isDirectory).isTrue()
    }

    @Test
    fun `getDirectory replaces broken symlink occupying Images path`() {
        val mediaRoot = tempFolder.newFolder("media_broken_symlink")
        val linkPath = File(mediaRoot, SUBFOLDER_IMAGES).toPath()
        val missingTarget = File(mediaRoot, "does_not_exist_target").toPath()
        Files.createSymbolicLink(linkPath, missingTarget)
        assertThat(Files.exists(linkPath, java.nio.file.LinkOption.NOFOLLOW_LINKS)).isTrue()

        val dir = getDirectory(mediaRoot, SUBFOLDER_IMAGES)

        assertThat(dir.exists()).isTrue()
        assertThat(dir.isDirectory).isTrue()
    }
}
