package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.desktop.DesktopAppInfo
import java.awt.GraphicsEnvironment
import java.awt.Image
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.ActionListener
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dispatches a single native OS desktop notification. */
interface DesktopNotificationPresenter {
    /**
     * Attempts to display a native OS desktop notification.
     *
     * @param payload Sanitized, length-bounded notification content.
     * @param openActionLabel Localized label for the primary Open action (where supported).
     * @param onActivated Optional callback invoked asynchronously when user clicks notification.
     */
    suspend fun present(
        payload: DesktopNotificationPayload,
        openActionLabel: String,
        onActivated: () -> Unit,
    ): NotificationDeliveryResult

    /** Cancels any lingering async click listeners or transient resources on app shutdown. */
    fun shutdown() {}
}

/** Result of executing an external OS notification command. */
internal data class CommandExecutionResult(
    val exitCode: Int,
    val stdout: String,
    val timedOut: Boolean = false,
)

/** Handle to a running async OS process (e.g. `notify-send --action`). */
internal interface RunningProcessHandle {
    fun waitForExit(timeoutMillis: Long): CommandExecutionResult

    fun destroyForcibly()
}

/** Abstraction over [ProcessBuilder] for deterministic presenter unit testing. */
internal interface DesktopProcessRunner {
    fun run(command: List<String>, timeoutMillis: Long): CommandExecutionResult

    fun start(command: List<String>): RunningProcessHandle
}

internal object JvmDesktopProcessRunner : DesktopProcessRunner {
    override fun run(command: List<String>, timeoutMillis: Long): CommandExecutionResult {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val finished = process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)
        if (!finished) {
            process.destroyForcibly()
            return CommandExecutionResult(exitCode = -1, stdout = "", timedOut = true)
        }
        val stdout = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return CommandExecutionResult(exitCode = process.exitValue(), stdout = stdout)
    }

    override fun start(command: List<String>): RunningProcessHandle {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        return object : RunningProcessHandle {
            override fun waitForExit(timeoutMillis: Long): CommandExecutionResult {
                val finished = process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    return CommandExecutionResult(exitCode = -1, stdout = "", timedOut = true)
                }
                val stdout =
                    process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                return CommandExecutionResult(exitCode = process.exitValue(), stdout = stdout)
            }

            override fun destroyForcibly() {
                process.destroyForcibly()
            }
        }
    }
}

/** Selects the appropriate OS-native presenter for the current Desktop platform. */
object DesktopNotificationPresenterFactory {
    fun create(
        pathProvider: PathProvider,
        osName: String = System.getProperty("os.name").orEmpty(),
        isHeadless: Boolean = GraphicsEnvironment.isHeadless(),
        env: Map<String, String> = System.getenv(),
        appName: String = DesktopAppInfo.DEFAULT_APP_NAME,
    ): DesktopNotificationPresenter {
        val normalized = osName.lowercase()
        return when {
            normalized.contains("linux") ->
                LinuxNotifySendPresenter(
                    pathProvider = pathProvider,
                    env = env,
                    appName = appName,
                )
            normalized.contains("mac") || normalized.contains("darwin") ->
                if (isHeadless) {
                    UnavailableNotificationPresenter("Headless macOS environment")
                } else {
                    MacOsNotificationPresenter(appName = appName)
                }
            normalized.contains("win") ->
                if (isHeadless) {
                    UnavailableNotificationPresenter("Headless Windows environment")
                } else {
                    WindowsNotificationPresenter(appName = appName)
                }
            else -> UnavailableNotificationPresenter("Unsupported desktop OS: $osName")
        }
    }
}

/** Presenter used in headless or unsupported environments to trigger in-app fallback alerts. */
class UnavailableNotificationPresenter(
    private val reason: String = "Desktop notifications unavailable"
) : DesktopNotificationPresenter {
    override suspend fun present(
        payload: DesktopNotificationPayload,
        openActionLabel: String,
        onActivated: () -> Unit,
    ): NotificationDeliveryResult = NotificationDeliveryResult.Unavailable(reason)
}

/**
 * Linux presenter backed by `notify-send` (`libnotify`) using strict argv arrays with `--`.
 *
 * Probes `--action` support once lazily (libnotify >= 0.8) so clicking the notification action
 * brings NotallyX to the foreground and opens the reminded note. Automatically falls back to
 * fire-and-forget `notify-send` on older libnotify installations.
 */
