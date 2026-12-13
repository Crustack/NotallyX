package com.philkes.notallyx.desktop.reminder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.preference.EditListAction
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.editor.NoteActionHandler
import com.philkes.notallyx.feature.editor.bottomsheet.createMoreListActions
import com.philkes.notallyx.feature.editor.bottomsheet.createMoreNoteActions
import com.philkes.notallyx.pin_to_status_bar
import com.philkes.notallyx.unpin_from_status_bar
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test

class DesktopReminderAlertOverlayTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun alertOverlay_displaysAlertsAndDispatchesOpenAndDismissActions() {
        val opened = mutableListOf<DesktopReminderAlert>()
        val dismissed = mutableListOf<String>()
        val noteAlert =
            DesktopReminderAlert(
                id = "note:1:reminder:1:1000",
                title = "Dentist Appointment",
                body = "Bring insurance card",
                target =
                    DesktopReminderNavigationTarget.OpenNote(noteId = 1L, noteType = Type.NOTE),
            )
        val summaryAlert =
            DesktopReminderAlert(
                id = "missed-summary:2000",
                title = "Missed Reminders",
                body = "4 missed reminders (Task 1, Task 2, Task 3)",
                target = DesktopReminderNavigationTarget.OpenRemindersOverview,
                isMissedCatchUp = true,
            )

        composeTestRule.setContent {
            NotallyXTheme {
                DesktopReminderAlertOverlay(
                    alerts = listOf(noteAlert, summaryAlert),
                    onOpenAlert = { opened.add(it) },
                    onDismissAlert = { dismissed.add(it) },
                )
            }
        }

        composeTestRule.onNodeWithTag(TAG_OVERLAY).assertIsDisplayed()
        composeTestRule.onNodeWithText("Dentist Appointment").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bring insurance card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Missed Reminders").assertIsDisplayed()

        composeTestRule.onNodeWithTag("${TAG_OPEN_PREFIX}${noteAlert.id}").performClick()
        composeTestRule.onNodeWithTag("${TAG_DISMISS_PREFIX}${summaryAlert.id}").performClick()

        assertThat(opened).containsExactly(noteAlert)
        assertThat(dismissed).containsExactly(summaryAlert.id)
    }

    @Test
    fun moreNoteAndListActions_hidePinToStatusBarWhenDisallowedOnDesktop() {
        val noopHandler =
            object : NoteActionHandler {
                override fun handleAction(action: EditAction) {}

                override fun handleListAction(action: EditListAction) {}
            }

        val desktopNoteActions =
            createMoreNoteActions(
                actionHandler = noopHandler,
                allowPinToStatus = false,
            )
        val desktopListActions =
            createMoreListActions(
                actionHandler = noopHandler,
                allowPinToStatus = false,
            )
        val androidNoteActions =
            createMoreNoteActions(
                actionHandler = noopHandler,
                allowPinToStatus = true,
            )

        assertThat(desktopNoteActions.map { it.labelRes })
            .doesNotContain(com.philkes.notallyx.Res.string.pin_to_status_bar)
            .doesNotContain(com.philkes.notallyx.Res.string.unpin_from_status_bar)
        assertThat(desktopListActions.map { it.labelRes })
            .doesNotContain(com.philkes.notallyx.Res.string.pin_to_status_bar)
            .doesNotContain(com.philkes.notallyx.Res.string.unpin_from_status_bar)
        assertThat(androidNoteActions.map { it.labelRes })
            .contains(com.philkes.notallyx.Res.string.pin_to_status_bar)
    }
}
