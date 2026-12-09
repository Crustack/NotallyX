package com.philkes.notallyx.feature.migration.backup

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder
import com.philkes.notallyx.core.platform.PlatformUri
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Entities

/**
 * Desktop JVM [PdfExporter] that normalizes note HTML to well-formed XHTML via Jsoup and renders
 * standards-compliant PDF documents via OpenHTMLtoPDF (Apache PDFBox 3).
 */
class DesktopPdfExporter : PdfExporter {

    override suspend fun exportHtmlToPdf(
        htmlContent: String,
        targetUri: PlatformUri,
    ): Result<PlatformUri> =
        withContext(Dispatchers.IO) {
            val tempFile = File.createTempFile("notallyx_export_", ".pdf")
            try {
                val targetFile = resolveTargetFile(targetUri)
                targetFile.parentFile?.mkdirs()

                val xhtml = toWellFormedXhtml(htmlContent)
                FileOutputStream(tempFile).use { outputStream ->
                    val builder = PdfRendererBuilder()
                    registerSystemUnicodeFonts(builder)
                    builder.withHtmlContent(xhtml, targetFile.parentFile?.toURI()?.toString())
                    builder.toStream(outputStream)
                    builder.run()
                    outputStream.flush()
                }

                if (!isValidPdfFile(tempFile)) {
                    throw IOException("Generated PDF file is empty or invalid")
                }

                tempFile.copyTo(targetFile, overwrite = true)
                if (!isValidPdfFile(targetFile)) {
                    runCatching { targetFile.delete() }
                    throw IOException("Exported PDF destination file is empty or invalid")
                }
                Result.success(targetUri)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                runCatching { tempFile.delete() }
            }
        }

    internal fun toWellFormedXhtml(htmlContent: String): String {
        val doc = Jsoup.parse(htmlContent)
        // OpenHTMLtoPDF ignores <input type="checkbox"> outside <form>; render visible checkboxes.
        doc.select("input[type=checkbox]").forEach { input ->
            val checked = input.hasAttr("checked")
            val symbol = if (checked) "\u2611 " else "\u2610 "
            input.replaceWith(
                org.jsoup.nodes.Element("span").attr("class", "notallyx-checkbox").text(symbol)
            )
        }
        doc.outputSettings()
            .syntax(Document.OutputSettings.Syntax.xml)
            .escapeMode(Entities.EscapeMode.xhtml)
            .charset(Charsets.UTF_8)
            .prettyPrint(false)

        // Ensure clean printable margins and wrapping even if source HTML has minimal CSS.
        if (doc.head().select("style[data-notallyx-pdf]").isEmpty()) {
            doc.head()
                .append(
                    "<style data-notallyx-pdf=\"true\">" +
                        "@page { size: A4; margin: 16mm; } " +
                        "body { font-family: 'NotallySans', sans-serif; font-size: 11pt; line-height: 1.45; word-wrap: break-word; overflow-wrap: break-word; } " +
                        "pre, code { font-family: 'NotallyMono', monospace; white-space: pre-wrap; }" +
                        "</style>"
                )
        }
        return doc.html()
    }

    private fun resolveTargetFile(targetUri: PlatformUri): File {
        val raw = targetUri.uriString.trim()
        if (raw.isEmpty()) throw IOException("Target PDF path is empty")
        return if (raw.startsWith("file:", ignoreCase = true)) {
            File(URI(raw))
        } else {
            File(raw)
        }
    }

    private fun registerSystemUnicodeFonts(builder: PdfRendererBuilder) {
        val sansCandidates =
            listOf(
                "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
                "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf",
                "/System/Library/Fonts/Supplemental/Arial.ttf",
                "C:\\Windows\\Fonts\\arial.ttf",
            )
        val monoCandidates =
            listOf(
                "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf",
                "/usr/share/fonts/truetype/liberation/LiberationMono-Regular.ttf",
                "/System/Library/Fonts/Supplemental/Courier New.ttf",
                "C:\\Windows\\Fonts\\cour.ttf",
            )
        sansCandidates
            .firstOrNull { File(it).isFile }
            ?.let { path -> runCatching { builder.useFont(File(path), "NotallySans") } }
        monoCandidates
            .firstOrNull { File(it).isFile }
            ?.let { path -> runCatching { builder.useFont(File(path), "NotallyMono") } }
    }

    companion object {
        private val PDF_HEADER = "%PDF-".toByteArray(Charsets.US_ASCII)

        internal fun isValidPdfFile(file: File): Boolean {
            if (!file.exists() || file.length() < PDF_HEADER.size) return false
            return runCatching {
                    file.inputStream().use { input ->
                        val bytes = ByteArray(PDF_HEADER.size)
                        val read = input.read(bytes)
                        read == PDF_HEADER.size && bytes.contentEquals(PDF_HEADER)
                    }
                }
                .getOrDefault(false)
        }
    }
}
