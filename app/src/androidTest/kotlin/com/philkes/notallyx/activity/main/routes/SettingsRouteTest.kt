package com.philkes.notallyx.activity.main.routes

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog as isComposeDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.intent.matcher.IntentMatchers.hasType
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.filters.Suppress as SuppressTest
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.philkes.notallyx.NotallyXApplication
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.extensions.MIME_TYPE_ZIP
import com.philkes.notallyx.core.common.extensions.getExternalBackupsDirectory
import com.philkes.notallyx.core.common.extensions.getExternalMediaDirectory
import com.philkes.notallyx.core.common.extensions.getUriForFile
import com.philkes.notallyx.core.common.extensions.listZipFiles
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.PeriodicBackup
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.preference.getText
import com.philkes.notallyx.core.preference.textResId
import com.philkes.notallyx.core.ui.extensions.format
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.feature.editor.refreshStatusBarPin
import com.philkes.notallyx.feature.main.MainActivity
import com.philkes.notallyx.feature.main.routes.settings.AutoRemoveDeletedNotesWorker
import com.philkes.notallyx.feature.migration.backup.ON_SAVE_BACKUP_FILE
import com.philkes.notallyx.feature.migration.backup.PERIODIC_BACKUP_FILE_PREFIX
import com.philkes.notallyx.feature.migration.backup.deleteModifiedNoteBackup
import com.philkes.notallyx.navigation.NotallyNavKey
import com.philkes.notallyx.test.UiTestBase
import com.philkes.notallyx.test.appendText
import com.philkes.notallyx.test.checkAndUpdateNoteTitle
import com.philkes.notallyx.test.createBaseNote
import com.philkes.notallyx.test.createListItem
import com.philkes.notallyx.test.disableBiometricLock
import com.philkes.notallyx.test.disableDataInPublic
import com.philkes.notallyx.test.enableBiometricLock
import com.philkes.notallyx.test.enableDataInPublic
import com.philkes.notallyx.test.initFakeBiometric
import com.philkes.notallyx.test.lockAndUnlockDevice
import com.philkes.notallyx.test.navigateTo
import com.philkes.notallyx.test.waitUntil
import com.philkes.notallyx.test.waitUntilSettingsValue
import java.io.File
import java.util.Date
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.`is`
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@FixMethodOrder
class SettingsRouteTest : UiTestBase() {

    @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun settings() {
        initFakeBiometric()
        Intents.init()
        try {
            val settingsExportFile =
                File(context.getExternalMediaDirectory(), "NotallyX_Settings.json").apply {
                    delete()
                }
            var pinnedToStatusNote =
                createBaseNote(
                    title = "Test",
                    body = "Body",
                    labels = listOf("label"),
                    isPinnedToStatus = true,
                )
            runBlocking {
                pinnedToStatusNote =
                    pinnedToStatusNote.copy(
                        id = database.getBaseNoteDao().insert(pinnedToStatusNote)
                    )
                intending(
                        allOf(
                            hasAction(Intent.ACTION_CHOOSER),
                            hasExtra(
                                `is`(Intent.EXTRA_INTENT),
                                hasAction(Intent.ACTION_CREATE_DOCUMENT),
                            ),
                        )
                    )
                    .respondWithFunction { intent ->
                        Instrumentation.ActivityResult(
                            Activity.RESULT_OK,
                            Intent().apply {
                                data = context.getUriForFile(settingsExportFile)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            },
                        )
                    }
                intending(
                        allOf(
                            hasAction(Intent.ACTION_CHOOSER),
                            hasExtra(
                                `is`(Intent.EXTRA_INTENT),
                                hasAction(Intent.ACTION_OPEN_DOCUMENT),
                            ),
                        )
                    )
                    .respondWithFunction { intent ->
                        Instrumentation.ActivityResult(
                            Activity.RESULT_OK,
                            Intent().apply {
                                data = context.getUriForFile(settingsExportFile)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            },
                        )
                    }
            }

            composeTestRule.activity.refreshStatusBarPin(pinnedToStatusNote)

            composeTestRule.navigateTo(NotallyNavKey.Settings)

            val saveLabel = context.getString(R.string.save)

            composeTestRule
                .onNodeWithText(context.getString(R.string.view))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.grid)) and hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()

