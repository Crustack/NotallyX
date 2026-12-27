package com.philkes.notallyx.feature.migration.backup

import android.content.ContextWrapper
import android.print.PdfPrintListener
import android.print.printPdf
import androidx.documentfile.provider.DocumentFile
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.extensions.createFileSafe
import com.philkes.notallyx.core.common.extensions.getCurrentImagesDirectory
import com.philkes.notallyx.core.common.extensions.openTruncatingOutputStream
import com.philkes.notallyx.core.common.extensions.showToast
import com.philkes.notallyx.core.common.result.Progress
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.security.TextEncryption
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.extensions.toHtml
import com.philkes.notallyx.data.model.extensions.toJson
import com.philkes.notallyx.data.model.extensions.toMarkdown
import com.philkes.notallyx.data.model.extensions.toTxt
import com.philkes.notallyx.feature.migration.ExportMimeType
import com.philkes.notallyx.feature.migration.progress.BackupProgress
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File
import java.io.IOException
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

fun exportPdfFileFolder(
    app: ContextWrapper,
    note: BaseNote,
    folder: DocumentFile,
    fileName: String = note.title,
    pdfPrintListener: PdfPrintListener? = null,
    progress: MutableStateFlow<Progress?>? = null,
    counter: AtomicInteger? = null,
    total: Int? = null,
    duplicateFileCount: Int = 1,
) {
    val validFileName = fileName.ifBlank { app.getString(R.string.note) }
    val filePath = "$validFileName.${ExportMimeType.PDF.fileExtension}"
    if (folder.findFile(filePath)?.exists() == true) {
        val duplicateFileName =
            findFreeDuplicateFileName(folder, validFileName, ExportMimeType.PDF.fileExtension)
        return exportPdfFileFolder(
            app,
            note,
            folder,
            duplicateFileName,
            pdfPrintListener,
            progress,
            counter,
            total,
            duplicateFileCount + 1,
        )
    }
    folder
        .createFileSafe(
            ExportMimeType.PDF.mimeType,
            validFileName,
            ".${ExportMimeType.PDF.fileExtension}",
        )
        .let { exportPdfFile(app, note, it, progress, counter, total, pdfPrintListener) }
}

suspend fun exportPdfFileFolderSuspend(
    app: ContextWrapper,
    note: BaseNote,
    folder: DocumentFile,
    pdfExporter: PdfExporter,
    fileName: String = note.title,
    encrypt: Boolean = false,
): Result<DocumentFile> {
    val validFileName = fileName.ifBlank { app.getString(R.string.note) }
    val filePath = "$validFileName.${ExportMimeType.PDF.fileExtension}"
    val finalName =
        if (folder.findFile(filePath)?.exists() == true) {
            findFreeDuplicateFileName(folder, validFileName, ExportMimeType.PDF.fileExtension)
        } else {
            validFileName
        }
    val outputFile =
        folder.createFileSafe(
            ExportMimeType.PDF.mimeType,
            finalName,
            ".${ExportMimeType.PDF.fileExtension}",
        )
    val html =
        note.toHtml(
            NotallyXPreferences.getInstance(app).showDateCreated(),
            app.getCurrentImagesDirectory(),
        )
    val result =
        if (encrypt) {
            exportEncryptedPdf(app, note, outputFile)
        } else {
            pdfExporter.exportHtmlToPdf(html, PlatformUri(outputFile.uri.toString()))
        }
    return if (result.isSuccess) {
        Result.success(outputFile)
    } else {
        runCatching { if (outputFile.length() == 0L) outputFile.delete() }
        Result.failure(result.exceptionOrNull() ?: java.io.IOException("PDF export failed"))
    }
}

