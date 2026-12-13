package com.philkes.notallyx.feature.migration.backup

import android.content.Context
import android.net.Uri
import android.print.PdfPrintListener
import android.print.printPdf
import androidx.documentfile.provider.DocumentFile
import com.philkes.notallyx.core.common.extensions.openTruncatingOutputStream
import com.philkes.notallyx.core.platform.PlatformUri
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AndroidPdfExporter(private val context: Context) : PdfExporter {

    private val exportMutex = Mutex()

    override suspend fun exportHtmlToPdf(
        htmlContent: String,
        targetUri: PlatformUri,
    ): Result<PlatformUri> = exportMutex.withLock {
        val exportedDir = File(context.cacheDir, "exported").apply { mkdirs() }
        val tempFile =
            withContext(Dispatchers.IO) { File.createTempFile("export_", ".pdf", exportedDir) }
        try {
            val renderResult =
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine<Result<DocumentFile>> { continuation ->
                        val tempDoc = DocumentFile.fromFile(tempFile)
                        context.printPdf(
                            tempDoc,
                            htmlContent,
                            object : PdfPrintListener {
                                override fun onSuccess(file: DocumentFile) {
                                    if (continuation.isActive) {
                                        continuation.resume(Result.success(file))
                                    }
                                }

                                override fun onFailure(message: CharSequence?) {
                                    if (continuation.isActive) {
                                        continuation.resume(
                                            Result.failure(
                                                IOException(
                                                    message?.toString() ?: "PDF export failed"
                                                )
                                            )
                                        )
                                    }
                                }
                            },
                        )
                    }
                }

            val renderedDoc = renderResult.getOrElse { error ->
                return@withLock Result.failure(error)
            }

            withContext(Dispatchers.IO) {
                val outputUri = Uri.parse(targetUri.uriString)
                val inputStream =
                    context.contentResolver.openInputStream(renderedDoc.uri)
                        ?: throw IOException(
                            "Could not open rendered temp PDF '${renderedDoc.uri}'"
                        )
                inputStream.use { input ->
                    context.contentResolver.openTruncatingOutputStream(outputUri).use { out ->
                        input.copyTo(out)
                        out.flush()
                    }
                }
            }
            Result.success(targetUri)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            withContext(Dispatchers.IO) { runCatching { tempFile.delete() } }
        }
    }
}
