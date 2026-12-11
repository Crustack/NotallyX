package com.philkes.notallyx.desktop

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LabelOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.ui.NavDisplay
import com.philkes.notallyx.Res
import com.philkes.notallyx.archived
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.ui.platform.ShareHandler
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.deleted
import com.philkes.notallyx.desktop.reminder.DesktopReminderAlertOverlay
import com.philkes.notallyx.desktop.reminder.DesktopReminderController
import com.philkes.notallyx.desktop.reminder.DesktopReminderNavigationTarget
import com.philkes.notallyx.feature.editor.EditListRoute
import com.philkes.notallyx.feature.editor.EditNoteRoute
import com.philkes.notallyx.feature.labels.LabelsRoute
import com.philkes.notallyx.feature.main.routes.archived.ArchivedRoute
import com.philkes.notallyx.feature.main.routes.deleted.DeletedRoute
import com.philkes.notallyx.feature.main.routes.labels.UnlabeledRoute
import com.philkes.notallyx.feature.main.routes.notes.NotesRoute
import com.philkes.notallyx.feature.main.routes.picknote.CommonPickNoteRoute
import com.philkes.notallyx.feature.main.routes.search.SearchRoute
import com.philkes.notallyx.feature.media.audio.AudioPlayer
import com.philkes.notallyx.feature.media.audio.CommonPlayAudioRoute
import com.philkes.notallyx.feature.media.image.CommonViewImageRoute
import com.philkes.notallyx.feature.reminder.CommonNoteRemindersRoute
import com.philkes.notallyx.feature.reminder.RemindersRoute
import com.philkes.notallyx.feature.settings.SettingsRoute
import com.philkes.notallyx.feature.settings.toNoteCardDisplayConfig
import com.philkes.notallyx.feature.sync.SyncCoordinator
import com.philkes.notallyx.feature.sync.SyncSettingsRoute
import com.philkes.notallyx.feature.sync.syncStatusTitle
import com.philkes.notallyx.labels
import com.philkes.notallyx.navigation.AudioDeletedResult
import com.philkes.notallyx.navigation.ImagesDeletedResult
import com.philkes.notallyx.navigation.ListDetailScene
import com.philkes.notallyx.navigation.LocalNavigator
import com.philkes.notallyx.navigation.Navigator
import com.philkes.notallyx.navigation.NotallyNavKey
import com.philkes.notallyx.navigation.PickedNoteResult
import com.philkes.notallyx.navigation.RemindersUpdatedResult
import com.philkes.notallyx.navigation.rememberListDetailSceneStrategy
import com.philkes.notallyx.navigation.rememberNavigationState
import com.philkes.notallyx.notes
import com.philkes.notallyx.open_documentation_failed
import com.philkes.notallyx.reminder_note_not_found
import com.philkes.notallyx.reminders
import com.philkes.notallyx.search
import com.philkes.notallyx.settings
import com.philkes.notallyx.unlabeled
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.GlobalContext

