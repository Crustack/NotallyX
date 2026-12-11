package com.philkes.notallyx.desktop.test

import com.philkes.notallyx.core.database.DatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AppInfo
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.platform.FileStorage
import com.philkes.notallyx.core.platform.Logger
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.TaskScheduler
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.core.ui.platform.PermissionChecker
import com.philkes.notallyx.core.ui.platform.ShareHandler
import com.philkes.notallyx.desktop.DesktopPreferencesStore
import com.philkes.notallyx.desktop.di.desktopAppModules
import com.philkes.notallyx.desktop.reminder.DesktopReminderController
import com.philkes.notallyx.desktop.reminder.DesktopReminderScheduler
import com.philkes.notallyx.feature.media.audio.AudioPlayer
import com.philkes.notallyx.feature.media.audio.AudioRecorder
import com.philkes.notallyx.feature.migration.backup.PdfExporter
import com.philkes.notallyx.feature.reminder.ReminderScheduler
import com.philkes.notallyx.feature.settings.PreferencesUiModel
import java.io.File
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.KoinTest
import org.koin.test.verify.verify

class DesktopDiVerificationTest : KoinTest {

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun verifyDesktopAppModulesGraph() {
        val combinedModule = module { includes(desktopAppModules) }
        combinedModule.verify(
            extraTypes =
                listOf(
                    File::class,
                    PreferencesUiModel::class,
                )
        )
    }

    @Test
    fun desktopAppModules_resolveAllBindingsCleanly() {
        val tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-desktop-di-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
        val isolatedPathModule = module {
            single<PathProvider> { DesktopPathProvider(baseDirOverride = tempDir) }
        }
        val koinApp = koinApplication {
            allowOverride(true)
            modules(desktopAppModules + isolatedPathModule)
        }
        var database: NotallyDatabase? = null
        try {
            val koin = koinApp.koin
            assertNotNull(koin.get<AppInfo>())
            assertNotNull(koin.get<FileStorage>())
            assertNotNull(koin.get<PathProvider>())
            assertNotNull(koin.get<Logger>())
            assertNotNull(koin.get<FilePicker>())
            assertNotNull(koin.get<ShareHandler>())
            assertNotNull(koin.get<PermissionChecker>())
            assertNotNull(koin.get<TaskScheduler>())
            val reminderScheduler = koin.get<ReminderScheduler>()
            val reminderController = koin.get<DesktopReminderController>()
            assertNotNull(reminderScheduler)
            assertNotNull(reminderController)
            assertSame(reminderScheduler, reminderController)
            assert(reminderScheduler is DesktopReminderScheduler)
            assertNotNull(koin.get<AudioPlayer>())
            assertNotNull(koin.get<AudioRecorder>())
            assertNotNull(koin.get<PdfExporter>())
            assertNotNull(koin.get<DesktopPreferencesStore>())
            assertNotNull(koin.get<DatabaseDriverFactory>())

            database = koin.get<NotallyDatabase>()
            assertNotNull(database)
            val dbFlow = koin.get<StateFlow<NotallyDatabase?>>()
            assertSame(database, dbFlow.value)
        } finally {
            runCatching { database?.close() }
            NotallyDatabase.clearInstance()
            koinApp.close()
            tempDir.deleteRecursively()
        }
    }
}
