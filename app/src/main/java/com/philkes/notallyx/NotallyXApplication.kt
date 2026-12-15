package com.philkes.notallyx

import android.app.Activity
import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import cat.ereza.customactivityoncrash.config.CaocConfig
import com.google.android.material.color.DynamicColors
import com.philkes.notallyx.NotallyXApplication.Companion.AUTO_REMOVE_DELETED_NOTES
import com.philkes.notallyx.NotallyXApplication.Companion.TAG
import com.philkes.notallyx.core.common.error.PidCrashDataCollector
import com.philkes.notallyx.core.common.extensions.log
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.BiometricLock
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.preference.NotallyXPreferences.Companion.EMPTY_PATH
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.preference.withPrevious
import com.philkes.notallyx.core.security.UnlockReceiver
import com.philkes.notallyx.core.ui.extensions.setEnabledSecureFlag
import com.philkes.notallyx.di.appModules
import com.philkes.notallyx.feature.main.routes.settings.AutoRemoveDeletedNotesWorker
import com.philkes.notallyx.feature.migration.backup.AUTO_BACKUP_WORK_NAME
import com.philkes.notallyx.feature.migration.backup.autoBackupOnSave
import com.philkes.notallyx.feature.migration.backup.autoBackupOnSaveFileExists
import com.philkes.notallyx.feature.migration.backup.cancelAutoBackup
import com.philkes.notallyx.feature.migration.backup.containsNonCancelled
import com.philkes.notallyx.feature.migration.backup.createBackup
import com.philkes.notallyx.feature.migration.backup.isEqualTo
import com.philkes.notallyx.feature.migration.backup.modifiedNoteBackupExists
import com.philkes.notallyx.feature.migration.backup.performCheckBackupOnSave
import com.philkes.notallyx.feature.migration.backup.scheduleAutoBackup
import com.philkes.notallyx.feature.migration.backup.updateAutoBackup
import com.philkes.notallyx.feature.reminder.PinnedNotificationManager
import com.philkes.notallyx.feature.widget.NoteWidget
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class NotallyXApplication : Application(), Application.ActivityLifecycleCallbacks {

    private val applicationScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var preferences: NotallyXPreferences
    private var unlockReceiver: UnlockReceiver? = null
    private var startedActivityCount = 0

    val locked = MutableStateFlow(true)

    override fun onCreate() {
        super.onCreate()
        com.philkes.notallyx.core.platform.AppInfoProvider.current =
            com.philkes.notallyx.core.platform.AndroidAppInfo()
        com.philkes.notallyx.core.security.AuthenticatorProvider.factory = {
            com.philkes.notallyx.core.security.SystemBiometricAuthenticator()
        }
        com.philkes.notallyx.core.security.AuthenticatorProvider.reset()
        com.philkes.notallyx.feature.migration.backup.AutoBackupHandler.onCheckBackupOnSave =
            { context, prefs, note, forceFullBackup ->
                val wrapper = context as? ContextWrapper ?: ContextWrapper(context)
                wrapper.performCheckBackupOnSave(prefs, note, forceFullBackup)
            }
        if (GlobalContext.getOrNull() == null) {
            startKoin {
                androidLogger(Level.DEBUG)
                androidContext(this@NotallyXApplication)
                workManagerFactory()
                modules(appModules)
            }
        }
        GlobalContext.get().getOrNull<com.philkes.notallyx.core.platform.Logger>()?.let {
            com.philkes.notallyx.core.platform.AppLogger.delegate = it
        }
        CaocConfig.Builder.create().customCrashDataCollector(PidCrashDataCollector()).apply()
        registerActivityLifecycleCallbacks(this)
        preferences = NotallyXPreferences.getInstance(this)
        if (preferences.useDynamicColors.value) {
            if (DynamicColors.isDynamicColorAvailable()) {
                DynamicColors.applyToActivitiesIfAvailable(this)
            }
        } else {
            setTheme(R.style.AppTheme)
        }
        if (isTestRunner()) return
        applicationScope.launch {
            NotallyDatabase.instance.filterNotNull().distinctUntilChanged().collect {
                runCatching {
                    GlobalContext.get()
                        .getOrNull<com.philkes.notallyx.feature.sync.SyncCoordinator>()
                        ?.startObservingDatabase()
                }
            }
        }
        runOnIODispatcher {
            com.philkes.notallyx.feature.migration.backup.CacheCleanupManager.sweepOrphanedCache(
                cacheDir
            )
        }
        restorePinnedNotifications()

        applicationScope.launch {
            preferences.theme.flow.withPrevious().collect { (oldTheme, theme) ->
                if (!isInstrumentationTest()) {
                    when (theme) {
                        Theme.DARK,
                        Theme.SUPER_DARK ->
                            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)

                        Theme.LIGHT ->
                            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)

                        Theme.FOLLOW_SYSTEM ->
                            AppCompatDelegate.setDefaultNightMode(
                                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                            )
                    }
                }
                if (oldTheme != null) {
                    NoteWidget.updateWidgets(this@NotallyXApplication)
                }
            }
        }

        applicationScope.launch {
            preferences.backupsFolder.flow.withPrevious().collect {
                (backupFolderBefore, backupFolder) ->
                checkUpdatePeriodicBackup(
                    backupFolderBefore,
                    backupFolder,
                    preferences.periodicBackups.value.periodInDays.toLong(),
                    execute = true,
                )
                checkUpdateAutoBackupOnSave(backupFolderBefore, backupFolder)
            }
        }

        applicationScope.launch {
            preferences.periodicBackups.flow.collect { value ->
                val backupFolder = preferences.backupsFolder.value
                checkUpdatePeriodicBackup(backupFolder, backupFolder, value.periodInDays.toLong())
            }
        }

        applicationScope.launch {
            preferences.autoRemoveDeletedNotesAfterDays.flow.collect { value ->
                checkUpdateAutoRemoveOldDeletedNotes(value)
            }
        }

        val filter = IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF) }
        applicationScope.launch {
            preferences.biometricLock.flow.collect { biometricLock ->
                if (biometricLock == BiometricLock.ENABLED) {
                    if (unlockReceiver == null) {
                        unlockReceiver = UnlockReceiver(this@NotallyXApplication)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            registerReceiver(unlockReceiver, filter, RECEIVER_NOT_EXPORTED)
                        } else {
                            registerReceiver(unlockReceiver, filter)
                        }
                    }
                } else {
                    unlockReceiver?.let { unregisterReceiver(it) }
                    unlockReceiver = null
                    if (locked.value) {
                        locked.value = false
                    }
                }
            }
        }

        applicationScope.launch {
            locked.collect { NoteWidget.updateWidgets(this@NotallyXApplication) }
        }

        applicationScope.launch {
            preferences.backupPassword.flow.withPrevious().collect {
                (previousBackupPassword, backupPassword) ->
                if (preferences.backupOnSave.value) {
                    val backupPath = preferences.backupsFolder.value
                    if (backupPath != EMPTY_PATH && hasBackupFolderWritePermission(backupPath)) {
                        if (
                            !modifiedNoteBackupExists(backupPath) ||
                                (previousBackupPassword != null &&
                                    previousBackupPassword != backupPassword)
                        ) {
                            runOnIODispatcher {
                                autoBackupOnSave(
                                    backupPath,
                                    savedNote = null,
                                    password = backupPassword,
                                    previousPassword = previousBackupPassword ?: backupPassword,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun folderChanged(folderBefore: String?, folderAfter: String): Boolean {
        return !(folderBefore == null || folderAfter == EMPTY_PATH) && folderBefore != folderAfter
    }

    internal fun restorePinnedNotifications() {
        val database =
            try {
                NotallyDatabase.getDatabase(this@NotallyXApplication)
            } catch (e: Exception) {
                log(
                    TAG,
                    "Could not restore pinned notifications since failed to get database",
                    throwable = e,
                )
                return
            }
        runOnIODispatcher {
            val allPinnedToStatusNotes =
                try {
                    database.value!!.getBaseNoteDao().getAllPinnedToStatusNotes()
                } catch (e: Exception) {
                    log(TAG, "Could not restore pinned notifications", throwable = e)
                    return@runOnIODispatcher
                }
            allPinnedToStatusNotes.forEach { note ->
                if (note.isPinnedToStatus) {
                    PinnedNotificationManager.notify(this@NotallyXApplication, note)
                }
            }
            Log.d(TAG, "Restored ${allPinnedToStatusNotes.size} pinned notifications")
        }
    }

    private fun hasBackupFolderWritePermission(backupFolder: String): Boolean {
        if (backupFolder == EMPTY_PATH) return false
        val uri = android.net.Uri.parse(backupFolder)
        if (uri.scheme != android.content.ContentResolver.SCHEME_CONTENT) return true
        return contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == uri && perm.isWritePermission
        }
    }

    private fun checkUpdatePeriodicBackup(
        backupFolderBefore: String?,
        backupFolder: String,
        periodInDays: Long,
        execute: Boolean = false,
    ) {
        val workManager = getWorkManagerSafe() ?: return
        applicationScope.launch {
            val workInfos = workManager.getWorkInfosForUniqueWorkFlow(AUTO_BACKUP_WORK_NAME).first()
            if (
                backupFolder == EMPTY_PATH ||
                    periodInDays < 1 ||
                    !hasBackupFolderWritePermission(backupFolder)
            ) {
                if (workInfos?.containsNonCancelled() == true) {
                    workManager.cancelAutoBackup()
                }
            } else if (
                workInfos.isNullOrEmpty() ||
                    workInfos.all { it.state == WorkInfo.State.CANCELLED } ||
                    folderChanged(backupFolderBefore, backupFolder)
            ) {
                workManager.scheduleAutoBackup(this@NotallyXApplication, periodInDays)
                if (execute) {
                    runOnIODispatcher { createBackup() }
                }
            } else if (
                workInfos.first().periodicityInfo?.isEqualTo(periodInDays, TimeUnit.DAYS) == false
            ) {
                workManager.updateAutoBackup(workInfos, periodInDays)
                if (execute) {
                    runOnIODispatcher { createBackup() }
                }
            }
        }
    }

    private fun checkUpdateAutoBackupOnSave(backupFolderBefore: String?, backupFolder: String) {
        if (
            !preferences.backupOnSave.value ||
                backupFolder == EMPTY_PATH ||
                !hasBackupFolderWritePermission(backupFolder)
        ) {
            return
        }
        val initialBackupMissing =
            backupFolderBefore == null && !autoBackupOnSaveFileExists(backupFolder)
        if (initialBackupMissing || folderChanged(backupFolderBefore, backupFolder)) {
            runOnIODispatcher {
                autoBackupOnSave(backupFolder, preferences.backupPassword.value, null)
            }
        }
    }

    private fun checkUpdateAutoRemoveOldDeletedNotes(days: Int) {
        val workManager = getWorkManagerSafe() ?: return
        if (days > 0) {
            workManager.scheduleAutoRemoveOldDeletedNotes(this)
        } else {
            workManager.cancelAutoRemoveOldDeletedNotes()
        }
    }

    private fun getWorkManagerSafe(): WorkManager? {
        return try {
            WorkManager.getInstance(this)
        } catch (e: Exception) {
            // TODO: Happens when ErrorActivity is launched
            null
        }
    }

    private fun <T> runOnIODispatcher(block: suspend CoroutineScope.() -> T) {
        MainScope().launch { withContext(Dispatchers.IO, block) }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        activity.setEnabledSecureFlag(preferences.secureFlag.value)
    }

    override fun onActivityStarted(activity: Activity) {
        if (startedActivityCount == 0 && !isTestRunner()) {
            runCatching {
                GlobalContext.getOrNull()
                    ?.getOrNull<com.philkes.notallyx.feature.sync.SyncCoordinator>()
                    ?.onAppForegrounded()
            }
        }
        startedActivityCount++
    }

    override fun onActivityResumed(activity: Activity) {}

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityStopped(activity: Activity) {
        startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {}

    companion object {
        const val TAG = "NotallyXApplication"
        const val AUTO_REMOVE_DELETED_NOTES = "com.philkes.notallyx.AutoRemoveDeletedNotes"

        fun isTestRunner(): Boolean {
            return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        }

        fun isInstrumentationTest(): Boolean {
            return try {
                Class.forName("androidx.test.platform.app.InstrumentationRegistry") != null
            } catch (_: Throwable) {
                false
            }
        }
    }
}

fun WorkManager.scheduleAutoRemoveOldDeletedNotes(context: ContextWrapper) {
    Log.d(TAG, "Scheduling auto removal of old deleted notes")
    val request =
        PeriodicWorkRequest.Builder(AutoRemoveDeletedNotesWorker::class.java, 1, TimeUnit.DAYS)
            .build()
    try {
        enqueueUniquePeriodicWork(
            AUTO_REMOVE_DELETED_NOTES,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    } catch (e: IllegalStateException) {
        // only happens in Unit-Tests
        context.log(TAG, "Scheduling auto removal of old deleted notes failed", throwable = e)
    }
}

fun WorkManager.cancelAutoRemoveOldDeletedNotes() {
    Log.d(TAG, "Cancelling auto removal of old deleted notes")
    cancelUniqueWork(AUTO_REMOVE_DELETED_NOTES)
}
