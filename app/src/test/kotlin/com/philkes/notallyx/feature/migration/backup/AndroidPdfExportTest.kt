package com.philkes.notallyx.feature.migration.backup

import android.content.ContentResolver
import android.net.Uri
import android.print.hasValidPdfHeader
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayInputStream
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class AndroidPdfExportTest {

    @Test
    fun `hasValidPdfHeader returns true for valid PDF bytes and false for empty or corrupt bytes`() {
        val resolver = mockk<ContentResolver>()
        val validUri = Uri.parse("file:///tmp/valid.pdf")
        val emptyUri = Uri.parse("file:///tmp/empty.pdf")
        val corruptUri = Uri.parse("file:///tmp/corrupt.pdf")

        every { resolver.openInputStream(validUri) } returns
            ByteArrayInputStream("%PDF-1.4\n1 0 obj".toByteArray())
        every { resolver.openInputStream(emptyUri) } returns ByteArrayInputStream(ByteArray(0))
        every { resolver.openInputStream(corruptUri) } returns
            ByteArrayInputStream("<html>not a pdf</html>".toByteArray())

        assertThat(resolver.hasValidPdfHeader(validUri)).isTrue()
        assertThat(resolver.hasValidPdfHeader(emptyUri)).isFalse()
        assertThat(resolver.hasValidPdfHeader(corruptUri)).isFalse()
    }
}
