package com.philkes.notallyx.data.model

import com.philkes.notallyx.core.common.NoteSplitUtils
import com.philkes.notallyx.core.common.extensions.findAllOccurrences
import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.platform.MimeTypeUtils
import com.philkes.notallyx.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.philkes.notallyx.data.model.extensions.createNoteUrl
import com.philkes.notallyx.data.model.extensions.toHtml
import com.philkes.notallyx.data.model.extensions.toTxt
import java.io.File
import java.text.DateFormat
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contract S3 tests covering HTML/TXT note export formatting, [CommonDao.importBackup]
 * deduplication and splitting, [DesktopPathProvider] directory resolution, [MimeTypeUtils], and
 * [findAllOccurrences]. Runs identically on Android Host JVM and Desktop JVM.
 */
class NoteExportFormattingCommonTest {

    private lateinit var tempDir: File
    private var db: NotallyDatabase? = null

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-export-common-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db?.close()
        db = null
        tempDir.deleteRecursively()
    }

    private fun createNote(
        title: String = "Sample Title",
        body: String = "",
        type: Type = Type.NOTE,
        timestamp: Long = 1_700_000_000_000L,
        spans: List<SpanRepresentation> = emptyList(),
        items: List<ListItem> = emptyList(),
        images: List<FileAttachment> = emptyList(),
        labels: List<String> = emptyList(),
    ): BaseNote =
        BaseNote(
            id = 0L,
            type = type,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = timestamp,
            modifiedTimestamp = timestamp,
            labels = labels,
            body = body,
            spans = spans,
            items = items,
            images = images,
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun toHtml_rendersOverlappingSpansLinksMultilineAndEscapesHtml() {
        val body = "Hello World!\n\n<script>&\"'test</script>"
        val spans =
            listOf(
                SpanRepresentation(start = 0, end = 8, bold = true),
                SpanRepresentation(start = 4, end = 12, italic = true),
                SpanRepresentation(
                    start = 6,
                    end = 11,
                    link = true,
                    linkData = "https://example.com",
                ),
                SpanRepresentation(start = 0, end = 5, monospace = true),
                SpanRepresentation(start = 8, end = 12, strikethrough = true),
            )
        val note = createNote(title = "Title <1> & \"2\"", body = body, spans = spans)

        val htmlWithoutDate = note.toHtml(showDateCreated = false, imagesRootFolder = null)
        assertTrue(htmlWithoutDate.startsWith("<!DOCTYPE html><html><head>"))
        assertTrue(htmlWithoutDate.contains("<title>Title &lt;1&gt; &amp; &quot;2&quot;</title>"))
        assertTrue(htmlWithoutDate.contains("<h2>Title &lt;1&gt; &amp; &quot;2&quot;</h2>"))
        // Overlapping spans split cleanly across boundaries:
        // [0..4) bold + mono, [4..5) bold + italic + mono, [5..6) bold + italic,
        // [6..8) bold + italic + link, [8..11) italic + strike + link, [11..12) italic + strike
        assertTrue(
            htmlWithoutDate.contains(
                "<p dir=\"ltr\"><b><tt>Hell</tt></b><b><i><tt>o</tt></i></b><b><i> </i></b><a href=\"https://example.com\"><b><i>Wo</i></b></a><a href=\"https://example.com\"><i><s>rld</s></i></a><i><s>!</s></i></p>"
            )
        )
        // Empty line becomes <br>
        assertTrue(htmlWithoutDate.contains("<p dir=\"ltr\"><br></p>"))
        // Special HTML chars in body are escaped (no raw <script>)
        assertTrue(
            htmlWithoutDate.contains(
                "<p dir=\"ltr\">&lt;script&gt;&amp;&quot;&#39;test&lt;/script&gt;</p>"
            )
        )
        assertFalse(htmlWithoutDate.contains("<script>"))

        val expectedDate = DateFormat.getDateInstance(DateFormat.FULL).format(note.timestamp)
        assertFalse(htmlWithoutDate.contains("<p>$expectedDate</p>"))

        val htmlWithDate = note.toHtml(showDateCreated = true, imagesRootFolder = null)
        assertTrue(htmlWithDate.contains("<p>$expectedDate</p>"))
    }

    @Test
    fun toHtml_rendersChecklistItemsWithCheckedAndChildIndentation() {
        val listNote =
            createNote(
                title = "Shopping <List>",
                type = Type.LIST,
                items =
                    listOf(
                        ListItem(
                            "Milk & Bread",
                            checked = false,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            "Organic",
                            checked = true,
                            isChild = true,
                            order = 1,
                            children = mutableListOf(),
                        ),
                    ),
            )

        val html = listNote.toHtml(showDateCreated = false, imagesRootFolder = null)
        assertTrue(html.contains("<ol style=\"list-style: none; padding: 0;\">"))
        assertTrue(html.contains("<li><input type=\"checkbox\"  >Milk &amp; Bread</li>"))
        assertTrue(
            html.contains(
                "<li><input type=\"checkbox\" style=\"margin-left: 20px\" checked>Organic</li>"
            )
        )
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun toHtml_embedsBase64ImagesWithAndWithoutDimensions() {
        val imagesDir = File(tempDir, "images").apply { mkdirs() }
        val rawBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0x03)
        File(imagesDir, "local_pic.jpg").writeBytes(rawBytes)
        val expectedBase64 = Base64.encode(rawBytes)

        val noteWithImage =
            createNote(
                title = "Image Note",
                body = "See photo",
                images = listOf(FileAttachment("local_pic.jpg", "vacation.jpg", "image/jpeg")),
            )

        val htmlWithDims =
            noteWithImage.toHtml(
                showDateCreated = false,
                imagesRootFolder = imagesDir,
                decodeImageDimensions = { Pair(800, 600) },
            )
        assertTrue(htmlWithDims.contains("<h3>Attached Images</h3>"))
        assertTrue(
            htmlWithDims.contains(
                "<img src=\"data:image/jpeg;base64,$expectedBase64\" alt=\"vacation.jpg\" width=\"800\" height=\"600\" />"
            )
        )

        val htmlWithoutDims =
            noteWithImage.toHtml(showDateCreated = false, imagesRootFolder = imagesDir)
        assertTrue(
            htmlWithoutDims.contains(
                "<img src=\"data:image/jpeg;base64,$expectedBase64\" alt=\"vacation.jpg\" />"
            )
        )
    }

    @Test
    fun toTxt_formatsTextNotesAndChecklistsRespectingFlags() {
        val ts = 1_700_000_000_000L
        val formattedDate = DateFormat.getDateInstance(DateFormat.FULL).format(ts)
        val textNote = createNote(title = "My Note", body = "Line 1\nLine 2", timestamp = ts)

        assertEquals(
            "My Note\n\n$formattedDate\n\nLine 1\nLine 2",
            textNote.toTxt(includeTitle = true, includeCreationDate = true),
        )
        assertEquals(
            "$formattedDate\n\nLine 1\nLine 2",
            textNote.toTxt(includeTitle = false, includeCreationDate = true),
        )
        assertEquals(
            "My Note\n\nLine 1\nLine 2",
            textNote.toTxt(includeTitle = true, includeCreationDate = false),
        )
        assertEquals(
            "Line 1\nLine 2",
            textNote.toTxt(includeTitle = false, includeCreationDate = false),
        )

        val listNote =
            createNote(
                title = "Tasks",
                type = Type.LIST,
                timestamp = ts,
                items =
                    listOf(
                        ListItem(
                            "Parent",
                            checked = false,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            "Subtask",
                            checked = true,
                            isChild = true,
                            order = 1,
                            children = mutableListOf(),
                        ),
                    ),
            )
        assertEquals(
            "Tasks\n\n[ ] Parent\n    [✓] Subtask\n",
            listNote.toTxt(includeTitle = true, includeCreationDate = false),
        )
    }

    @Test
    fun commonDaoImportBackup_deduplicatesNormalizedContentAndSplitsOversizedNotes() = runTest {
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val driverFactory = DesktopDatabaseDriverFactory(pathProvider)
        val database =
            NotallyDatabase.createDatabase(driverFactory, inMemory = true).also { db = it }
        val baseNoteDao = database.getBaseNoteDao()
        val labelDao = database.getLabelDao()
        val commonDao = database.getCommonDao()

        // Seed an existing note with extra spaces and CRLF line endings
        baseNoteDao.insert(
            createNote(title = "Duplicate Note", body = "Hello   world\r\n\r\nLine 2")
        )

        val duplicateCandidate = createNote(title = "Duplicate Note", body = "Hello world\nLine 2")
        val uniqueCandidate = createNote(title = "Unique Note", body = "Fresh content")
        val oversizedCandidate =
            createNote(title = "Huge Note", body = "k".repeat(MAX_BODY_CHAR_LENGTH + 40))

        val result =
            commonDao.importBackup(
                baseNotes = listOf(duplicateCandidate, uniqueCandidate, oversizedCandidate),
                labels = listOf(Label("ImportedA", 0), Label("ImportedB", 1)),
                readCorrupted = 1,
                checkDuplicates = true,
            )

        assertEquals(2, result.inserted)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.corruptedNotes)

        val allNotes = baseNoteDao.getAll()
        // 1 original + 1 unique + 2 split parts of oversized note = 4 rows
        assertEquals(4, allNotes.size)
        val hugeFirst = allNotes.single { it.title == "Huge Note" }
        val hugeSecond = allNotes.single { it.title == "Huge Note (1)" }
        assertTrue(hugeFirst.body.endsWith(NoteSplitUtils.LINK_TEXT))
        assertEquals(MAX_BODY_CHAR_LENGTH, hugeFirst.body.length)
        assertEquals(
            hugeSecond.id.createNoteUrl(Type.NOTE),
            hugeFirst.spans.single { it.link }.linkData,
        )

        val labels = labelDao.getAll().first()
        assertEquals(setOf("ImportedA", "ImportedB"), labels.map { it.value }.toSet())

        // With checkDuplicates = false, even matching title/body is inserted again
        val nonDedupResult =
            commonDao.importBackup(
                baseNotes = listOf(duplicateCandidate),
                labels = emptyList(),
                readCorrupted = 0,
                checkDuplicates = false,
            )
        assertEquals(1, nonDedupResult.inserted)
        assertEquals(0, nonDedupResult.duplicates)
        assertEquals(2, baseNoteDao.getByTitle("Duplicate Note").size)
    }

    @Test
    fun desktopPathProvider_resolvesDirectoriesForInternalPublicCacheAndStandardOs() {
        val provider = DesktopPathProvider(baseDirOverride = tempDir)

        assertEquals(tempDir, provider.appDataDirectory)
        assertTrue(provider.appDataDirectory.exists())

        val internalDb = provider.getDatabaseFile("NotallyDatabase", dataInPublicFolder = false)
        assertEquals(File(File(tempDir, "databases"), "NotallyDatabase"), internalDb)
        assertTrue(internalDb.parentFile!!.exists())

        val publicDb = provider.getDatabaseFile("NotallyDatabase", dataInPublicFolder = true)
        assertEquals(File(tempDir, "NotallyDatabase"), publicDb)

        // getDatabaseFiles returns only files that exist on disk
        assertTrue(
            provider.getDatabaseFiles("NotallyDatabase", dataInPublicFolder = false).isEmpty()
        )
        internalDb.writeText("db")
        val walFile = File(internalDb.parentFile, "NotallyDatabase-wal").apply { writeText("wal") }
        assertEquals(
            setOf(internalDb, walFile),
            provider.getDatabaseFiles("NotallyDatabase", dataInPublicFolder = false).toSet(),
        )

        assertEquals(
            File(File(tempDir, "attachments"), "Images"),
            provider.getMediaDirectory("Images", dataInPublicFolder = false),
        )
        assertEquals(
            File(tempDir, "Images"),
            provider.getMediaDirectory("Images", dataInPublicFolder = true),
        )
        assertEquals(
            File(File(File(tempDir, "attachments"), "Files"), "doc.pdf"),
            provider.resolveAttachmentFile("Files", "doc.pdf", dataInPublicFolder = false),
        )
        assertNull(provider.resolveAttachmentFile("UnknownFolder", "doc.pdf"))

        assertEquals(File(tempDir, "Backups"), provider.getBackupsDirectory())
        assertEquals(File(tempDir, "datastore"), provider.getPreferencesDirectory())
        assertEquals(
            File(File(tempDir, "datastore"), "prefs.pb"),
            provider.getDataStoreFile("prefs.pb"),
        )
        assertEquals(File(tempDir, "logs"), provider.getLogsDirectory())

        val cacheSub = provider.getCacheDirectory("exports", clearIfExisting = false)
        val cachedFile = File(cacheSub, "temp.txt").apply { writeText("cached") }
        assertTrue(cachedFile.exists())
        provider.getCacheDirectory("exports", clearIfExisting = false)
        assertTrue(cachedFile.exists())
        provider.getCacheDirectory("exports", clearIfExisting = true)
        assertFalse(cachedFile.exists())

        val standardOsDir = DesktopPathProvider.resolveStandardOsAppDataDirectory("NotallyXTestApp")
        assertNotNull(standardOsDir)
        assertEquals("NotallyXTestApp", standardOsDir.name)
    }

    @Test
    fun mimeTypeUtils_mapsExtensionsMimeTypesFileNamesAndUrls() {
        assertEquals("jpg", MimeTypeUtils.getExtensionFromMimeType("image/jpeg"))
        assertEquals("txt", MimeTypeUtils.getExtensionFromMimeType("text/plain; charset=utf-8"))
        assertEquals("pdf", MimeTypeUtils.getExtensionFromMimeType("application/pdf"))
        assertEquals("md", MimeTypeUtils.getExtensionFromMimeType("text/markdown"))
        assertNull(MimeTypeUtils.getExtensionFromMimeType("application/octet-stream"))
        assertNull(MimeTypeUtils.getExtensionFromMimeType(null))
        assertNull(MimeTypeUtils.getExtensionFromMimeType("   "))

        assertEquals("image/jpeg", MimeTypeUtils.getMimeTypeFromExtension("jpg"))
        assertEquals("image/png", MimeTypeUtils.getMimeTypeFromExtension(".PNG"))
        assertEquals("text/markdown", MimeTypeUtils.getMimeTypeFromExtension("markdown"))
        assertEquals("text/html", MimeTypeUtils.getMimeTypeFromExtension("htm"))
        assertNull(MimeTypeUtils.getMimeTypeFromExtension(""))

        assertEquals("application/pdf", MimeTypeUtils.getMimeTypeFromFileName("manual.pdf"))
        assertEquals("text/markdown", MimeTypeUtils.getMimeTypeFromFileName("README.md"))
        assertNull(MimeTypeUtils.getMimeTypeFromFileName(null))

        assertEquals(
            "jpg",
            MimeTypeUtils.getFileExtensionFromUrl("https://example.com/a/photo.JPG?size=lg#frag"),
        )
        assertEquals("", MimeTypeUtils.getFileExtensionFromUrl("https://example.com/no-extension"))
        assertEquals("", MimeTypeUtils.getFileExtensionFromUrl(null))
    }

    @Test
    fun findAllOccurrences_handlesCaseSensitivityMultipleMatchesAndEdgeCases() {
        val text = "Note about note and NOTE"

        assertEquals(
            listOf(0 to 4, 11 to 15, 20 to 24),
            text.findAllOccurrences("note", caseSensitive = false),
        )
        assertEquals(
            listOf(11 to 15),
            text.findAllOccurrences("note", caseSensitive = true),
        )
        assertEquals(
            listOf(0 to 2, 2 to 4),
            "aaaa".findAllOccurrences("aa"),
        )
        assertTrue(text.findAllOccurrences("").isEmpty())
        assertTrue(text.findAllOccurrences("missing").isEmpty())
    }
}
