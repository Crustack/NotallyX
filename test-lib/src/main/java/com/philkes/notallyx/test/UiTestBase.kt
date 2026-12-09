package com.philkes.notallyx.test

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.test.espresso.ViewInteraction
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.philkes.notallyx.NotallyXApplication
import com.philkes.notallyx.R
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.preference.NotallyXPreferences.Companion.EMPTY_PATH
import com.philkes.notallyx.core.preference.PeriodicBackup
import com.philkes.notallyx.core.security.AuthenticatorProvider
import com.philkes.notallyx.data.model.Folder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

abstract class UiTestBase : KoinComponent {

    val context
        get() = ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext)

    val database: NotallyDatabase
        get() = NotallyDatabase.getDatabase(context).value!!

    val preferences: NotallyXPreferences
        get() = get()

    val toolbarBackButton: ViewInteraction
        get() = R.string.back.byContentDescription()

    @Before
    fun setup() {
        val packageName = context.packageName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
            uiAutomation.grantRuntimePermission(
                packageName,
                Manifest.permission.RECORD_AUDIO,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                uiAutomation.grantRuntimePermission(
                    packageName,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            // Allows your app to set exact alarms without forcing the user to Settings
            device.executeShellCommand("appops set $packageName SCHEDULE_EXACT_ALARM allow")
        }
        preferences.backupsFolder.save(EMPTY_PATH)
        preferences.periodicBackups.save(PeriodicBackup(0, 0))
        preferences.backupOnSave.save(false)
    }

    @After
    open fun tearDown() {
        runCatching {
            runBlocking {
                val db = NotallyDatabase.instance.value ?: NotallyDatabase.getDatabase(context).value
                if (db != null) {
                    val baseNoteDao = db.getBaseNoteDao()
                    Folder.entries.forEach { folder -> baseNoteDao.deleteFrom(folder) }
                    db.getLabelDao().deleteAll()
                }
            }
        }
        runCatching { preferences.reset() }
        runCatching { AuthenticatorProvider.reset() }
        runCatching {
            (context.applicationContext as? NotallyXApplication)?.locked?.value = false
        }
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancelAll()
        }
        runCatching { context.cacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
    }
}
