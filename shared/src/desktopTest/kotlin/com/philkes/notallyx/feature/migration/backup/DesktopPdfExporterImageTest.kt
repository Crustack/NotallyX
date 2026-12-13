package com.philkes.notallyx.feature.migration.backup

import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.toHtml
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopPdfExporterImageTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir =
            File(System.getProperty("java.io.tmpdir"), "notallyx-pdf-img-${System.nanoTime()}")
                .apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun exportHtmlAndPdf_withAttachedPng_embedsBase64ImageAndProducesValidPdf() = runTest {
        val imagesDir = File(tempDir, "Images").apply { mkdirs() }
        val pngFile = File(imagesDir, "chart.png")
        val img =
            BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB).apply {
                val g = createGraphics()
                g.color = Color.BLUE
                g.fillRect(0, 0, 16, 16)
                g.dispose()
            }
        ImageIO.write(img, "png", pngFile)

        val note =
            BaseNote(
                id = 1L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = BaseNote.COLOR_DEFAULT,
                title = "Note With Image",
                pinned = false,
                timestamp = 1_700_000_000_000L,
                modifiedTimestamp = 1_700_000_000_000L,
                labels = emptyList(),
                body = "See attached chart below.",
                spans = emptyList(),
                items = emptyList(),
                images = listOf(FileAttachment("chart.png", "chart.png", "image/png")),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )

        val html =
            note.toHtml(
                showDateCreated = true,
                imagesRootFolder = imagesDir,
                decodeImageDimensions = { file ->
                    runCatching { ImageIO.read(file)?.let { it.width to it.height } }.getOrNull()
                },
            )
        assertTrue(html.contains("data:image/png;base64,"))

        val exporter = DesktopPdfExporter()
        val pdfFile = File(tempDir, "exported.pdf")
        val result = exporter.exportHtmlToPdf(html, PlatformUri.fromFile(pdfFile))
        assertTrue(
            "Expected PDF export success, got: ${result.exceptionOrNull()}",
            result.isSuccess,
        )
        assertTrue(DesktopPdfExporter.isValidPdfFile(pdfFile))
        assertTrue(pdfFile.length() > 500L)
    }
}
