package com.philkes.notallyx.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.database.NotallyDatabase.Companion.setupEncryption
import com.philkes.notallyx.core.preference.BiometricLock
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.test.FakeAndroidKeyStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class NotallyDatabaseTest {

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
    fun biometricLockEncryptsDb_defaultIsFalse() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val preferences = NotallyXPreferences.getInstance(application)
        assertFalse(preferences.biometricLockEncryptsDb.value)
    }

    @Test
    fun setupEncryption_whenBiometricLockEncryptsDbIsFalse_doesNotEnableEncryptionOrModifyPreferences() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val preferences = NotallyXPreferences.getInstance(application)
        runBlocking {
            preferences.biometricLockEncryptsDb.update(false)
            preferences.biometricLock.update(BiometricLock.ENABLED)
            preferences.biometricLock.flow.first { it == BiometricLock.ENABLED }
        }

        val builder = NotallyDatabase.builder(application, false)
        builder.setupEncryption(application, preferences, BiometricLock.ENABLED)

        assertEquals(BiometricLock.ENABLED, preferences.biometricLock.value)
    }
}
