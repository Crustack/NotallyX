package com.philkes.notallyx.core.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

actual fun Modifier.clickableHoverIcon(enabled: Boolean): Modifier = this

actual fun Modifier.resizeHorizontalHoverIcon(): Modifier = this

@Composable
actual fun PlatformTooltip(
    text: String,
    shortcutHint: String?,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    content()
}
