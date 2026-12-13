package com.philkes.notallyx.activity.main

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog as isComposeDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.extensions.getExternalMediaDirectory
import com.philkes.notallyx.core.common.extensions.getUriForFile
import com.philkes.notallyx.feature.main.MainActivity
import com.philkes.notallyx.navigation.NotallyNavKey
import com.philkes.notallyx.test.UiTestBase
import com.philkes.notallyx.test.assertNoteCardsOrdered
import com.philkes.notallyx.test.createBaseNote
import com.philkes.notallyx.test.navigateTo
import com.philkes.notallyx.test.waitUntil
import java.io.File
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.`is`
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android UI tests covering J7 and A3:
 * - J7: Changing Notes Sort order strictly via Settings UI, verifying exact rendered card order on
 *   Notes overview, and verifying preference & visual order survive Activity relaunch.
 * - A3: Configuring backup password via Settings UI, exporting encrypted backup, Clear Data via
 *   Settings UI, rejecting wrong password, restoring with right password, and importing plain-text
 *   notes via Settings Import UI.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class SettingsVisualAndBackupE2ETest : UiTestBase() {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    @Test
    fun sortOrderChangedViaSettingsUi_updatesRenderedOrderAndPersistsAcrossRestart() {
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(title = "Zebra", body = "Z", timestamp = 3000L),
                        createBaseNote(title = "Apple", body = "A", timestamp = 2000L),
                        createBaseNote(title = "Mango", body = "M", timestamp = 1000L),
                    )
                )
        }

        val notesSortedByLabel = context.getString(R.string.notes_sorted_by)
        val titleLabel = context.getString(R.string.title)
        val ascendingLabel = context.getString(R.string.ascending)
        val descendingLabel = context.getString(R.string.descending)
        val saveLabel = context.getString(R.string.save)

        val scenario1 = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.navigateTo(NotallyNavKey.Settings)
            composeTestRule.onNodeWithText(notesSortedByLabel).performScrollTo().performClick()
            composeTestRule
                .onNode(hasText(titleLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()
            composeTestRule
                .onNode(hasText(ascendingLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()

            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.assertNoteCardsOrdered("Apple", "Mango", "Zebra")

            // Switch to Title Descending
            composeTestRule.navigateTo(NotallyNavKey.Settings)
            composeTestRule.onNodeWithText(notesSortedByLabel).performScrollTo().performClick()
            composeTestRule
                .onNode(hasText(descendingLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()

            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.assertNoteCardsOrdered("Zebra", "Mango", "Apple")
        } finally {
            scenario1.close()
        }

        // Cold relaunch confirms sort order persists
        val scenario2 = ActivityScenario.launch(MainActivity::class.java)
        try {
            composeTestRule.assertNoteCardsOrdered("Zebra", "Mango", "Apple")
        } finally {
            scenario2.close()
        }
    }

    @Test
    fun encryptedBackupExport_clearData_wrongAndRightPasswordRestore() {
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(listOf(createBaseNote(title = "Secret Vault Note", body = "Top secret")))
        }

        val backupZip =
            File(context.getExternalMediaDirectory(), "NotallyX_Encrypted_E2E.zip").apply {
                delete()
            }

        val backupPasswordLabel = context.getString(R.string.backup_password)
        val exportBackupLabel = context.getString(R.string.export_backup)
        val clearDataLabel = context.getString(R.string.clear_data)
        val importBackupLabel = context.getString(R.string.import_backup)
        val saveLabel = context.getString(R.string.save)
        val deleteAllLabel = context.getString(R.string.delete_all)

        Intents.init()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            intending(
                    allOf(
                        hasAction(Intent.ACTION_CHOOSER),
                        hasExtra(
                            `is`(Intent.EXTRA_INTENT),
                            hasAction(Intent.ACTION_CREATE_DOCUMENT),
                        ),
                    )
                )
                .respondWithFunction {
                    backupZip.createNewFile()
                    Instrumentation.ActivityResult(
                        Activity.RESULT_OK,
                        Intent().apply {
                            data = context.getUriForFile(backupZip)
                            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        },
                    )
                }

            intending(
                    allOf(
                        hasAction(Intent.ACTION_CHOOSER),
                        hasExtra(`is`(Intent.EXTRA_INTENT), hasAction(Intent.ACTION_OPEN_DOCUMENT)),
                    )
                )
                .respondWithFunction {
                    Instrumentation.ActivityResult(
                        Activity.RESULT_OK,
                        Intent().apply {
                            data = context.getUriForFile(backupZip)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                    )
                }

            composeTestRule.navigateTo(NotallyNavKey.Settings)

            // 1. Set backup password via Settings UI
            composeTestRule.onNodeWithText(backupPasswordLabel).performScrollTo().performClick()
            composeTestRule
                .onAllNodes(hasSetTextAction() and hasAnyAncestor(isComposeDialog()))
                .onFirst()
                .performTextInput("correct-pass-123")
            composeTestRule.onNodeWithText(saveLabel).performClick()
            waitUntil(5_000) { preferences.backupPassword.value == "correct-pass-123" }

            // 2. Export backup ZIP via Settings UI
            composeTestRule.onNodeWithText(exportBackupLabel).performScrollTo().performClick()
            waitUntil(15_000) { backupZip.exists() && backupZip.length() > 100 }

            // 3. Clear Data via Settings UI
            composeTestRule.onNodeWithText(clearDataLabel).performScrollTo().performClick()
            composeTestRule
                .onNode(hasText(deleteAllLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()
            waitUntil(10_000) { runBlocking { database.getBaseNoteDao().getAll().isEmpty() } }

            // 4. Attempt import with a wrong password in the ImportNotesDialog and verify rejection
            composeTestRule.onNodeWithText(importBackupLabel).performScrollTo().performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasSetTextAction() and hasAnyAncestor(isComposeDialog()))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule
                .onAllNodes(hasSetTextAction() and hasAnyAncestor(isComposeDialog()))
                .onFirst()
                .performTextReplacement("wrong-pass")
            composeTestRule
                .onNode(hasText(importBackupLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()
            composeTestRule.waitForIdle()
            assertTrue(
                "DB must remain empty when wrong password is supplied",
                runBlocking { database.getBaseNoteDao().getAll().isEmpty() },
            )

            // 5. Supply correct password in the ImportNotesDialog and verify restore
            composeTestRule.onNodeWithText(importBackupLabel).performScrollTo().performClick()
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasSetTextAction() and hasAnyAncestor(isComposeDialog()))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule
                .onAllNodes(hasSetTextAction() and hasAnyAncestor(isComposeDialog()))
                .onFirst()
                .performTextReplacement("correct-pass-123")
            composeTestRule
                .onNode(hasText(importBackupLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()

            waitUntil(15_000) {
                runBlocking {
                    database.getBaseNoteDao().getAll().any { it.title == "Secret Vault Note" }
                }
            }

            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasText("Secret Vault Note"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithText("Secret Vault Note").assertIsDisplayed()
        } finally {
            scenario.close()
            Intents.release()
            backupZip.delete()
        }
    }

    @Test
    fun importPlainTextFile_viaSettingsImportUi_createsNote() {
        val plainTextFile =
            File(context.getExternalMediaDirectory(), "ImportedPlainNote.txt").apply {
                writeText("Plain text imported body content")
            }

        val importOtherLabel = context.getString(R.string.import_other)
        val plainTextLabel = context.getString(R.string.plain_text_files)
        val importLabel = context.getString(R.string.import_action)
        val singleFileLabel = context.getString(R.string.single_file)

        Intents.init()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            intending(
                    allOf(
                        hasAction(Intent.ACTION_CHOOSER),
                        hasExtra(`is`(Intent.EXTRA_INTENT), hasAction(Intent.ACTION_OPEN_DOCUMENT)),
                    )
                )
                .respondWithFunction {
                    Instrumentation.ActivityResult(
                        Activity.RESULT_OK,
                        Intent().apply {
                            data = Uri.fromFile(plainTextFile)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                    )
                }

            composeTestRule.navigateTo(NotallyNavKey.Settings)
            composeTestRule.onNodeWithText(importOtherLabel).performScrollTo().performClick()
            composeTestRule.onNodeWithText(plainTextLabel).performClick()
            composeTestRule
                .onNode(hasText(importLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()
            composeTestRule
                .onNode(hasText(singleFileLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()

            waitUntil(15_000) {
                runBlocking {
                    database.getBaseNoteDao().getAll().any {
                        it.body.contains("Plain text imported body content")
                    }
                }
            }
            val imported = runBlocking { database.getBaseNoteDao().getAll() }
            assertEquals(1, imported.size)
        } finally {
            scenario.close()
            Intents.release()
            plainTextFile.delete()
        }
    }
}
