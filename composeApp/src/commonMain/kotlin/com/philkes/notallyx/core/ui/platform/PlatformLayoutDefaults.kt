package com.philkes.notallyx.core.ui.platform

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Immutable per-platform layout tokens supplied via `expect`/`actual` so shared `commonMain`
 * screens adapt cleanly to wide desktop viewports without altering Android layouts.
 */
data class PlatformLayoutDefaults(
    val maxEditorContentWidth: Dp = Dp.Unspecified,
    val maxOverviewListWidth: Dp = Dp.Unspecified,
    val maxGridColumns: Int = Int.MAX_VALUE,
    val minGridCardWidth: Dp = 180.dp,
    val maxSettingsContentWidth: Dp = Dp.Unspecified,
    val useCompactDesktopControls: Boolean = false,
    val useSubtleTransitions: Boolean = false,
)

expect val PlatformLayoutConfig: PlatformLayoutDefaults

expect object PlatformShortcutFormatter {
    val isMacOs: Boolean

    fun formatPrimary(key: String): String

    fun formatPrimaryShift(key: String): String
}
