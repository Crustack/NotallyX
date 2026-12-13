package com.philkes.notallyx.core.ui.platform

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput

actual fun Modifier.platformDragHandle(
    key: Any?,
    onDragStart: () -> Unit,
    onDrag: (deltaY: Float) -> Unit,
    onDragEnd: () -> Unit,
): Modifier =
    this.pointerHoverIcon(PointerIcon.Hand).pointerInput(key) {
        detectDragGestures(
            onDragStart = { onDragStart() },
            onDragEnd = { onDragEnd() },
            onDragCancel = { onDragEnd() },
            onDrag = { change, dragAmount ->
                change.consume()
                onDrag(dragAmount.y)
            },
        )
    }

@OptIn(ExperimentalComposeUiApi::class)
actual fun Modifier.platformCardPointerSelect(
    enabled: Boolean,
    onCtrlClick: () -> Unit,
    onShiftClick: () -> Unit,
): Modifier {
    if (!enabled) return this
    return this.onPointerEvent(PointerEventType.Press) { event ->
        if (!event.buttons.isPrimaryPressed) return@onPointerEvent
        val modifiers = event.keyboardModifiers
        when {
            modifiers.isShiftPressed -> {
                event.changes.forEach { it.consume() }
                onShiftClick()
            }
            modifiers.isCtrlPressed || modifiers.isMetaPressed -> {
                event.changes.forEach { it.consume() }
                onCtrlClick()
            }
        }
    }
}
