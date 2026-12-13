package com.philkes.notallyx.core.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun PlatformActionMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<ContextualActionItem>,
    title: String? = null,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformContextMenu(
    items: List<ContextualActionItem>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
)
