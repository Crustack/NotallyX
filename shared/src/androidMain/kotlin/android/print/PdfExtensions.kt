package android.print

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.documentfile.provider.DocumentFile
import com.philkes.notallyx.core.common.extensions.nameWithoutExtension
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "PdfExtensions"
private val PDF_MAGIC_HEADER = "%PDF-".toByteArray(Charsets.US_ASCII)

/**
 * Needs to be in android.print package to access the package private methods of
 * [PrintDocumentAdapter].
 */
fun Context.printPdf(file: DocumentFile, content: String, pdfPrintListener: PdfPrintListener) {
    val webView = WebView(this)
    val pageHandled = AtomicBoolean(false)
    val completed = AtomicBoolean(false)

    fun finishSuccess(target: DocumentFile) {
        if (completed.compareAndSet(false, true)) {
            runCatching { webView.destroy() }
            pdfPrintListener.onSuccess(target)
        }
    }

    fun finishFailure(message: CharSequence?) {
        if (completed.compareAndSet(false, true)) {
            runCatching { webView.destroy() }
            pdfPrintListener.onFailure(message ?: "PDF export failed")
        }
    }

    // Assign WebViewClient BEFORE loading HTML so onPageFinished is never missed.
    webView.webViewClient =
        object : WebViewClient() {

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!pageHandled.compareAndSet(false, true)) return
                try {
                    val docName = file.nameWithoutExtension?.ifBlank { "note" } ?: "note"
                    val adapter = webView.createPrintDocumentAdapter(docName)
                    contentResolver.printPdf(
                        file = file,
                        adapter = adapter,
                        onSuccess = ::finishSuccess,
                        onFailure = ::finishFailure,
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to create or run PrintDocumentAdapter", e)
                    finishFailure(e.message ?: "Failed to render PDF")
                }
            }

            @Suppress("DEPRECATION")
            override fun onReceivedError(
                view: WebView?,
                errorCode: Int,
                description: String?,
                failingUrl: String?,
            ) {
                Log.w(TAG, "PDF WebView load error $errorCode: $description @ $failingUrl")
                if (pageHandled.compareAndSet(false, true)) {
                    finishFailure(description ?: "WebView error $errorCode")
                }
            }
        }

    webView.loadDataWithBaseURL(null, content, "text/html", "utf-8", null)
}

private fun ContentResolver.printPdf(
    file: DocumentFile,
    adapter: PrintDocumentAdapter,
    onSuccess: (DocumentFile) -> Unit,
    onFailure: (CharSequence?) -> Unit,
) {
    val onLayoutResult =
        object : PrintDocumentAdapter.LayoutResultCallback() {

            override fun onLayoutFailed(error: CharSequence?) {
                runCatching { adapter.onFinish() }
                onFailure(error ?: "PDF layout failed")
            }

            override fun onLayoutCancelled() {
                runCatching { adapter.onFinish() }
                onFailure("PDF layout cancelled")
            }

            override fun onLayoutFinished(info: PrintDocumentInfo?, changed: Boolean) {
                this@printPdf.writeToFile(file, adapter, onSuccess, onFailure)
            }
        }

    adapter.onStart()
    adapter.onLayout(null, createPrintAttributes(), null, onLayoutResult, null)
}

private fun ContentResolver.writeToFile(
    file: DocumentFile,
    adapter: PrintDocumentAdapter,
    onSuccess: (DocumentFile) -> Unit,
    onFailure: (CharSequence?) -> Unit,
) {
    val fileDescriptor: ParcelFileDescriptor =
        try {
            openFileDescriptor(file.uri, "rwt")
                ?: openFileDescriptor(file.uri, "rw")
                ?: throw IOException("Could not open ParcelFileDescriptor for '${file.uri}'")
        } catch (e: Exception) {
            runCatching { adapter.onFinish() }
            onFailure(e.message ?: "Failed to open PDF output descriptor")
            return
        }

    val onWriteResult =
        object : PrintDocumentAdapter.WriteResultCallback() {

            override fun onWriteFailed(error: CharSequence?) {
                runCatching { fileDescriptor.close() }
                runCatching { adapter.onFinish() }
                onFailure(error ?: "PDF write failed")
            }

            override fun onWriteCancelled() {
                runCatching { fileDescriptor.close() }
                runCatching { adapter.onFinish() }
                onFailure("PDF write cancelled")
            }

            override fun onWriteFinished(pages: Array<out PageRange>?) {
                // Close descriptor BEFORE validating/reading so all buffered PDF bytes are flushed.
                runCatching { fileDescriptor.close() }
                runCatching { adapter.onFinish() }
                if (pages.isNullOrEmpty()) {
                    onFailure("PDF write produced no pages")
                    return
                }
                if (!hasValidPdfHeader(file.uri)) {
                    onFailure("Generated PDF is empty or invalid")
                    return
                }
                onSuccess(file)
            }
        }

    val pages = arrayOf(PageRange.ALL_PAGES)
    try {
        adapter.onWrite(pages, fileDescriptor, null, onWriteResult)
    } catch (e: Exception) {
        runCatching { fileDescriptor.close() }
        runCatching { adapter.onFinish() }
        onFailure(e.message ?: "PDF write threw exception")
    }
}

fun ContentResolver.hasValidPdfHeader(uri: Uri): Boolean {
    return runCatching {
            openInputStream(uri)?.use { input ->
                val header = ByteArray(PDF_MAGIC_HEADER.size)
                var totalRead = 0
                while (totalRead < header.size) {
                    val read = input.read(header, totalRead, header.size - totalRead)
                    if (read == -1) break
                    totalRead += read
                }
                totalRead == PDF_MAGIC_HEADER.size && header.contentEquals(PDF_MAGIC_HEADER)
            } ?: false
        }
        .getOrDefault(false)
}

private fun createPrintAttributes(): PrintAttributes {
    return with(PrintAttributes.Builder()) {
        setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        setResolution(PrintAttributes.Resolution("Standard", "Standard", 100, 100))
        build()
    }
}

interface PdfPrintListener {

    fun onSuccess(file: DocumentFile)

    fun onFailure(message: CharSequence?)
}
