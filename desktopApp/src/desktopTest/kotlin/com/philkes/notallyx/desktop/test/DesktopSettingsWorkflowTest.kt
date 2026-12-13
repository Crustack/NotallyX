package com.philkes.notallyx.desktop.test

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import com.philkes.notallyx.Res
import com.philkes.notallyx.ascending
import com.philkes.notallyx.back
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.NotesSort
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.preference.SortDirection
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.dark
import com.philkes.notallyx.data.model.extensions.formatDate
import com.philkes.notallyx.date
import com.philkes.notallyx.date_format_overview
import com.philkes.notallyx.descending
import com.philkes.notallyx.feature.settings.SettingsCategory
import com.philkes.notallyx.grid
import com.philkes.notallyx.max_items_to_display
import com.philkes.notallyx.max_lines_to_display
import com.philkes.notallyx.save
import com.philkes.notallyx.settings
import com.philkes.notallyx.super_dark
import com.philkes.notallyx.text_size_overview
import com.philkes.notallyx.time
import com.philkes.notallyx.title
import java.util.Date
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopSettingsWorkflowTest : DesktopComposeUiTestBase() {

    private fun ComposeUiTest.setSettingsSlider(titleRes: StringResource, targetValue: Float) {
        val title = runBlocking { getString(titleRes) }
        onNode(
                hasAnyDescendant(hasTestTag("${TestTags.THUMB}_$title")) and
                    SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress),
                useUnmergedTree = true,
            )
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(targetValue) }
    }

    @Test
    fun themeAndNotesView_viaSettingsUi_updateDisplayAndPersistAfterRestart() {
        insertNote(title = "Card One", body = "First note")
        insertNote(title = "Card Two", body = "Second note")

        runDesktopAppTest {
            waitForText("Card One")
            waitForText("Card Two")

            // Default view is LIST: cards stack vertically at same left edge
            val listBounds1 =
                onNodeWithText("Card One", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val listBounds2 =
                onNodeWithText("Card Two", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(listBounds1.left, listBounds2.left, 4f)

            // Open Settings via drawer
            openDrawerAndNavigate(Res.string.settings)
            onNodeWithTag(TestTags.NAV_SETTINGS).assertIsDisplayed()
            onNodeWithTag(TestTags.SETTINGS_LIST).assertIsDisplayed()

            // Toggle Notes View from LIST -> GRID via inline desktop SegmentedButton
            val gridText = runBlocking { getString(Res.string.grid) }
            onNode(hasAnyAncestor(hasTestTag(TestTags.SETTINGS_NOTES_VIEW)) and hasText(gridText))
                .performScrollTo()
                .performClick()
            assertEquals(NotesView.GRID, preferencesStore.preferences.value.notesView)
            onNodeWithTextRes(Res.string.grid).assertIsDisplayed()

            // Change Theme to Dark, then Super Dark via inline desktop Dropdown
            onNodeWithTag(TestTags.SETTINGS_THEME).performScrollTo().performClick()
            onNodeWithTextRes(Res.string.dark).performClick()
            assertEquals(Theme.DARK, preferencesStore.preferences.value.theme)

            onNodeWithTag(TestTags.SETTINGS_THEME).performScrollTo().performClick()
            onNodeWithTextRes(Res.string.super_dark).performClick()
            assertEquals(Theme.SUPER_DARK, preferencesStore.preferences.value.theme)

            // Return to Notes and verify GRID layout places cards side-by-side
            onNodeWithContentDescriptionRes(Res.string.back).performClick()
            onNodeWithTag(TestTags.NAV_NOTES).assertIsDisplayed()
            val gridBounds1 =
                onNodeWithText("Card One", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val gridBounds2 =
                onNodeWithText("Card Two", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(gridBounds1.top, gridBounds2.top, 10f)
            assertTrue(
                "Expected side-by-side grid columns",
                kotlin.math.abs(gridBounds1.left - gridBounds2.left) > 100f,
            )
        }

        // Cold restart and verify Theme + Grid view persist
        restartDesktopApp()

        runDesktopAppTest {
            assertEquals(Theme.SUPER_DARK, preferencesStore.preferences.value.theme)
            assertEquals(NotesView.GRID, preferencesStore.preferences.value.notesView)

            waitForText("Card One")
            waitForText("Card Two")
            val restoredBounds1 =
                onNodeWithText("Card One", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val restoredBounds2 =
                onNodeWithText("Card Two", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(restoredBounds1.top, restoredBounds2.top, 10f)
            assertTrue(kotlin.math.abs(restoredBounds1.left - restoredBounds2.left) > 100f)
        }
    }

    @Test
    fun notesSort_viaSettingsUi_ordersCardsAndPersistsAfterRestart() {
        insertNote(title = "Zebra", body = "Zebra body")
        insertNote(title = "Apple", body = "Apple body")
        insertNote(title = "Mango", body = "Mango body")

        runDesktopAppTest {
            waitForText("Zebra")

            // Set Title Ascending in Settings UI (Behaviour category)
            openDrawerAndNavigate(Res.string.settings)
            onNodeWithTag("SettingsCategory_${SettingsCategory.BEHAVIOR.name}").performClick()
            onNodeWithTag(TestTags.SETTINGS_SORTING).performScrollTo().performClick()
            onNodeWithTextRes(Res.string.title).performClick()
            onNodeWithTextRes(Res.string.ascending).performClick()
            onNodeWithTextRes(Res.string.save).performClick()

            assertEquals(
                NotesSort(NotesSortBy.TITLE, SortDirection.ASC),
                preferencesStore.preferences.value.notesSort,
            )

            onNodeWithContentDescriptionRes(Res.string.back).performClick()
            assertNoteCardsOrdered("Apple", "Mango", "Zebra")

            // Set Title Descending in Settings UI (Behaviour category)
            openDrawerAndNavigate(Res.string.settings)
            onNodeWithTag("SettingsCategory_${SettingsCategory.BEHAVIOR.name}").performClick()
            onNodeWithTag(TestTags.SETTINGS_SORTING).performScrollTo().performClick()
            onNodeWithTextRes(Res.string.title).performClick()
            onNodeWithTextRes(Res.string.descending).performClick()
            onNodeWithTextRes(Res.string.save).performClick()

            onNodeWithContentDescriptionRes(Res.string.back).performClick()
            assertNoteCardsOrdered("Zebra", "Mango", "Apple")
        }

        restartDesktopApp()

        runDesktopAppTest {
            assertEquals(
                NotesSort(NotesSortBy.TITLE, SortDirection.DESC),
                preferencesStore.preferences.value.notesSort,
            )
            assertNoteCardsOrdered("Zebra", "Mango", "Apple")
        }
    }

    @Test
    fun maxItemsAndMaxLines_viaSettingsUi_updateOverviewAndPersistAfterRestart() {
        val multilineBody = "First Line\nSecond Line\nThird Line\nFourth Line"
        insertChecklistNote(
            title = "Checklist Tasks",
            itemBodies = listOf("Task 1", "Task 2", "Task 3", "Task 4", "Task 5"),
        )
        insertNote(title = "Multiline Note", body = multilineBody)

        runDesktopAppTest {
            waitForText("Checklist Tasks")
            waitForText("Multiline Note")

            // Default maxItems is 4; default maxLines is 8
            onNodeWithText("Task 1", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("Task 4", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("Task 5", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText(multilineBody, useUnmergedTree = true).assertIsDisplayed()

            // Set maxItems = 2 and maxLines = 0 strictly via Settings UI sliders (Content Density)
            openDrawerAndNavigate(Res.string.settings)
            onNodeWithTag("SettingsCategory_${SettingsCategory.CONTENT_DENSITY.name}")
                .performClick()
            setSettingsSlider(Res.string.max_items_to_display, 2f)
            setSettingsSlider(Res.string.max_lines_to_display, 0f)

            assertEquals(2, preferencesStore.preferences.value.maxItems)
            assertEquals(0, preferencesStore.preferences.value.maxLines)

            // Return to Notes and verify live display updates
            onNodeWithContentDescriptionRes(Res.string.back).performClick()
            onNodeWithText("Task 1", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("Task 2", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("Task 3", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Multiline Note", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText(multilineBody, useUnmergedTree = true).assertDoesNotExist()
        }

        // Cold restart and verify both settings and visual truncation persist
        restartDesktopApp()

        runDesktopAppTest {
            assertEquals(2, preferencesStore.preferences.value.maxItems)
            assertEquals(0, preferencesStore.preferences.value.maxLines)

            waitForText("Checklist Tasks")
            onNodeWithText("Task 1", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("Task 2", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("Task 3", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Multiline Note", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText(multilineBody, useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test
    fun textSizeOverview_viaSettingsUi_updatesNoteCardFontSizeAndPersistsAfterRestart() {
        insertNote(title = "Scalable Title Note", body = "Body Text")

        runDesktopAppTest {
            waitForText("Scalable Title Note")

            val initialLayouts = mutableListOf<TextLayoutResult>()
            onNodeWithText("Scalable Title Note", useUnmergedTree = true).performSemanticsAction(
                SemanticsActions.GetTextLayoutResult
            ) {
                it(initialLayouts)
            }
            assertEquals(1, initialLayouts.size)
            val initialFontSize = initialLayouts.first().layoutInput.style.fontSize
            assertEquals(16.sp, initialFontSize)

            // Adjust textSizeOverview slider in Settings UI to 24f
            openDrawerAndNavigate(Res.string.settings)
            setSettingsSlider(Res.string.text_size_overview, 24f)
            assertEquals(24f, preferencesStore.preferences.value.textSizeOverview)

            // Return to Notes and verify updated font size via GetTextLayoutResult
            onNodeWithContentDescriptionRes(Res.string.back).performClick()
            waitForText("Scalable Title Note")

            val updatedLayouts = mutableListOf<TextLayoutResult>()
            onNodeWithText("Scalable Title Note", useUnmergedTree = true).performSemanticsAction(
                SemanticsActions.GetTextLayoutResult
            ) {
                it(updatedLayouts)
            }
            assertEquals(1, updatedLayouts.size)
            val updatedFontSize = updatedLayouts.first().layoutInput.style.fontSize
            assertEquals(24.sp, updatedFontSize)
            assertTrue(updatedFontSize.value > initialFontSize.value)
        }

        // Cold restart and verify font size persists
        restartDesktopApp()

        runDesktopAppTest {
            assertEquals(24f, preferencesStore.preferences.value.textSizeOverview)
            waitForText("Scalable Title Note")

            val restoredLayouts = mutableListOf<TextLayoutResult>()
            onNodeWithText("Scalable Title Note", useUnmergedTree = true).performSemanticsAction(
                SemanticsActions.GetTextLayoutResult
            ) {
                it(restoredLayouts)
            }
            assertEquals(1, restoredLayouts.size)
            assertEquals(24.sp, restoredLayouts.first().layoutInput.style.fontSize)
        }
    }

    @Test
    fun dateTimeFormat_viaSettingsUi_updatesNoteCardAndPersistsAfterRestart() {
        val noteId = insertNote(title = "Dated Note", body = "Timestamp check")
        val noteTimestamp = runBlocking { noteDao.get(noteId)!!.timestamp }
        val expectedFormatted =
            Date(noteTimestamp).formatDate(DateFormat.SHORT_ISO, TimeFormat.TWENTY_FOUR_H)

        runDesktopAppTest {
            waitForText("Dated Note")

            // Change DateFormat to SHORT_ISO and TimeFormat to TWENTY_FOUR_H in Settings UI
            openDrawerAndNavigate(Res.string.settings)
            onNodeWithTextRes(Res.string.date_format_overview).performScrollTo().performClick()

            onNodeWithTextRes(Res.string.date).performClick()
            onNodeWithTag(TestTags.DATE_FORMAT_ITEM_PREFIX + DateFormat.SHORT_ISO.name)
                .performClick()

            onNodeWithTextRes(Res.string.time).performClick()
            onNodeWithTag(TestTags.TIME_FORMAT_ITEM_PREFIX + TimeFormat.TWENTY_FOUR_H.name)
                .performClick()

            onNodeWithTextRes(Res.string.save).performClick()

            assertEquals(
                DateFormat.SHORT_ISO,
                preferencesStore.preferences.value.dateFormatOverview,
            )
            assertEquals(
                TimeFormat.TWENTY_FOUR_H,
                preferencesStore.preferences.value.timeFormatOverview,
            )

            // Return to Notes and assert formatted date+time renders on card
            onNodeWithContentDescriptionRes(Res.string.back).performClick()
            waitForText("Dated Note")
            onNodeWithText(expectedFormatted, substring = true, useUnmergedTree = true)
                .assertIsDisplayed()
        }

        restartDesktopApp()

        runDesktopAppTest {
            assertEquals(
                DateFormat.SHORT_ISO,
                preferencesStore.preferences.value.dateFormatOverview,
            )
            assertEquals(
                TimeFormat.TWENTY_FOUR_H,
                preferencesStore.preferences.value.timeFormatOverview,
            )
            waitForText("Dated Note")
            onNodeWithText(expectedFormatted, substring = true, useUnmergedTree = true)
                .assertIsDisplayed()
        }
    }
}
