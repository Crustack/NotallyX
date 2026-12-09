package com.philkes.notallyx.feature.labels

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.edit
import com.philkes.notallyx.edit_label
import com.philkes.notallyx.save
import com.philkes.notallyx.test.CommonComposeUiTestBase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class LabelsRouteCommonTest : CommonComposeUiTestBase() {

    @Test
    fun emptyLabels_displaysEmptyState() = runUiTest {
        setContent {
            NotallyXTheme {
                LabelsRoute(
                    labelDao = labelDao,
                    onBack = {},
                )
            }
        }

        onNodeWithTag(TestTags.NAV_LABELS).assertIsDisplayed()
        onAllNodesWithTag(TestTags.LABEL_ITEM).assertCountEquals(0)
    }

    @Test
    fun addLabel_persistsToDatabase() = runUiTest {
        setContent {
            NotallyXTheme {
                LabelsRoute(
                    labelDao = labelDao,
                    onBack = {},
                )
            }
        }

        onNodeWithTag(TestTags.ADD_LABEL_INPUT).performTextInput("Work")
        onNodeWithTag(TestTags.ADD_LABEL_BUTTON).performClick()

        waitUntil(timeoutMillis = 5_000) { runBlocking { labelDao.getAll().first().isNotEmpty() } }

        onNodeWithText("Work").assertIsDisplayed()

        runBlocking {
            val labels = labelDao.getAll().first()
            assertEquals(1, labels.size)
            assertEquals("Work", labels.first().value)
        }
    }

    @Test
    fun editLabel_renamesAndPersistsToDatabase() = runUiTest {
        insertLabel("Personal")

        setContent {
            NotallyXTheme {
                LabelsRoute(
                    labelDao = labelDao,
                    onBack = {},
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Personal").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Personal").assertIsDisplayed()

        onNodeWithContentDescriptionRes(Res.string.edit).performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTextRes(Res.string.edit_label).fetchSemanticsNodes().isNotEmpty()
        }

        onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("Work")
        onNodeWithTextRes(Res.string.save).performClick()

        waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                val values = labelDao.getAll().first().map { it.value }
                values.contains("Work") && !values.contains("Personal")
            }
        }

        onNodeWithText("Work").assertIsDisplayed()
        onNodeWithText("Personal").assertDoesNotExist()

        runBlocking {
            val labels = labelDao.getAll().first()
            assertEquals(listOf("Work"), labels.map { it.value })
        }
    }

    @Test
    fun deleteLabel_confirmsAndRemovesFromDatabase() = runUiTest {
        insertLabel("Urgent")

        setContent {
            NotallyXTheme {
                LabelsRoute(
                    labelDao = labelDao,
                    onBack = {},
                )
            }
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Urgent").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Urgent").assertIsDisplayed()

        onNodeWithTag(TestTags.LABEL_DELETE).performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(TestTags.CONFIRM_DIALOG_CONFIRM).performClick()

        waitUntil(timeoutMillis = 5_000) { runBlocking { labelDao.getAll().first().isEmpty() } }

        onNodeWithText("Urgent").assertDoesNotExist()
        runBlocking { assertTrue(labelDao.getAll().first().isEmpty()) }
    }
}
