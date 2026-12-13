package com.philkes.notallyx.desktop

import androidx.compose.runtime.staticCompositionLocalOf
import com.philkes.notallyx.navigation.NotallyNavKey
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface DesktopCommand {
    data object NewNote : DesktopCommand

    data object NewList : DesktopCommand

    data object OpenSettings : DesktopCommand

    data object FocusSearch : DesktopCommand

    data object ToggleSidebar : DesktopCommand

    data object ToggleGridList : DesktopCommand

    data class NavigateTo(val key: NotallyNavKey) : DesktopCommand

    data object OpenDocs : DesktopCommand

    data object OpenLogsFolder : DesktopCommand

    data object SendFeedback : DesktopCommand

    data object ShowAbout : DesktopCommand

    // Contextual active-screen commands
    data object Save : DesktopCommand

    data object Undo : DesktopCommand

    data object Redo : DesktopCommand

    data object Find : DesktopCommand

    data object SelectAll : DesktopCommand

    data object DeleteSelected : DesktopCommand

    data object Export : DesktopCommand

    data object CloseActivePane : DesktopCommand
}

class DesktopCommandBus {
    private val _commands = MutableSharedFlow<DesktopCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<DesktopCommand> = _commands.asSharedFlow()

    fun emit(command: DesktopCommand) {
        _commands.tryEmit(command)
    }
}

val LocalDesktopCommandBus = staticCompositionLocalOf<DesktopCommandBus?> { null }
