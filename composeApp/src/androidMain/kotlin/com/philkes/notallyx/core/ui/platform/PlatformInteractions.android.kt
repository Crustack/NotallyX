package com.philkes.notallyx.core.ui.platform

import androidx.compose.ui.Modifier

actual fun Modifier.platformDragHandle(
    key: Any?,
    onDragStart: () -> Unit,
    onDrag: (deltaY: Float) -> Unit,
    onDragEnd: () -> Unit,
): Modifier = this

actual fun Modifier.platformCardPointerSelect(
    enabled: Boolean,
    onCtrlClick: () -> Unit,
    onShiftClick: () -> Unit,
): Modifier = this
