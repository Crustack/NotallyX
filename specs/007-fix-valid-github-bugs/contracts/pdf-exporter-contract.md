# Contract: Cross-Platform PDF Exporter (`PdfExporter`)

**Issues**: `#1168` (`FR-012`, `FR-013`, `FR-014`, `FR-015`)
**Primary Interface**: `shared/src/commonMain/kotlin/com/philkes/notallyx/feature/migration/backup/PdfExporter.kt`

---

## Interface Definition

```kotlin
interface PdfExporter {
    suspend fun exportHtmlToPdf(
        htmlContent: String,
        targetUri: PlatformUri,
    ): Result<PlatformUri>
}
```

## Behavioral Guarantees (All Implementations)

1. **Non-blocking caller**: Heavy I/O and PDF rendering MUST NOT block the UI thread for file copying or JVM PDF rendering (Android `WebView` interaction runs on `Dispatchers.Main`; file copy and Desktop rendering run on `Dispatchers.IO`).
2. **Valid output validation**: Before returning `Result.success(targetUri)`, the implementation MUST verify that the produced PDF bytes are non-empty (`size > 0`) and begin with the ASCII `%PDF-` magic header.
3. **Guaranteed handle & temp cleanup**:
   - All output streams, input streams, and file descriptors MUST be explicitly closed **before** returning `Result.success`.
   - Every invocation MUST use an isolated temporary file (`File.createTempFile("export_", ".pdf", ...)`) deleted in `finally`, preventing concurrent/batch corruption.
4. **Failure hygiene**:
   - Any failure returns `Result.failure(exception)` with a non-blank diagnostic message (never silently returning `Result.success` with 0 bytes).
   - Callers (`EditNoteViewModel`, `EditListViewModel`, `NotesRouteViewModel`, common `EditNoteRoute` / `EditListRoute`) MUST show user-facing error feedback and delete any pre-created 0-byte destination document where supported.

## Platform-Specific Contracts

### Android (`AndroidPdfExporter` + `android.print.PdfExtensions`)
- **Serialization**: Acquires an internal `Mutex` so sequential/batch exports never race on `WebView` printing.
- **WebView & `PrintDocumentAdapter` lifecycle**:
  1. Attach `WebViewClient` **before** calling `loadDataWithBaseURL(null, content, "text/html", "utf-8", null)`.
  2. Guard `onPageFinished` with `AtomicBoolean(false)` (`compareAndSet(false, true)`) to ignore duplicate page-finished events.
  3. Call `adapter.onStart()` before `adapter.onLayout(...)`.
  4. Open temp file descriptor with `"rwt"`; fail explicitly if `null`.
  5. Close `ParcelFileDescriptor` inside both `onWriteFinished` and `onWriteFailed` **before** invoking `PdfPrintListener.onSuccess` / `onFailure`.
  6. Call `adapter.onFinish()` and `webView.destroy()` on completion/error/cancellation.
  7. Verify `pages.isNullOrEmpty() == false`, `tempFile.length() > 0`, and `%PDF-` prefix.
  8. Copy `tempFile` to `targetUri` on `Dispatchers.IO` using `contentResolver.openTruncatingOutputStream(outputUri)` and `.use` on both streams; delete `tempFile` in `finally`.

### Desktop (`DesktopPdfExporter` in `shared/desktopMain`)
- Replaces `NoOpPdfExporter` in `desktopPlatformModule` (`DesktopModule.kt`).
- Runs on `Dispatchers.IO`:
  1. Converts `htmlContent` to well-formed XHTML via `Jsoup.parse(htmlContent)` (`Syntax.xml`, UTF-8).
  2. Renders via `openhtmltopdf-pdfbox` (`PdfRendererBuilder`) into an isolated temp file, registering available system Unicode sans-serif/monospace TrueType fonts when present.
  3. Validates non-empty size and `%PDF-` header.
  4. Atomically moves/copies temp file to `targetUri` (`FileStorage` / `PlatformUri`), deleting temp file in `finally`.
- Wired into common `EditNoteRoute` and `EditListRoute` when handling `EditAction.EXPORT` -> `ExportFileType.PDF` via `FilePicker.createDocument(...)` + `PdfExporter`.