fun exportPdfFile(
    app: ContextWrapper,
    note: BaseNote,
    outputFile: DocumentFile,
    progress: MutableStateFlow<Progress?>? = null,
    counter: AtomicInteger? = null,
    total: Int? = null,
    pdfPrintListener: PdfPrintListener? = null,
) {
    val exportedDir = File(app.cacheDir, "exported").apply { mkdirs() }
    val rawTempFile = File.createTempFile("export_", ".pdf", exportedDir)
    val tempFile = DocumentFile.fromFile(rawTempFile)
    val html =
        note.toHtml(
            NotallyXPreferences.getInstance(app).showDateCreated(),
            app.getCurrentImagesDirectory(),
        )
    app.printPdf(
        tempFile,
        html,
        object : PdfPrintListener {
            override fun onSuccess(file: DocumentFile) {
                try {
                    val input =
                        app.contentResolver.openInputStream(file.uri)
                            ?: throw java.io.IOException("Could not open rendered PDF")
                    input.use { inStream ->
                        app.contentResolver.openTruncatingOutputStream(outputFile.uri).use {
                            outStream ->
                            inStream.copyTo(outStream)
                            outStream.flush()
                        }
                    }
                    if (progress != null) {
                        progress.value =
                            BackupProgress(current = counter!!.incrementAndGet(), total = total!!)
                        if (counter.get() == total) {
                            pdfPrintListener?.onSuccess(outputFile)
                        }
                    } else {
                        pdfPrintListener?.onSuccess(outputFile)
                    }
                } catch (e: Exception) {
                    runCatching { if (outputFile.length() == 0L) outputFile.delete() }
                    pdfPrintListener?.onFailure(e.message ?: "Failed to copy PDF")
                } finally {
                    runCatching { rawTempFile.delete() }
                }
            }

            override fun onFailure(message: CharSequence?) {
                runCatching { rawTempFile.delete() }
                runCatching { if (outputFile.length() == 0L) outputFile.delete() }
                pdfPrintListener?.onFailure(message)
            }
        },
    )
}

fun isExportEncryptionEnabled(app: ContextWrapper): Boolean =
    NotallyXPreferences.getInstance(app).exportPassword.value.isNotEmpty()

/**
 * Renders [note] as a PDF protected with the export password, which any PDF reader asks for. The
 * unencrypted PDF only ever exists in the app's cache.
 */
suspend fun exportEncryptedPdf(
    app: ContextWrapper,
    note: BaseNote,
    outputFile: DocumentFile,
): Result<Unit> {
    val preferences = NotallyXPreferences.getInstance(app)
    val password = preferences.exportPassword.value
    val exportedDir = File(app.cacheDir, "exported").apply { mkdirs() }
    val plainFile = File.createTempFile("export_", ".pdf", exportedDir)
    val encryptedFile = File.createTempFile("export_encrypted_", ".pdf", exportedDir)
    return try {
        val html = note.toHtml(preferences.showDateCreated(), app.getCurrentImagesDirectory())
        check(password.isNotEmpty()) { "Export password is not available" }
        renderPdf(app, html, plainFile)
        withContext(Dispatchers.IO) {
            encryptPdf(app, plainFile, encryptedFile, password)
            ensureActive()
            app.contentResolver.openTruncatingOutputStream(outputFile.uri).use { output ->
                encryptedFile.inputStream().use { it.copyTo(output) }
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        runCatching { if (outputFile.length() == 0L) outputFile.delete() }
        throw e
    } catch (e: IllegalArgumentException) {
        // PDF encryption does not accept every character, e.g. many emojis
        withContext(Dispatchers.Main) {
            app.showToast(R.string.export_password_unsupported_pdf)
        }
        runCatching { if (outputFile.length() == 0L) outputFile.delete() }
        Result.failure(e)
    } catch (e: Exception) {
        runCatching { if (outputFile.length() == 0L) outputFile.delete() }
        Result.failure(e)
    } finally {
        plainFile.delete()
        encryptedFile.delete()
    }
}

/** The Android print framework has to be used from the main thread */
private suspend fun renderPdf(app: ContextWrapper, html: String, target: File) =
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<Unit> { continuation ->
            app.printPdf(
                DocumentFile.fromFile(target),
                html,
                object : PdfPrintListener {
                    override fun onSuccess(file: DocumentFile) {
                        if (continuation.isActive) {
                            continuation.resume(Unit)
                        } else {
                            // Cancelled meanwhile, don't leave an unencrypted copy behind
                            target.delete()
                        }
                    }

                    override fun onFailure(message: CharSequence?) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(IOException(message?.toString()))
                        } else {
                            target.delete()
                        }
                    }
                },
            )
        }
    }

