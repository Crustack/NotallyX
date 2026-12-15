package com.philkes.notallyx.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.philkes.notallyx.Res
import com.philkes.notallyx.about
import com.philkes.notallyx.archived
import com.philkes.notallyx.close
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.platform.Logger
import com.philkes.notallyx.core.ui.platform.DesktopFilePicker
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.core.ui.platform.PlatformShortcutFormatter
import com.philkes.notallyx.delete
import com.philkes.notallyx.deleted
import com.philkes.notallyx.desktop.di.desktopAppModules
import com.philkes.notallyx.desktop.reminder.DesktopReminderController
import com.philkes.notallyx.edit
import com.philkes.notallyx.export
import com.philkes.notallyx.feature.sync.SyncCoordinator
import com.philkes.notallyx.file_menu
import com.philkes.notallyx.find
import com.philkes.notallyx.help
import com.philkes.notallyx.labels
import com.philkes.notallyx.make_list
import com.philkes.notallyx.navigation.NotallyNavKey
import com.philkes.notallyx.notes
import com.philkes.notallyx.open_documentation
import com.philkes.notallyx.open_logs_folder
import com.philkes.notallyx.quit
import com.philkes.notallyx.redo
import com.philkes.notallyx.reminders
import com.philkes.notallyx.save
import com.philkes.notallyx.search
import com.philkes.notallyx.select_all
import com.philkes.notallyx.send_feedback
import com.philkes.notallyx.settings
import com.philkes.notallyx.take_note
import com.philkes.notallyx.toggle_grid_list
import com.philkes.notallyx.toggle_sidebar
import com.philkes.notallyx.undo
import com.philkes.notallyx.view
import java.awt.Dimension
import java.awt.Frame
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

