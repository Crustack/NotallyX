package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.data.model.Type
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test

class DesktopNotificationPresenterTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-presenter-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun samplePayload(
        title: String = "- Urgent \"Review\" $(whoami) <tag>&'",
        body: String = "Line 1 & <script> \"quoted\" 'single'",
    ) =
        DesktopNotificationPayload(
            notificationId = "note:1:reminder:1:1000",
            title = title,
            body = body,
            target = DesktopReminderNavigationTarget.OpenNote(noteId = 1L, noteType = Type.NOTE),
        )

    @Test
    fun linuxPresenter_returnsUnavailableWhenHeadlessWithoutDisplayEnv() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val recorded = mutableListOf<List<String>>()
        val runner =
            object : DesktopProcessRunner {
                override fun run(
                    command: List<String>,
                    timeoutMillis: Long,
                ): CommandExecutionResult {
                    recorded.add(command)
                    return CommandExecutionResult(0, "")
                }

                override fun start(command: List<String>): RunningProcessHandle {
                    error("Should not start process without DISPLAY/WAYLAND_DISPLAY")
                }
            }
        val presenter =
            LinuxNotifySendPresenter(
                pathProvider = DesktopPathProvider(baseDirOverride = tempDir),
                processRunner = runner,
                env = emptyMap(),
                ioDispatcher = dispatcher,
            )

        val result = presenter.present(samplePayload(), "Open Note") {}
        presenter.shutdown()

        assertThat(result).isInstanceOf(NotificationDeliveryResult.Unavailable::class.java)
        assertThat(recorded).isEmpty()
    }

    @Test
    fun linuxPresenter_usesStrictArgvSeparatorAndFallsBackWhenActionUnsupported() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val commands = mutableListOf<List<String>>()
        val runner =
            object : DesktopProcessRunner {
                override fun run(
                    command: List<String>,
                    timeoutMillis: Long,
                ): CommandExecutionResult {
                    commands.add(command)
                    return if (command.contains("--help")) {
                        CommandExecutionResult(0, "Usage: notify-send [OPTIONS] <summary> [body]")
                    } else {
                        CommandExecutionResult(0, "")
                    }
                }

                override fun start(command: List<String>): RunningProcessHandle {
                    error("Should not use async --action when --help omits --action")
                }
            }
        val presenter =
            LinuxNotifySendPresenter(
                pathProvider = DesktopPathProvider(baseDirOverride = tempDir),
                processRunner = runner,
                env = mapOf("DISPLAY" to ":0"),
                ioDispatcher = dispatcher,
            )

        val payload = samplePayload()
        val result = presenter.present(payload, "Open Note") {}
        presenter.shutdown()

        assertThat(result).isEqualTo(NotificationDeliveryResult.Delivered)
        val notifyCmd = commands.last()
        assertThat(notifyCmd.first()).isEqualTo("notify-send")
        assertThat(notifyCmd).contains("--app-name=NotallyX", "--")
        val separatorIdx = notifyCmd.indexOf("--")
        assertThat(notifyCmd[separatorIdx + 1]).isEqualTo(payload.title)
        assertThat(notifyCmd[separatorIdx + 2]).isEqualTo(payload.body)
    }

    @Test
    fun linuxPresenter_invokesOnActivatedWhenActionOutputMatchesOpen() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val activated = AtomicBoolean(false)
        val runner =
            object : DesktopProcessRunner {
                override fun run(
                    command: List<String>,
                    timeoutMillis: Long,
                ): CommandExecutionResult {
                    return CommandExecutionResult(0, "  --action=NAME=TEXT  Specify an action")
                }

                override fun start(command: List<String>): RunningProcessHandle {
                    assertThat(command).contains("--action=open=Open Note")
                    return object : RunningProcessHandle {
                        override fun waitForExit(timeoutMillis: Long): CommandExecutionResult =
                            CommandExecutionResult(exitCode = 0, stdout = "open\n")

                        override fun destroyForcibly() {}
                    }
                }
            }
        val presenter =
            LinuxNotifySendPresenter(
                pathProvider = DesktopPathProvider(baseDirOverride = tempDir),
                processRunner = runner,
                env = mapOf("WAYLAND_DISPLAY" to "wayland-0"),
                ioDispatcher = dispatcher,
            )

        val result = presenter.present(samplePayload(), "Open Note") { activated.set(true) }
        presenter.shutdown()

        assertThat(result).isEqualTo(NotificationDeliveryResult.Delivered)
        assertThat(activated.get()).isTrue()
    }

    @Test
    fun linuxPresenter_retriesWithoutActionWhenOlderNotifySendRejectsActionFlag() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fallbackRan = AtomicBoolean(false)
        val runner =
            object : DesktopProcessRunner {
                override fun run(
                    command: List<String>,
                    timeoutMillis: Long,
                ): CommandExecutionResult {
                    if (command.contains("--help")) {
                        return CommandExecutionResult(0, "--action supported")
                    }
                    fallbackRan.set(true)
                    assertThat(command.none { it.startsWith("--action=") }).isTrue()
                    return CommandExecutionResult(0, "")
                }

                override fun start(command: List<String>): RunningProcessHandle {
                    return object : RunningProcessHandle {
                        override fun waitForExit(timeoutMillis: Long): CommandExecutionResult =
                            CommandExecutionResult(exitCode = 1, stdout = "Unknown option --action")

                        override fun destroyForcibly() {}
                    }
                }
            }
        val presenter =
            LinuxNotifySendPresenter(
                pathProvider = DesktopPathProvider(baseDirOverride = tempDir),
                processRunner = runner,
                env = mapOf("DISPLAY" to ":0"),
                ioDispatcher = dispatcher,
            )

        val result = presenter.present(samplePayload(), "Open Note") {}
        presenter.shutdown()

        assertThat(result).isEqualTo(NotificationDeliveryResult.Delivered)
        assertThat(fallbackRan.get()).isTrue()
    }

    @Test
    fun macOsPresenter_passesUserTextStrictlyViaArgvZeroInterpolation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var captured: List<String>? = null
        val runner =
            object : DesktopProcessRunner {
                override fun run(
                    command: List<String>,
                    timeoutMillis: Long,
                ): CommandExecutionResult {
                    captured = command
                    return CommandExecutionResult(0, "")
                }

                override fun start(command: List<String>): RunningProcessHandle = error("unused")
            }
        val presenter =
            MacOsNotificationPresenter(processRunner = runner, ioDispatcher = dispatcher)
        val payload = samplePayload()

        val result = presenter.present(payload, "Open Note") {}

        assertThat(result).isEqualTo(NotificationDeliveryResult.Delivered)
        val cmd = captured!!
        assertThat(cmd.first()).isEqualTo("/usr/bin/osascript")
        val sepIdx = cmd.indexOf("--")
        assertThat(sepIdx).isGreaterThan(0)
        // Script arguments before "--" MUST NOT contain any user payload content
        val scriptArgs = cmd.subList(0, sepIdx).joinToString(" ")
        assertThat(scriptArgs).doesNotContain("whoami", "Urgent", "<script>")
        assertThat(cmd[sepIdx + 1]).isEqualTo(payload.title)
        assertThat(cmd[sepIdx + 2]).isEqualTo(payload.body)
    }

    @Test
    fun windowsPresenter_escapesXmlAndUsesUtf16LeEncodedCommand() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var captured: List<String>? = null
        val runner =
            object : DesktopProcessRunner {
                override fun run(
                    command: List<String>,
                    timeoutMillis: Long,
                ): CommandExecutionResult {
                    captured = command
                    return CommandExecutionResult(0, "")
                }

                override fun start(command: List<String>): RunningProcessHandle = error("unused")
            }
        val presenter =
            WindowsNotificationPresenter(processRunner = runner, ioDispatcher = dispatcher)
        val payload = samplePayload()

        val result = presenter.present(payload, "Open Note") {}
        presenter.shutdown()

        assertThat(result).isEqualTo(NotificationDeliveryResult.Delivered)
        val cmd = captured!!
        assertThat(cmd.take(6))
            .containsExactly(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-WindowStyle",
                "Hidden",
                "-EncodedCommand",
            )
        val decodedScript = String(Base64.getDecoder().decode(cmd[6]), StandardCharsets.UTF_16LE)
        assertThat(decodedScript).contains("ToastNotificationManager")
        assertThat(decodedScript)
            .contains("&lt;tag&gt;&amp;&apos;")
            .contains("&lt;script&gt;")
            .doesNotContain("<script>")
    }

    @Test
    fun presenterHandlesMissingBinaryCleanlyWithoutCrashing() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val failingRunner =
            object : DesktopProcessRunner {
                override fun run(
                    command: List<String>,
                    timeoutMillis: Long,
                ): CommandExecutionResult {
                    throw IOException("Cannot run program")
                }

                override fun start(command: List<String>): RunningProcessHandle {
                    throw IOException("Cannot run program")
                }
            }
        val presenter =
            MacOsNotificationPresenter(processRunner = failingRunner, ioDispatcher = dispatcher)

        val result = presenter.present(samplePayload(), "Open Note") {}

        assertThat(result).isInstanceOf(NotificationDeliveryResult.Unavailable::class.java)
    }

    @Test
    fun factory_selectsCorrectPresenterForOsAndHeadlessModes() {
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        assertThat(
                DesktopNotificationPresenterFactory.create(
                    pathProvider = pathProvider,
                    osName = "Linux",
                    isHeadless = true,
                    env = emptyMap(),
                )
            )
            .isInstanceOf(LinuxNotifySendPresenter::class.java)
        assertThat(
                DesktopNotificationPresenterFactory.create(
                    pathProvider = pathProvider,
                    osName = "Mac OS X",
                    isHeadless = true,
                )
            )
            .isInstanceOf(UnavailableNotificationPresenter::class.java)
        assertThat(
                DesktopNotificationPresenterFactory.create(
                    pathProvider = pathProvider,
                    osName = "Windows 11",
                    isHeadless = true,
                )
            )
            .isInstanceOf(UnavailableNotificationPresenter::class.java)
        assertThat(
                DesktopNotificationPresenterFactory.create(
                    pathProvider = pathProvider,
                    osName = "Mac OS X",
                    isHeadless = false,
                )
            )
            .isInstanceOf(MacOsNotificationPresenter::class.java)
        assertThat(
                DesktopNotificationPresenterFactory.create(
                    pathProvider = pathProvider,
                    osName = "Windows 11",
                    isHeadless = false,
                )
            )
            .isInstanceOf(WindowsNotificationPresenter::class.java)
    }
}