private fun encryptPdf(app: ContextWrapper, source: File, target: File, password: String) {
    PDFBoxResourceLoader.init(app)
    PDDocument.load(source).use { document ->
        val policy = StandardProtectionPolicy(password, password, AccessPermission())
        policy.encryptionKeyLength = 256
        document.protect(policy)
        target.outputStream().use { document.save(it) }
    }
}

suspend fun exportPlainTextFileFolder(
    app: ContextWrapper,
    note: BaseNote,
    exportType: ExportMimeType,
    folder: DocumentFile,
    fileName: String = note.title,
    progress: MutableStateFlow<Progress?>? = null,
    counter: AtomicInteger? = null,
    total: Int? = null,
    duplicateFileCount: Int = 1,
    encrypt: Boolean = false,
): DocumentFile? {
    val validFileName = fileName.ifBlank { app.getString(R.string.note) }
    if (folder.findFile("$validFileName.${exportType.fileExtension}")?.exists() == true) {
        val duplicateFileName =
            findFreeDuplicateFileName(folder, validFileName, exportType.fileExtension)
        return exportPlainTextFileFolder(
            app,
            note,
            exportType,
            folder,
            duplicateFileName,
            progress,
            counter,
            total,
            duplicateFileCount + 1,
            encrypt,
        )
    }
    return withContext(Dispatchers.IO) {
        val file =
            folder
                .createFileSafe(exportType.mimeType, validFileName, ".${exportType.fileExtension}")
                .let {
                    exportPlainTextFile(app, note, it, exportType, encrypt)
                    it
                }
        progress?.value = BackupProgress(current = counter!!.incrementAndGet(), total = total!!)
        return@withContext file
    }
}

suspend fun exportPlainTextFile(
    app: ContextWrapper,
    note: BaseNote,
    outputFile: DocumentFile,
    exportType: ExportMimeType,
    encrypt: Boolean = false,
) =
    withContext(Dispatchers.IO) {
        val text =
            when (exportType) {
                ExportMimeType.TXT -> note.toTxt(includeTitle = false, includeCreationDate = false)

                ExportMimeType.JSON -> note.toJson()
                ExportMimeType.HTML ->
                    note.toHtml(
                        NotallyXPreferences.getInstance(app).showDateCreated(),
                        app.getCurrentImagesDirectory(),
                    )

                ExportMimeType.MD -> note.toMarkdown()
                else -> TODO("Unsupported MimeType for Export: $exportType")
            }
        val password = NotallyXPreferences.getInstance(app).exportPassword.value
        val content =
            if (encrypt) {
                // Fail instead of writing plaintext if the password cannot be read
                check(password.isNotEmpty()) { "Export password is not available" }
                TextEncryption.encrypt(text, password)
            } else text
        app.contentResolver.openOutputStream(outputFile.uri)?.use { stream ->
            OutputStreamWriter(stream).use { writer -> writer.write(content) }
        }
    }

private fun findFreeDuplicateFileName(
    folder: DocumentFile,
    fileName: String,
    fileExtension: String,
): String {
    val existingNames = folder.listFiles().mapNotNull { it.name }.toSet()
    if ("$fileName.$fileExtension" !in existingNames) return fileName

    var index = 0
    var newName: String

    do {
        index++
        newName = "$fileName ($index).$fileExtension"
    } while (newName in existingNames)

    return "$fileName ($index)"
}
