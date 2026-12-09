package com.philkes.notallyx.data.imports

// TODO: wait for new roboelectric version for API 35
//  see https://github.com/robolectric/robolectric/pull/9680

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.common.extensions.*
import com.philkes.notallyx.core.database.BackupSQLiteDriver
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.data.ShadowContextImplMedia
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.*
import com.philkes.notallyx.feature.migration.imports.ImportSource
import com.philkes.notallyx.feature.migration.imports.NotesImporter
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Condition
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowEnvironment

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35], shadows = [ShadowContextImplMedia::class])
class NotesImporterTest {
    private lateinit var application: Application
    private lateinit var database: NotallyDatabase

    @Before
    fun setup() {
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        application = ApplicationProvider.getApplicationContext()
        database =
            Room.inMemoryDatabaseBuilder(application, NotallyDatabase::class.java)
                .setDriver(BackupSQLiteDriver(application))
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `importFiles Google Keep`() {
        testImport(ImportSource.GOOGLE_KEEP, 8)
    }

    @Test
    fun `importFiles Google Keep german Takeout zip`() {
        testImport(
            prepareImportSources(ImportSource.GOOGLE_KEEP, "Takeout_German.zip"),
            ImportSource.GOOGLE_KEEP,
            8,
        )
    }

    @Test
    fun `importFiles Google Keep other Takeout zip`() {
        testImport(
            prepareImportSources(ImportSource.GOOGLE_KEEP, "Takeout_Other.zip"),
            ImportSource.GOOGLE_KEEP,
            8,
        )
    }

    @Test
    fun `importFiles Evernote`() {
        // Evernote does not export archived and deleted notes
        testImport(ImportSource.EVERNOTE, 6)
    }

    @Test
    fun `importFiles Quillpad`() {
        testImport(ImportSource.QUILLPAD, 9)
    }

    @Test
    fun `importFiles PlainText single file`() {
        val tempDir = Files.createTempDirectory("imports-plaintext-single").toFile()
        try {
            File(tempDir, "quick_note.txt").writeText("Single plain text body\nSecond line")
            val authority = registerTestDocumentsProvider(tempDir)
            val singleUri = DocumentsContract.buildDocumentUri(authority, "quick_note.txt")

            runBlocking {
                val result =
                    NotesImporter(application, database).import(singleUri, ImportSource.PLAIN_TEXT)
                assertThat(result.inserted).isEqualTo(1)
                assertThat(result.duplicates).isEqualTo(0)
                assertThat(result.corruptedNotes).isEqualTo(0)

                val notes = database.getBaseNoteDao().getAll()
                assertThat(notes).hasSize(1)
                val note = notes.single()
                assertThat(note.title).isEqualTo("quick_note")
                assertThat(note.type).isEqualTo(Type.NOTE)
                assertThat(note.body).isEqualTo("Single plain text body\nSecond line")
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `importFiles PlainText directory tree handles txt markdown checklist nested dir and deduplication`() {
        val tempDir = Files.createTempDirectory("imports-plaintext-tree").toFile()
        try {
            File(tempDir, "meeting.txt").writeText("Team sync notes\nAction items")
            File(tempDir, "formatted.md").writeText("Hello **bold** and *italic*")
            File(tempDir, "shopping.txt").writeText("- [ ] Milk\n- [x] Eggs\n    - [ ] Organic")
            File(tempDir, "ignored.png").writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
            val nestedDir = File(tempDir, "nested").apply { mkdirs() }
            File(nestedDir, "subnote.txt").writeText("Nested note body")

            val authority = registerTestDocumentsProvider(tempDir)
            val treeUri =
                DocumentsContract.buildTreeDocumentUri(authority, TestDocumentsProvider.ROOT_DOC_ID)

            runBlocking {
                val importer = NotesImporter(application, database)
                val firstImport = importer.import(treeUri, ImportSource.PLAIN_TEXT)
                assertThat(firstImport.inserted).isEqualTo(4)
                assertThat(firstImport.duplicates).isEqualTo(0)
                assertThat(firstImport.corruptedNotes).isEqualTo(0)

                val notesByTitle = database.getBaseNoteDao().getAll().associateBy { it.title }
                assertThat(notesByTitle.keys)
                    .containsExactlyInAnyOrder("meeting", "formatted", "shopping", "subnote")

                val meeting = notesByTitle.getValue("meeting")
                assertThat(meeting.type).isEqualTo(Type.NOTE)
                assertThat(meeting.body).isEqualTo("Team sync notes\nAction items")

                val formatted = notesByTitle.getValue("formatted")
                assertThat(formatted.type).isEqualTo(Type.NOTE)
                assertThat(formatted.body).isEqualTo("Hello bold and italic")
                assertThat(formatted.spans)
                    .anySatisfy { span ->
                        assertThat(span.bold).isTrue()
                        assertThat(span.start).isEqualTo(6)
                        assertThat(span.end).isEqualTo(10)
                    }
                    .anySatisfy { span ->
                        assertThat(span.italic).isTrue()
                        assertThat(span.start).isEqualTo(15)
                        assertThat(span.end).isEqualTo(21)
                    }

                val shopping = notesByTitle.getValue("shopping")
                assertThat(shopping.type).isEqualTo(Type.LIST)
                assertThat(shopping.items).hasSize(3)
                assertThat(shopping.items[0].body).isEqualTo("Milk")
                assertThat(shopping.items[0].checked).isFalse()
                assertThat(shopping.items[0].isChild).isFalse()
                assertThat(shopping.items[1].body).isEqualTo("Eggs")
                assertThat(shopping.items[1].checked).isTrue()
                assertThat(shopping.items[1].isChild).isFalse()
                assertThat(shopping.items[2].body).isEqualTo("Organic")
                assertThat(shopping.items[2].checked).isFalse()
                assertThat(shopping.items[2].isChild).isTrue()

                val subnote = notesByTitle.getValue("subnote")
                assertThat(subnote.type).isEqualTo(Type.NOTE)
                assertThat(subnote.body).isEqualTo("Nested note body")

                // Re-importing the exact same tree skips all 4 duplicates
                val secondImport = importer.import(treeUri, ImportSource.PLAIN_TEXT)
                assertThat(secondImport.inserted).isEqualTo(0)
                assertThat(secondImport.duplicates).isEqualTo(4)
                assertThat(database.getBaseNoteDao().getAll()).hasSize(4)
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `importFiles Json single file`() {
        val tempDir = Files.createTempDirectory("imports-json-single").toFile()
        try {
            val sourceNote =
                BaseNote(
                    id = 42L,
                    type = Type.NOTE,
                    folder = Folder.NOTES,
                    color = "#FAAFA9",
                    title = "Original Title",
                    pinned = true,
                    timestamp = 1_700_000_000_000L,
                    modifiedTimestamp = 1_700_000_005_000L,
                    labels = listOf("JsonLabel"),
                    body = "Formatted JSON note body",
                    spans = listOf(SpanRepresentation(start = 0, end = 9, bold = true)),
                    items = emptyList(),
                    images = emptyList(),
                    files = emptyList(),
                    audios = emptyList(),
                    reminders = emptyList(),
                    viewMode = NoteViewMode.READ_ONLY,
                    isPinnedToStatus = false,
                )
            File(tempDir, "exported_note.json").writeText(sourceNote.toJson())
            val authority = registerTestDocumentsProvider(tempDir)
            val singleUri = DocumentsContract.buildDocumentUri(authority, "exported_note.json")

            runBlocking {
                val result =
                    NotesImporter(application, database).import(singleUri, ImportSource.JSON)
                assertThat(result.inserted).isEqualTo(1)
                assertThat(result.duplicates).isEqualTo(0)
                assertThat(result.corruptedNotes).isEqualTo(0)

                val imported = database.getBaseNoteDao().getAll().single()
                assertThat(imported.title).isEqualTo("exported_note")
                assertThat(imported.type).isEqualTo(Type.NOTE)
                assertThat(imported.color).isEqualTo("#FAAFA9")
                assertThat(imported.pinned).isTrue()
                assertThat(imported.body).isEqualTo("Formatted JSON note body")
                assertThat(imported.spans)
                    .containsExactly(SpanRepresentation(start = 0, end = 9, bold = true))
                assertThat(imported.labels).containsExactly("JsonLabel")
                assertThat(imported.viewMode).isEqualTo(NoteViewMode.READ_ONLY)

                val labels = database.getLabelDao().getAll().first()
                assertThat(labels.map { it.value }).containsExactly("JsonLabel")
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `importFiles Json directory tree imports notes and lists and skips non-json files`() {
        val tempDir = Files.createTempDirectory("imports-json-tree").toFile()
        try {
            val textNote =
                BaseNote(
                    id = 1L,
                    type = Type.NOTE,
                    folder = Folder.NOTES,
                    color = "#E2F6D3",
                    title = "Alpha",
                    pinned = false,
                    timestamp = 1_700_000_000_000L,
                    modifiedTimestamp = 1_700_000_000_000L,
                    labels = listOf("AlphaLabel"),
                    body = "Alpha body",
                    spans = listOf(SpanRepresentation(start = 0, end = 5, italic = true)),
                    items = emptyList(),
                    images = emptyList(),
                    files = emptyList(),
                    audios = emptyList(),
                    reminders = emptyList(),
                    viewMode = NoteViewMode.EDIT,
                    isPinnedToStatus = false,
                )
            val listNote =
                BaseNote(
                    id = 2L,
                    type = Type.LIST,
                    folder = Folder.NOTES,
                    color = BaseNote.COLOR_DEFAULT,
                    title = "Todo",
                    pinned = true,
                    timestamp = 1_700_000_010_000L,
                    modifiedTimestamp = 1_700_000_010_000L,
                    labels = listOf("ListLabel"),
                    body = "",
                    spans = emptyList(),
                    items =
                        listOf(
                            ListItem(
                                "Task A",
                                checked = true,
                                isChild = false,
                                order = 0,
                                children = mutableListOf(),
                            ),
                            ListItem(
                                "Task B",
                                checked = false,
                                isChild = true,
                                order = 1,
                                children = mutableListOf(),
                            ),
                        ),
                    images = emptyList(),
                    files = emptyList(),
                    audios = emptyList(),
                    reminders = emptyList(),
                    viewMode = NoteViewMode.EDIT,
                    isPinnedToStatus = false,
                )

            File(tempDir, "alpha_note.json").writeText(textNote.toJson())
            File(tempDir, "todo_list.json").writeText(listNote.toJson())
            File(tempDir, "readme.txt").writeText("Should be ignored by JsonImporter")

            val authority = registerTestDocumentsProvider(tempDir)
            val treeUri =
                DocumentsContract.buildTreeDocumentUri(authority, TestDocumentsProvider.ROOT_DOC_ID)

            runBlocking {
                val importer = NotesImporter(application, database)
                val firstImport = importer.import(treeUri, ImportSource.JSON)
                assertThat(firstImport.inserted).isEqualTo(2)
                assertThat(firstImport.duplicates).isEqualTo(0)
                assertThat(firstImport.corruptedNotes).isEqualTo(0)

                val notesByTitle = database.getBaseNoteDao().getAll().associateBy { it.title }
                assertThat(notesByTitle.keys).containsExactlyInAnyOrder("alpha_note", "todo_list")

                val importedAlpha = notesByTitle.getValue("alpha_note")
                assertThat(importedAlpha.type).isEqualTo(Type.NOTE)
                assertThat(importedAlpha.body).isEqualTo("Alpha body")
                assertThat(importedAlpha.color).isEqualTo("#E2F6D3")
                assertThat(importedAlpha.spans)
                    .containsExactly(SpanRepresentation(start = 0, end = 5, italic = true))

                val importedTodo = notesByTitle.getValue("todo_list")
                assertThat(importedTodo.type).isEqualTo(Type.LIST)
                assertThat(importedTodo.pinned).isTrue()
                assertThat(importedTodo.items).hasSize(2)
                assertThat(importedTodo.items[0].body).isEqualTo("Task A")
                assertThat(importedTodo.items[0].checked).isTrue()
                assertThat(importedTodo.items[1].body).isEqualTo("Task B")
                assertThat(importedTodo.items[1].isChild).isTrue()

                val labels = database.getLabelDao().getAll().first().map { it.value }
                assertThat(labels).containsExactlyInAnyOrder("AlphaLabel", "ListLabel")

                // Re-importing the same JSON directory deduplicates both notes
                val secondImport = importer.import(treeUri, ImportSource.JSON)
                assertThat(secondImport.inserted).isEqualTo(0)
                assertThat(secondImport.duplicates).isEqualTo(2)
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun registerTestDocumentsProvider(rootDir: File): String {
        val authority = "com.philkes.notallyx.test.docs.${System.nanoTime()}"
        val provider = TestDocumentsProvider(rootDir)
        provider.attachInfo(application, ProviderInfo().apply { this.authority = authority })
        ShadowContentResolver.registerProviderInternal(authority, provider)
        return authority
    }

    private class TestDocumentsProvider(private val rootDir: File) : ContentProvider() {

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val segments = uri.pathSegments
            if (segments.lastOrNull() == "children") {
                val parentDocId = segments[segments.size - 2]
                val parentDir = resolveFile(parentDocId)
                val cols = projection ?: arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val cursor = MatrixCursor(cols)
                parentDir
                    .listFiles()
                    ?.sortedBy { it.name }
                    ?.forEach { child ->
                        val childDocId =
                            child.relativeTo(rootDir).path.replace(File.separatorChar, '/')
                        cursor.addRow(buildRow(cols, childDocId, child))
                    }
                return cursor
            }

            val docId = extractDocumentId(uri)
            val file = resolveFile(docId)
            val cols =
                projection
                    ?: arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                    )
            val cursor = MatrixCursor(cols)
            if (file.exists()) {
                cursor.addRow(buildRow(cols, docId, file))
            }
            return cursor
        }

        override fun getType(uri: Uri): String {
            return mimeTypeFor(resolveFile(extractDocumentId(uri)))
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val file = resolveFile(extractDocumentId(uri))
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
            0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        private fun extractDocumentId(uri: Uri): String {
            val segments = uri.pathSegments
            val docIndex = segments.indexOf("document")
            return if (docIndex >= 0 && docIndex + 1 < segments.size) {
                segments[docIndex + 1]
            } else {
                segments.last()
            }
        }

        private fun resolveFile(docId: String): File =
            if (docId == ROOT_DOC_ID) rootDir else File(rootDir, docId)

        private fun mimeTypeFor(file: File): String {
            if (file.isDirectory) return DocumentsContract.Document.MIME_TYPE_DIR
            return when (file.extension.lowercase()) {
                "txt" -> "text/plain"
                "md" -> "text/markdown"
                "json" -> MIME_TYPE_JSON
                "png" -> "image/png"
                else -> "application/octet-stream"
            }
        }

        private fun buildRow(
            cols: Array<out String>,
            docId: String,
            file: File,
        ): Array<Any?> {
            return cols
                .map { col ->
                    when (col) {
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID -> docId
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME -> file.name
                        DocumentsContract.Document.COLUMN_MIME_TYPE -> mimeTypeFor(file)
                        DocumentsContract.Document.COLUMN_SIZE -> file.length()
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED -> file.lastModified()
                        DocumentsContract.Document.COLUMN_FLAGS -> 0
                        else -> null
                    }
                }
                .toTypedArray()
        }

        companion object {
            const val ROOT_DOC_ID = "root"
        }
    }

    private fun testImport(importSource: ImportSource, expectedAmountNotes: Int) {
        testImport(prepareImportSources(importSource), importSource, expectedAmountNotes)
    }

    private fun testImport(
        importSourceFile: File,
        importSource: ImportSource,
        expectedAmountNotes: Int,
    ) {
        val importOutputFolder = application.getCurrentMediaRoot()
        runBlocking {
            NotesImporter(application, database).import(importSourceFile.toUri(), importSource)

            val actual = database.getBaseNoteDao().getAll().sortedBy { it.title }
            assertThat(actual).hasSize(expectedAmountNotes)
            actual.forEach { note ->
                note.images.forEach {
                    val imageFile = File(importOutputFolder, "Images/${it.localName}")
                    assertThat(imageFile)
                        .exists()
                        .`is`(
                            Condition(
                                { file ->
                                    val bitmap = file.decodeToBitmap()
                                    bitmap != null && bitmap.width == 1200 && bitmap.height == 1600
                                },
                                "Image",
                            )
                        )
                }
                note.files.forEach {
                    assertThat(File(importOutputFolder, "Files/${it.localName}")).exists()
                }
                note.audios.forEach {
                    val audioFile = File(importOutputFolder, "Audios/${it.name}")
                    assertThat(audioFile).exists()
                    // TODO: Metadata is not properly stored
                    //                        .`is`(
                    //                            Condition(
                    //                                { file ->
                    //                                    val retriever = MediaMetadataRetriever()
                    //
                    // retriever.setDataSource(file.absolutePath)
                    //                                    val hasAudio =
                    //                                        retriever.extractMetadata(
                    //
                    // MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO
                    //                                        )
                    //                                    hasAudio != null
                    //                                },
                    //                                "Audio",
                    //                            )
                    //                        )
                }
            }
        }
    }

    private fun prepareImportSources(importSource: ImportSource, fileName: String? = null): File {
        val tempDir = Files.createTempDirectory("imports-${importSource.name.lowercase()}").toFile()
        copyTestFilesToTempDir("imports/${importSource.name.lowercase()}", tempDir)
        println("Input folder: ${tempDir.absolutePath}")
        if (fileName != null) {
            return File(tempDir, fileName)
        }
        return when (importSource) {
            ImportSource.GOOGLE_KEEP -> File(tempDir, "Takeout.zip")
            ImportSource.EVERNOTE -> File(tempDir, "Notebook.enex")
            ImportSource.PLAIN_TEXT -> File(tempDir, "text.txt")
            ImportSource.JSON -> File(tempDir, "text.json")
            ImportSource.QUILLPAD -> File(tempDir, "quillpad_backup.zip")
        }
    }

    private fun copyTestFilesToTempDir(resourceFolderPath: String, destination: File) {
        val files =
            javaClass.classLoader!!.getResources(resourceFolderPath).toList().flatMap { url ->
                File(url.toURI()).listFiles()?.toList() ?: listOf()
            }
        files
            .filter { !it.isDirectory }
            .forEach { file ->
                val outputFile = File(destination, file.name)
                file.inputStream().use { input ->
                    outputFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
    }
}
