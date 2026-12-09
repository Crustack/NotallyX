package com.philkes.notallyx.core.common.extensions

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class ZipVerificationExtensionsTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun `sha256Hash returns equal digest bytes for identical content`() {
        val content = "unchanged export content".toByteArray()

        val originalDigest = ByteArrayInputStream(content).sha256Hash()
        val copiedDigest = ByteArrayInputStream(content.copyOf()).sha256Hash()

        assertArrayEquals(originalDigest, copiedDigest)
    }

    @Test
    fun `sha256Hash returns different digest bytes for modified content`() {
        val originalDigest =
            ByteArrayInputStream("original export content".toByteArray()).sha256Hash()
        val modifiedDigest =
            ByteArrayInputStream("modified export content".toByteArray()).sha256Hash()

        assertFalse(originalDigest.contentEquals(modifiedDigest))
    }

    @Test
    fun `sha256Hash returns published digest for abc`() {
        val digest = ByteArrayInputStream("abc".toByteArray()).sha256Hash()
        val digestHex = digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }

        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            digestHex,
        )
    }

    @Test
    fun `writeAndVerifySha256 retries delayed cloud read-back and succeeds`() {
        val source = tempFolder.newFile("source.zip").apply { writeText("backup payload bytes") }
        val written = ByteArrayOutputStream()
        val resolver = mockk<ContentResolver>()
        val context = mockk<Context>(relaxed = true)
        val target = Uri.parse("content://cloud/NotallyX_AutoBackup.zip")
        val attempts = AtomicInteger(0)

        every { context.contentResolver } returns resolver
        every { resolver.openOutputStream(target, "wt") } returns written
        every { resolver.openInputStream(target) } answers
            {
                if (attempts.incrementAndGet() < 2) {
                    throw FileNotFoundException("Not yet synced")
                }
                ByteArrayInputStream(written.toByteArray())
            }

        context.writeAndVerifySha256(source, target, backoffMs = longArrayOf(0L, 1L, 1L))

        assertThat(attempts.get()).isEqualTo(2)
        assertThat(written.toByteArray()).isEqualTo(source.readBytes())
    }

    @Test
    fun `writeAndVerifySha256 accepts verified streaming write when cloud content URI rejects read-back`() {
        val source = tempFolder.newFile("source_cloud.zip").apply { writeText("cloud payload") }
        val written = ByteArrayOutputStream()
        val resolver = mockk<ContentResolver>()
        val context = mockk<Context>(relaxed = true)
        val target = Uri.parse("content://cloud/writeonly.zip")

        every { context.contentResolver } returns resolver
        every { resolver.openOutputStream(target, "wt") } returns written
        every { resolver.openInputStream(target) } throws
            FileNotFoundException("Error downloading file")
        every { resolver.query(target, any(), null, null, null) } returns null

        context.writeAndVerifySha256(source, target, backoffMs = longArrayOf(0L, 1L))

        assertThat(written.toByteArray()).isEqualTo(source.readBytes())
    }

    @Test
    fun `writeAndVerifySha256 preserves underlying cause on local file read-back failure`() {
        val source = tempFolder.newFile("source_local.zip").apply { writeText("local payload") }
        val targetFile = tempFolder.newFile("target_local.zip")
        val target = Uri.fromFile(targetFile)
        val resolver = mockk<ContentResolver>()
        val context = mockk<Context>(relaxed = true)
        val rootCause = IOException("Disk read I/O failure")

        every { context.contentResolver } returns resolver
        every { resolver.openOutputStream(target, "wt") } returns targetFile.outputStream()
        every { resolver.openInputStream(target) } throws rootCause

        assertThatThrownBy {
                context.writeAndVerifySha256(source, target, backoffMs = longArrayOf(0L, 1L))
            }
            .isInstanceOf(IOException::class.java)
            .hasCause(rootCause)
    }
}
