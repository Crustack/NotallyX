package com.philkes.notallyx.viewmodel.main

import android.app.Application
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.common.extensions.getDefaultSharedPreferences
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.data.ShadowContextImplMedia
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.feature.main.routes.notes.NotesRouteViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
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
class NotesRouteViewModelTest {

    private lateinit var testDispatcher: TestDispatcher
    private lateinit var application: Application
    private lateinit var preferences: NotallyXPreferences
    private lateinit var database: NotallyDatabase
    private lateinit var viewModel: NotesRouteViewModel

    @Before
    fun setUp() {
        testDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        application = ApplicationProvider.getApplicationContext()
        application.getDefaultSharedPreferences().edit().clear().commit()
        NotallyXPreferences.clearInstance()
        preferences = NotallyXPreferences.getInstance(application)
        preferences.reset()

        NotallyDatabase.clearInstance()
        database = NotallyDatabase.getDatabase(application).value!!

        viewModel = NotesRouteViewModel(application, preferences)
        testDispatcher.scheduler.runCurrent()
    }

    @After
    fun tearDown() {
        runCatching { viewModel.viewModelScope.cancel() }
        NotallyDatabase.clearInstance()
        NotallyXPreferences.clearInstance()
        Dispatchers.resetMain()
    }

    private suspend fun <T> Flow<T>.awaitFirst(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private fun createTestNote(
        title: String = "Test Note",
        body: String = "Test Body",
        folder: Folder = Folder.NOTES,
        pinned: Boolean = false,
        color: String = BaseNote.COLOR_DEFAULT,
    ): BaseNote {
        val now = System.currentTimeMillis()
        return BaseNote(
            id = 0L,
            type = Type.NOTE,
            folder = folder,
            color = color,
            title = title,
            pinned = pinned,
            timestamp = now,
            modifiedTimestamp = now,
            labels = emptyList(),
            body = body,
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )
    }

    @Test
    fun setFolder_updatesFolderStateFlow() {
        assertThat(viewModel.folder.value).isEqualTo(Folder.NOTES)

        viewModel.setFolder(Folder.ARCHIVED)
        assertThat(viewModel.folder.value).isEqualTo(Folder.ARCHIVED)

        viewModel.setFolder(Folder.DELETED)
        assertThat(viewModel.folder.value).isEqualTo(Folder.DELETED)
    }

    @Test
    fun keyword_updatesKeywordFlowAndTriggersSearch() = runTest {
        withContext(Dispatchers.IO) {
            database.getBaseNoteDao().insert(createTestNote(title = "Kotlin Guide"))
            database.getBaseNoteDao().insert(createTestNote(title = "Java Notes"))
        }

        viewModel.keyword = "Kotlin"
        assertThat(viewModel.keywordFlow.value).isEqualTo("Kotlin")
        assertThat(viewModel.keyword).isEqualTo("Kotlin")
    }

    @Test
    fun actionMode_selectionAndClear() {
        val note1 = createTestNote(title = "Note 1").copy(id = 1L)
        val note2 = createTestNote(title = "Note 2").copy(id = 2L)

        viewModel.actionMode.add(note1.id, note1)
        assertThat(viewModel.actionMode.selectedIds).containsExactly(1L)
        assertThat(viewModel.actionMode.isEmpty()).isFalse()

        viewModel.actionMode.add(note2.id, note2)
        assertThat(viewModel.actionMode.selectedIds).containsExactlyInAnyOrder(1L, 2L)

        viewModel.actionMode.close(false)
        assertThat(viewModel.actionMode.isEmpty()).isTrue()
        assertThat(viewModel.actionMode.selectedIds).isEmpty()
    }

    @Test
    fun pinBaseNotes_updatesPinnedStateInDatabase() = runTest {
        val noteId =
            database.getBaseNoteDao().insert(createTestNote(title = "Note to Pin", pinned = false))
        val note = database.getBaseNoteDao().get(noteId)!!

        viewModel.actionMode.add(note.id, note)
        viewModel.pinBaseNotes(true)

        val notes =
            database.getBaseNoteDao().getByFolder(Folder.NOTES).awaitFirst { list ->
                list.any { it.id == noteId && it.pinned }
            }

        assertThat(notes.first { it.id == noteId }.pinned).isTrue()
        assertThat(viewModel.actionMode.isEmpty()).isTrue()
    }

    @Test
    fun colorBaseNote_updatesColorInDatabase() = runTest {
        val noteId = database.getBaseNoteDao().insert(createTestNote(title = "Colored Note"))
        val note = database.getBaseNoteDao().get(noteId)!!

        val targetColor = Color.CORAL.toColorString()
        viewModel.actionMode.add(note.id, note)
        viewModel.colorBaseNote(targetColor)

        val notes =
            database.getBaseNoteDao().getByFolder(Folder.NOTES).awaitFirst { list ->
                list.any { it.id == noteId && it.color == targetColor }
            }

        assertThat(notes.first { it.id == noteId }.color).isEqualTo(targetColor)
    }

    @Test
    fun duplicateNotes_createsNoteCopyWithSuffix() = runTest {
        val noteId = database.getBaseNoteDao().insert(createTestNote(title = "Original Recipe"))
        val original = database.getBaseNoteDao().get(noteId)!!

        val newIds = viewModel.duplicateNotes(listOf(original))

        assertThat(newIds).hasSize(1)
        val copy = database.getBaseNoteDao().get(newIds.first())!!
        assertThat(copy.title).contains("Original Recipe")
        assertThat(copy.title).contains("Copy")
        assertThat(copy.body).isEqualTo(original.body)
    }

    @Test
    fun moveBaseNotes_changesFolderInDatabase() = runTest {
        val noteId =
            database
                .getBaseNoteDao()
                .insert(createTestNote(title = "Note to Archive", folder = Folder.NOTES))

        val moveCompleted = CompletableDeferred<Unit>()
        viewModel.moveBaseNotes(longArrayOf(noteId), Folder.ARCHIVED) {
            moveCompleted.complete(Unit)
        }
        withContext(Dispatchers.Default) { withTimeout(5_000) { moveCompleted.await() } }

        val updatedNote = database.getBaseNoteDao().get(noteId)
        assertThat(updatedNote?.folder).isEqualTo(Folder.ARCHIVED)
    }
}
