package com.philkes.notallyx.core.platform

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DesktopLogger(private val pathProvider: PathProvider? = null) : Logger {
    private val logScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    override fun d(tag: String, message: String) {
        println("[DEBUG] [$tag] $message")
        appendToFile("DEBUG", tag, message, null)
    }

    override fun i(tag: String, message: String) {
        println("[INFO] [$tag] $message")
        appendToFile("INFO", tag, message, null)
    }

    override fun w(tag: String, message: String, throwable: Throwable?) {
        System.err.println("[WARN] [$tag] $message")
        throwable?.printStackTrace(System.err)
        appendToFile("WARN", tag, message, throwable)
    }

    override fun e(tag: String, message: String, throwable: Throwable?) {
        System.err.println("[ERROR] [$tag] $message")
        throwable?.printStackTrace(System.err)
        appendToFile("ERROR", tag, message, throwable)
    }

    private fun appendToFile(level: String, tag: String, message: String, throwable: Throwable?) {
        val provider = pathProvider ?: return
        val timestamp = synchronized(dateFormatter) { dateFormatter.format(Date()) }
        val entry = buildString {
            append(timestamp)
            append(" [")
            append(level)
            append("] [")
            append(tag)
            append("] ")
            appendLine(message)
            if (throwable != null) {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                append(sw.toString())
            }
        }
        logScope.launch {
            runCatching {
                val dir = provider.getLogsDirectory().apply { mkdirs() }
                val logFile = File(dir, LOG_FILE_NAME)
                if (logFile.exists() && logFile.length() >= MAX_LOG_SIZE_BYTES) {
                    val rotated = File(dir, "$LOG_FILE_NAME.1")
                    if (rotated.exists()) rotated.delete()
                    logFile.renameTo(rotated)
                }
                logFile.appendText(entry)
            }
        }
    }

    companion object {
        const val LOG_FILE_NAME = "notallyx.log"
        private const val MAX_LOG_SIZE_BYTES = 2L * 1024L * 1024L
    }
}
