package com.philkes.notallyx.core.ui.platform

import com.philkes.notallyx.Res
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.save_file
import com.philkes.notallyx.select_directory
import com.philkes.notallyx.select_file
import com.philkes.notallyx.select_files
import java.awt.Dialog
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Window
import java.io.File
import java.io.FilenameFilter
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

class DesktopFilePicker(
    private val onPickFile: (suspend (List<String>) -> PlatformUri?)? = null,
    private val onPickMultipleFiles: (suspend (List<String>) -> List<PlatformUri>)? = null,
    private val onPickDirectory: (suspend () -> PlatformUri?)? = null,
    private val onCreateDocument: (suspend (String, String) -> PlatformUri?)? = null,
    @Volatile var parentWindowProvider: () -> Window? = { null },
) : FilePicker {

    override suspend fun pickFile(mimeTypes: List<String>): PlatformUri? {
        if (onPickFile != null) return onPickFile.invoke(mimeTypes)
        val title = runCatching { getString(Res.string.select_file) }.getOrDefault("Select File")
        return withContext(Dispatchers.IO) {
            if (GraphicsEnvironment.isHeadless()) return@withContext null
            showAwtFileDialog(
                    title = title,
                    mode = FileDialog.LOAD,
                    multiple = false,
                    mimeTypes = mimeTypes,
                )
                .firstOrNull()
        }
    }

    override suspend fun pickMultipleFiles(mimeTypes: List<String>): List<PlatformUri> {
        if (onPickMultipleFiles != null) return onPickMultipleFiles.invoke(mimeTypes)
        val title = runCatching { getString(Res.string.select_files) }.getOrDefault("Select Files")
        return withContext(Dispatchers.IO) {
            if (GraphicsEnvironment.isHeadless()) return@withContext emptyList()
            showAwtFileDialog(
                title = title,
                mode = FileDialog.LOAD,
                multiple = true,
                mimeTypes = mimeTypes,
            )
        }
    }

    override suspend fun pickDirectory(): PlatformUri? {
        if (onPickDirectory != null) return onPickDirectory.invoke()
        val title = runCatching {
            getString(Res.string.select_directory)
        }
            .getOrDefault("Select Directory")
        return withContext(Dispatchers.IO) {
            if (GraphicsEnvironment.isHeadless()) return@withContext null
            val osName = System.getProperty("os.name").orEmpty().lowercase()
            if (osName.contains("mac") || osName.contains("darwin")) {
                pickDirectoryMacOs(title)
            } else {
                pickDirectorySystemSwing(title)
            }
        }
    }

    override suspend fun createDocument(fileName: String, mimeType: String): PlatformUri? {
        if (onCreateDocument != null) return onCreateDocument.invoke(fileName, mimeType)
        val title = runCatching { getString(Res.string.save_file) }.getOrDefault("Save File")
        return withContext(Dispatchers.IO) {
            if (GraphicsEnvironment.isHeadless()) return@withContext null
            showAwtFileDialog(
                    title = title,
                    mode = FileDialog.SAVE,
                    multiple = false,
                    mimeTypes = listOf(mimeType),
                    initialFileName = fileName,
                )
                .firstOrNull()
        }
    }

    private fun showAwtFileDialog(
        title: String,
        mode: Int,
        multiple: Boolean,
        mimeTypes: List<String>,
        initialFileName: String? = null,
    ): List<PlatformUri> {
        var result: List<PlatformUri> = emptyList()
        val showBlock = {
            val parent = parentWindowProvider()
            val dialog =
                when (parent) {
                    is Frame -> FileDialog(parent, title, mode)
                    is Dialog -> FileDialog(parent, title, mode)
                    else -> FileDialog(null as Frame?, title, mode)
                }
            dialog.isMultipleMode = multiple
            if (!initialFileName.isNullOrBlank()) {
                dialog.file = initialFileName
            }
            val filter = buildFilenameFilter(mimeTypes)
            if (filter != null) {
                dialog.filenameFilter = filter
            }
            dialog.isVisible = true
            val selectedFiles =
                if (multiple) {
                    dialog.files?.toList().orEmpty()
                } else {
                    val dir = dialog.directory
                    val file = dialog.file
                    if (dir != null && file != null) listOf(File(dir, file)) else emptyList()
                }
            dialog.dispose()
            result = selectedFiles.map { PlatformUri.fromFile(it) }
        }
        if (SwingUtilities.isEventDispatchThread()) {
            showBlock()
        } else {
            SwingUtilities.invokeAndWait(showBlock)
        }
        return result
    }

    private fun pickDirectoryMacOs(title: String): PlatformUri? {
        val previous = System.getProperty("apple.awt.fileDialogForDirectories")
        System.setProperty("apple.awt.fileDialogForDirectories", "true")
        return try {
            showAwtFileDialog(
                    title = title,
                    mode = FileDialog.LOAD,
                    multiple = false,
                    mimeTypes = emptyList(),
                )
                .firstOrNull()
        } finally {
            if (previous == null) {
                System.clearProperty("apple.awt.fileDialogForDirectories")
            } else {
                System.setProperty("apple.awt.fileDialogForDirectories", previous)
            }
        }
    }

    private fun pickDirectorySystemSwing(title: String): PlatformUri? {
        var picked: PlatformUri? = null
        val showBlock = {
            runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
            val chooser =
                JFileChooser().apply {
                    dialogTitle = title
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                    isAcceptAllFileFilterUsed = false
                }
            if (chooser.showOpenDialog(parentWindowProvider()) == JFileChooser.APPROVE_OPTION) {
                picked = chooser.selectedFile?.let { PlatformUri.fromFile(it) }
            }
        }
        if (SwingUtilities.isEventDispatchThread()) {
            showBlock()
        } else {
            SwingUtilities.invokeAndWait(showBlock)
        }
        return picked
    }

    companion object {
        internal fun extensionsForMimeTypes(mimeTypes: List<String>): Set<String> {
            if (mimeTypes.isEmpty() || mimeTypes.any { it == "*/*" }) return emptySet()
            return buildSet {
                mimeTypes.forEach { mime ->
                    when (mime.lowercase().trim()) {
                        "image/*" -> addAll(listOf("png", "jpg", "jpeg", "gif", "webp", "bmp"))
                        "image/png" -> add("png")
                        "image/jpeg",
                        "image/jpg" -> addAll(listOf("jpg", "jpeg"))
                        "image/webp" -> add("webp")
                        "audio/*" ->
                            addAll(listOf("mp3", "wav", "m4a", "ogg", "flac", "aac", "opus"))
                        "application/json" -> add("json")
                        "application/pdf" -> add("pdf")
                        "text/plain" -> add("txt")
                        "text/markdown" -> addAll(listOf("md", "markdown"))
                        "text/html" -> addAll(listOf("html", "htm"))
                        "application/zip" -> add("zip")
                    }
                }
            }
        }

        internal fun buildFilenameFilter(mimeTypes: List<String>): FilenameFilter? {
            val allowed = extensionsForMimeTypes(mimeTypes)
            if (allowed.isEmpty()) return null
            return FilenameFilter { _, name ->
                val ext = name.substringAfterLast('.', "").lowercase()
                ext in allowed
            }
        }
    }
}
