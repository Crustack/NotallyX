package com.philkes.notallyx.core.platform

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopPlatformTest {

    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun testDesktopFileStorageOperations() = runTest {
        val storage = DesktopFileStorage()
        val tempDir = temporaryFolder.newFolder("storage_test")
        val dirUri = PlatformUri.fromFile(tempDir)

        val childUri = storage.createChildFile(dirUri, "text/plain", "test_file", "txt")
        assertNotNull(childUri)
        val nonNullUri = childUri!!
        assertTrue(storage.exists(nonNullUri))
        assertEquals("test_file.txt", storage.getFileName(nonNullUri))
        assertEquals("text/plain", storage.getMimeType(nonNullUri))

        val output = storage.openOutputStream(nonNullUri)
        assertNotNull(output)
        output!!.use { it.write("Hello Desktop".toByteArray()) }

        val input = storage.openInputStream(nonNullUri)
        assertNotNull(input)
        val content = input!!.use { it.bufferedReader().readText() }
        assertEquals("Hello Desktop", content)

        val children = storage.listChildren(dirUri)
        assertEquals(1, children.size)

        val destFile = File(tempDir, "copy_dest.txt")
        val copySuccess = storage.copyToInternalFile(nonNullUri, destFile)
        assertTrue(copySuccess)
        assertTrue(destFile.exists())
        assertEquals("Hello Desktop", destFile.readText())

        val deleted = storage.delete(nonNullUri)
        assertTrue(deleted)
        assertFalse(storage.exists(nonNullUri))
    }

    @Test
    fun testDesktopLogger() {
        val tempDir = temporaryFolder.newFolder("desktop_logs_test")
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val logger = DesktopLogger(pathProvider)
        logger.d("SyncTest", "Debug message")
        logger.i("SyncTest", "Info message")
        logger.w("SyncTest", "Warn message", RuntimeException("Warn cause"))
        logger.e("SyncTest", "Error message", IllegalStateException("Error cause"))

        val logFile = File(pathProvider.getLogsDirectory(), DesktopLogger.LOG_FILE_NAME)
        val deadline = System.currentTimeMillis() + 5_000L
        while (
            System.currentTimeMillis() < deadline &&
                (!logFile.exists() || !logFile.readText().contains("Error cause"))
        ) {
            Thread.sleep(25L)
        }
        assertTrue("Expected log file at ${logFile.absolutePath}", logFile.exists())
        val content = logFile.readText()
        assertTrue(content.contains("[DEBUG] [SyncTest] Debug message"))
        assertTrue(content.contains("[INFO] [SyncTest] Info message"))
        assertTrue(content.contains("[WARN] [SyncTest] Warn message"))
        assertTrue(content.contains("Warn cause"))
        assertTrue(content.contains("[ERROR] [SyncTest] Error message"))
        assertTrue(content.contains("IllegalStateException: Error cause"))
    }
}