internal class LinuxNotifySendPresenter(
    private val pathProvider: PathProvider,
    private val processRunner: DesktopProcessRunner = JvmDesktopProcessRunner,
    private val env: Map<String, String> = System.getenv(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val actionWaitTimeoutMs: Long = ACTION_WAIT_TIMEOUT_MS,
    private val appName: String = DesktopAppInfo.DEFAULT_APP_NAME,
) : DesktopNotificationPresenter {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val activeHandles = CopyOnWriteArrayList<RunningProcessHandle>()

    @Volatile private var supportsActions: Boolean? = null

    @Volatile private var cachedIconPath: String? = null
    @Volatile private var iconChecked: Boolean = false

    override suspend fun present(
        payload: DesktopNotificationPayload,
        openActionLabel: String,
        onActivated: () -> Unit,
    ): NotificationDeliveryResult =
        withContext(ioDispatcher) {
            val hasGraphicalSession =
                !env["DISPLAY"].isNullOrBlank() || !env["WAYLAND_DISPLAY"].isNullOrBlank()
            if (!hasGraphicalSession) {
                return@withContext NotificationDeliveryResult.Unavailable(
                    "No graphical display session (DISPLAY/WAYLAND_DISPLAY unset)"
                )
            }

            val iconPath = resolveIconPath()
            val actionSupported = checkActionSupport()
            if (actionSupported) {
                val actionCommand =
                    buildCommand(
                        payload = payload,
                        iconPath = iconPath,
                        actionSpec = "$ACTION_KEY_OPEN=$openActionLabel",
                    )
                val started = startActionProcess(actionCommand, onActivated)
                if (started != null) {
                    return@withContext started
                }
            }

            val fallbackCommand =
                buildCommand(payload = payload, iconPath = iconPath, actionSpec = null)
            runFireAndForget(fallbackCommand)
        }

    private fun startActionProcess(
        command: List<String>,
        onActivated: () -> Unit,
    ): NotificationDeliveryResult? {
        return try {
            val handle = processRunner.start(command)
            activeHandles.add(handle)
            // Wait briefly for immediate CLI rejection (e.g. unrecognized --action option)
            val quickCheck = handle.waitForExit(ACTION_QUICK_CHECK_MS)
            if (quickCheck.timedOut) {
                // Still alive waiting for user click — observe asynchronously
                scope.launch {
                    try {
                        val result = handle.waitForExit(actionWaitTimeoutMs)
                        if (!result.timedOut && result.exitCode == 0) {
                            val chosen = result.stdout.trim()
                            if (chosen == ACTION_KEY_OPEN || chosen == "default") {
                                onActivated()
                            }
                        }
                    } finally {
                        activeHandles.remove(handle)
                        handle.destroyForcibly()
                    }
                }
                NotificationDeliveryResult.Delivered
            } else {
                activeHandles.remove(handle)
                if (quickCheck.exitCode == 0) {
                    val chosen = quickCheck.stdout.trim()
                    if (chosen == ACTION_KEY_OPEN || chosen == "default") {
                        onActivated()
                    }
                    NotificationDeliveryResult.Delivered
                } else {
                    // Older/non-standard notify-send rejected --action; retry without it
                    supportsActions = false
                    null
                }
            }
        } catch (_: IOException) {
            NotificationDeliveryResult.Unavailable("notify-send binary not available")
        } catch (_: SecurityException) {
            NotificationDeliveryResult.Unavailable("Permission denied running notify-send")
        }
    }

    private fun runFireAndForget(command: List<String>): NotificationDeliveryResult {
        return try {
            val result = processRunner.run(command, DISPATCH_TIMEOUT_MS)
            when {
                result.timedOut -> NotificationDeliveryResult.Failed("notify-send timed out")
                result.exitCode == 0 -> NotificationDeliveryResult.Delivered
                else ->
                    NotificationDeliveryResult.Unavailable(
                        "notify-send exited with code ${result.exitCode}"
                    )
            }
        } catch (e: IOException) {
            NotificationDeliveryResult.Unavailable("notify-send unavailable: ${e.message}")
        } catch (e: SecurityException) {
            NotificationDeliveryResult.Unavailable("notify-send denied: ${e.message}")
        }
    }

    internal fun buildCommand(
        payload: DesktopNotificationPayload,
        iconPath: String?,
        actionSpec: String?,
    ): List<String> = buildList {
        add("notify-send")
        add("--app-name=$appName")
        add("--category=reminder")
        add("--urgency=normal")
        if (!iconPath.isNullOrBlank()) {
            add("--icon")
            add(iconPath)
        }
        if (!actionSpec.isNullOrBlank()) {
            add("--action=$actionSpec")
        }
        add("--")
        add(payload.title)
        if (payload.body.isNotEmpty()) {
            add(payload.body)
        }
    }

    private fun checkActionSupport(): Boolean {
        supportsActions?.let {
            return it
        }
        val detected =
            try {
                val res = processRunner.run(listOf("notify-send", "--help"), DISPATCH_TIMEOUT_MS)
                !res.timedOut && res.exitCode == 0 && res.stdout.contains("--action")
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }
        supportsActions = detected
        return detected
    }

    private fun resolveIconPath(): String? {
        if (iconChecked) return cachedIconPath
        iconChecked = true
        cachedIconPath =
            try {
                val stream =
                    Thread.currentThread()
                        .contextClassLoader
                        ?.getResourceAsStream("notallyx_icon.png")
                if (stream == null) {
                    null
                } else {
                    val cacheDir = pathProvider.getCacheDirectory("notifications")
                    val iconFile = File(cacheDir, "notallyx_icon.png")
                    if (!iconFile.exists()) {
                        stream.use { input -> iconFile.outputStream().use { input.copyTo(it) } }
                    } else {
                        stream.close()
                    }
                    iconFile.absolutePath
                }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        return cachedIconPath
    }

    override fun shutdown() {
        for (handle in activeHandles) {
            handle.destroyForcibly()
        }
        activeHandles.clear()
        scope.cancel()
    }

    companion object {
        private const val ACTION_KEY_OPEN = "open"
        private const val DISPATCH_TIMEOUT_MS = 5_000L
        private const val ACTION_QUICK_CHECK_MS = 200L
        private const val ACTION_WAIT_TIMEOUT_MS = 5 * 60_000L
    }
}

/**
 * macOS presenter invoking `/usr/bin/osascript` with `on run argv` so user text never touches
 * AppleScript source code (eliminating injection risk).
 */
internal class MacOsNotificationPresenter(
    private val processRunner: DesktopProcessRunner = JvmDesktopProcessRunner,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val appName: String = DesktopAppInfo.DEFAULT_APP_NAME,
) : DesktopNotificationPresenter {

    override suspend fun present(
        payload: DesktopNotificationPayload,
        openActionLabel: String,
        onActivated: () -> Unit,
    ): NotificationDeliveryResult =
        withContext(ioDispatcher) {
            val command = buildCommand(payload)
            try {
                val result = processRunner.run(command, DISPATCH_TIMEOUT_MS)
                when {
                    result.timedOut -> NotificationDeliveryResult.Failed("osascript timed out")
                    result.exitCode == 0 -> NotificationDeliveryResult.Delivered
                    else ->
                        NotificationDeliveryResult.Unavailable(
                            "osascript exited with code ${result.exitCode}"
                        )
                }
            } catch (e: IOException) {
                NotificationDeliveryResult.Unavailable("osascript unavailable: ${e.message}")
            } catch (e: SecurityException) {
                NotificationDeliveryResult.Unavailable("osascript denied: ${e.message}")
            }
        }

    internal fun buildCommand(payload: DesktopNotificationPayload): List<String> =
        listOf(
            "/usr/bin/osascript",
            "-e",
            "on run argv",
            "-e",
            "display notification (item 2 of argv) with title (item 1 of argv) subtitle (item 3 of argv)",
            "-e",
            "end run",
            "--",
            payload.title,
            payload.body.ifEmpty { payload.title },
            appName,
        )

    companion object {
        private const val DISPATCH_TIMEOUT_MS = 5_000L
    }
}

/**
 * Windows presenter using PowerShell WinRT ToastNotificationManager with strict XML escaping and
 * `-EncodedCommand` (UTF-16LE Base64). Falls back to a transient AWT `TrayIcon` balloon removed
 * immediately after display (never leaving a persistent tray icon).
 */
internal class WindowsNotificationPresenter(
    private val processRunner: DesktopProcessRunner = JvmDesktopProcessRunner,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val trayBalloonLifetimeMs: Long = TRANSIENT_TRAY_LIFETIME_MS,
    private val appName: String = DesktopAppInfo.DEFAULT_APP_NAME,
) : DesktopNotificationPresenter {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val activeTrayIcons = CopyOnWriteArrayList<TrayIcon>()

    override suspend fun present(
        payload: DesktopNotificationPayload,
        openActionLabel: String,
        onActivated: () -> Unit,
    ): NotificationDeliveryResult =
        withContext(ioDispatcher) {
            val command = buildPowerShellCommand(payload)
            val toastResult =
                try {
                    val result = processRunner.run(command, DISPATCH_TIMEOUT_MS)
                    if (!result.timedOut && result.exitCode == 0) {
                        NotificationDeliveryResult.Delivered
                    } else {
                        NotificationDeliveryResult.Failed(
                            "PowerShell toast exited with code ${result.exitCode}"
                        )
                    }
                } catch (e: IOException) {
                    NotificationDeliveryResult.Unavailable(
                        "powershell.exe unavailable: ${e.message}"
                    )
                } catch (e: SecurityException) {
                    NotificationDeliveryResult.Unavailable("powershell.exe denied: ${e.message}")
                }

            if (toastResult is NotificationDeliveryResult.Delivered) {
                return@withContext toastResult
            }

            presentTransientTrayBalloon(payload, onActivated) ?: toastResult
        }

    internal fun buildToastXml(payload: DesktopNotificationPayload): String {
        val escapedTitle = escapeXml(payload.title)
        val escapedBody = escapeXml(payload.body)
        return buildString {
            append("<toast><visual><binding template=\"ToastGeneric\">")
            append("<text>").append(escapedTitle).append("</text>")
            if (escapedBody.isNotEmpty()) {
                append("<text>").append(escapedBody).append("</text>")
            }
            append("</binding></visual></toast>")
        }
    }

    internal fun buildPowerShellCommand(payload: DesktopNotificationPayload): List<String> {
        val toastXml = buildToastXml(payload)
        val escapedAppName = appName.replace("'", "''")
        val script =
            """
            [Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] | Out-Null
            [Windows.Data.Xml.Dom.XmlDocument, Windows.Data.Xml.Dom.XmlDocument, ContentType = WindowsRuntime] | Out-Null
            ${'$'}xml = New-Object Windows.Data.Xml.Dom.XmlDocument
            ${'$'}xml.LoadXml(@'
            $toastXml
            '@)
            ${'$'}toast = [Windows.UI.Notifications.ToastNotification]::new(${'$'}xml)
            ${'$'}notifier = [Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier('$escapedAppName')
            ${'$'}notifier.Show(${'$'}toast)
            """
                .trimIndent()
        val encoded =
            Base64.getEncoder().encodeToString(script.toByteArray(StandardCharsets.UTF_16LE))
        return listOf(
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-WindowStyle",
            "Hidden",
            "-EncodedCommand",
            encoded,
        )
    }

    private fun presentTransientTrayBalloon(
        payload: DesktopNotificationPayload,
        onActivated: () -> Unit,
    ): NotificationDeliveryResult? {
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) {
            return null
        }
        return try {
            val tray = SystemTray.getSystemTray()
            val image: Image = loadTrayImage() ?: return null
            val icon = TrayIcon(image, appName).apply { isImageAutoSize = true }
            val listener = ActionListener {
                onActivated()
                removeTrayIcon(tray, icon)
            }
            icon.addActionListener(listener)
            tray.add(icon)
            activeTrayIcons.add(icon)
            icon.displayMessage(payload.title, payload.body, TrayIcon.MessageType.INFO)
            scope.launch {
                delay(trayBalloonLifetimeMs)
                removeTrayIcon(tray, icon)
            }
            NotificationDeliveryResult.Delivered
        } catch (_: UnsupportedOperationException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: java.awt.AWTException) {
            null
        }
    }

    private fun removeTrayIcon(tray: SystemTray, icon: TrayIcon) {
        if (activeTrayIcons.remove(icon)) {
            tray.remove(icon)
        }
    }

    private fun loadTrayImage(): Image? =
        try {
            Thread.currentThread()
                .contextClassLoader
                ?.getResourceAsStream("notallyx_icon.png")
                ?.use { ImageIO.read(it) }
        } catch (_: IOException) {
            null
        }

    override fun shutdown() {
        scope.cancel()
        if (!GraphicsEnvironment.isHeadless() && SystemTray.isSupported()) {
            val tray = SystemTray.getSystemTray()
            for (icon in activeTrayIcons) {
                tray.remove(icon)
            }
        }
        activeTrayIcons.clear()
    }

    companion object {
        private const val DISPATCH_TIMEOUT_MS = 5_000L
        private const val TRANSIENT_TRAY_LIFETIME_MS = 15_000L

        internal fun escapeXml(input: String): String {
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    '&' -> sb.append("&amp;")
                    '<' -> sb.append("&lt;")
                    '>' -> sb.append("&gt;")
                    '"' -> sb.append("&quot;")
                    '\'' -> sb.append("&apos;")
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }
    }
}
