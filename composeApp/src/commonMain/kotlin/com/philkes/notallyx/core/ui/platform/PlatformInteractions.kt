package com.philkes.notallyx.core.ui.platform

import androidx.compose.ui.Modifier

expect fun Modifier.platformDragHandle(
    key: Any?,
    onDragStart: () -> Unit,
    onDrag: (deltaY: Float) -> Unit,
    onDragEnd: () -> Unit,
): Modifier

expect fun Modifier.platformCardPointerSelect(
    enabled: Boolean,
    onCtrlClick: () -> Unit,
    onShiftClick: () -> Unit,
): Modifier
