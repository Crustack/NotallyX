package com.philkes.notallyx.feature.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.grid
import com.philkes.notallyx.test.CommonComposeUiTestBase
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SettingsScreenTest : CommonComposeUiTestBase() {

    @Test
    fun settingsScreen_rendersBiometricRow_whenBiometricsAvailable() = runUiTest {
        setContent {
            NotallyXTheme {
                SettingsScreen(
                    state = SettingsUiState(isBiometricsAvailable = true),
                    onAction = {},
                )
            }
        }

        onNodeWithTag(TestTags.SETTINGS_LIST).assertIsDisplayed()
        if (onAllNodesWithTag(TestTags.SETTINGS_CATEGORY_LIST).fetchSemanticsNodes().isNotEmpty()) {
            onNodeWithTag("SettingsCategory_${SettingsCategory.SECURITY.name}").performClick()
        }
        onNodeWithTag(TestTags.SETTINGS_BIOMETRIC_LOCK).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settingsScreen_hidesBiometricRow_whenBiometricsUnavailable() = runUiTest {
        setContent {
            NotallyXTheme {
                SettingsScreen(
                    state = SettingsUiState(isBiometricsAvailable = false),
                    onAction = {},
                )
            }
        }

        onNodeWithTag(TestTags.SETTINGS_LIST).assertIsDisplayed()
        onNodeWithTag(TestTags.SETTINGS_BIOMETRIC_LOCK).assertDoesNotExist()
    }

    @Test
    fun settingsScreen_dispatchesAction_whenBiometricLockClicked() = runUiTest {
        var dispatchedAction: SettingsAction? = null

        setContent {
            NotallyXTheme {
                SettingsScreen(
                    state = SettingsUiState(isBiometricsAvailable = true),
                    onAction = { dispatchedAction = it },
                )
            }
        }

        if (onAllNodesWithTag(TestTags.SETTINGS_CATEGORY_LIST).fetchSemanticsNodes().isNotEmpty()) {
            onNodeWithTag("SettingsCategory_${SettingsCategory.SECURITY.name}").performClick()
        }
        onNodeWithTag(TestTags.SETTINGS_BIOMETRIC_LOCK).performScrollTo().performClick()
        assertEquals(SettingsAction.ShowBiometricLockDialog, dispatchedAction)
    }

    @Test
    fun settingsScreen_dispatchesAction_whenNotesViewClicked() = runUiTest {
        var dispatchedAction: SettingsAction? = null

        setContent {
            NotallyXTheme {
                SettingsScreen(
                    state = SettingsUiState(),
                    onAction = { dispatchedAction = it },
                )
            }
        }

        if (PlatformLayoutConfig.useCompactDesktopControls) {
            val gridText = runBlocking { getString(Res.string.grid) }
            onNode(hasAnyAncestor(hasTestTag(TestTags.SETTINGS_NOTES_VIEW)) and hasText(gridText))
                .performClick()
            assertEquals(SettingsAction.SetNotesView(NotesView.GRID), dispatchedAction)
        } else {
            onNodeWithTag(TestTags.SETTINGS_NOTES_VIEW).performClick()
            assertEquals(SettingsAction.ShowNotesViewDialog, dispatchedAction)
        }
    }
}
