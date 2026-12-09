package com.philkes.notallyx.feature.migration.backup

import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.toHtml
import java.io.File
import kotlinx.coroutines.test.runTest
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopPdfExporterTest {

    @get:Rule val tempFolder = TemporaryFolder()

    private val exporter = DesktopPdfExporter()

    @Test
    fun `exportHtmlToPdf generates readable PDF for rich-text note`() = runTest {
        val note =
            BaseNote(
                id = 1L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = BaseNote.COLOR_DEFAULT,
                title = "Quarterly Report",
                pinned = false,
                timestamp = 1700000000000L,
                modifiedTimestamp = 1700000000000L,
                labels = emptyList(),
                body = "Hello bold world and link example",
                spans =
                    listOf(
                        SpanRepresentation(start = 6, end = 10, bold = true),
                        SpanRepresentation(
                            start = 21,
                            end = 25,
                            link = true,
                            linkData = "https://example.com",
                        ),
                    ),
                items = emptyList(),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = com.philkes.notallyx.data.model.NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )
        val outFile = File(tempFolder.root, "note.pdf")

        val result =
            exporter.exportHtmlToPdf(
                note.toHtml(showDateCreated = true, imagesRootFolder = null),
                PlatformUri.fromFile(outFile),
            )

        assertThat(result.isSuccess).isTrue()
        assertThat(outFile).exists()
        assertThat(DesktopPdfExporter.isValidPdfFile(outFile)).isTrue()

        Loader.loadPDF(outFile).use { doc ->
            assertThat(doc.numberOfPages).isGreaterThanOrEqualTo(1)
            val text = PDFTextStripper().apply { sortByPosition = true }.getText(doc)
            assertThat(text).contains("Quarterly Report")
            assertThat(text).contains("Hello bold world")
        }
    }

    @Test
    fun `exportHtmlToPdf generates multi-page readable PDF for nested checklist`() = runTest {
        val items =
            (1..80).map { idx ->
                ListItem(
                    body = "Checklist entry #$idx",
                    checked = idx % 3 == 0,
                    isChild = idx % 4 == 0,
                    order = idx,
                    children = mutableListOf(),
                )
            }
        val listNote =
            BaseNote(
                id = 2L,
                type = Type.LIST,
                folder = Folder.NOTES,
                color = BaseNote.COLOR_DEFAULT,
                title = "Long Checklist",
                pinned = false,
                timestamp = 1700000000000L,
                modifiedTimestamp = 1700000000000L,
                labels = emptyList(),
                body = "",
                spans = emptyList(),
                items = items,
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = com.philkes.notallyx.data.model.NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )
        val outFile = File(tempFolder.root, "checklist.pdf")

        val result =
            exporter.exportHtmlToPdf(
                listNote.toHtml(showDateCreated = false, imagesRootFolder = null),
                PlatformUri.fromFile(outFile),
            )

        assertThat(result.isSuccess).isTrue()
        Loader.loadPDF(outFile).use { doc ->
            assertThat(doc.numberOfPages).isGreaterThan(1)
            val text = PDFTextStripper().apply { sortByPosition = true }.getText(doc)
            assertThat(text).contains("Long Checklist")
            assertThat(text).contains("Checklist entry #1")
            assertThat(text).contains("Checklist entry #80")
        }
    }

    @Test
    fun `exportHtmlToPdf returns failure for empty target path`() = runTest {
        val result = exporter.exportHtmlToPdf("<html><body>Hello</body></html>", PlatformUri(""))

        assertThat(result.isFailure).isTrue()
    }
}
