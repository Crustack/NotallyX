package com.philkes.notallyx.feature.main

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.philkes.notallyx.Res
import com.philkes.notallyx.ascending
import com.philkes.notallyx.color
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.NotesSort
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.preference.SortDirection
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.dark
import com.philkes.notallyx.date
import com.philkes.notallyx.date_format
import com.philkes.notallyx.date_format_overview
import com.philkes.notallyx.feature.settings.PreferencesUiModel
import com.philkes.notallyx.feature.settings.SettingsCategory
import com.philkes.notallyx.feature.settings.SettingsRoute
import com.philkes.notallyx.grid
import com.philkes.notallyx.images_hidden_in_overview_title
import com.philkes.notallyx.labels_hidden_in_overview_title
import com.philkes.notallyx.list
import com.philkes.notallyx.modified_date
import com.philkes.notallyx.notes_sorted_by
import com.philkes.notallyx.save
import com.philkes.notallyx.test.CommonComposeUiTestBase
import com.philkes.notallyx.theme
import com.philkes.notallyx.theme_use_dynamic_colors
import com.philkes.notallyx.time
import com.philkes.notallyx.title
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SettingsRouteCommonTest : CommonComposeUiTestBase() {

    @Test
    fun settingsScreen_rendersOptionsAndAllowsToggling() = runUiTest {
        var updatedPrefs: PreferencesUiModel? = null

        setContent {
            NotallyXTheme {
                SettingsRoute(
                    database = database,
                    initialPreferences = PreferencesUiModel(notesView = NotesView.LIST),
                    onPreferencesChanged = { updatedPrefs = it },
                    onBack = {},
                )
            }
        }

        onNodeWithTag(TestTags.NAV_SETTINGS).assertIsDisplayed()
        onNodeWithTag(TestTags.SETTINGS_LIST).assertIsDisplayed()
        onNodeWithTag(TestTags.SETTINGS_NOTES_VIEW).assertIsDisplayed()
        onNodeWithTag(TestTags.SETTINGS_THEME).assertIsDisplayed()
        onNodeWithTextRes(Res.string.list).assertIsDisplayed()

        if (PlatformLayoutConfig.useCompactDesktopControls) {
            val gridText = runBlocking { getString(Res.string.grid) }
            val listText = runBlocking { getString(Res.string.list) }
            onNode(hasAnyAncestor(hasTestTag(TestTags.SETTINGS_NOTES_VIEW)) and hasText(gridText))
                .performClick()
            assertEquals(NotesView.GRID, updatedPrefs?.notesView)

            onNode(hasAnyAncestor(hasTestTag(TestTags.SETTINGS_NOTES_VIEW)) and hasText(listText))
                .performClick()
            assertEquals(NotesView.LIST, updatedPrefs?.notesView)
        } else {
            // Toggle notes view from LIST to GRID
            onNodeWithTag(TestTags.SETTINGS_NOTES_VIEW).performClick()
            assertEquals(NotesView.GRID, updatedPrefs?.notesView)
            onNodeWithTextRes(Res.string.grid).assertIsDisplayed()

            // Toggle notes view back from GRID to LIST
            onNodeWithTag(TestTags.SETTINGS_NOTES_VIEW).performClick()
            assertEquals(NotesView.LIST, updatedPrefs?.notesView)
            onNodeWithTextRes(Res.string.list).assertIsDisplayed()
        }
    }

    @Test
    fun settingsScreen_themeDialog_selectsAndSavesThemeAndDynamicColors() = runUiTest {
        var updatedPrefs: PreferencesUiModel? = null

        setContent {
            NotallyXTheme {
                SettingsRoute(
                    database = database,
                    initialPreferences =
                        PreferencesUiModel(theme = Theme.FOLLOW_SYSTEM, useDynamicColors = false),
                    onPreferencesChanged = { updatedPrefs = it },
                    onBack = {},
                )
            }
        }

        if (PlatformLayoutConfig.useCompactDesktopControls) {
            onNodeWithTag(TestTags.SETTINGS_THEME).performClick()
            onNodeWithTextRes(Res.string.dark).performClick()
            assertEquals(Theme.DARK, updatedPrefs?.theme)
            onNodeWithTextRes(Res.string.dark).assertIsDisplayed()
        } else {
            onNodeWithTag(TestTags.SETTINGS_THEME).performClick()
            onAllNodesWithTextRes(Res.string.theme).assertCountEquals(2)
            onNodeWithTextRes(Res.string.theme_use_dynamic_colors).assertIsDisplayed()

            onNodeWithTextRes(Res.string.dark).performClick()
            onNodeWithTag(TestTags.SETTINGS_THEME_DYNAMIC_COLORS).performClick()
            onNodeWithTextRes(Res.string.save).performClick()

            onNodeWithTextRes(Res.string.theme_use_dynamic_colors).assertDoesNotExist()
            assertEquals(Theme.DARK, updatedPrefs?.theme)
            assertEquals(true, updatedPrefs?.useDynamicColors)
            onNodeWithTextRes(Res.string.dark).assertIsDisplayed()
        }
    }

    @Test
    fun settingsScreen_sortingDialog_selectsAndSavesSortOrder() = runUiTest {
        var updatedPrefs: PreferencesUiModel? = null

        setContent {
            NotallyXTheme {
                SettingsRoute(
                    database = database,
                    initialPreferences =
                        PreferencesUiModel(
                            notesSort = NotesSort(NotesSortBy.MODIFIED_DATE, SortDirection.DESC)
                        ),
                    onPreferencesChanged = { updatedPrefs = it },
                    onBack = {},
                )
            }
        }

        if (onAllNodesWithTag(TestTags.SETTINGS_CATEGORY_LIST).fetchSemanticsNodes().isNotEmpty()) {
            onNodeWithTag("SettingsCategory_${SettingsCategory.BEHAVIOR.name}").performClick()
        }
        onNodeWithTag(TestTags.SETTINGS_SORTING).performScrollTo().performClick()
        onAllNodesWithTextRes(Res.string.notes_sorted_by).assertCountEquals(2)
        onNodeWithTextRes(Res.string.modified_date).assertIsDisplayed()
        onNodeWithTextRes(Res.string.color).assertIsDisplayed()

        onNodeWithTextRes(Res.string.title).performClick()
        onNodeWithTextRes(Res.string.ascending).performClick()
        onNodeWithTextRes(Res.string.save).performClick()

        onNodeWithTextRes(Res.string.color).assertDoesNotExist()
        assertEquals(NotesSort(NotesSortBy.TITLE, SortDirection.ASC), updatedPrefs?.notesSort)
    }

    @Test
    fun cardDisplayPreferences_togglesVisibilitySettings() = runUiTest {
        var updatedPrefs: PreferencesUiModel? = null

        setContent {
            NotallyXTheme {
                SettingsRoute(
                    database = database,
                    initialPreferences =
                        PreferencesUiModel(
                            labelTagsHiddenInOverview = false,
                            imagesHiddenInOverview = false,
                        ),
                    onPreferencesChanged = { updatedPrefs = it },
                    onBack = {},
                )
            }
        }

        if (onAllNodesWithTag(TestTags.SETTINGS_CATEGORY_LIST).fetchSemanticsNodes().isNotEmpty()) {
            onNodeWithTag("SettingsCategory_${SettingsCategory.CONTENT_DENSITY.name}")
                .performClick()
        }
        onNodeWithTextRes(Res.string.labels_hidden_in_overview_title)
            .performScrollTo()
            .assertIsDisplayed()
        onNodeWithTextRes(Res.string.labels_hidden_in_overview_title).performClick()
        assertEquals(true, updatedPrefs?.labelTagsHiddenInOverview)

        onNodeWithTextRes(Res.string.images_hidden_in_overview_title)
            .performScrollTo()
            .assertIsDisplayed()
        onNodeWithTextRes(Res.string.images_hidden_in_overview_title).performClick()
        assertEquals(true, updatedPrefs?.imagesHiddenInOverview)

        onNodeWithTextRes(Res.string.labels_hidden_in_overview_title)
            .performScrollTo()
            .performClick()
        assertEquals(false, updatedPrefs?.labelTagsHiddenInOverview)
    }

    @Test
    fun dateFormatSettings_selectsAndSavesDateTimeFormat() = runUiTest {
        var updatedPrefs: PreferencesUiModel? = null

        setContent {
            NotallyXTheme {
                SettingsRoute(
                    database = database,
                    initialPreferences =
                        PreferencesUiModel(
                            dateFormatOverview = DateFormat.NONE,
                            timeFormatOverview = TimeFormat.NONE,
                        ),
                    onPreferencesChanged = { updatedPrefs = it },
                    onBack = {},
                )
            }
        }

        onNodeWithTextRes(Res.string.date_format_overview).performScrollTo().performClick()
        onNodeWithTextRes(Res.string.date_format).assertIsDisplayed()

        onNodeWithTextRes(Res.string.date).performClick()
        onNodeWithTag(TestTags.DATE_FORMAT_ITEM_PREFIX + DateFormat.SHORT_ISO.name).performClick()

        onNodeWithTextRes(Res.string.time).performClick()
        onNodeWithTag(TestTags.TIME_FORMAT_ITEM_PREFIX + TimeFormat.TWENTY_FOUR_H.name)
            .performClick()

        onNodeWithTextRes(Res.string.save).performClick()

        onNodeWithTextRes(Res.string.date_format).assertDoesNotExist()
        assertEquals(DateFormat.SHORT_ISO, updatedPrefs?.dateFormatOverview)
        assertEquals(TimeFormat.TWENTY_FOUR_H, updatedPrefs?.timeFormatOverview)
    }
}
