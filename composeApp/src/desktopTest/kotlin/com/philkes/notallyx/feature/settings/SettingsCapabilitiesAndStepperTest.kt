package com.philkes.notallyx.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCapabilitiesAndStepperTest {

    @Test
    fun androidDefault_includesAllCategoriesWhenBiometricsAvailable() {
        val visible =
            SettingsCapabilities.AndroidDefault.visibleCategories(isBiometricsAvailable = true)
        assertEquals(SettingsCategory.entries, visible)
    }

    @Test
    fun desktopDefault_omitsBackupAndSecurityCategoriesAndMobileCapabilities() {
        val caps = SettingsCapabilities.DesktopDefault
        assertFalse(caps.supportsDynamicColors)
        assertFalse(caps.supportsAlwaysShowSearchBar)
        assertFalse(caps.supportsBackup)
        assertFalse(caps.supportsBiometrics)
        assertFalse(caps.supportsBackupPassword)
        assertFalse(caps.supportsSecureFlag)
        assertFalse(caps.supportsPlayStoreRating)
        assertFalse(caps.supportsCrashLogs)
        assertTrue(caps.supportsViewLogs)
        assertTrue(caps.supportsSendFeedback)

        val visible = caps.visibleCategories(isBiometricsAvailable = true)
        assertFalse(SettingsCategory.BACKUP in visible)
        assertFalse(SettingsCategory.SECURITY in visible)
        assertEquals(
            listOf(
                SettingsCategory.APPEARANCE,
                SettingsCategory.BEHAVIOR,
                SettingsCategory.CONTENT_DENSITY,
                SettingsCategory.SYNCHRONIZATION,
                SettingsCategory.GENERAL,
                SettingsCategory.ABOUT,
            ),
            visible,
        )
    }

    @Test
    fun parseStepperInput_handlesRawNumbersFormattedUnitsAndClamping() {
        assertEquals(5, parseStepperInput("5", -1..60))
        assertEquals(5, parseStepperInput("5s", -1..60))
        assertEquals(7, parseStepperInput("7 days", 0..365))
        assertEquals(-1, parseStepperInput("-1", -1..60))
        assertEquals(60, parseStepperInput("999", -1..60))
        assertEquals(0, parseStepperInput("-5", 0..365))
        assertNull(parseStepperInput("Off", -1..60))
        assertNull(parseStepperInput("", 0..30))
    }
}
