package com.philkes.notallyx.core.ui.components

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.feature.editor.bottomsheet.ActionBottomSheetContent
import com.philkes.notallyx.feature.editor.bottomsheet.ActionItem
import com.philkes.notallyx.feature.reminder.NoteRemindersScreen
import com.philkes.notallyx.feature.reminder.NoteRemindersUiState
import com.philkes.notallyx.feature.settings.SettingsAction
import com.philkes.notallyx.feature.settings.SettingsCategory
import com.philkes.notallyx.feature.settings.SettingsScreen
import com.philkes.notallyx.feature.settings.SettingsUiState
import com.philkes.notallyx.feature.sync.SyncSettingsAction
import com.philkes.notallyx.feature.sync.SyncSettingsScreen
import com.philkes.notallyx.feature.sync.SyncSettingsUiState
import com.philkes.notallyx.test.CommonComposeUiTestBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DocsHelpButtonTest : CommonComposeUiTestBase() {

    @Test
    fun docsHelpButton_invokesCallbackOnClick() = runUiTest {
        var clicked = false
        setContent { NotallyXTheme { DocsHelpButton(onClick = { clicked = true }) } }

        onNodeWithTag(TestTags.DOCS_HELP_BUTTON).assertIsDisplayed().performClick()
        assertTrue(clicked)
    }

    @Test
    fun settingsScreen_sectionHelpButtons_dispatchExpectedDocsUrls() = runUiTest {
        val openedUrls = mutableListOf<String>()
        setContent {
            NotallyXTheme {
                SettingsScreen(
                    state = SettingsUiState(),
                    onAction = { action ->
                        if (action is SettingsAction.OpenDocs) {
                            openedUrls.add(action.url)
                        }
                    },
                )
            }
        }

        fun selectCategoryIfTwoPane(category: SettingsCategory) {
            if (
                onAllNodesWithTag(TestTags.SETTINGS_CATEGORY_LIST)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            ) {
                onNodeWithTag("SettingsCategory_${category.name}").performClick()
            }
        }

        selectCategoryIfTwoPane(SettingsCategory.SYNCHRONIZATION)
        onNodeWithTag(TestTags.SETTINGS_SYNC_HELP_BUTTON).performScrollTo().performClick()
        selectCategoryIfTwoPane(SettingsCategory.BACKUP)
        onNodeWithTag(TestTags.SETTINGS_BACKUP_HELP_BUTTON).performScrollTo().performClick()
        selectCategoryIfTwoPane(SettingsCategory.SECURITY)
        onNodeWithTag(TestTags.SETTINGS_SECURITY_HELP_BUTTON).performScrollTo().performClick()

        assertEquals(
            listOf(DocsLinks.sync, DocsLinks.backups, DocsLinks.securityPrivacy),
            openedUrls,
        )
    }

    @Test
    fun syncSettingsScreen_topBarHelpButton_dispatchesOpenDocs() = runUiTest {
        val actions = mutableListOf<SyncSettingsAction>()
        setContent {
            NotallyXTheme {
                SyncSettingsScreen(
                    state = SyncSettingsUiState(),
                    onAction = { actions.add(it) },
                )
            }
        }

        onNodeWithTag(TestTags.DOCS_HELP_BUTTON).assertIsDisplayed().performClick()
        assertTrue(actions.contains(SyncSettingsAction.OpenDocs))
    }

    @Test
    fun noteRemindersScreen_topBarHelpButton_invokesCallback() = runUiTest {
        var helpClicked = false
        setContent {
            NotallyXTheme {
                NoteRemindersScreen(
                    state = NoteRemindersUiState(),
                    onAction = {},
                    onBackClick = {},
                    onHelpClick = { helpClicked = true },
                )
            }
        }

        onNodeWithTag(TestTags.DOCS_HELP_BUTTON).assertIsDisplayed().performClick()
        assertTrue(helpClicked)
    }

    @Test
    fun actionBottomSheetContent_headerHelpButton_invokesCallback() = runUiTest {
        var helpClicked = false
        setContent {
            NotallyXTheme {
                ActionBottomSheetContent(
                    actions = listOf(ActionItem(label = EditAction.PIN.name, onClick = {})),
                    title = "Swap Action",
                    onReset = {},
                    onHelpClick = { helpClicked = true },
                )
            }
        }

        onNodeWithTag(TestTags.DOCS_HELP_BUTTON).assertIsDisplayed().performClick()
        assertTrue(helpClicked)
    }
}
