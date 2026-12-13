package com.philkes.notallyx.core.ui.platform

import androidx.compose.ui.unit.dp
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Test

class PlatformShortcutFormatterAndLayoutTest {

    @After
    fun tearDown() {
        PlatformShortcutFormatter.osNameOverride = null
    }

    @Test
    fun desktopLayoutConfig_hasDesktopBounds() {
        assertThat(PlatformLayoutConfig.maxEditorContentWidth).isEqualTo(760.dp)
        assertThat(PlatformLayoutConfig.maxOverviewListWidth).isEqualTo(840.dp)
        assertThat(PlatformLayoutConfig.maxGridColumns).isEqualTo(5)
        assertThat(PlatformLayoutConfig.minGridCardWidth).isEqualTo(220.dp)
        assertThat(PlatformLayoutConfig.maxSettingsContentWidth).isEqualTo(720.dp)
        assertThat(PlatformLayoutConfig.useCompactDesktopControls).isTrue()
        assertThat(PlatformLayoutConfig.useSubtleTransitions).isTrue()
    }

    @Test
    fun shortcutFormatter_usesCtrlOnLinuxAndWindows() {
        PlatformShortcutFormatter.osNameOverride = "Linux"
        assertThat(PlatformShortcutFormatter.isMacOs).isFalse()
        assertThat(PlatformShortcutFormatter.formatPrimary("B")).isEqualTo("Ctrl+B")
        assertThat(PlatformShortcutFormatter.formatPrimaryShift("N")).isEqualTo("Ctrl+Shift+N")

        PlatformShortcutFormatter.osNameOverride = "Windows 11"
        assertThat(PlatformShortcutFormatter.isMacOs).isFalse()
        assertThat(PlatformShortcutFormatter.formatPrimary("Z")).isEqualTo("Ctrl+Z")
    }

    @Test
    fun shortcutFormatter_usesCommandGlyphOnMacOs() {
        PlatformShortcutFormatter.osNameOverride = "Mac OS X"
        assertThat(PlatformShortcutFormatter.isMacOs).isTrue()
        assertThat(PlatformShortcutFormatter.formatPrimary("B")).isEqualTo("⌘B")
        assertThat(PlatformShortcutFormatter.formatPrimaryShift("N")).isEqualTo("⇧⌘N")
    }
}