@Composable
fun DesktopNavDisplay(
    database: NotallyDatabase = remember {
        GlobalContext.get().getOrNull<NotallyDatabase>() ?: NotallyDatabase.instance.value!!
    },
    preferencesStore: DesktopPreferencesStore = remember {
        GlobalContext.get().getOrNull<DesktopPreferencesStore>()
            ?: DesktopPreferencesStore(DesktopPathProvider())
    },
    reminderController: DesktopReminderController? = remember {
        GlobalContext.getOrNull()?.getOrNull<DesktopReminderController>()
    },
    onBringWindowToFront: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val preferences by preferencesStore.preferences.collectAsState()
    val displayConfig = remember(preferences) { preferences.toNoteCardDisplayConfig() }

    val navigationState = rememberNavigationState(startRoute = NotallyNavKey.Notes)
    val navigator = remember(navigationState) { Navigator(navigationState) }
    val listDetailStrategy = rememberListDetailSceneStrategy<NavKey>()

    val noteDao = remember(database) { database.getBaseNoteDao() }
    val labelDao = remember(database) { database.getLabelDao() }
    val commonDao = remember(database) { database.getCommonDao() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val showMessage: (String) -> Unit =
        remember(scope, snackbarHostState) {
            { message -> scope.launch { snackbarHostState.showSnackbar(message) } }
        }
    val openDocsFailedMessage = stringResource(Res.string.open_documentation_failed)
    val reminderNoteNotFoundMessage = stringResource(Res.string.reminder_note_not_found)
    val reminderAlerts = reminderController?.inAppAlerts?.collectAsState()?.value ?: emptyList()

    LaunchedEffect(reminderController, noteDao, navigator, reminderNoteNotFoundMessage) {
        reminderController?.navigationRequests?.collect { target ->
            onBringWindowToFront()
            when (target) {
                is DesktopReminderNavigationTarget.OpenRemindersOverview -> {
                    navigator.navigate(NotallyNavKey.Reminders)
                }
                is DesktopReminderNavigationTarget.OpenNote -> {
                    val existing = withContext(Dispatchers.IO) { noteDao.get(target.noteId) }
                    if (existing == null || existing.folder == Folder.DELETED) {
                        showMessage(reminderNoteNotFoundMessage)
                    } else {
                        val dest =
                            if (existing.type == Type.LIST) {
                                NotallyNavKey.EditList(noteId = existing.id)
                            } else {
                                NotallyNavKey.EditNote(noteId = existing.id)
                            }
                        navigator.navigate(dest)
                    }
                }
            }
        }
    }
    val openExternalUrl: (String) -> Unit =
        remember(openDocsFailedMessage, showMessage) {
            { url ->
                val shareHandler = GlobalContext.getOrNull()?.getOrNull<ShareHandler>()
                val opened = shareHandler?.openUrl(url) == true
                if (!opened) {
                    showMessage(openDocsFailedMessage)
                }
            }
        }
    val decodeImageDimensions: (java.io.File) -> Pair<Int, Int>? = remember {
        { file -> runCatching { ImageIO.read(file)?.let { it.width to it.height } }.getOrNull() }
    }

    val keyboardModifier =
        Modifier.focusRequester(focusRequester).focusable().onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                if ((event.isCtrlPressed || event.isMetaPressed) && event.key == Key.N) {
                    navigator.navigate(NotallyNavKey.EditNote(noteId = 0L))
                    true
                } else if (event.key == Key.Escape) {
                    if (drawerState.isOpen) {
                        scope.launch { drawerState.close() }
                        true
                    } else {
                        navigator.goBack()
                    }
                } else {
                    false
                }
            } else {
                false
            }
        }

    LaunchedEffect(navigator.currentRoute) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    NotallyXTheme(theme = preferences.theme) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(280.dp).testTag(TestTags.NAV_DRAWER)) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "NotallyX",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(8.dp))

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Description, contentDescription = null) },
                        label = { Text(stringResource(Res.string.notes)) },
                        selected = navigator.currentTopLevelRoute == NotallyNavKey.Notes,
                        onClick = {
                            navigator.navigate(NotallyNavKey.Notes)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Search, contentDescription = null) },
                        label = { Text(stringResource(Res.string.search)) },
                        selected = navigator.currentRoute is NotallyNavKey.Search,
                        onClick = {
                            navigator.navigate(NotallyNavKey.Search())
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null) },
                        label = { Text(stringResource(Res.string.labels)) },
                        selected = navigator.currentTopLevelRoute == NotallyNavKey.Labels,
                        onClick = {
                            navigator.navigate(NotallyNavKey.Labels)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.LabelOff, contentDescription = null) },
                        label = { Text(stringResource(Res.string.unlabeled)) },
                        selected = navigator.currentTopLevelRoute == NotallyNavKey.Unlabeled,
                        onClick = {
                            navigator.navigate(NotallyNavKey.Unlabeled)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Notifications, contentDescription = null) },
                        label = { Text(stringResource(Res.string.reminders)) },
                        selected = navigator.currentTopLevelRoute == NotallyNavKey.Reminders,
                        onClick = {
                            navigator.navigate(NotallyNavKey.Reminders)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Archive, contentDescription = null) },
                        label = { Text(stringResource(Res.string.archived)) },
                        selected = navigator.currentTopLevelRoute == NotallyNavKey.Archived,
                        onClick = {
                            navigator.navigate(NotallyNavKey.Archived)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        label = { Text(stringResource(Res.string.deleted)) },
                        selected = navigator.currentTopLevelRoute == NotallyNavKey.Deleted,
                        onClick = {
                            navigator.navigate(NotallyNavKey.Deleted)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text(stringResource(Res.string.settings)) },
                        selected = navigator.currentTopLevelRoute == NotallyNavKey.Settings,
                        onClick = {
                            navigator.navigate(NotallyNavKey.Settings)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
            },
            modifier = modifier.fillMaxSize().then(keyboardModifier),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                val entryProvider =
                    entryProvider<NavKey> {
                        entry<NotallyNavKey.Notes>(metadata = ListDetailScene.listPane()) {
                            val imageRoot = remember {
                                GlobalContext.getOrNull()
                                    ?.getOrNull<com.philkes.notallyx.core.platform.PathProvider>()
                                    ?.getMediaDirectory("Images")
                            }
                            NotesRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfig,
                                isGrid = preferences.notesView == NotesView.GRID,
                                notesSort = preferences.notesSort,
                                imageRoot = imageRoot,
                                userPreferences = preferences,
                                onUpdatePreferences = { update ->
                                    preferencesStore.updatePreferences(update)
                                },
                                onNotesSortChanged = { sort ->
                                    preferencesStore.updatePreferences { it.copy(notesSort = sort) }
                                },
                                onToggleGrid = { isGrid ->
                                    preferencesStore.updatePreferences {
                                        it.copy(
                                            notesView =
                                                if (isGrid) NotesView.GRID else NotesView.LIST
                                        )
                                    }
                                },
                                onOpenNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = it))
                                },
                                onOpenList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = it))
                                },
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onCreateNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = 0L))
                                },
                                onCreateList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = 0L))
                                },
                            )
                        }

                        entry<NotallyNavKey.Unlabeled>(metadata = ListDetailScene.listPane()) {
                            UnlabeledRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfig,
                                onOpenNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = it))
                                },
                                onOpenList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = it))
                                },
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                            )
                        }

                        entry<NotallyNavKey.DisplayLabel>(
                            metadata = ListDetailScene.listPane(isTopLevel = false)
                        ) { key ->
                            SearchRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfig,
                                initialKeyword = key.label,
                                initialFolder = Folder.NOTES,
                                onOpenNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = it))
                                },
                                onOpenList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = it))
                                },
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.Search>(
                            metadata = ListDetailScene.listPane(isTopLevel = false)
                        ) { key ->
                            SearchRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfig,
                                initialKeyword = key.initialLabel ?: "",
                                initialFolder = key.initialFolder ?: Folder.NOTES,
                                onOpenNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = it))
                                },
                                onOpenList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = it))
                                },
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.Labels>(metadata = ListDetailScene.topLevel()) {
                            LabelsRoute(
                                labelDao = labelDao,
                                commonDao = commonDao,
                                onBack = { navigator.goBack() },
                                onLabelClick = { label ->
                                    navigator.navigate(NotallyNavKey.Search(initialLabel = label))
                                },
                                onOpenUrl = openExternalUrl,
                            )
                        }

                        entry<NotallyNavKey.Reminders>(metadata = ListDetailScene.listPane()) {
                            RemindersRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfig,
                                onOpenNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = it))
                                },
                                onOpenList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = it))
                                },
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenUrl = openExternalUrl,
                            )
                        }

                        entry<NotallyNavKey.Archived>(metadata = ListDetailScene.listPane()) {
                            ArchivedRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfig,
                                onOpenNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = it))
                                },
                                onOpenList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = it))
                                },
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.Deleted>(metadata = ListDetailScene.listPane()) {
                            DeletedRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfig,
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.Settings>(metadata = ListDetailScene.topLevel()) {
                            val filePicker: com.philkes.notallyx.core.ui.platform.FilePicker =
                                org.koin.mp.KoinPlatform.getKoin().get()
                            val fileStorage: com.philkes.notallyx.core.platform.FileStorage =
                                org.koin.mp.KoinPlatform.getKoin().get()
                            val syncCoordinator = remember {
                                GlobalContext.getOrNull()?.getOrNull<SyncCoordinator>()
                            }
                            val syncStatus = syncCoordinator?.status?.collectAsState()?.value
                            val syncSubtitle = syncStatus?.let { syncStatusTitle(it) }
                            SettingsRoute(
                                database = database,
                                initialPreferences = preferences,
                                onPreferencesChanged = { updated ->
                                    preferencesStore.setPreferences(updated)
                                },
                                onOpenSyncSettings = {
                                    navigator.navigate(NotallyNavKey.SyncSettings)
                                },
                                syncStatusSubtitle = syncSubtitle,
                                onOpenUrl = openExternalUrl,
                                onExportSettings = {
                                    scope.launch {
                                        val uri =
                                            filePicker.createDocument(
                                                "NotallyX_Settings.json",
                                                "application/json",
                                            ) ?: return@launch
                                        kotlinx.coroutines.withContext(
                                            kotlinx.coroutines.Dispatchers.IO
                                        ) {
                                            fileStorage
                                                .openOutputStream(uri)
                                                ?.bufferedWriter()
                                                ?.use { it.write(preferencesStore.exportToJson()) }
                                        }
                                    }
                                },
                                onImportSettings = {
                                    scope.launch {
                                        val uri =
                                            filePicker.pickFile(listOf("application/json"))
                                                ?: return@launch
                                        val jsonContent =
                                            kotlinx.coroutines.withContext(
                                                kotlinx.coroutines.Dispatchers.IO
                                            ) {
                                                fileStorage
                                                    .openInputStream(uri)
                                                    ?.bufferedReader()
                                                    ?.use { it.readText() }
                                            } ?: return@launch
                                        preferencesStore.importFromJson(jsonContent)
                                    }
                                },
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.SyncSettings>(metadata = ListDetailScene.topLevel()) {
                            val koin = GlobalContext.get()
                            val filePicker: com.philkes.notallyx.core.ui.platform.FilePicker =
                                koin.get()
                            val fileStorage: com.philkes.notallyx.core.platform.FileStorage =
                                koin.get()
                            SyncSettingsRoute(
                                syncCoordinator = koin.get(),
                                securePreferencesStore = koin.get(),
                                onBack = { navigator.goBack() },
                                onPickLocalFolder = { onPicked ->
                                    scope.launch {
                                        val picked = filePicker.pickDirectory() ?: return@launch
                                        onPicked(
                                            picked.uriString,
                                            fileStorage.toReadablePath(picked),
                                        )
                                    }
                                },
                                onOpenUrl = openExternalUrl,
                            )
                        }

                        entry<NotallyNavKey.EditNote>(metadata = ListDetailScene.detailPane()) { key
                            ->
                            val koin = org.koin.mp.KoinPlatform.getKoin()
                            EditNoteRoute(
                                key = key,
                                noteDao = noteDao,
                                labelDao = labelDao,
                                pdfExporter = koin.get(),
                                filePicker = koin.get(),
                                fileStorage = koin.get(),
                                pathProvider = koin.get(),
                                attachmentStorageHelper = koin.get(),
                                shareHandler = koin.get(),
                                userPreferences = preferences,
                                onUpdatePreferences = { update ->
                                    preferencesStore.updatePreferences(update)
                                },
                                onOpenViewImage = { targetNoteId, idx ->
                                    navigator.navigate(
                                        NotallyNavKey.ViewImage(
                                            noteId = targetNoteId,
                                            initialIndex = idx,
                                        )
                                    )
                                },
                                onOpenPlayAudio = { audio ->
                                    navigator.navigate(
                                        NotallyNavKey.PlayAudio(
                                            audioName = audio.name,
                                            duration = audio.duration,
                                            timestamp = audio.timestamp,
                                        )
                                    )
                                },
                                onOpenReminders = { targetNoteId ->
                                    navigator.navigate(NotallyNavKey.NoteReminders(targetNoteId))
                                },
                                onPickNote = { excludeId ->
                                    navigator.navigate(
                                        NotallyNavKey.PickNote(excludeNoteId = excludeId)
                                    )
                                },
                                onOpenLinkedNote = { targetNoteId, targetType ->
                                    val dest =
                                        if (targetType == Type.LIST) {
                                            NotallyNavKey.EditList(noteId = targetNoteId)
                                        } else {
                                            NotallyNavKey.EditNote(noteId = targetNoteId)
                                        }
                                    navigator.navigate(dest)
                                },
                                onRegisterFlush = DesktopAppLifecycle::registerPendingFlush,
                                decodeImageDimensions = decodeImageDimensions,
                                onShowMessage = showMessage,
                                resultEventBus = navigationState.resultEventBus,
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.EditList>(metadata = ListDetailScene.detailPane()) { key
                            ->
                            val koin = org.koin.mp.KoinPlatform.getKoin()
                            EditListRoute(
                                key = key,
                                noteDao = noteDao,
                                labelDao = labelDao,
                                pdfExporter = koin.get(),
                                filePicker = koin.get(),
                                fileStorage = koin.get(),
                                pathProvider = koin.get(),
                                attachmentStorageHelper = koin.get(),
                                shareHandler = koin.get(),
                                userPreferences = preferences,
                                onUpdatePreferences = { update ->
                                    preferencesStore.updatePreferences(update)
                                },
                                onOpenViewImage = { targetNoteId, idx ->
                                    navigator.navigate(
                                        NotallyNavKey.ViewImage(
                                            noteId = targetNoteId,
                                            initialIndex = idx,
                                        )
                                    )
                                },
                                onOpenPlayAudio = { audio ->
                                    navigator.navigate(
                                        NotallyNavKey.PlayAudio(
                                            audioName = audio.name,
                                            duration = audio.duration,
                                            timestamp = audio.timestamp,
                                        )
                                    )
                                },
                                onOpenReminders = { targetNoteId ->
                                    navigator.navigate(NotallyNavKey.NoteReminders(targetNoteId))
                                },
                                onRegisterFlush = DesktopAppLifecycle::registerPendingFlush,
                                decodeImageDimensions = decodeImageDimensions,
                                onShowMessage = showMessage,
                                resultEventBus = navigationState.resultEventBus,
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.ViewImage>(metadata = ListDetailScene.detailPane()) {
                            key ->
                            val koin = org.koin.mp.KoinPlatform.getKoin()
                            val resultBus = LocalResultEventBus.current
                            CommonViewImageRoute(
                                key = key,
                                noteDao = noteDao,
                                pathProvider = koin.get(),
                                attachmentStorageHelper = koin.get(),
                                filePicker = koin.get(),
                                shareHandler = koin.get(),
                                onDeletedImages = { deleted ->
                                    resultBus.sendResult(ImagesDeletedResult(deleted))
                                },
                                onBackClick = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.PlayAudio>(metadata = ListDetailScene.detailPane()) {
                            key ->
                            val koin = org.koin.mp.KoinPlatform.getKoin()
                            val resultBus = LocalResultEventBus.current
                            val audioPlayer = remember(key) { koin.get<AudioPlayer>() }
                            CommonPlayAudioRoute(
                                key = key,
                                audioPlayer = audioPlayer,
                                pathProvider = koin.get(),
                                attachmentStorageHelper = koin.get(),
                                filePicker = koin.get(),
                                shareHandler = koin.get(),
                                onAudioDeleted = { audioName ->
                                    resultBus.sendResult(AudioDeletedResult(audioName))
                                },
                                onBackClick = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.NoteReminders>(
                            metadata = ListDetailScene.detailPane()
                        ) { key ->
                            val resultBus = LocalResultEventBus.current
                            CommonNoteRemindersRoute(
                                noteId = key.noteId,
                                noteDao = noteDao,
                                dateFormat = preferences.dateFormatNoteView,
                                timeFormat = preferences.timeFormatNoteView,
                                onRemindersUpdated = { updatedNoteId ->
                                    resultBus.sendResult(RemindersUpdatedResult(updatedNoteId))
                                },
                                onBackClick = { navigator.goBack() },
                                onOpenUrl = openExternalUrl,
                            )
                        }

                        entry<NotallyNavKey.PickNote>(metadata = ListDetailScene.detailPane()) { key
                            ->
                            val resultBus = LocalResultEventBus.current
                            val imageRoot = remember {
                                GlobalContext.getOrNull()
                                    ?.getOrNull<com.philkes.notallyx.core.platform.PathProvider>()
                                    ?.getMediaDirectory("Images")
                            }
                            CommonPickNoteRoute(
                                excludeNoteId = key.excludeNoteId,
                                noteDao = noteDao,
                                displayConfig = displayConfig,
                                imageRoot = imageRoot,
                                onNotePicked = { pickedNote ->
                                    resultBus.sendResult(
                                        PickedNoteResult(
                                            noteId = pickedNote.id,
                                            noteTitle = pickedNote.title,
                                            noteType = pickedNote.type,
                                        )
                                    )
                                    navigator.goBack()
                                },
                                onBackClick = { navigator.goBack() },
                            )
                        }
                    }

                CompositionLocalProvider(
                    LocalNavigator provides navigator,
                    LocalResultEventBus provides navigationState.resultEventBus,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        NavDisplay(
                            entries = navigationState.toDecoratedEntries(entryProvider),
                            sceneStrategies = listOf(listDetailStrategy),
                            transitionSpec = {
                                val fromTopLevel =
                                    initialState.entries
                                        .lastOrNull()
                                        ?.metadata
                                        ?.contains(ListDetailScene.TopLevelKey) == true
                                val toTopLevel =
                                    targetState.entries
                                        .lastOrNull()
                                        ?.metadata
                                        ?.contains(ListDetailScene.TopLevelKey) == true
                                if (fromTopLevel && toTopLevel) {
                                    fadeIn(animationSpec = tween(220)) togetherWith
                                        fadeOut(animationSpec = tween(220))
                                } else {
                                    slideInHorizontally(
                                        initialOffsetX = { it },
                                        animationSpec = tween(300),
                                    ) + fadeIn(animationSpec = tween(300)) togetherWith
                                        slideOutHorizontally(
                                            targetOffsetX = { -it / 3 },
                                            animationSpec = tween(300),
                                        ) + fadeOut(animationSpec = tween(150))
                                }
                            },
                            popTransitionSpec = {
                                val fromTopLevel =
                                    initialState.entries
                                        .lastOrNull()
                                        ?.metadata
                                        ?.contains(ListDetailScene.TopLevelKey) == true
                                val toTopLevel =
                                    targetState.entries
                                        .lastOrNull()
                                        ?.metadata
                                        ?.contains(ListDetailScene.TopLevelKey) == true
                                if (fromTopLevel && toTopLevel) {
                                    fadeIn(animationSpec = tween(220)) togetherWith
                                        fadeOut(animationSpec = tween(220))
                                } else {
                                    slideInHorizontally(
                                        initialOffsetX = { -it / 3 },
                                        animationSpec = tween(300),
                                    ) + fadeIn(animationSpec = tween(150)) togetherWith
                                        slideOutHorizontally(
                                            targetOffsetX = { it },
                                            animationSpec = tween(300),
                                        ) + fadeOut(animationSpec = tween(300))
                                }
                            },
                            predictivePopTransitionSpec = { _ ->
                                slideInHorizontally(
                                    initialOffsetX = { -it / 3 },
                                    animationSpec = tween(300),
                                ) + fadeIn(animationSpec = tween(150)) togetherWith
                                    slideOutHorizontally(
                                        targetOffsetX = { it },
                                        animationSpec = tween(300),
                                    ) + fadeOut(animationSpec = tween(300))
                            },
                            onBack = { navigator.goBack() },
                            modifier = Modifier.fillMaxSize(),
                        )
                        DesktopReminderAlertOverlay(
                            alerts = reminderAlerts,
                            onOpenAlert = { alert -> reminderController?.activateAlert(alert.id) },
                            onDismissAlert = { alertId ->
                                reminderController?.dismissAlert(alertId)
                            },
                            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                        )
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }
}
