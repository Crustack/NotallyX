package com.philkes.notallyx.feature.migration.imports.txt

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.philkes.notallyx.core.common.extensions.MIME_TYPE_JSON
import com.philkes.notallyx.core.common.extensions.log
import com.philkes.notallyx.core.common.extensions.readFileContents
import com.philkes.notallyx.core.common.result.Progress
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.migration.ExportMimeType
import com.philkes.notallyx.feature.migration.imports.ExternalImporter
import com.philkes.notallyx.feature.migration.imports.utils.parseBodyAndSpansFromMarkdown
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

class PlainTextImporter : ExternalImporter {

    override fun import(
        app: Application,
        source: Uri,
        destination: File,
        progress: MutableStateFlow<Progress?>?,
    ): Pair<List<BaseNote>, File?> {
        val notes = mutableListOf<BaseNote>()
        fun readTxtFiles(file: DocumentFile) {
            when {
                file.isDirectory -> {
                    file.listFiles().forEach { readTxtFiles(it) }
                }

                file.isFile -> {
                    if (file.type?.isTextMimeType() == false) {
                        return
                    }
                    val fileNameWithoutExtension = file.name?.substringBeforeLast(".") ?: ""
                    var content = app.contentResolver.readFileContents(file.uri)
                    val listItems = mutableListOf<ListItem>()
                    // If content contains recognizable list syntax, prefer importing as LIST
                    // If its markdown there could only be a headerline, ignore it for LISTs
                    val listContent =
                        if (file.isMarkdownFile() && content.startsWith("#")) {
                            content.lines().drop(1).joinToString("\n")
                        } else content
                    listContent.findListSyntaxRegex()?.let { listSyntaxRegex ->
                        listItems.addAll(listContent.extractListItems(listSyntaxRegex))
                        content = ""
                    }
                    val timestamp = System.currentTimeMillis()

                    val (body, spans) =
                        if (file.isMarkdownFile() && listItems.isEmpty()) {
                            // Parse Markdown into body + spans, ignoring unsupported formatting
                            try {
                                parseBodyAndSpansFromMarkdown(content)
                            } catch (e: Exception) {
                                app.log(
                                    TAG,
                                    msg =
                                        "Parsing from Markdown content failed, will import as raw text. Markdown Content:\n$content",
                                    throwable = e,
                                )
                                // Fallback to plain text if parser fails
                                Pair(content, emptyList())
                            }
                        } else Pair(content, emptyList())

                    notes.add(
                        BaseNote(
                            id = 0L, // Auto-generated
                            type = if (listItems.isEmpty()) Type.NOTE else Type.LIST,
                            folder = Folder.NOTES,
                            color = BaseNote.COLOR_DEFAULT,
                            title = fileNameWithoutExtension,
                            pinned = false,
                            timestamp = timestamp,
                            modifiedTimestamp = timestamp,
                            labels = listOf(),
                            body = if (listItems.isEmpty()) body else "",
                            spans = if (listItems.isEmpty()) spans else listOf(),
                            items = listItems,
                            images = listOf(),
                            files = listOf(),
                            audios = listOf(),
                            reminders = listOf(),
                            NoteViewMode.EDIT,
                            false,
                        )
                    )
                }
            }
        }
        val file =
            when {
                source.scheme == ContentResolver.SCHEME_FILE ->
                    source.path?.let { DocumentFile.fromFile(File(it)) }
                source.pathSegments.firstOrNull() == "tree" -> DocumentFile.fromTreeUri(app, source)
                else -> DocumentFile.fromSingleUri(app, source)
            }
        file?.let { readTxtFiles(it) }
        return Pair(notes, null)
    }

    private fun String.isTextMimeType(): Boolean {
        return startsWith("text/") || this in APPLICATION_TEXT_MIME_TYPES
    }

    private fun DocumentFile.isMarkdownFile(): Boolean {
        return (type?.equals(ExportMimeType.MD.mimeType, ignoreCase = true) == true) ||
            (name
                ?.substringAfterLast('.', "")
                ?.equals(ExportMimeType.MD.fileExtension, ignoreCase = true) == true)
    }

    companion object {
        private const val TAG = "PlainTextImporter"
    }
}

val APPLICATION_TEXT_MIME_TYPES =
    arrayOf(
        MIME_TYPE_JSON,
        "application/xml",
        "application/javascript",
        "application/xhtml+xml",
        "application/yaml",
    )