            composeTestRule
                .onNodeWithText(context.getString(R.string.always_show_search_bar))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.enabled)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()

            composeTestRule
                .onNodeWithText(context.getString(R.string.notes_sorted_by))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.ascending)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()

            composeTestRule
                .onNodeWithText(context.getString(R.string.backup_password))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(hasSetTextAction() and hasAnyAncestor(isComposeDialog()))
                .performTextInput("1234")
            composeTestRule.onNodeWithText(saveLabel).performClick()

            composeTestRule
                .onNodeWithText(context.getString(R.string.disallow_screenshots))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.enabled)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()

            composeTestRule
                .onNodeWithText(context.getString(R.string.disallow_screenshots))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.disabled)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()

            if (NotallyDatabase.FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER) {
                composeTestRule.enableDataInPublic(context)
            }

            composeTestRule.enableBiometricLock()

            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.checkAndUpdateNoteTitle("Test", " Foo")

            composeTestRule.navigateTo(NotallyNavKey.Settings)
            composeTestRule
                .onNodeWithText(context.getString(R.string.export_settings))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.export)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            waitUntil(10_000) { settingsExportFile.exists() }

            composeTestRule
                .onNodeWithText(context.getString(R.string.reset_settings))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.reset_settings)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            composeTestRule.waitUntilSettingsValue(
                R.string.always_show_search_bar,
                R.string.disabled,
            )
            composeTestRule.waitUntilSettingsValue(R.string.biometric_lock, R.string.disabled)
            if (NotallyDatabase.FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER) {
                composeTestRule.waitUntilSettingsValue(R.string.data_in_public, R.string.disabled)
            }

            composeTestRule
                .onNodeWithText(context.getString(R.string.import_settings))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.import_action)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()

            composeTestRule.waitUntilSettingsValue(
                R.string.always_show_search_bar,
                R.string.enabled,
            )
            if (NotallyDatabase.FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER) {
                composeTestRule.waitUntilSettingsValue(R.string.data_in_public, R.string.disabled)
            }
            composeTestRule.waitUntilSettingsValue(R.string.biometric_lock, R.string.disabled)

            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.checkAndUpdateNoteTitle("Test Foo", " Bar")
        } finally {
            Intents.release()
        }
    }

    @Test
    fun periodicBackupCreatedAndImport() {
        Intents.init()
        try {
            val backupPath = context.getExternalBackupsDirectory().toUri()
            runBlocking {
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
                database.checkpoint()
                preferences.backupsFolder.save(backupPath.toString())
                preferences.periodicBackups.save(PeriodicBackup(maxBackups = 1))
                preferences.backupOnSave.save(false)
            }
            intending(
                    allOf(
                        hasAction(Intent.ACTION_CHOOSER),
                        hasExtra(`is`(Intent.EXTRA_INTENT), hasAction(Intent.ACTION_OPEN_DOCUMENT)),
                    )
                )
                .respondWithFunction { intent ->
                    val periodicBackup =
                        DocumentFile.fromFile(File(backupPath.path!!))
                            .listZipFiles(PERIODIC_BACKUP_FILE_PREFIX)
                            .sortedByDescending { it.lastModified() }
                            .firstOrNull()
                            ?: throw IllegalStateException(
                                "No periodic backup zip found in $backupPath"
                            )
                    Instrumentation.ActivityResult(
                        Activity.RESULT_OK,
                        Intent().apply {
                            data = context.getUriForFile(File(periodicBackup.uri.path!!))
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                    )
                }

            composeTestRule.waitUntil(15_000) {
                val zipFile =
                    DocumentFile.fromFile(File(backupPath.path!!))
                        .listZipFiles(PERIODIC_BACKUP_FILE_PREFIX)
                        .firstOrNull()
                zipFile != null && zipFile.length() > 100
            }

            // Delete note "Test" from Notes
            composeTestRule.onNodeWithText("Test").performTouchInput { longClick() }
            composeTestRule
                .onNodeWithContentDescription(context.getString(R.string.delete))
                .performClick()
            composeTestRule.onNodeWithText("Test").assertDoesNotExist()

            // Delete note "Test" forever from Deleted
            composeTestRule.navigateTo(NotallyNavKey.Deleted)
            composeTestRule.onNodeWithText("Test").performTouchInput { longClick() }
            composeTestRule
                .onNodeWithContentDescription(context.getString(R.string.delete_forever))
                .performClick()
            composeTestRule.onNodeWithText(context.getString(R.string.delete)).performClick()
            composeTestRule.onNodeWithText("Test").assertDoesNotExist()

            // Go to Settings and import backup
            composeTestRule.navigateTo(NotallyNavKey.Settings)
            composeTestRule
                .onNodeWithText(context.getString(R.string.import_backup))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.import_backup)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            waitUntil(15_000L) {
                runBlocking {
                    withContext(Dispatchers.IO) { database.getBaseNoteDao().getAll().isNotEmpty() }
                }
            }

            // Navigate back to Notes and verify restored note
            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodes(hasText("Test")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Test").assertIsDisplayed()
        } finally {
            Intents.release()
        }
    }

    @Test
    fun autoSaveBackupCreatedAndImport() {
        Intents.init()
        try {
            val backupPath = context.getExternalBackupsDirectory().toUri()
            context.deleteModifiedNoteBackup(backupPath.toString())
            runBlocking {
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
                preferences.backupsFolder.save(backupPath.toString())
                preferences.periodicBackups.save(PeriodicBackup(0, 0))
                preferences.backupOnSave.save(true)
            }
            intending(
                    allOf(
                        hasAction(Intent.ACTION_CHOOSER),
                        hasExtra(`is`(Intent.EXTRA_INTENT), hasAction(Intent.ACTION_OPEN_DOCUMENT)),
                    )
                )
                .respondWithFunction { intent ->
                    val periodicBackup =
                        DocumentFile.fromFile(File(backupPath.path!!))
                            .listZipFiles(ON_SAVE_BACKUP_FILE)
                            .firstOrNull()
                            ?: throw IllegalStateException(
                                "No auto save backup zip found in $backupPath"
                            )
                    Instrumentation.ActivityResult(
                        Activity.RESULT_OK,
                        Intent().apply {
                            data = context.getUriForFile(File(periodicBackup.uri.path!!))
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                    )
                }

            composeTestRule.onNodeWithText("Test").performClick()
            composeTestRule
                .onNodeWithContentDescription(context.getString(R.string.title))
                .appendText(" Foo")
            composeTestRule
                .onNodeWithContentDescription(context.getString(R.string.note))
                .appendText(" Foo")
            composeTestRule
                .onNodeWithContentDescription(context.getString(R.string.back))
                .performClick()
            waitUntil(10_000) {
                val backupFile =
                    DocumentFile.fromFile(File(backupPath.path!!))
                        .listZipFiles(ON_SAVE_BACKUP_FILE)
                        .firstOrNull()
                        ?.uri
                        ?.path
                        ?.let(::File) ?: return@waitUntil false
                runCatching {
                        java.util.zip.ZipInputStream(backupFile.inputStream().buffered()).use { zis
                            ->
                            var found = false
                            var entry = zis.nextEntry
                            while (entry != null) {
                                if (entry.name == NotallyDatabase.DATABASE_NAME) {
                                    val content = String(zis.readBytes(), Charsets.ISO_8859_1)
                                    found = content.contains("Test Foo")
                                    break
                                }
                                entry = zis.nextEntry
                            }
                            found
                        }
                    }
                    .getOrDefault(false)
            }

            composeTestRule.onNodeWithText("Test Foo").performTouchInput { longClick() }
            composeTestRule
                .onNodeWithContentDescription(context.getString(R.string.delete))
                .performClick()
            composeTestRule.onNodeWithText("Test Foo").assertDoesNotExist()

            composeTestRule.navigateTo(NotallyNavKey.Deleted)
            composeTestRule.onNodeWithText("Test Foo").performTouchInput { longClick() }
            composeTestRule
                .onNodeWithContentDescription(context.getString(R.string.delete_forever))
                .performClick()
            composeTestRule.onNodeWithText(context.getString(R.string.delete)).performClick()
            composeTestRule.onNodeWithText("Test Foo").assertDoesNotExist()

            composeTestRule.navigateTo(NotallyNavKey.Settings)
            composeTestRule
                .onNodeWithText(context.getString(R.string.import_backup))
                .performScrollTo()
                .performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(R.string.import_backup)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            waitUntil(15_000L) {
                runBlocking {
                    withContext(Dispatchers.IO) { database.getBaseNoteDao().getAll().isNotEmpty() }
                }
            }

            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodes(hasText("Test Foo")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("Test Foo").assertIsDisplayed()
        } finally {
            Intents.release()
        }
    }

    @Test
    fun biometricLock_no_encryption() {
        val fakeBiometricAuthenticator = initFakeBiometric()
        val pinnedToStatusNote = createBaseNote(title = "Pinned", isPinnedToStatus = true)
        runBlocking {
            withContext(Dispatchers.Main) {
                database.getBaseNoteDao().apply {
                    insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
                    insert(pinnedToStatusNote)
                }
            }
        }

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.enableBiometricLock()

        composeTestRule.navigateTo(NotallyNavKey.Notes)

        composeTestRule.checkAndUpdateNoteTitle("Test", " Foo")

        lockAndUnlockDevice()

        composeTestRule.checkAndUpdateNoteTitle("Test Foo", " Bar")

        assertFalse(preferences.biometricLockEncryptsDb.value)
        val expectedEncrypt = 0
        val expectedDecrypt1 = 0
        val expectedDecrypt2 = 0

        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt1, fakeBiometricAuthenticator.getDecryptionCounter())

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.disableBiometricLock()
        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt2, fakeBiometricAuthenticator.getDecryptionCounter())

        composeTestRule.navigateTo(NotallyNavKey.Notes)

        composeTestRule.checkAndUpdateNoteTitle("Test Foo Bar", " 123")

        lockAndUnlockDevice()

        composeTestRule.waitUntil(10_000) {
            composeTestRule
                .onAllNodes(hasText("Test Foo Bar 123"))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithText("Test Foo Bar 123").assertIsDisplayed()
        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt2, fakeBiometricAuthenticator.getDecryptionCounter())
    }

    @SuppressTest
    @Ignore("Disabled while FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB is false")
    @Test
    fun biometricLock_with_encryption() {
        val fakeBiometricAuthenticator = initFakeBiometric()
        val pinnedToStatusNote = createBaseNote(title = "Pinned", isPinnedToStatus = true)
        runBlocking {
            withContext(Dispatchers.Main) {
                database.getBaseNoteDao().apply {
                    insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
                    insert(pinnedToStatusNote)
                }
            }
        }

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.enableBiometricLock(encryptDb = true)

        composeTestRule.navigateTo(NotallyNavKey.Notes)

        composeTestRule.checkAndUpdateNoteTitle("Test", " Foo")

        lockAndUnlockDevice()

        composeTestRule.checkAndUpdateNoteTitle("Test Foo", " Bar")

        assertTrue(preferences.biometricLockEncryptsDb.value)
        val expectedEncrypt = 1
        val expectedDecrypt1 = 1
        val expectedDecrypt2 = 2

        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt1, fakeBiometricAuthenticator.getDecryptionCounter())

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.disableBiometricLock()
        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt2, fakeBiometricAuthenticator.getDecryptionCounter())

        composeTestRule.navigateTo(NotallyNavKey.Notes)

        composeTestRule.checkAndUpdateNoteTitle("Test Foo Bar", " 123")

        lockAndUnlockDevice()

        composeTestRule.waitUntil(10_000) {
            composeTestRule
                .onAllNodes(hasText("Test Foo Bar 123"))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithText("Test Foo Bar 123").assertIsDisplayed()
        assertEquals(expectedEncrypt, fakeBiometricAuthenticator.getEncryptionCounter())
        assertEquals(expectedDecrypt2, fakeBiometricAuthenticator.getDecryptionCounter())
    }

    @Ignore("Disabled while FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER is false")
    @Test
    fun dataInPublic() {
        initFakeBiometric()
        runBlocking {
            withContext(Dispatchers.Main) {
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(title = "Test", body = "Body", labels = listOf("label")))
            }
        }

        composeTestRule.navigateTo(NotallyNavKey.Settings)

        composeTestRule.enableDataInPublic(context)
        composeTestRule.navigateTo(NotallyNavKey.Notes)
        composeTestRule.checkAndUpdateNoteTitle("Test", " Foo")

        lockAndUnlockDevice()

        composeTestRule.checkAndUpdateNoteTitle("Test Foo", " Bar")

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.disableDataInPublic(context)

        composeTestRule.navigateTo(NotallyNavKey.Notes)

        composeTestRule.checkAndUpdateNoteTitle("Test Foo Bar", " 123")

        lockAndUnlockDevice()

        composeTestRule.waitUntil(10_000) {
            composeTestRule
                .onAllNodes(hasText("Test Foo Bar 123"))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithText("Test Foo Bar 123").assertIsDisplayed()
    }

    @Ignore("Disabled while FEATURE_FLAG_DATA_IN_PUBLIC_FOLDER is false")
    @Test
    fun dataInPublicAndBiometric() {
        val fakeBiometricAuthenticator = initFakeBiometric()
        var pinnedToStatusNote =
            createBaseNote(
                title = "Text",
                body = "Body",
                labels = listOf("label"),
                isPinnedToStatus = true,
            )
        runBlocking {
            withContext(Dispatchers.Main) {
                database.getBaseNoteDao().apply {
                    insert(
                        createBaseNote(
                            title = "List",
                            timestamp = Date().time - 24 * 60 * 60 * 1000,
                            items = mutableListOf(createListItem(body = "Item1")),
                            labels = listOf("label"),
                        )
                    )
                    pinnedToStatusNote = pinnedToStatusNote.copy(id = insert(pinnedToStatusNote))
                }
            }
        }

        composeTestRule.activity.refreshStatusBarPin(pinnedToStatusNote)

        composeTestRule.checkAndUpdateNoteTitle("Text", "")
        composeTestRule.checkAndUpdateNoteTitle("List", "")

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.enableDataInPublic(context)

        composeTestRule.navigateTo(NotallyNavKey.Notes)
        composeTestRule.checkAndUpdateNoteTitle("Text", " Foo")
        composeTestRule.checkAndUpdateNoteTitle("List", " Foo")

        lockAndUnlockDevice()

        composeTestRule.checkAndUpdateNoteTitle("Text Foo", " Bar")
        composeTestRule.checkAndUpdateNoteTitle("List Foo", " Bar")

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.enableBiometricLock()

        composeTestRule.navigateTo(NotallyNavKey.Notes)
        composeTestRule.checkAndUpdateNoteTitle("Text Foo Bar", " Bio")
        composeTestRule.checkAndUpdateNoteTitle("List Foo Bar", " Bio")

        lockAndUnlockDevice()

        composeTestRule.checkAndUpdateNoteTitle("Text Foo Bar Bio", " Lock")
        composeTestRule.checkAndUpdateNoteTitle("List Foo Bar Bio", " Lock")

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.disableDataInPublic(context)

        composeTestRule.navigateTo(NotallyNavKey.Notes)

        composeTestRule.checkAndUpdateNoteTitle("Text Foo Bar Bio Lock", " Public")
        composeTestRule.checkAndUpdateNoteTitle("List Foo Bar Bio Lock", " Public")

        lockAndUnlockDevice()

        composeTestRule.checkAndUpdateNoteTitle("Text Foo Bar Bio Lock Public", " Lock")
        composeTestRule.checkAndUpdateNoteTitle("List Foo Bar Bio Lock Public", " Lock")

        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.disableBiometricLock()

        composeTestRule.navigateTo(NotallyNavKey.Notes)

        composeTestRule.checkAndUpdateNoteTitle("Text Foo Bar Bio Lock Public Lock", " BioDis")
        composeTestRule.checkAndUpdateNoteTitle("List Foo Bar Bio Lock Public Lock", " BioDis")

        lockAndUnlockDevice()

        composeTestRule.checkAndUpdateNoteTitle("Text Foo Bar Bio Lock Public Lock BioDis", " Lock")
        composeTestRule.checkAndUpdateNoteTitle("List Foo Bar Bio Lock Public Lock BioDis", " Lock")
    }

    @Test
    fun switchAppThemesAndOledMode() {
        val saveLabel = context.getString(R.string.save)
        val cancelLabel = context.getString(R.string.cancel)
        val themeLabel = context.getString(R.string.theme)
        val lightLabel = context.getString(R.string.light)
        val darkLabel = context.getString(R.string.dark)
        val superDarkLabel = context.getString(R.string.super_dark)
        val followSystemLabel = context.getString(R.string.follow_system)
        val dynamicColorsLabel = context.getString(R.string.theme_use_dynamic_colors)

        val initialTheme = preferences.theme.value
        val initialDynamicColors = preferences.useDynamicColors.value

        composeTestRule.navigateTo(NotallyNavKey.Settings)

        // Ensure dynamic colors start disabled for baseline theme checks
        if (initialDynamicColors) {
            composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
            composeTestRule
                .onNode(
                    hasTestTag(TestTags.SETTINGS_THEME_DYNAMIC_COLORS) or
                        (hasText(dynamicColorsLabel) and hasAnyAncestor(isComposeDialog()))
                )
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()
            waitUntil(10_000) { !preferences.useDynamicColors.value }
        }

        // 1. Verify dialog cancellation does not mutate theme
        composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
        composeTestRule
            .onNode(hasText(lightLabel) and hasAnyAncestor(isComposeDialog()))
            .performClick()
        composeTestRule.onNodeWithText(cancelLabel).performClick()
        assertEquals(initialTheme, preferences.theme.value)

        // 2. Switch to Light theme and verify preference
        composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
        composeTestRule
            .onNode(hasText(lightLabel) and hasAnyAncestor(isComposeDialog()))
            .performClick()
        composeTestRule.onNodeWithText(saveLabel).performClick()
        composeTestRule.waitUntilSettingsValue(R.string.theme, R.string.light)
        assertEquals(Theme.LIGHT, preferences.theme.value)

        // 3. Switch to Dark theme and verify preference
        composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
        composeTestRule
            .onNode(hasText(darkLabel) and hasAnyAncestor(isComposeDialog()))
            .performClick()
        composeTestRule.onNodeWithText(saveLabel).performClick()
        composeTestRule.waitUntilSettingsValue(R.string.theme, R.string.dark)
        assertEquals(Theme.DARK, preferences.theme.value)

        // 4. Switch to Super Dark (OLED Black) theme and verify preference
        composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
        composeTestRule
            .onNode(hasText(superDarkLabel) and hasAnyAncestor(isComposeDialog()))
            .performClick()
        composeTestRule.onNodeWithText(saveLabel).performClick()
        composeTestRule.waitUntilSettingsValue(R.string.theme, R.string.super_dark)
        assertEquals(Theme.SUPER_DARK, preferences.theme.value)

        // 5. Switch to Follow System theme and verify preference
        composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
        composeTestRule
            .onNode(hasText(followSystemLabel) and hasAnyAncestor(isComposeDialog()))
            .performClick()
        composeTestRule.onNodeWithText(saveLabel).performClick()
        composeTestRule.waitUntilSettingsValue(R.string.theme, R.string.follow_system)
        assertEquals(Theme.FOLLOW_SYSTEM, preferences.theme.value)

        // 6. Test Dynamic Colors: toggle dynamic colors
        composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
        composeTestRule
            .onNode(
                hasTestTag(TestTags.SETTINGS_THEME_DYNAMIC_COLORS) or
                    (hasText(dynamicColorsLabel) and hasAnyAncestor(isComposeDialog()))
            )
            .performClick()
        composeTestRule.onNodeWithText(saveLabel).performClick()
        waitUntil(10_000) { preferences.useDynamicColors.value }
        assertTrue(preferences.useDynamicColors.value)

        // Restore initial settings
        if (preferences.useDynamicColors.value != initialDynamicColors) {
            composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
            composeTestRule
                .onNode(
                    hasTestTag(TestTags.SETTINGS_THEME_DYNAMIC_COLORS) or
                        (hasText(dynamicColorsLabel) and hasAnyAncestor(isComposeDialog()))
                )
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()
            waitUntil(10_000) { preferences.useDynamicColors.value == initialDynamicColors }
        }

        if (preferences.theme.value != initialTheme) {
            composeTestRule.onNodeWithText(themeLabel).performScrollTo().performClick()
            composeTestRule
                .onNode(
                    hasText(context.getString(initialTheme.textResId)) and
                        hasAnyAncestor(isComposeDialog())
                )
                .performClick()
            composeTestRule.onNodeWithText(saveLabel).performClick()
            composeTestRule.waitUntilSettingsValue(R.string.theme, initialTheme.textResId)
        }
    }

    @Test
    fun autoRemoveDeletedNotesRetention() {
        val now = System.currentTimeMillis()
        val oneDayMillis = 24 * 60 * 60 * 1000L

        // Prepare test data with different deletion timestamps:
        // 1. Deleted 40 days ago (> 30 days retention threshold)
        val note40DaysTitle = "DeletedNote40Days"
        var note40Days =
            createBaseNote(
                title = note40DaysTitle,
                body = "Deleted 40 days ago",
                folder = Folder.DELETED,
                timestamp = now - (40 * oneDayMillis),
                modifiedTimestamp = now - (40 * oneDayMillis),
            )
        // 2. Deleted 15 days ago (between 7 and 30 days retention threshold)
        val note15DaysTitle = "DeletedNote15Days"
        var note15Days =
            createBaseNote(
                title = note15DaysTitle,
                body = "Deleted 15 days ago",
                folder = Folder.DELETED,
                timestamp = now - (15 * oneDayMillis),
                modifiedTimestamp = now - (15 * oneDayMillis),
            )
        // 3. Deleted 2 days ago (< 7 days retention threshold)
        val note2DaysTitle = "DeletedNote2Days"
        var note2Days =
            createBaseNote(
                title = note2DaysTitle,
                body = "Deleted 2 days ago",
                folder = Folder.DELETED,
                timestamp = now - (2 * oneDayMillis),
                modifiedTimestamp = now - (2 * oneDayMillis),
            )
        // 4. Active note in NOTES folder modified 50 days ago (must never be deleted by
        // auto-remove)
        val activeNoteTitle = "ActiveNote50Days"
        var activeNote =
            createBaseNote(
                title = activeNoteTitle,
                body = "Active note modified long ago",
                folder = Folder.NOTES,
                timestamp = now - (50 * oneDayMillis),
                modifiedTimestamp = now - (50 * oneDayMillis),
            )

        runBlocking {
            withContext(Dispatchers.IO) {
                note40Days = note40Days.copy(id = database.getBaseNoteDao().insert(note40Days))
                note15Days = note15Days.copy(id = database.getBaseNoteDao().insert(note15Days))
                note2Days = note2Days.copy(id = database.getBaseNoteDao().insert(note2Days))
                activeNote = activeNote.copy(id = database.getBaseNoteDao().insert(activeNote))
                database.checkpoint()
            }
        }

        val autoRemoveTitle = context.getString(R.string.auto_remove_deleted_notes)
        val offLabel = context.getString(R.string.off)
        val workManager = WorkManager.getInstance(context)

        // Ensure baseline preference starts at 0 (Off)
        preferences.autoRemoveDeletedNotesAfterDays.save(0)

        // 1. Navigate to Settings and scroll to auto remove preference
        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle"))
            .performScrollTo()

        assertEquals(0, preferences.autoRemoveDeletedNotesAfterDays.value)
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle"))
            .assertIsDisplayed()

        val days30Text = "30 ${context.resources.getQuantityString(R.plurals.days, 30)}"
        val days7Text = "7 ${context.resources.getQuantityString(R.plurals.days, 7)}"
        val days1Text = "1 ${context.resources.getQuantityString(R.plurals.days, 1)}"

        fun runAutoRemoveWorker(): ListenableWorker.Result = runBlocking {
            val worker =
                TestListenableWorkerBuilder<AutoRemoveDeletedNotesWorker>(context)
                    .setWorkerFactory(
                        object : WorkerFactory() {
                            override fun createWorker(
                                appContext: android.content.Context,
                                workerClassName: String,
                                workerParameters: WorkerParameters,
                            ): ListenableWorker =
                                AutoRemoveDeletedNotesWorker(
                                    appContext,
                                    workerParameters,
                                    preferences,
                                )
                        }
                    )
                    .build()
            worker.doWork()
        }

        // 2. Change retention period to 30 days via text input
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle"))
            .performScrollTo()
            .performTextReplacement("30")
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle"))
            .performImeAction()

        composeTestRule.waitUntil(10_000) {
            preferences.autoRemoveDeletedNotesAfterDays.value == 30 &&
                composeTestRule
                    .onAllNodes(
                        hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle") and
                            hasText(days30Text)
                    )
                    .fetchSemanticsNodes()
                    .isNotEmpty()
        }
        assertEquals(30, preferences.autoRemoveDeletedNotesAfterDays.value)
        composeTestRule
            .onNode(
                hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle") and hasText(days30Text)
            )
            .performScrollTo()
            .assertIsDisplayed()

        // Verify WorkManager periodic work is scheduled
        val workInfos30 =
            workManager
                .getWorkInfosForUniqueWork(NotallyXApplication.AUTO_REMOVE_DELETED_NOTES)
                .get()
        assertTrue("WorkManager should have scheduled auto-remove work", workInfos30.isNotEmpty())
        assertTrue(
            "Scheduled work should be ENQUEUED or RUNNING",
            workInfos30.any {
                it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
            },
        )

        // Execute AutoRemoveDeletedNotesWorker for 30 days retention
        val result30 = runAutoRemoveWorker()
        assertEquals(ListenableWorker.Result.success(), result30)

        // Verify database state after 30-day retention cleanup:
        // - Note deleted 40 days ago (> 30 days) should be permanently removed
        // - Note deleted 15 days ago (<= 30 days) should still exist
        // - Note deleted 2 days ago (<= 30 days) should still exist
        // - Active note should still exist
        runBlocking {
            withContext(Dispatchers.IO) {
                val remainingIds = database.getBaseNoteDao().getAll().map { it.id }.toSet()
                assertFalse(
                    "Note deleted 40 days ago should be removed",
                    remainingIds.contains(note40Days.id),
                )
                assertTrue(
                    "Note deleted 15 days ago should remain",
                    remainingIds.contains(note15Days.id),
                )
                assertTrue(
                    "Note deleted 2 days ago should remain",
                    remainingIds.contains(note2Days.id),
                )
                assertTrue("Active note should remain", remainingIds.contains(activeNote.id))
            }
        }

        // 3. Change retention period to 7 days via text input
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle"))
            .performScrollTo()
            .performTextReplacement("7")
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle"))
            .performImeAction()

        composeTestRule.waitUntil(10_000) {
            preferences.autoRemoveDeletedNotesAfterDays.value == 7 &&
                composeTestRule
                    .onAllNodes(
                        hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle") and
                            hasText(days7Text)
                    )
                    .fetchSemanticsNodes()
                    .isNotEmpty()
        }
        assertEquals(7, preferences.autoRemoveDeletedNotesAfterDays.value)
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle") and hasText(days7Text))
            .performScrollTo()
            .assertIsDisplayed()

        // Execute AutoRemoveDeletedNotesWorker for 7 days retention
        val result7 = runAutoRemoveWorker()
        assertEquals(ListenableWorker.Result.success(), result7)

        // Verify database state after 7-day retention cleanup:
        // - Note deleted 15 days ago (> 7 days) should now be permanently removed
        // - Note deleted 2 days ago (<= 7 days) should still exist
        // - Active note should still exist
        runBlocking {
            withContext(Dispatchers.IO) {
                val remainingIds = database.getBaseNoteDao().getAll().map { it.id }.toSet()
                assertFalse(
                    "Note deleted 15 days ago should be removed",
                    remainingIds.contains(note15Days.id),
                )
                assertTrue(
                    "Note deleted 2 days ago should remain",
                    remainingIds.contains(note2Days.id),
                )
                assertTrue("Active note should remain", remainingIds.contains(activeNote.id))
            }
        }

        // 4. Change retention period to Never (0 / Off) via text input
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle"))
            .performScrollTo()
            .performTextReplacement("0")
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle"))
            .performImeAction()

        composeTestRule.waitUntil(10_000) { preferences.autoRemoveDeletedNotesAfterDays.value == 0 }
        assertEquals(0, preferences.autoRemoveDeletedNotesAfterDays.value)
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle") and hasText(offLabel))
            .performScrollTo()
            .assertIsDisplayed()

        // Verify WorkManager periodic work is cancelled when disabled
        composeTestRule.waitUntil(10_000) {
            val infos =
                workManager
                    .getWorkInfosForUniqueWork(NotallyXApplication.AUTO_REMOVE_DELETED_NOTES)
                    .get()
            infos.isEmpty() || infos.all { it.state == WorkInfo.State.CANCELLED }
        }

        // Running AutoRemoveDeletedNotesWorker when days <= 0 should do nothing
        val result0 = runAutoRemoveWorker()
        assertEquals(ListenableWorker.Result.success(), result0)
        runBlocking {
            withContext(Dispatchers.IO) {
                val remainingIds = database.getBaseNoteDao().getAll().map { it.id }.toSet()
                assertTrue(
                    "Note deleted 2 days ago should remain when auto-remove is Off",
                    remainingIds.contains(note2Days.id),
                )
                assertTrue("Active note should remain", remainingIds.contains(activeNote.id))
            }
        }

        // 5. Test Stepper button increments and decrements (Increase & Decrease)
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INCREASE}_$autoRemoveTitle"))
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(10_000) {
            preferences.autoRemoveDeletedNotesAfterDays.value == 1 &&
                composeTestRule
                    .onAllNodes(
                        hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle") and
                            hasText(days1Text)
                    )
                    .fetchSemanticsNodes()
                    .isNotEmpty()
        }
        assertEquals(1, preferences.autoRemoveDeletedNotesAfterDays.value)
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle") and hasText(days1Text))
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_DECREASE}_$autoRemoveTitle"))
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(10_000) { preferences.autoRemoveDeletedNotesAfterDays.value == 0 }
        assertEquals(0, preferences.autoRemoveDeletedNotesAfterDays.value)
        composeTestRule
            .onNode(hasTestTag("${TestTags.STEPPER_INPUT}_$autoRemoveTitle") and hasText(offLabel))
            .performScrollTo()
            .assertIsDisplayed()

        // 6. Verify UI reflected in Deleted screen: noteDeleted2Days should be visible, others not
        composeTestRule.navigateTo(NotallyNavKey.Deleted)
        composeTestRule.waitUntil(10_000) {
            composeTestRule.onAllNodes(hasText(note2DaysTitle)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(note2DaysTitle).assertIsDisplayed()
        composeTestRule.onNodeWithText(note15DaysTitle).assertDoesNotExist()
        composeTestRule.onNodeWithText(note40DaysTitle).assertDoesNotExist()

        // Verify UI reflected in Notes screen: activeNoteOld should be visible
        composeTestRule.navigateTo(NotallyNavKey.Notes)
        composeTestRule.waitUntil(10_000) {
            composeTestRule.onAllNodes(hasText(activeNoteTitle)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(activeNoteTitle).assertIsDisplayed()
    }

    @Test
    fun importNotesDialog_importsGoogleKeepZip() {
        Intents.init()
        try {
            // 1. Create a minimal Google Keep Takeout zip file
            val zipFile = File(context.cacheDir, "test_keep_takeout.zip")
            if (zipFile.exists()) zipFile.delete()

            val keepNoteJson =
                """
                {
                  "color": "DEFAULT",
                  "isTrashed": false,
                  "isPinned": false,
                  "isArchived": false,
                  "textContent": "Imported Google Keep Body",
                  "title": "Imported Keep Note",
                  "userEditedTimestampUsec": 1729518341059120,
                  "createdTimestampUsec": 1729518341059000,
                  "labels": []
                }
                """
                    .trimIndent()

            java.util.zip.ZipOutputStream(java.io.FileOutputStream(zipFile)).use { zos ->
                val entry = java.util.zip.ZipEntry("Takeout/Keep/keep_note.json")
                zos.putNextEntry(entry)
                zos.write(keepNoteJson.toByteArray())
                zos.closeEntry()
            }

            // 2. Intercept ACTION_OPEN_DOCUMENT intent and return the test zip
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
                            data = context.getUriForFile(zipFile)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                    )
                }

            // 3. Navigate to Settings
            composeTestRule.navigateTo(NotallyNavKey.Settings)

            // 4. Scroll to and click "Import from other apps" (R.string.import_other)
            composeTestRule
                .onNodeWithText(context.getString(R.string.import_other))
                .performScrollTo()
                .performClick()

            // 5. In "Choose other app" dialog, select Google Keep
            val keepLabel = context.getString(R.string.google_keep)
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodes(hasText(keepLabel)).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText(keepLabel).performClick()

            // 6. In confirmation dialog, click "Import" (R.string.import_action)
            val importActionLabel = context.getString(R.string.import_action)
            composeTestRule.waitUntil(5_000) {
                composeTestRule
                    .onAllNodes(hasText(importActionLabel) and hasAnyAncestor(isComposeDialog()))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule
                .onNode(hasText(importActionLabel) and hasAnyAncestor(isComposeDialog()))
                .performClick()

            // 7. Wait for import to complete and note to be in database
            waitUntil(15_000) {
                runBlocking {
                    database.getBaseNoteDao().getAll().any { it.title == "Imported Keep Note" }
                }
            }

            // 8. Navigate back to Notes and verify imported note is displayed
            composeTestRule.navigateTo(NotallyNavKey.Notes)
            composeTestRule.waitUntil(10_000) {
                composeTestRule
                    .onAllNodes(hasText("Imported Keep Note"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeTestRule.onNodeWithText("Imported Keep Note").assertIsDisplayed()
        } finally {
            Intents.release()
        }
    }

    @SuppressTest
    @Ignore("Disabled while FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB is false")
    @Test
    fun encryptAndDecryptDatabaseWithPassphrase() {
        initFakeBiometric()
        runBlocking {
            withContext(Dispatchers.Main) {
                database
                    .getBaseNoteDao()
                    .insert(
                        createBaseNote(
                            title = "Crypto Note",
                            body = "Secret Data",
                            labels = listOf("crypto"),
                        )
                    )
            }
            withContext(Dispatchers.IO) { database.checkpoint() }
        }

        // 1. Navigate to Settings
        composeTestRule.navigateTo(NotallyNavKey.Settings)

        // 2. Click Biometric Lock row
        val biometricLockText = context.getString(R.string.biometric_lock)
        composeTestRule.onNodeWithText(biometricLockText).performScrollTo().performClick()

        // 3. Select Enabled and click Save
        composeTestRule
            .onNode(
                hasText(context.getString(R.string.enabled)) and hasAnyAncestor(isComposeDialog())
            )
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.save)).performClick()

        // 4. In first advice dialog, click Continue
        val continueText = context.getString(R.string.continue_)
        composeTestRule.waitUntil(10_000) {
            composeTestRule.onAllNodes(hasText(continueText)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(continueText).performClick()

        // 5. Verify EncryptDatabaseDialog is displayed with advice message and checkbox
        val encryptAdviceText = context.getString(R.string.encrypt_database_advice)
        val encryptViaBiometricText = context.getString(R.string.encrypt_database_via_biometric)
        composeTestRule.waitUntil(10_000) {
            composeTestRule
                .onAllNodes(hasText(encryptAdviceText))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithText(encryptAdviceText).assertIsDisplayed()

        // 6. Check the "Encrypt database via biometric" checkbox in EncryptDatabaseDialog
        composeTestRule.onNodeWithText(encryptViaBiometricText).performClick()

        // 7. Click Continue to trigger SQLCipher encryption
        composeTestRule.onNodeWithText(continueText).performClick()

        // 8. Verify biometric lock with encryption is enabled
        composeTestRule.waitUntilSettingsValue(
            R.string.biometric_lock,
            R.string.biometric_lock_enabled_with_encryption,
        )
        assertTrue(preferences.biometricLockEncryptsDb.value)
        assertTrue(preferences.isLockEnabled)

        // 9. Navigate to Notes, verify note is accessible
        composeTestRule.navigateTo(NotallyNavKey.Notes)
        composeTestRule.waitUntil(10_000) {
            composeTestRule.onAllNodes(hasText("Crypto Note")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Crypto Note").assertIsDisplayed()

        // 10. Disable biometric lock, triggering decryption back to plain SQLite
        composeTestRule.navigateTo(NotallyNavKey.Settings)
        composeTestRule.disableBiometricLock()

        assertFalse(preferences.biometricLockEncryptsDb.value)
        assertFalse(preferences.isLockEnabled)

        // 11. Verify notes still intact after decryption
        composeTestRule.navigateTo(NotallyNavKey.Notes)
        composeTestRule.waitUntil(10_000) {
            composeTestRule.onAllNodes(hasText("Crypto Note")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Crypto Note").assertIsDisplayed()
    }

    @Test
    fun exportBackupViaSaf() {
        val noteTitle = "Backup Note Title"
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(createBaseNote(title = noteTitle, body = "Backup Note Body"))
        }

        Intents.init()
        val exportFile =
            File(context.cacheDir, "manual_backup_saf_test.zip").apply { if (exists()) delete() }

        try {
            val exportUri = context.getUriForFile(exportFile)
            val exportResult =
                Instrumentation.ActivityResult(
                    Activity.RESULT_OK,
                    Intent().apply {
                        data = exportUri
                        addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    },
                )

            intending(
                    allOf(
                        hasAction(Intent.ACTION_CHOOSER),
                        hasExtra(
                            `is`(Intent.EXTRA_INTENT),
                            hasAction(Intent.ACTION_CREATE_DOCUMENT),
                        ),
                    )
                )
                .respondWith(exportResult)

            composeTestRule.navigateTo(NotallyNavKey.Settings)

            // Scroll to and click "Export backup"
            val exportBackupText = context.getString(R.string.export_backup)
            composeTestRule.onNodeWithText(exportBackupText).performScrollTo().performClick()

            // Verify ACTION_CREATE_DOCUMENT intent launched via chooser with ZIP mime type
            intended(
                allOf(
                    hasAction(Intent.ACTION_CHOOSER),
                    hasExtra(
                        `is`(Intent.EXTRA_INTENT),
                        allOf(
                            hasAction(Intent.ACTION_CREATE_DOCUMENT),
                            hasType(MIME_TYPE_ZIP),
                        ),
                    ),
                )
            )

            // Wait until ZIP backup is written to disk
            waitUntil(15_000) { exportFile.exists() && exportFile.length() > 0 }
            assertTrue("Backup zip file should exist", exportFile.exists())
            assertTrue("Backup zip file should not be empty", exportFile.length() > 0)

            // Verify ZIP contents contain database file
            ZipFile(exportFile).use { zip ->
                val entryNames = zip.entries().asSequence().map { it.name }.toList()
                assertTrue(
                    "Backup zip should contain database file",
                    entryNames.any { it.contains(NotallyDatabase.DATABASE_NAME) },
                )
            }
        } finally {
            Intents.release()
            exportFile.delete()
        }
    }

    @Test
    fun changeDateTimeFormat() {
        val testTimestamp = 1700000000000L // Wed Nov 15 2023
        val noteTitle = "Format Test Note"
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        title = noteTitle,
                        body = "Testing timestamp formats",
                        timestamp = testTimestamp,
                        modifiedTimestamp = testTimestamp,
                    )
                )
        }

        composeTestRule.navigateTo(NotallyNavKey.Settings)

        // 1. Open DateTimeFormatDialog for overview
        composeTestRule
            .onNodeWithText(context.getString(R.string.date_format_overview))
            .performScrollTo()
            .performClick()

        // 2. Select Date format: click Date dropdown anchor
        composeTestRule
            .onNode(hasText(context.getString(R.string.date)) and hasAnyAncestor(isComposeDialog()))
            .performClick()

        val targetDateFormat = DateFormat.SHORT_ISO
        composeTestRule
            .onNode(
                hasTestTag(TestTags.DATE_FORMAT_ITEM_PREFIX + targetDateFormat.name) or
                    hasText(targetDateFormat.getText(context))
            )
            .performClick()

        // 3. Select Time format: click Time dropdown anchor
        composeTestRule
            .onNode(hasText(context.getString(R.string.time)) and hasAnyAncestor(isComposeDialog()))
            .performClick()

        val targetTimeFormat = TimeFormat.TWENTY_FOUR_H
        composeTestRule
            .onNode(
                hasTestTag(TestTags.TIME_FORMAT_ITEM_PREFIX + targetTimeFormat.name) or
                    hasText(targetTimeFormat.getText(context))
            )
            .performClick()

        // 4. Save dialog
        composeTestRule
            .onNode(hasText(context.getString(R.string.save)) and hasAnyAncestor(isComposeDialog()))
            .performClick()

        // 5. Verify preferences updated
        assertEquals(targetDateFormat, preferences.dateFormatOverview.value)
        assertEquals(targetTimeFormat, preferences.timeFormatOverview.value)

        // 6. Navigate to Notes overview and verify timestamp format on note card
        composeTestRule.navigateTo(NotallyNavKey.Notes)

        val expectedTimestampString = Date(testTimestamp).format(targetDateFormat, targetTimeFormat)
        composeTestRule.waitUntil(10_000) {
            composeTestRule
                .onAllNodes(hasText(expectedTimestampString, substring = true))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule
            .onNodeWithText(expectedTimestampString, substring = true)
            .assertIsDisplayed()
    }
}
