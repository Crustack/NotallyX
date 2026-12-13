package com.philkes.notallyx.desktop.di

import com.philkes.notallyx.core.database.DatabaseDriverFactory
import com.philkes.notallyx.core.database.DesktopDatabaseDriverFactory
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AppInfo
import com.philkes.notallyx.core.platform.DesktopFileStorage
import com.philkes.notallyx.core.platform.DesktopLogger
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.platform.FileStorage
import com.philkes.notallyx.core.platform.Logger
import com.philkes.notallyx.core.platform.NoOpTaskScheduler
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.TaskScheduler
import com.philkes.notallyx.core.preference.DesktopSecurePreferencesStore
import com.philkes.notallyx.core.preference.SecurePreferencesStore
import com.philkes.notallyx.core.ui.platform.DesktopFilePicker
import com.philkes.notallyx.core.ui.platform.DesktopPermissionChecker
import com.philkes.notallyx.core.ui.platform.DesktopShareHandler
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.core.ui.platform.PermissionChecker
import com.philkes.notallyx.core.ui.platform.ShareHandler
import com.philkes.notallyx.desktop.DesktopAppInfo
import com.philkes.notallyx.desktop.DesktopCommandBus
import com.philkes.notallyx.desktop.DesktopPreferencesStore
import com.philkes.notallyx.desktop.DesktopWindowStateStore
import com.philkes.notallyx.desktop.reminder.ComposeDesktopNotificationStringsProvider
import com.philkes.notallyx.desktop.reminder.DesktopClock
import com.philkes.notallyx.desktop.reminder.DesktopNotificationPresenter
import com.philkes.notallyx.desktop.reminder.DesktopNotificationPresenterFactory
import com.philkes.notallyx.desktop.reminder.DesktopNotificationStringsProvider
import com.philkes.notallyx.desktop.reminder.DesktopReminderController
import com.philkes.notallyx.desktop.reminder.DesktopReminderScheduler
import com.philkes.notallyx.desktop.reminder.DesktopReminderStateStore
import com.philkes.notallyx.desktop.reminder.FileDesktopReminderStateStore
import com.philkes.notallyx.desktop.sync.DesktopSyncBackgroundScheduler
import com.philkes.notallyx.feature.editor.AttachmentStorageHelper
import com.philkes.notallyx.feature.media.audio.AudioPlayer
import com.philkes.notallyx.feature.media.audio.AudioRecorder
import com.philkes.notallyx.feature.media.audio.JvmAudioPlayer
import com.philkes.notallyx.feature.media.audio.NoOpAudioRecorder
import com.philkes.notallyx.feature.migration.backup.DesktopPdfExporter
import com.philkes.notallyx.feature.migration.backup.PdfExporter
import com.philkes.notallyx.feature.reminder.ReminderScheduler
import com.philkes.notallyx.feature.sync.DataStoreSyncConfigStore
import com.philkes.notallyx.feature.sync.DefaultSyncCoordinator
import com.philkes.notallyx.feature.sync.SyncBackgroundScheduler
import com.philkes.notallyx.feature.sync.SyncConfigStore
import com.philkes.notallyx.feature.sync.SyncCoordinator
import com.philkes.notallyx.feature.sync.crypto.JvmSyncCrypto
import com.philkes.notallyx.feature.sync.crypto.SyncCrypto
import com.philkes.notallyx.feature.sync.engine.SyncEngine
import com.philkes.notallyx.feature.sync.webdav.LocalFolderSyncClient
import com.philkes.notallyx.feature.sync.webdav.OkHttpWebDavClient
import com.philkes.notallyx.feature.sync.webdav.RoutingSyncClient
import com.philkes.notallyx.feature.sync.webdav.SmbSyncClient
import com.philkes.notallyx.feature.sync.webdav.WebDavClient
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.context.GlobalContext
import org.koin.dsl.module

