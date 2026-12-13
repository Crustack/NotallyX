package com.philkes.notallyx.feature.editor

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class EditorCommand {
    SAVE,
    UNDO,
    REDO,
    FIND,
    EXPORT,
}

class EditorCommandBus {
    private val _commands = MutableSharedFlow<EditorCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<EditorCommand> = _commands.asSharedFlow()

    fun emit(command: EditorCommand) {
        _commands.tryEmit(command)
    }
}

val LocalEditorCommandBus = staticCompositionLocalOf<EditorCommandBus?> { null }
