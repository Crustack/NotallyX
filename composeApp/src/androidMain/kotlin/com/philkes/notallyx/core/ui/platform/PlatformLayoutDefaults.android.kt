package com.philkes.notallyx.core.ui.platform

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

actual val PlatformLayoutConfig: PlatformLayoutDefaults =
    PlatformLayoutDefaults(
        maxEditorContentWidth = Dp.Unspecified,
        maxOverviewListWidth = Dp.Unspecified,
        maxGridColumns = Int.MAX_VALUE,
        minGridCardWidth = 180.dp,
        maxSettingsContentWidth = Dp.Unspecified,
        useCompactDesktopControls = false,
        useSubtleTransitions = false,
    )

actual object PlatformShortcutFormatter {
    actual val isMacOs: Boolean = false

    actual fun formatPrimary(key: String): String = ""

    actual fun formatPrimaryShift(key: String): String = ""
}