val desktopPlatformModule = module {
    single<DesktopAppInfo> { DesktopAppInfo() }
    single<AppInfo> { get<DesktopAppInfo>() }
    single<FileStorage> { DesktopFileStorage() }
    single<PathProvider> { DesktopPathProvider(appName = get<DesktopAppInfo>().appDataDirName) }
    single<Logger> { DesktopLogger(get()) }
    single<FilePicker> { DesktopFilePicker() }
    single<ShareHandler> { DesktopShareHandler() }
    single<PermissionChecker> { DesktopPermissionChecker() }
    single<TaskScheduler> { NoOpTaskScheduler() }
    single<DesktopClock> { DesktopClock { System.currentTimeMillis() } }
    single<DesktopReminderStateStore> { FileDesktopReminderStateStore(get()) }
    single<DesktopNotificationStringsProvider> { ComposeDesktopNotificationStringsProvider() }
    single<DesktopNotificationPresenter> {
        DesktopNotificationPresenterFactory.create(
            pathProvider = get(),
            appName = get<DesktopAppInfo>().appName,
        )
    }
    single<DesktopReminderScheduler> {
        DesktopReminderScheduler(
            database = get(),
            stateStore = get(),
            presenter = get(),
            stringsProvider = get(),
            clock = get(),
        )
    }
    single<DesktopReminderController> { get<DesktopReminderScheduler>() }
    single<ReminderScheduler> { get<DesktopReminderScheduler>() }
    factory<AudioPlayer> { JvmAudioPlayer() }
    single<AudioRecorder> { NoOpAudioRecorder() }
    single<AttachmentStorageHelper> {
        AttachmentStorageHelper(
            pathProvider = get(),
            fileStorage = get(),
            database = get(),
            validateImage = { file ->
                runCatching { ImageIO.read(file) != null }.getOrDefault(false)
            },
            probeAudioDurationMs = JvmAudioPlayer::probeDurationMs,
        )
    }
    single<PdfExporter> { DesktopPdfExporter() }
    single<DesktopPreferencesStore> { DesktopPreferencesStore(get()) }
    single<DesktopWindowStateStore> { DesktopWindowStateStore(get()) }
    single<DesktopCommandBus> { DesktopCommandBus() }
    single<SecurePreferencesStore> { DesktopSecurePreferencesStore(get()) }
    single<WebDavClient> {
        RoutingSyncClient(
            webDavClient = OkHttpWebDavClient(),
            localFolderClient = LocalFolderSyncClient(),
            smbClient = SmbSyncClient(),
        )
    }
    single<SyncCrypto> { JvmSyncCrypto() }
    single<SyncConfigStore> { DataStoreSyncConfigStore(get()) }
    single<DesktopSyncBackgroundScheduler> { DesktopSyncBackgroundScheduler() }
    single<SyncBackgroundScheduler> { get<DesktopSyncBackgroundScheduler>() }
    single<SyncCoordinator> {
        DefaultSyncCoordinator(
            databaseProvider = {
                GlobalContext.getOrNull()?.getOrNull<NotallyDatabase>()
                    ?: NotallyDatabase.instance.value
            },
            webDavClient = get(),
            syncEngineFactory = { db ->
                SyncEngine(
                    database = db,
                    webDavClient = get(),
                    crypto = get(),
                    pathProvider = get(),
                )
            },
            configStore = get(),
            securePreferencesStore = get(),
            backgroundScheduler = get(),
        )
    }
}

val desktopDatabaseModule = module {
    single<DatabaseDriverFactory> { DesktopDatabaseDriverFactory(get()) }
    single<NotallyDatabase> {
        val driverFactory: DatabaseDriverFactory = get()
        NotallyDatabase.createDatabase(driverFactory).also { db ->
            NotallyDatabase.postInstance(db)
        }
    }
    single<StateFlow<NotallyDatabase?>> {
        get<NotallyDatabase>()
        NotallyDatabase.instance
    }
}

val desktopAppModules = listOf(desktopPlatformModule, desktopDatabaseModule)
