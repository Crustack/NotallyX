package com.philkes.notallyx.desktop.test

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.createNoteUrl
import com.philkes.notallyx.data.model.extensions.getNoteIdFromUrl
import com.philkes.notallyx.data.model.extensions.isNoteUrl
import com.philkes.notallyx.desktop.DesktopAppLifecycle
import com.philkes.notallyx.desktop.DesktopPreferencesStore
import com.philkes.notallyx.desktop.di.desktopAppModules
import com.philkes.notallyx.feature.editor.AttachmentImportResult
import com.philkes.notallyx.feature.editor.AttachmentStorageHelper
import com.philkes.notallyx.feature.editor.NoteEditorOperations
import com.philkes.notallyx.feature.media.audio.AudioPlayer
import com.philkes.notallyx.feature.media.audio.JvmAudioPlayer
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.util.Date
import javax.imageio.ImageIO
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class DesktopEditorParityIntegrationTest {

    @Test
    fun desktopEditorDiAttachmentsRemindersColorsAndShutdownFlush_workEndToEnd() = runTest {
        val tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-desktop-editor-${System.nanoTime()}",
                )
                .apply { mkdirs() }
        val srcDir = File(tempDir, "external_src").apply { mkdirs() }
        val isolatedPathModule = module {
            single<PathProvider> { DesktopPathProvider(baseDirOverride = tempDir) }
        }
        val koinApp = koinApplication {
            allowOverride(true)
            modules(desktopAppModules + isolatedPathModule)
        }
        var db: NotallyDatabase? = null
        try {
            val koin = koinApp.koin
            db = koin.get<NotallyDatabase>()
            val noteDao = db.getBaseNoteDao()
            val audioPlayer = koin.get<AudioPlayer>()
            val attachmentHelper = koin.get<AttachmentStorageHelper>()
            val prefsStore = koin.get<DesktopPreferencesStore>()

            assertTrue(audioPlayer is JvmAudioPlayer)

            // 1. Custom hex color + default color + toolbar preferences persist across reload
            prefsStore.updatePreferences {
                it.copy(
                    customColors = listOf("#123456", "not-a-hex", "#123456"),
                    defaultNoteColor = "#123456",
                    noteTopActions =
                        listOf(
                            EditAction.SEARCH,
                            EditAction.DUPLICATE,
                            EditAction.PIN_TO_STATUS,
                            EditAction.PIN,
                        ),
                )
            }
            val reloadedPrefs =
                DesktopPreferencesStore(DesktopPathProvider(baseDirOverride = tempDir))
            assertEquals(listOf("#123456"), reloadedPrefs.preferences.value.customColors)
            assertEquals("#123456", reloadedPrefs.preferences.value.defaultNoteColor)
            assertFalse(
                reloadedPrefs.preferences.value.noteTopActions.contains(EditAction.PIN_TO_STATUS)
            )

            // 2. Import real PNG image via AttachmentStorageHelper (ImageIO validation)
            val pngFile = File(srcDir, "photo.png")
            val buffered =
                BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB).apply {
                    val g = createGraphics()
                    g.color = Color.RED
                    g.fillRect(0, 0, 8, 8)
                    g.dispose()
                }
            ImageIO.write(buffered, "png", pngFile)
            val imgResult =
                attachmentHelper.importImages(listOf(PlatformUri.fromFile(pngFile))).single()
            assertTrue(imgResult is AttachmentImportResult.Success)
            val imgAtt = (imgResult as AttachmentImportResult.Success).attachment

            // 3. Create note, duplicate it, convert to list, attach reminder, verify note-link URL
            val now = 1_750_000_000_000L
            val originalId =
                noteDao.insert(
                    BaseNote(
                        id = 0L,
                        type = Type.NOTE,
                        folder = Folder.NOTES,
                        color = "#123456",
                        title = "Project Plan",
                        pinned = false,
                        timestamp = now,
                        modifiedTimestamp = now,
                        labels = listOf("Work"),
                        body = "Step 1\nStep 2",
                        spans = emptyList(),
                        items = emptyList(),
                        images = listOf(imgAtt),
                        files = emptyList(),
                        audios = emptyList(),
                        reminders = emptyList(),
                        viewMode = NoteViewMode.EDIT,
                        isPinnedToStatus = false,
                    )
                )
            val original = noteDao.get(originalId)!!
            val duplicateId =
                noteDao.insert(NoteEditorOperations.createDuplicate(original, now + 1))
            assertEquals(2, noteDao.count())

            // Convert original to checklist -> image & metadata preserved
            val converted = NoteEditorOperations.convertNoteToList(original, now + 2)
            noteDao.insertSafe(converted)
            val reloadedConverted = noteDao.get(originalId)!!
            assertEquals(Type.LIST, reloadedConverted.type)
            assertEquals(2, reloadedConverted.items.size)
            assertEquals(listOf(imgAtt), reloadedConverted.images)

            // Add reminder & verify persistence
            val reminder =
                Reminder(1L, Date(now + 3_600_000L), Repetition(1, RepetitionTimeUnit.DAYS))
            noteDao.updateReminders(originalId, listOf(reminder))
            assertEquals(1, noteDao.get(originalId)!!.reminders.size)

            // Verify note-to-note URL roundtrip
            val noteLink = duplicateId.createNoteUrl(Type.NOTE)
            assertTrue(noteLink.isNoteUrl())
            assertEquals(duplicateId, noteLink.getNoteIdFromUrl())

            // 4. Verify DesktopAppLifecycle flushes active editor edits before checkpoint
            var flushed = false
            val unregister = DesktopAppLifecycle.registerPendingFlush { flushed = true }
            try {
                DesktopAppLifecycle.checkpoint(db)
                assertTrue(flushed)
            } finally {
                unregister()
            }
        } finally {
            runCatching { db?.close() }
            NotallyDatabase.clearInstance()
            tempDir.deleteRecursively()
        }
    }
}
