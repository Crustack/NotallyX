package com.philkes.notallyx.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.desktop.di.desktopAppModules
import com.philkes.notallyx.desktop.reminder.DesktopReminderController
import com.philkes.notallyx.feature.sync.SyncCoordinator
import java.awt.Dimension
import java.awt.Frame
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

fun main() = application {
    if (GlobalContext.getOrNull() == null) {
        startKoin { modules(desktopAppModules) }
    }
    val koin = GlobalContext.get()
    val database = koin.get<NotallyDatabase>()
    val syncCoordinator = koin.getOrNull<SyncCoordinator>()
    syncCoordinator?.startObservingDatabase()
    syncCoordinator?.onAppForegrounded()
    val reminderController = koin.getOrNull<DesktopReminderController>()
    reminderController?.start()

    val windowState =
        rememberWindowState(
            size = DpSize(width = 800.dp, height = 650.dp),
            position = WindowPosition(Alignment.Center),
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

    Window(
        onCloseRequest = {
            DesktopAppLifecycle.shutdown(database)
            exitApplication()
        },
        title = "NotallyX",
        icon = windowIcon,
        state = windowState,
    ) {
        window.minimumSize = Dimension(400, 300)

        DisposableEffect(Unit) {
            val listener =
                object : WindowAdapter() {
                    override fun windowClosing(e: WindowEvent?) {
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
                window.removeWindowListener(listener)
                window.removeWindowFocusListener(focusListener)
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

        NotallyXTheme {
            DesktopNavDisplay(
                database = database,
                reminderController = reminderController,
                onBringWindowToFront = bringWindowToFront,
            )
        }
    }
}
