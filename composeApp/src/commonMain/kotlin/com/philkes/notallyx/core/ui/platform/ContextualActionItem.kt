package com.philkes.notallyx.core.ui.platform

import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/**
 * Platform-agnostic action descriptor rendered as a row inside a mobile bottom sheet on Android or
 * inside an anchored popover / right-click context menu on Desktop.
 */
data class ContextualActionItem(
    val id: String,
    val label: StringResource,
    val icon: DrawableResource? = null,
    val shortcutHint: String? = null,
    val isDestructive: Boolean = false,
    val enabled: Boolean = true,
    val showDividerAfter: Boolean = false,
    val onClick: () -> Unit,
)
