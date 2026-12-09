package com.philkes.notallyx.feature.labels

import com.philkes.notallyx.R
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
class LabelsViewModelTest {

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
    fun addAndEditAndToggleAndReorderLabels() = runTest {
        val viewModel = LabelsViewModel(preferences, dbFlow, pathProvider)

        viewModel.onAction(LabelsAction.RequestAddLabel)
        val addDialogState =
            viewModel.uiState.awaitFirst { it.activeDialog == LabelDialogState.Add }
        assertThat(addDialogState.activeDialog).isEqualTo(LabelDialogState.Add)

        viewModel.onAction(LabelsAction.ConfirmAddLabel("Personal"))
        val afterAddState =
            viewModel.uiState.awaitFirst {
                it.activeDialog == null && it.labels.any { label -> label.value == "Personal" }
            }
        assertThat(afterAddState.activeDialog).isNull()
        assertThat(database.getLabelDao().exists("Personal")).isTrue()

        // Duplicate label triggers toast side effect
        viewModel.onAction(LabelsAction.ConfirmAddLabel("Personal"))
        val toastEffect = viewModel.sideEffects.awaitFirst { true }
        assertThat(toastEffect).isInstanceOf(LabelsSideEffect.ShowToast::class.java)
        assertThat((toastEffect as LabelsSideEffect.ShowToast).messageRes)
            .isEqualTo(R.string.label_exists)

        // Edit label
        viewModel.onAction(LabelsAction.RequestEditLabel(LabelData("Personal", true, 0)))
        val editDialogState =
            viewModel.uiState.awaitFirst { it.activeDialog == LabelDialogState.Edit("Personal") }
        assertThat(editDialogState.activeDialog).isEqualTo(LabelDialogState.Edit("Personal"))

        viewModel.onAction(LabelsAction.ConfirmEditLabel("Personal", "Work"))
        val afterEditState =
            viewModel.uiState.awaitFirst {
                it.activeDialog == null &&
                    it.labels.any { label -> label.value == "Work" } &&
                    it.labels.none { label -> label.value == "Personal" }
            }
        assertThat(afterEditState.activeDialog).isNull()
        assertThat(database.getLabelDao().exists("Work")).isTrue()
        assertThat(database.getLabelDao().exists("Personal")).isFalse()

        // Toggle visibility
        viewModel.onAction(LabelsAction.ToggleVisibility(LabelData("Work", true, 0)))
        val hiddenAfterToggle = preferences.labelsHidden.flow.awaitFirst { it.contains("Work") }
        assertThat(hiddenAfterToggle).contains("Work")

        // Click label
        viewModel.onAction(LabelsAction.LabelClicked(LabelData("Work", false, 0)))
        val navEffect = viewModel.sideEffects.awaitFirst { true }
        assertThat(navEffect).isInstanceOf(LabelsSideEffect.NavigateToLabel::class.java)
        assertThat((navEffect as LabelsSideEffect.NavigateToLabel).label).isEqualTo("Work")

        // Reorder
        viewModel.onAction(
            LabelsAction.ReorderLabels(
                listOf(
                    LabelData("Work", false, 0),
                    LabelData("Other", true, 1),
                )
            )
        )

        // Delete label
        viewModel.onAction(LabelsAction.ConfirmDeleteLabel("Work"))
        viewModel.uiState.awaitFirst {
            it.activeDialog == null && it.labels.none { label -> label.value == "Work" }
        }
        val hiddenAfterDelete = preferences.labelsHidden.flow.awaitFirst { !it.contains("Work") }
        assertThat(database.getLabelDao().exists("Work")).isFalse()
        assertThat(hiddenAfterDelete).doesNotContain("Work")
    }
}
