package com.philkes.notallyx.feature.main.routes.search

import android.app.Application
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.common.extensions.getDefaultSharedPreferences
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.test.CommonComposeUiTestBase
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class AndroidSearchRouteTest : CommonComposeUiTestBase() {

    private lateinit var application: Application
    private lateinit var preferences: NotallyXPreferences

    @Before
    fun setUpPreferences() {
        application = ApplicationProvider.getApplicationContext()
        application.getDefaultSharedPreferences().edit().clear().commit()
        NotallyXPreferences.clearInstance()
        preferences = NotallyXPreferences.getInstance(application)
        preferences.reset()
    }

    @After
    fun tearDownPreferences() {
        NotallyXPreferences.clearInstance()
    }

    @Test
    fun searchRoute_autoFocusesCompactSearchInputOnLaunch() = runUiTest {
        val viewModel = SearchViewModel(application, preferences)

        setContent {
            NotallyXTheme {
                SearchRoute(
                    initialFolder = Folder.NOTES,
                    initialLabel = null,
                    displayConfig = NoteCardDisplayConfig(),
                    onNoteClick = { _, _ -> },
                    onNoteLongClick = { _, _, _ -> },
                    onReminderClick = {},
                    searchViewModel = viewModel,
                )
            }
        }

        onNodeWithTag(TestTags.SEARCH_INPUT).assertIsDisplayed()
        onNodeWithTag(TestTags.SEARCH_INPUT).assertIsFocused()
        val height = onNodeWithTag(TestTags.SEARCH_INPUT).getUnclippedBoundsInRoot().height
        assertTrue("Expected compact search bar height <= 44.dp, was $height", height <= 44.dp)
    }
}