@OptIn(FlowPreview::class)
fun main() = application {
    if (GlobalContext.getOrNull() == null) {
        startKoin { modules(desktopAppModules) }
    }
    val koin = GlobalContext.get()
    koin.getOrNull<Logger>()?.let { AppLogger.delegate = it }
    val appInfo = koin.get<DesktopAppInfo>()
    val database = koin.get<NotallyDatabase>()
    val windowStateStore = koin.get<DesktopWindowStateStore>()
    val commandBus = koin.get<DesktopCommandBus>()
    val filePicker = koin.getOrNull<FilePicker>() as? DesktopFilePicker
    val syncCoordinator = koin.getOrNull<SyncCoordinator>()
    syncCoordinator?.startObservingDatabase()
    syncCoordinator?.onAppForegrounded()
    val reminderController = koin.getOrNull<DesktopReminderController>()
    reminderController?.start()

    val savedWindowState = remember { windowStateStore.state.value }
    val initialPosition =
        remember(savedWindowState) {
            if (savedWindowState.positionX != null && savedWindowState.positionY != null) {
                WindowPosition.Absolute(
                    x = savedWindowState.positionX.dp,
                    y = savedWindowState.positionY.dp,
                )
            } else {
                WindowPosition(Alignment.Center)
            }
        }
    val windowState =
        rememberWindowState(
            placement =
                if (savedWindowState.isMaximized) WindowPlacement.Maximized
                else WindowPlacement.Floating,
            size =
                DpSize(width = savedWindowState.widthDp.dp, height = savedWindowState.heightDp.dp),
            position = initialPosition,
        )

    val windowIcon = remember {
        runCatching {
            Thread.currentThread()
                .contextClassLoader
                ?.getResourceAsStream("notallyx_icon.png")
                ?.use { ImageIO.read(it) }
                ?.toComposeImageBitmap()
                ?.let(::BitmapPainter)
        }
            .getOrNull()
    }

    val isMac = PlatformShortcutFormatter.isMacOs
    fun primaryShortcut(key: Key, shift: Boolean = false): KeyShortcut =
        KeyShortcut(key = key, ctrl = !isMac, meta = isMac, shift = shift)

    val shutdownApp: () -> Unit = {
        windowStateStore.flush()
        DesktopAppLifecycle.shutdown(database)
        exitApplication()
    }

    Window(
        onCloseRequest = shutdownApp,
        title = appInfo.appName,
        icon = windowIcon,
        state = windowState,
    ) {
        window.minimumSize = Dimension(400, 300)

        MenuBar {
            Menu(stringResource(Res.string.file_menu)) {
                Item(
                    text = stringResource(Res.string.take_note),
                    shortcut = primaryShortcut(Key.N),
                    onClick = { commandBus.emit(DesktopCommand.NewNote) },
                )
                Item(
                    text = stringResource(Res.string.make_list),
                    shortcut = primaryShortcut(Key.N, shift = true),
                    onClick = { commandBus.emit(DesktopCommand.NewList) },
                )
                Separator()
                Item(
                    text = stringResource(Res.string.save),
                    shortcut = primaryShortcut(Key.S),
                    onClick = { commandBus.emit(DesktopCommand.Save) },
                )
                Item(
                    text = stringResource(Res.string.export),
                    onClick = { commandBus.emit(DesktopCommand.Export) },
                )
                Separator()
                Item(
                    text = stringResource(Res.string.settings),
                    shortcut = primaryShortcut(Key.Comma),
                    onClick = { commandBus.emit(DesktopCommand.OpenSettings) },
                )
                Item(
                    text = stringResource(Res.string.close),
                    shortcut = KeyShortcut(Key.Escape),
                    onClick = { commandBus.emit(DesktopCommand.CloseActivePane) },
                )
                Separator()
                Item(
                    text = stringResource(Res.string.quit),
                    shortcut = primaryShortcut(Key.Q),
                    onClick = shutdownApp,
                )
            }
            Menu(stringResource(Res.string.edit)) {
                Item(
                    text = stringResource(Res.string.undo),
                    shortcut = primaryShortcut(Key.Z),
                    onClick = { commandBus.emit(DesktopCommand.Undo) },
                )
                Item(
                    text = stringResource(Res.string.redo),
                    shortcut = primaryShortcut(Key.Z, shift = true),
                    onClick = { commandBus.emit(DesktopCommand.Redo) },
                )
                Separator()
                Item(
                    text = stringResource(Res.string.find),
                    shortcut = primaryShortcut(Key.F),
                    onClick = { commandBus.emit(DesktopCommand.Find) },
                )
                Item(
                    text = stringResource(Res.string.select_all),
                    shortcut = primaryShortcut(Key.A),
                    onClick = { commandBus.emit(DesktopCommand.SelectAll) },
                )
                Item(
                    text = stringResource(Res.string.delete),
                    shortcut = KeyShortcut(Key.Delete),
                    onClick = { commandBus.emit(DesktopCommand.DeleteSelected) },
                )
            }
            Menu(stringResource(Res.string.view)) {
                Item(
                    text = stringResource(Res.string.toggle_sidebar),
                    shortcut = primaryShortcut(Key.Backslash),
                    onClick = { commandBus.emit(DesktopCommand.ToggleSidebar) },
                )
                Item(
                    text = stringResource(Res.string.toggle_grid_list),
                    onClick = { commandBus.emit(DesktopCommand.ToggleGridList) },
                )
                Item(
                    text = stringResource(Res.string.search),
                    shortcut = primaryShortcut(Key.K),
                    onClick = { commandBus.emit(DesktopCommand.FocusSearch) },
                )
                Separator()
                Item(
                    text = stringResource(Res.string.notes),
                    onClick = { commandBus.emit(DesktopCommand.NavigateTo(NotallyNavKey.Notes)) },
                )
                Item(
                    text = stringResource(Res.string.reminders),
                    onClick = {
                        commandBus.emit(DesktopCommand.NavigateTo(NotallyNavKey.Reminders))
                    },
                )
                Item(
                    text = stringResource(Res.string.labels),
                    onClick = { commandBus.emit(DesktopCommand.NavigateTo(NotallyNavKey.Labels)) },
                )
                Item(
                    text = stringResource(Res.string.archived),
                    onClick = {
                        commandBus.emit(DesktopCommand.NavigateTo(NotallyNavKey.Archived))
                    },
                )
                Item(
                    text = stringResource(Res.string.deleted),
                    onClick = { commandBus.emit(DesktopCommand.NavigateTo(NotallyNavKey.Deleted)) },
                )
            }
            Menu(stringResource(Res.string.help)) {
                Item(
                    text = stringResource(Res.string.open_documentation),
                    onClick = { commandBus.emit(DesktopCommand.OpenDocs) },
                )
                Item(
                    text = stringResource(Res.string.open_logs_folder),
                    onClick = { commandBus.emit(DesktopCommand.OpenLogsFolder) },
                )
                Item(
                    text = stringResource(Res.string.send_feedback),
                    onClick = { commandBus.emit(DesktopCommand.SendFeedback) },
                )
                Separator()
                Item(
                    text = stringResource(Res.string.about),
                    onClick = { commandBus.emit(DesktopCommand.ShowAbout) },
                )
            }
        }

        // Persist window geometry with 300ms debounce off the UI thread
        LaunchedEffect(windowState, windowStateStore) {
            snapshotFlow {
                    val pos = windowState.position
                    val isMaximized = windowState.placement == WindowPlacement.Maximized
                    Triple(windowState.size, pos, isMaximized)
                }
                .debounce(300L)
                .collect { (size, pos, isMaximized) ->
                    windowStateStore.update { current ->
                        current.copy(
                            widthDp = if (isMaximized) current.widthDp else size.width.value,
                            heightDp = if (isMaximized) current.heightDp else size.height.value,
                            positionX =
                                if (!isMaximized && pos.isSpecified) pos.x.value
                                else current.positionX,
                            positionY =
                                if (!isMaximized && pos.isSpecified) pos.y.value
                                else current.positionY,
                            isMaximized = isMaximized,
                        )
                    }
                    withContext(Dispatchers.IO) { windowStateStore.flush() }
                }
        }

        DisposableEffect(window) {
            filePicker?.parentWindowProvider = { window }
            val listener =
                object : WindowAdapter() {
                    override fun windowClosing(e: WindowEvent?) {
                        windowStateStore.flush()
                        DesktopAppLifecycle.checkpoint(database)
                    }
                }
            val focusListener =
                object : WindowFocusListener {
                    override fun windowGainedFocus(e: WindowEvent?) {
                        syncCoordinator?.onAppForegrounded()
                        reminderController?.onAppForegrounded()
                    }

                    override fun windowLostFocus(e: WindowEvent?) {}
                }
            window.addWindowListener(listener)
            window.addWindowFocusListener(focusListener)
            onDispose {
                filePicker?.parentWindowProvider = { null }
                window.removeWindowListener(listener)
                window.removeWindowFocusListener(focusListener)
                windowStateStore.flush()
                DesktopAppLifecycle.shutdown(database)
            }
        }

        val bringWindowToFront: () -> Unit =
            remember(window) {
                {
                    SwingUtilities.invokeLater {
                        if ((window.extendedState and Frame.ICONIFIED) != 0) {
                            window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
                        }
                        window.isVisible = true
                        window.toFront()
                        window.requestFocus()
                    }
                }
            }

        DesktopNavDisplay(
            database = database,
            windowStateStore = windowStateStore,
            commandBus = commandBus,
            reminderController = reminderController,
            onBringWindowToFront = bringWindowToFront,
        )
    }
}
