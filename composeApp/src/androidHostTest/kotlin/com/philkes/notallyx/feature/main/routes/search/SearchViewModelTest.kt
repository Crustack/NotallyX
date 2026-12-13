package com.philkes.notallyx.feature.main.routes.search

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.common.extensions.getDefaultSharedPreferences
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.ui.components.SampleNotes
import com.philkes.notallyx.data.ShadowContextImplMedia
import com.philkes.notallyx.data.model.Folder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35], shadows = [ShadowContextImplMedia::class])
class SearchViewModelTest {

    private lateinit var application: Application
    private lateinit var preferences: NotallyXPreferences

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        application = ApplicationProvider.getApplicationContext()
        application.getDefaultSharedPreferences().edit().clear().commit()
        NotallyXPreferences.clearInstance()
        preferences = NotallyXPreferences.getInstance(application)
        preferences.reset()
    }

    @After
    fun tearDown() {
        NotallyXPreferences.clearInstance()
        Dispatchers.resetMain()
    }

    private suspend fun <T> Flow<T>.awaitFirst(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    @Test
    fun testSearchActionsAndSideEffects() = runTest {
        val viewModel = SearchViewModel(application, preferences)

        viewModel.onAction(SearchAction.Init(Folder.ARCHIVED, "Work"))
        val initState =
            viewModel.uiState.awaitFirst {
                it.selectedFolder == Folder.ARCHIVED && it.currentLabel == "Work"
            }
        assertThat(initState.selectedFolder).isEqualTo(Folder.ARCHIVED)
        assertThat(initState.currentLabel).isEqualTo("Work")

        viewModel.onAction(SearchAction.KeywordChanged("shopping"))
        val keywordState = viewModel.uiState.awaitFirst { it.searchKeyword == "shopping" }
        assertThat(keywordState.searchKeyword).isEqualTo("shopping")

        viewModel.onAction(SearchAction.FolderSelected(Folder.DELETED))
        val folderState = viewModel.uiState.awaitFirst { it.selectedFolder == Folder.DELETED }
        assertThat(folderState.selectedFolder).isEqualTo(Folder.DELETED)

        val note = SampleNotes.LOREM_IPSUM_NOTE

        viewModel.onAction(SearchAction.NoteClicked(note, 0))
        val openEffect = viewModel.sideEffects.awaitFirst { true }
        assertThat(openEffect).isEqualTo(SearchSideEffect.OpenNote(note, 0))

        viewModel.onAction(SearchAction.ReminderClicked(note))
        val reminderEffect = viewModel.sideEffects.awaitFirst { true }
        assertThat(reminderEffect).isEqualTo(SearchSideEffect.OpenReminder(note))
    }
}
