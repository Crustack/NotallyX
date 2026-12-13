package com.philkes.notallyx.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.common.extensions.SUBFOLDER_IMAGES
import com.philkes.notallyx.core.common.extensions.getExternalMediaDirectory
import com.philkes.notallyx.core.common.extensions.getPrivateAttachmentsRoot
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.test.FakeAndroidKeyStore
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35], shadows = [ShadowContextImplMedia::class])
class PublicFolderSunsetMigrationTest {

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotallyXPreferences.clearInstance()
    }

    @After
    fun tearDown() {
        NotallyXPreferences.clearInstance()
    }

    @Test
    fun migratePublicDataToInternalOnStartupIfNeeded_movesDatabaseAndAttachmentsAndClearsFlag() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = NotallyXPreferences.getInstance(app)
        runBlocking {
            prefs.dataInPublicFolder.update(true)
            prefs.dataInPublicFolder.flow.first { it }
        }

        val externalDb = NotallyDatabase.getExternalDatabaseFile(app)
        externalDb.parentFile?.mkdirs()
        val fakeDbBytes = "SQLite format 3\u0000test-payload".encodeToByteArray()
        externalDb.writeBytes(fakeDbBytes)

        val externalImg = File(app.getExternalMediaDirectory(SUBFOLDER_IMAGES), "legacy.jpg")
        val imgBytes = byteArrayOf(1, 2, 3, 4, 5)
        externalImg.writeBytes(imgBytes)

        val migrated = NotallyDatabase.migratePublicDataToInternalOnStartupIfNeeded(app, prefs)
        assertTrue(migrated)
        runBlocking { prefs.dataInPublicFolder.flow.first { !it } }
        assertFalse(prefs.dataInPublicFolder.value)

        val internalDb = NotallyDatabase.getInternalDatabaseFile(app)
        assertTrue(internalDb.exists())
        assertArrayEquals(fakeDbBytes, internalDb.readBytes())

        val privateImg = File(File(app.getPrivateAttachmentsRoot(), SUBFOLDER_IMAGES), "legacy.jpg")
        assertTrue(privateImg.exists())
        assertArrayEquals(imgBytes, privateImg.readBytes())
    }
}
