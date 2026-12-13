package com.philkes.notallyx.core.ui.platform

import androidx.compose.ui.unit.dp

actual val PlatformLayoutConfig: PlatformLayoutDefaults =
    PlatformLayoutDefaults(
        maxEditorContentWidth = 760.dp,
        maxOverviewListWidth = 840.dp,
        maxGridColumns = 5,
        minGridCardWidth = 220.dp,
        maxSettingsContentWidth = 720.dp,
        useCompactDesktopControls = true,
        useSubtleTransitions = true,
    )

actual object PlatformShortcutFormatter {
    internal var osNameOverride: String? = null

    actual val isMacOs: Boolean
        get() {
            val osName = (osNameOverride ?: System.getProperty("os.name").orEmpty()).lowercase()
            return osName.contains("mac") || osName.contains("darwin")
        }

    actual fun formatPrimary(key: String): String = if (isMacOs) "⌘$key" else "Ctrl+$key"

    actual fun formatPrimaryShift(key: String): String =
        if (isMacOs) "⇧⌘$key" else "Ctrl+Shift+$key"
}
