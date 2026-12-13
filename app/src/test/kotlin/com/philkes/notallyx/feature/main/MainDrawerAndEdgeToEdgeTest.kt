package com.philkes.notallyx.feature.main

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.core.view.WindowInsetsControllerCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.Cache
import com.philkes.notallyx.core.common.extensions.putNavKey
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.editor.EditListViewModel
import com.philkes.notallyx.feature.editor.EditNoteViewModel
import com.philkes.notallyx.feature.editor.screens.EditNoteScreen
import com.philkes.notallyx.feature.editor.screens.EditNoteState
import com.philkes.notallyx.navigation.NotallyNavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MainDrawerAndEdgeToEdgeTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun mainDrawerContent_withManyLabels_settingsKeepsFullHeightAndIsScrollable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsText = context.getString(R.string.settings)
        val labels = (1..12).map { Label("Label $it", it) }
        var clickedNavKey: NotallyNavKey? = null

        composeTestRule.setContent {
            NotallyXTheme(theme = Theme.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(600.dp)) {
                    MainDrawerContent(
                        selectedNavKey = NotallyNavKey.Notes,
                        title = "NotallyX",
                        labels = labels,
                        onNavigationItemClick = { clickedNavKey = it },
                        onCloseDrawer = {},
                    )
                }
            }
        }

        val settingsNode = composeTestRule.onNodeWithText(settingsText)
        settingsNode.performScrollTo()
        val bounds = settingsNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Settings drawer item to retain full height instead of being squished, was ${bounds.height}",
            bounds.height >= 48.dp,
        )

        settingsNode.performClick()
        assertEquals(NotallyNavKey.Settings, clickedNavKey)
    }

    @Test
    fun mainActivity_disablesNavigationBarContrastEnforcement() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).putNavKey(NotallyNavKey.Notes)
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    assertFalse(
                        "Expected navigation bar contrast enforcement to be disabled for edge-to-edge note coloring",
                        activity.window.isNavigationBarContrastEnforced,
                    )
                }
                @Suppress("DEPRECATION")
                assertEquals(AndroidColor.TRANSPARENT, activity.window.navigationBarColor)
            }
        }
    }

    @Test
    fun editScreenScaffold_adaptsSystemBarIconsToNoteColorAndRestoresOnClose() {
        var showEditor by mutableStateOf(true)
        var noteBackground by mutableStateOf(Color(0xFFFFF59D)) // Bright pastel yellow

        composeTestRule.setContent {
            NotallyXTheme(theme = Theme.DARK) {
                if (showEditor) {
                    EditNoteScreen(noteState = EditNoteState(), backgroundColor = noteBackground)
                }
            }
        }

        composeTestRule.waitForIdle()
        val window = composeTestRule.activity.window
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        assertTrue(
            "Expected dark status bar icons for light-colored note in dark theme",
            controller.isAppearanceLightStatusBars,
        )
        assertTrue(
            "Expected dark navigation bar icons for light-colored note in dark theme",
            controller.isAppearanceLightNavigationBars,
        )

        // Switching to a dark note color should switch system bar icons to light
        noteBackground = Color(0xFF1A237E)
        composeTestRule.waitForIdle()
        assertFalse(controller.isAppearanceLightStatusBars)
        assertFalse(controller.isAppearanceLightNavigationBars)

        // Switching back to light note then closing editor should restore DARK theme icons (false)
        noteBackground = Color(0xFFFFF59D)
        composeTestRule.waitForIdle()
        assertTrue(controller.isAppearanceLightNavigationBars)

        showEditor = false
        composeTestRule.waitForIdle()
        assertFalse(
            "Expected status bar icons to restore to dark theme default on editor close",
            controller.isAppearanceLightStatusBars,
        )
        assertFalse(
            "Expected navigation bar icons to restore to dark theme default on editor close",
            controller.isAppearanceLightNavigationBars,
        )
    }

    @Test
    fun editNoteAndListViewModels_hydrateSynchronouslyFromPendingCacheOnFirstFrame() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val preferences = GlobalContext.get().get<NotallyXPreferences>()

        val cachedTextNote =
            BaseNote(
                id = 42L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = "#FFF59D",
                title = "Instant Note",
                pinned = true,
                timestamp = 1_700_000_000_000L,
                modifiedTimestamp = 1_700_000_000_000L,
                labels = listOf("Work"),
                body = "Loaded before frame 1",
                spans = emptyList(),
                items = emptyList(),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )
        Cache.putPending(cachedTextNote)
        val noteViewModel = EditNoteViewModel(app, preferences)
        noteViewModel.prepareForKey(NotallyNavKey.EditNote(noteId = 42L))

        val noteState = noteViewModel.uiState.value
        assertFalse(
            "Expected synchronous first-frame load with isLoading = false",
            noteState.isLoading,
        )
        assertEquals(42L, noteState.noteId)
        assertEquals("Instant Note", noteState.title)
        assertEquals("Loaded before frame 1", noteState.bodyValue.text)
        assertEquals("#FFF59D", noteState.color)
        assertEquals(listOf("Work"), noteState.labels)
        assertTrue(noteState.pinned)

        val cachedListNote =
            BaseNote(
                id = 99L,
                type = Type.LIST,
                folder = Folder.NOTES,
                color = "#C8E6C9",
                title = "Instant Checklist",
                pinned = false,
                timestamp = 1_700_000_000_000L,
                modifiedTimestamp = 1_700_000_000_000L,
                labels = listOf("Shopping"),
                body = "",
                spans = emptyList(),
                items =
                    listOf(
                        ListItem(
                            "Milk",
                            checked = false,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                            id = 1,
                        ),
                        ListItem(
                            "Bread",
                            checked = true,
                            isChild = false,
                            order = 1,
                            children = mutableListOf(),
                            id = 2,
                        ),
                    ),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )
        Cache.putPending(cachedListNote)
        val listViewModel = EditListViewModel(app, preferences)
        listViewModel.prepareForKey(NotallyNavKey.EditList(noteId = 99L))

        val listState = listViewModel.uiState.value
        assertFalse(
            "Expected synchronous first-frame list load with isLoading = false",
            listState.isLoading,
        )
        assertEquals(99L, listState.noteId)
        assertEquals("Instant Checklist", listState.title)
        assertEquals("#C8E6C9", listState.color)
        assertEquals(listOf("Shopping"), listState.labels)
        assertEquals(1, listState.items.size)
        assertEquals("Milk", listState.items.first().body)
        assertEquals(1, listState.checkedItems.size)
        assertEquals("Bread", listState.checkedItems.first().body)
    }
}
