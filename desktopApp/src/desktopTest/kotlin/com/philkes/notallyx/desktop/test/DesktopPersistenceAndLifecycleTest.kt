package com.philkes.notallyx.desktop.test

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import com.philkes.notallyx.Res
import com.philkes.notallyx.ascending
import com.philkes.notallyx.back
import com.philkes.notallyx.bold
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.NotesSort
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.preference.SortDirection
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.desktop.DesktopAppLifecycle
import com.philkes.notallyx.desktop.DesktopPreferencesStore
import com.philkes.notallyx.edit
import com.philkes.notallyx.feature.settings.SettingsCategory
import com.philkes.notallyx.grid
import com.philkes.notallyx.labels
import com.philkes.notallyx.make_list
import com.philkes.notallyx.pin
import com.philkes.notallyx.save
import com.philkes.notallyx.settings
import com.philkes.notallyx.super_dark
import com.philkes.notallyx.take_note
import com.philkes.notallyx.title
import com.philkes.notallyx.unpin
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koin.core.context.GlobalContext

@OptIn(ExperimentalTestApi::class)
class DesktopPersistenceAndLifecycleTest : DesktopComposeUiTestBase() {

    @Test
    fun fileBackedLifecycle_shutdownCheckpointsWalAndReopenRestoresFullState() {
        // Session 1: Create note with formatting + color + pin, checklist, label, and settings via
        // UI
        runDesktopAppTest {
            // 1. Create formatted pinned Coral text note
            onNodeWithContentDescriptionRes(Res.string.take_note).performClick()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("ZZZ Durable Rich Note")
            val bodyNode = onNodeWithTag(TestTags.NOTE_BODY_INPUT)
            bodyNode.performTextInput("BoldText Plain")

            if (
                onAllNodesWithTag(TestTags.EDITOR_TOP_FORMATTING_BAR)
                    .fetchSemanticsNodes()
                    .isEmpty()
            ) {
                onNodeWithContentDescriptionRes(Res.string.edit).performClick()
            }
            bodyNode.performTextInputSelection(TextRange(0, 8))
            onNodeWithContentDescriptionRes(Res.string.bold).performClick()

            onNodeWithContentDescriptionRes(Res.string.pin).performClick()
            onNodeWithTag(TestTags.COLOR_PICKER_BUTTON).performClick()
            onNodeWithContentDescription(Color.CORAL.toColorString()).performClick()
            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking {
                    noteDao.getByFolder(Folder.NOTES).first().any {
                        it.title == "ZZZ Durable Rich Note"
                    }
                }
            }

            // 2. Create checklist with 1 checked and 1 unchecked item
            onNodeWithContentDescriptionRes(Res.string.make_list).performClick()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).performTextInput("AAA Durable Checklist")
            onNodeWithTag(TestTags.CHECKLIST_ADD_BUTTON).performClick()
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[0].performTextInput("Done Item")
            onNodeWithTag(TestTags.CHECKLIST_ADD_BUTTON).performClick()
            onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)[1].performTextInput("Pending Item")
            onNode(
                    hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and
                        hasContentDescription("Done Item")
                )
                .performClick()
            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()

            waitUntil(timeoutMillis = 5_000) {
                runBlocking { noteDao.getByFolder(Folder.NOTES).first().size == 2 }
            }

            // 3. Create label via Labels route
            openDrawerAndNavigate(Res.string.labels)
            onNodeWithTag(TestTags.ADD_LABEL_INPUT).performTextInput("DurableLabel")
            onNodeWithTag(TestTags.ADD_LABEL_BUTTON).performClick()
            waitUntil(timeoutMillis = 5_000) { runBlocking { labelDao.exists("DurableLabel") } }
            onNodeWithContentDescriptionRes(Res.string.back).performClick()

            // 4. Update Theme, Notes View, and Notes Sort via Settings route
            openDrawerAndNavigate(Res.string.settings)
            val gridText = runBlocking {
                org.jetbrains.compose.resources.getString(Res.string.grid)
            }
            onNode(hasAnyAncestor(hasTestTag(TestTags.SETTINGS_NOTES_VIEW)) and hasText(gridText))
                .performScrollTo()
                .performClick()
            onNodeWithTag(TestTags.SETTINGS_THEME).performScrollTo().performClick()
            onNodeWithTextRes(Res.string.super_dark).performClick()
            onNodeWithTag("SettingsCategory_${SettingsCategory.BEHAVIOR.name}").performClick()
            onNodeWithTag(TestTags.SETTINGS_SORTING).performScrollTo().performClick()
            onNodeWithTextRes(Res.string.title).performClick()
            onNodeWithTextRes(Res.string.ascending).performClick()
            onNodeWithTextRes(Res.string.save).performClick()
            onNodeWithContentDescriptionRes(Res.string.back).performClick()
        }

        // Shutdown via DesktopAppLifecycle (checkpoints WAL, closes DB, clears singleton, stops
        // Koin)
        DesktopAppLifecycle.shutdown(database, closeDatabase = true)

        val dbFile = pathProvider.getDatabaseFile(NotallyDatabase.DATABASE_NAME)
        assertTrue(
            "Expected SQLite database file on disk at ${dbFile.absolutePath}",
            dbFile.exists(),
        )
        assertTrue("Expected non-empty SQLite database file", dbFile.length() > 0L)

        val walFile = File("${dbFile.absolutePath}-wal")
        assertTrue(
            "Expected WAL file truncated or removed after shutdown checkpoint",
            !walFile.exists() || walFile.length() == 0L,
        )

        val prefsFile =
            File(
                pathProvider.getPreferencesDirectory(),
                DesktopPreferencesStore.PREFERENCES_FILE_NAME,
            )
        assertTrue(
            "Expected preferences JSON file on disk at ${prefsFile.absolutePath}",
            prefsFile.exists() && prefsFile.length() > 0L,
        )
        assertNull(
            "Expected NotallyDatabase singleton cleared after shutdown",
            NotallyDatabase.instance.value,
        )
        assertNull("Expected Koin stopped after shutdown", GlobalContext.getOrNull())

        // Reopen fresh session against same tempDir
        openDesktopSession()

        // Session 2: Verify full UI and DB restoration
        runDesktopAppTest {
            assertEquals(Theme.SUPER_DARK, preferencesStore.preferences.value.theme)
            assertEquals(NotesView.GRID, preferencesStore.preferences.value.notesView)
            assertEquals(
                NotesSort(NotesSortBy.TITLE, SortDirection.ASC),
                preferencesStore.preferences.value.notesSort,
            )

            // Pinned note renders strictly first ahead of "AAA..."
            assertNoteCardsOrdered("ZZZ Durable Rich Note", "AAA Durable Checklist")

            // Open formatted note and verify rendered Bold span + pin + DB state
            onNodeWithText("ZZZ Durable Rich Note", useUnmergedTree = true).performClick()
            onNodeWithTag(TestTags.NOTE_TITLE_INPUT).assertTextContains("ZZZ Durable Rich Note")
            onNodeWithTag(TestTags.NOTE_BODY_INPUT).assertTextContains("BoldText Plain")
            onNodeWithContentDescriptionRes(Res.string.unpin).assertIsDisplayed()

            val restoredEditable =
                onNodeWithTag(TestTags.NOTE_BODY_INPUT)
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.EditableText]
            assertTrue(
                "Expected Bold span on 0..8 after restart",
                restoredEditable.spanStyles.any {
                    it.start == 0 && it.end == 8 && it.item.fontWeight == FontWeight.Bold
                },
            )

            // Open checklist and verify checkbox states
            onNodeWithText("AAA Durable Checklist", useUnmergedTree = true).performClick()
            onNode(
                    hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and
                        hasContentDescription("Done Item")
                )
                .assertIsOn()
            onNode(
                    hasTestTag(TestTags.CHECKLIST_ITEM_CHECKBOX) and
                        hasContentDescription("Pending Item")
                )
                .assertIsOff()

            // Verify label restored in Labels screen
            openDrawerAndNavigate(Res.string.labels)
            onNode(hasTestTag(TestTags.LABEL_ITEM) and hasText("DurableLabel")).assertIsDisplayed()

            // Verify DB rows directly
            runBlocking {
                val notes = noteDao.getByFolder(Folder.NOTES).first()
                assertEquals(2, notes.size)
                val rich = notes.first { it.title == "ZZZ Durable Rich Note" }
                assertTrue(rich.pinned)
                assertEquals(Color.CORAL.toColorString(), rich.color)
                assertTrue(rich.spans.any { it.start == 0 && it.end == 8 && it.bold })

                val checklist = notes.first { it.title == "AAA Durable Checklist" }
                assertEquals(Type.LIST, checklist.type)
                assertEquals(true, checklist.items.first { it.body == "Done Item" }.checked)
                assertEquals(false, checklist.items.first { it.body == "Pending Item" }.checked)

                assertTrue(labelDao.exists("DurableLabel"))
            }
        }
    }
}
