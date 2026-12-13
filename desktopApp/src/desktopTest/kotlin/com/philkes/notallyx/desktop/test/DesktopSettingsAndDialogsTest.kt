package com.philkes.notallyx.desktop.test

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.philkes.notallyx.Res
import com.philkes.notallyx.backup
import com.philkes.notallyx.clear_data
import com.philkes.notallyx.core.platform.AppInfo
import com.philkes.notallyx.core.preference.Constants
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.dark
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.disallow_screenshots
import com.philkes.notallyx.feature.settings.SettingsCategory
import com.philkes.notallyx.rate
import com.philkes.notallyx.reset_settings
import com.philkes.notallyx.save
import com.philkes.notallyx.security
import com.philkes.notallyx.settings
import com.philkes.notallyx.start_view
import com.philkes.notallyx.view_crash_logs
import com.philkes.notallyx.view_logs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopSettingsAndDialogsTest : DesktopComposeUiTestBase() {

    @Test
    fun desktopSettings_showsTwoPaneCategoriesHidesMobileRowsAndUpdatesInlineControls() =
        runDesktopAppTest(width = 1100, height = 768) {
            openDrawerAndNavigate(Res.string.settings)
            onNodeWithTag(TestTags.NAV_SETTINGS).assertIsDisplayed()
            onNodeWithTag(TestTags.SETTINGS_CATEGORY_LIST).assertIsDisplayed()
            onNodeWithTag(TestTags.SETTINGS_DETAIL_PANE).assertIsDisplayed()

            // Backup & Security categories are omitted on Desktop
            onNodeWithTag("SettingsCategory_${SettingsCategory.BACKUP.name}").assertDoesNotExist()
            onNodeWithTag("SettingsCategory_${SettingsCategory.SECURITY.name}").assertDoesNotExist()
            onNodeWithTextRes(Res.string.backup).assertDoesNotExist()
            onNodeWithTextRes(Res.string.security).assertDoesNotExist()
            onNodeWithTextRes(Res.string.disallow_screenshots).assertDoesNotExist()

            // Inline SegmentedButton updates NotesView immediately
            onNode(hasAnyAncestor(hasTestTag(TestTags.SETTINGS_NOTES_VIEW)) and hasText("Grid"))
                .performClick()
            assertEquals(NotesView.GRID, preferencesStore.preferences.value.notesView)

            // Inline Dropdown updates Theme immediately without modal Save dialog
            onNodeWithTag(TestTags.SETTINGS_THEME).performClick()
            onNodeWithTextRes(Res.string.dark).performClick()
            assertEquals(Theme.DARK, preferencesStore.preferences.value.theme)

            // Switch to About category -> verify no Play Store Rate or Crash Logs, real version
            // shown
            onNodeWithTag("SettingsCategory_${SettingsCategory.ABOUT.name}").performClick()
            onNodeWithTextRes(Res.string.rate).assertDoesNotExist()
            onNodeWithTextRes(Res.string.view_crash_logs).assertDoesNotExist()
            onNodeWithTextRes(Res.string.view_logs).assertIsDisplayed()
            val expectedVersion =
                "v${org.koin.core.context.GlobalContext.get().get<AppInfo>().versionName}"
            onNodeWithText(expectedVersion).assertIsDisplayed()
        }

    @Test
    fun desktopSettings_narrowWindowCollapsesCategorySidebar() =
        runDesktopAppTest(width = 620, height = 720) {
            openDrawerAndNavigate(Res.string.settings)
            onNodeWithTag(TestTags.NAV_SETTINGS).assertIsDisplayed()
            onNodeWithTag(TestTags.SETTINGS_CATEGORY_LIST).assertDoesNotExist()
            onNodeWithTag(TestTags.SETTINGS_LIST).assertIsDisplayed()
        }

    @Test
    fun desktopSettings_startViewResetSettingsAndClearDataWorkEndToEnd() =
        runDesktopAppTest(width = 1100, height = 768) {
            insertNote(title = "Note To Wipe", body = "Wipe me")
            waitForText("Note To Wipe")

            openDrawerAndNavigate(Res.string.settings)

            // Configure Start view -> Unlabeled
            onNodeWithTag("SettingsCategory_${SettingsCategory.BEHAVIOR.name}").performClick()
            onNodeWithTextRes(Res.string.start_view).performClick()
            onNode(hasText("Unlabeled") and !hasAnyAncestor(hasTestTag(TestTags.NAV_DRAWER)))
                .performClick()
            onNodeWithTextRes(Res.string.save).performClick()
            assertEquals(
                Constants.START_VIEW_UNLABELED,
                preferencesStore.preferences.value.startView,
            )

            // General -> Reset settings restores defaults
            onNodeWithTag("SettingsCategory_${SettingsCategory.GENERAL.name}").performClick()
            onNodeWithTextRes(Res.string.reset_settings).performClick()
            onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()
            assertEquals(Constants.START_VIEW_DEFAULT, preferencesStore.preferences.value.startView)

            // General -> Clear data deletes all local notes
            onNodeWithTextRes(Res.string.clear_data).performClick()
            onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()
            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.getByFolder(Folder.NOTES).first().isEmpty() }
            }
            assertTrue(runBlocking { noteDao.getByFolder(Folder.NOTES).first().isEmpty() })
        }
}
