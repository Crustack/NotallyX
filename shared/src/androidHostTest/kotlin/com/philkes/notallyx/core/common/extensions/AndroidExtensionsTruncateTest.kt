package com.philkes.notallyx.core.common.extensions

import android.content.ContentResolver
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class AndroidExtensionsTruncateTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun `openTruncatingOutputStream uses wt mode first when supported`() {
        val resolver = mockk<ContentResolver>()
        val uri = Uri.parse("content://provider/backup.zip")
        val stream = ByteArrayOutputStream()
        every { resolver.openOutputStream(uri, "wt") } returns stream

        val result = resolver.openTruncatingOutputStream(uri)

        assertThat(result).isSameAs(stream)
        verify(exactly = 1) { resolver.openOutputStream(uri, "wt") }
        verify(exactly = 0) { resolver.openOutputStream(uri, "w") }
    }

    @Test
    fun `openTruncatingOutputStream falls back to w and ignores Illegal seek on pipe FD`() {
        val resolver = mockk<ContentResolver>()
        val uri = Uri.parse("content://cloud/NotallyX_AutoBackup.zip")
        val pipeChannel = mockk<FileChannel>()
        every { pipeChannel.truncate(0) } throws IOException("Illegal seek")
        val pipeStream = mockk<FileOutputStream>(relaxed = true)
        every { pipeStream.channel } returns pipeChannel
        every { resolver.openOutputStream(uri, "wt") } throws
            IllegalArgumentException("Unsupported mode wt")
        every { resolver.openOutputStream(uri, "w") } returns pipeStream

        val result = resolver.openTruncatingOutputStream(uri)

        assertThat(result).isSameAs(pipeStream)
        verify(exactly = 1) { resolver.openOutputStream(uri, "wt") }
        verify(exactly = 1) { resolver.openOutputStream(uri, "w") }
        verify(exactly = 1) { pipeChannel.truncate(0) }
    }

    @Test
    fun `openTruncatingOutputStream falls back to w and truncates seekable file`() {
        val target = tempFolder.newFile("existing.zip")
        target.writeText("OLD_VERY_LONG_TRAILING_CONTENT_1234567890")
        val resolver = mockk<ContentResolver>()
        val uri = Uri.fromFile(target)
        every { resolver.openOutputStream(uri, "wt") } throws
            UnsupportedOperationException("wt not supported")
        every { resolver.openOutputStream(uri, "w") } answers { FileOutputStream(target, true) }

        resolver.openTruncatingOutputStream(uri).use { out -> out.write("NEW".toByteArray()) }

        assertThat(target.readText()).isEqualTo("NEW")
    }

    @Test
    fun `openTruncatingOutputStream throws IOException when provider returns null`() {
        val resolver = mockk<ContentResolver>()
        val uri = Uri.parse("content://broken/null.zip")
        every { resolver.openOutputStream(uri, "wt") } returns null

        assertThatThrownBy { resolver.openTruncatingOutputStream(uri) }
            .isInstanceOf(IOException::class.java)
            .hasMessageContaining("Could not open output stream")
    }
}
