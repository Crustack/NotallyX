package com.philkes.notallyx.core.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

expect fun Modifier.clickableHoverIcon(enabled: Boolean = true): Modifier

expect fun Modifier.resizeHorizontalHoverIcon(): Modifier

@Composable
expect fun PlatformTooltip(
    text: String,
    shortcutHint: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
)
