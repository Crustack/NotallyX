package com.philkes.notallyx.feature.migration.backup

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class ImportExtensionsCleanupTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun `importZip clears databaseFolder in finally even when password is wrong`() = runTest {
        val context = ContextWrapper(ApplicationProvider.getApplicationContext<Context>())
        val databaseFolder = tempFolder.newFolder("backup_staging")
        val dummyDb = tempFolder.newFile("NotallyDatabase").apply { writeText("dummy") }
        val encryptedZip = File(tempFolder.root, "encrypted.zip")
        val params =
            ZipParameters().apply {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
            }
        ZipFile(encryptedZip, "correct_password".toCharArray()).addFile(dummyDb, params)

        context.importZip(
            zipFileUri = Uri.fromFile(encryptedZip),
            databaseFolder = databaseFolder,
            zipPassword = "wrong_password",
            checkDuplicates = false,
        )

        assertThat(databaseFolder.listFiles().orEmpty()).isEmpty()
    }
}
