package com.philkes.notallyx.feature.labels

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.test.fakes.FakeDatabaseDriverFactory
import com.philkes.notallyx.test.fakes.FakePathProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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

@OptIn(ExperimentalCoroutinesApi::class)
class SelectLabelsViewModelTest {

    private lateinit var pathProvider: FakePathProvider
    private lateinit var preferences: NotallyXPreferences
    private lateinit var database: NotallyDatabase
    private lateinit var dbFlow: MutableStateFlow<NotallyDatabase?>

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        pathProvider = FakePathProvider()
        NotallyXPreferences.clearInstance()
        preferences = NotallyXPreferences.createPortable(pathProvider)

        NotallyDatabase.clearInstance()
        database =
            NotallyDatabase.createDatabase(
                driverFactory = FakeDatabaseDriverFactory(pathProvider),
                inMemory = true,
            )
        dbFlow = MutableStateFlow(database)
    }

    @After
    fun tearDown() {
        database.close()
        NotallyDatabase.clearInstance()
        NotallyXPreferences.clearInstance()
        pathProvider.rootDirectory.deleteRecursively()
        Dispatchers.resetMain()
    }

    private suspend fun <T> Flow<T>.awaitFirst(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    @Test
    fun selectLabelsFlow() = runTest {
        val viewModel = SelectLabelsViewModel(preferences, dbFlow, pathProvider)

        viewModel.onAction(SelectLabelsAction.Init(listOf("Personal")))
        val initState = viewModel.uiState.awaitFirst { it.selectedLabels.contains("Personal") }
        assertThat(initState.selectedLabels).containsExactly("Personal")

        viewModel.onAction(SelectLabelsAction.ToggleLabel("Work", true))
        val toggledOnState = viewModel.uiState.awaitFirst { it.selectedLabels.contains("Work") }
        assertThat(toggledOnState.selectedLabels).containsExactlyInAnyOrder("Personal", "Work")

        viewModel.onAction(SelectLabelsAction.ToggleLabel("Personal", false))
        val toggledOffState =
            viewModel.uiState.awaitFirst { !it.selectedLabels.contains("Personal") }
        assertThat(toggledOffState.selectedLabels).containsExactly("Work")

        viewModel.onAction(SelectLabelsAction.RequestAddLabel)
        val addDialogState =
            viewModel.uiState.awaitFirst { it.activeDialog == LabelDialogState.Add }
        assertThat(addDialogState.activeDialog).isEqualTo(LabelDialogState.Add)

        viewModel.onAction(SelectLabelsAction.ConfirmAddLabel("Urgent"))
        val afterAddState =
            viewModel.uiState.awaitFirst {
                it.activeDialog == null &&
                    it.selectedLabels.contains("Urgent") &&
                    it.labels.any { label -> label.value == "Urgent" }
            }
        assertThat(afterAddState.activeDialog).isNull()
        assertThat(database.getLabelDao().exists("Urgent")).isTrue()
        assertThat(afterAddState.selectedLabels).contains("Urgent")

        viewModel.onAction(SelectLabelsAction.BackClicked)
        val effect = viewModel.sideEffects.awaitFirst { true }
        assertThat(effect).isInstanceOf(SelectLabelsSideEffect.FinishWithResult::class.java)
        assertThat((effect as SelectLabelsSideEffect.FinishWithResult).selectedLabels)
            .containsExactlyInAnyOrder("Work", "Urgent")
    }
}
