package com.philkes.notallyx.desktop

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.ui.NavDisplay
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.common.Cache
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AppInfo
import com.philkes.notallyx.core.platform.DesktopPathProvider
import com.philkes.notallyx.core.platform.FileStorage
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.preference.Constants
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.core.ui.platform.ShareHandler
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data_cleared_done
import com.philkes.notallyx.desktop.reminder.DesktopReminderAlertOverlay
import com.philkes.notallyx.desktop.reminder.DesktopReminderController
import com.philkes.notallyx.desktop.reminder.DesktopReminderNavigationTarget
import com.philkes.notallyx.feature.editor.AttachmentStorageHelper
import com.philkes.notallyx.feature.editor.EditListRoute
import com.philkes.notallyx.feature.editor.EditNoteRoute
import com.philkes.notallyx.feature.editor.EditorCommand
import com.philkes.notallyx.feature.editor.EditorCommandBus
import com.philkes.notallyx.feature.editor.LocalEditorCommandBus
import com.philkes.notallyx.feature.labels.LabelsRoute
import com.philkes.notallyx.feature.main.routes.LocalOverviewCommandBus
import com.philkes.notallyx.feature.main.routes.OverviewCommand
import com.philkes.notallyx.feature.main.routes.OverviewCommandBus
import com.philkes.notallyx.feature.main.routes.archived.ArchivedRoute
import com.philkes.notallyx.feature.main.routes.deleted.DeletedRoute
import com.philkes.notallyx.feature.main.routes.labels.DisplayLabelRoute
import com.philkes.notallyx.feature.main.routes.labels.UnlabeledRoute
import com.philkes.notallyx.feature.main.routes.notes.NotesRoute
import com.philkes.notallyx.feature.main.routes.picknote.CommonPickNoteRoute
import com.philkes.notallyx.feature.main.routes.search.SearchRoute
import com.philkes.notallyx.feature.media.audio.AudioPlayer
import com.philkes.notallyx.feature.media.audio.CommonPlayAudioRoute
import com.philkes.notallyx.feature.media.image.CommonViewImageRoute
import com.philkes.notallyx.feature.migration.backup.PdfExporter
import com.philkes.notallyx.feature.reminder.CommonNoteRemindersRoute
import com.philkes.notallyx.feature.reminder.RemindersRoute
import com.philkes.notallyx.feature.settings.SettingsRoute
import com.philkes.notallyx.feature.settings.toNoteCardDisplayConfig
import com.philkes.notallyx.feature.sync.SyncCoordinator
import com.philkes.notallyx.feature.sync.SyncSettingsRoute
import com.philkes.notallyx.feature.sync.syncStatusTitle
import com.philkes.notallyx.logs_folder_path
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
import com.philkes.notallyx.open_documentation_failed
import com.philkes.notallyx.reminder_note_not_found
import com.philkes.notallyx.settings_reset_done
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.GlobalContext

private val PERSISTENT_SIDEBAR_BREAKPOINT = 900.dp

val LocalDesktopSidebarVisible = compositionLocalOf { false }

internal fun resolveStartRoute(startView: String): NotallyNavKey {
    return when {
        startView.isBlank() || startView == Constants.START_VIEW_DEFAULT -> NotallyNavKey.Notes
        startView == Constants.START_VIEW_UNLABELED -> NotallyNavKey.Unlabeled
        else -> NotallyNavKey.Notes
    }
}

@Composable
fun DesktopNavDisplay(
    database: NotallyDatabase = remember {
        GlobalContext.get().getOrNull<NotallyDatabase>() ?: NotallyDatabase.instance.value!!
    },
    preferencesStore: DesktopPreferencesStore = remember {
        GlobalContext.get().getOrNull<DesktopPreferencesStore>()
            ?: DesktopPreferencesStore(
                DesktopPathProvider(appName = DesktopAppInfo.defaultAppDataDirName())
            )
    },
    windowStateStore: DesktopWindowStateStore = remember {
        GlobalContext.getOrNull()?.getOrNull<DesktopWindowStateStore>()
            ?: DesktopWindowStateStore(
                DesktopPathProvider(appName = DesktopAppInfo.defaultAppDataDirName())
            )
    },
    commandBus: DesktopCommandBus = remember {
        GlobalContext.getOrNull()?.getOrNull<DesktopCommandBus>() ?: DesktopCommandBus()
    },
    reminderController: DesktopReminderController? = remember {
        GlobalContext.getOrNull()?.getOrNull<DesktopReminderController>()
    },
    onBringWindowToFront: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val preferences by preferencesStore.preferences.collectAsState()
    val windowUiState by windowStateStore.state.collectAsState()
    val displayConfig = remember(preferences) { preferences.toNoteCardDisplayConfig() }

    val initialStartRoute = remember { resolveStartRoute(preferences.startView) }
    val navigationState = rememberNavigationState(startRoute = initialStartRoute)
    val navigator = remember(navigationState) { Navigator(navigationState) }

    val noteDao = remember(database) { database.getBaseNoteDao() }
    val labelDao = remember(database) { database.getLabelDao() }
    val commonDao = remember(database) { database.getCommonDao() }
    val allLabels by remember(labelDao) { labelDao.getAll() }.collectAsState(initial = emptyList())
    val visibleLabels =
        remember(allLabels, preferences.labelsHiddenInNavigation) {
            allLabels
                .filterNot { it.value in preferences.labelsHiddenInNavigation }
                .sortedBy { it.order }
        }

    // Navigate to label startView on launch if user picked a specific label
    LaunchedEffect(Unit) {
        val sv = preferences.startView
        if (
            sv.isNotBlank() &&
                sv != Constants.START_VIEW_DEFAULT &&
                sv != Constants.START_VIEW_UNLABELED
        ) {
            navigator.navigate(NotallyNavKey.DisplayLabel(sv))
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val editorCommandBus = remember { EditorCommandBus() }
    val overviewCommandBus = remember { OverviewCommandBus() }
    val pathProvider = remember { GlobalContext.getOrNull()?.getOrNull<PathProvider>() }
    val pdfExporter = remember { GlobalContext.getOrNull()?.getOrNull<PdfExporter>() }
    val filePicker = remember { GlobalContext.getOrNull()?.getOrNull<FilePicker>() }
    val fileStorage = remember { GlobalContext.getOrNull()?.getOrNull<FileStorage>() }
    val attachmentStorageHelper = remember {
        GlobalContext.getOrNull()?.getOrNull<AttachmentStorageHelper>()
    }
    val shareHandler = remember { GlobalContext.getOrNull()?.getOrNull<ShareHandler>() }
    val imageRoot = remember(pathProvider) { pathProvider?.getMediaDirectory("Images") }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val openNote: (Long) -> Unit =
        remember(navigator, noteDao, scope) {
            { noteId ->
                if (noteId > 0L && !Cache.hasPendingOrInFlight(noteId)) {
                    Cache.prefetch(noteId, scope) { noteDao.get(noteId) }
                }
                navigator.navigate(NotallyNavKey.EditNote(noteId = noteId))
            }
        }
    val openList: (Long) -> Unit =
        remember(navigator, noteDao, scope) {
            { noteId ->
                if (noteId > 0L && !Cache.hasPendingOrInFlight(noteId)) {
                    Cache.prefetch(noteId, scope) { noteDao.get(noteId) }
                }
                navigator.navigate(NotallyNavKey.EditList(noteId = noteId))
            }
        }
    val showMessage: (String) -> Unit =
        remember(scope, snackbarHostState) {
            { message -> scope.launch { snackbarHostState.showSnackbar(message) } }
        }
    val openDocsFailedMessage = stringResource(Res.string.open_documentation_failed)
    val reminderNoteNotFoundMessage = stringResource(Res.string.reminder_note_not_found)
    val reminderAlerts = reminderController?.inAppAlerts?.collectAsState()?.value ?: emptyList()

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

    val openLogsFolder: () -> Unit =
        remember(scope, showMessage) {
            {
                scope.launch {
                    val pathProvider = GlobalContext.getOrNull()?.getOrNull<PathProvider>()
                    val shareHandler = GlobalContext.getOrNull()?.getOrNull<ShareHandler>()
                    val logsDir = pathProvider?.getLogsDirectory()
                    if (logsDir != null) {
                        val opened =
                            withContext(Dispatchers.IO) {
                                logsDir.mkdirs()
                                shareHandler?.openFileExternally(
                                    PlatformUri.fromFile(logsDir),
                                    "inode/directory",
                                ) == true
                            }
                        if (!opened) {
                            showMessage(
                                getString(Res.string.logs_folder_path, logsDir.absolutePath)
                            )
                        }
                    }
                }
            }
        }

    val sendFeedback: () -> Unit = remember {
        {
            val shareHandler = GlobalContext.getOrNull()?.getOrNull<ShareHandler>()
            val appInfo = GlobalContext.getOrNull()?.getOrNull<AppInfo>()
            val body = buildString {
                appendLine("NotallyX Desktop Feedback")
                if (appInfo != null) {
                    appendLine("Version: ${appInfo.versionName} (${appInfo.versionCode})")
                    appendLine("OS: ${appInfo.osVersion}")
                }
            }
            shareHandler?.sendBugReportEmail(
                recipient = "notallyx@philkes.com",
                subject = "NotallyX Desktop Feedback",
                body = body,
            )
        }
    }

    LaunchedEffect(commandBus, navigator, preferencesStore, windowStateStore) {
        commandBus.commands.collect { command ->
            when (command) {
                is DesktopCommand.NewNote -> navigator.navigate(NotallyNavKey.EditNote(noteId = 0L))
                is DesktopCommand.NewList -> navigator.navigate(NotallyNavKey.EditList(noteId = 0L))
                is DesktopCommand.OpenSettings -> navigator.navigate(NotallyNavKey.Settings)
                is DesktopCommand.ToggleSidebar -> {
                    windowStateStore.updateAndFlush {
                        it.copy(isSidebarCollapsed = !it.isSidebarCollapsed)
                    }
                }
                is DesktopCommand.ToggleGridList -> {
                    preferencesStore.updatePreferences { prefs ->
                        val next =
                            if (prefs.notesView == NotesView.GRID) NotesView.LIST
                            else NotesView.GRID
                        prefs.copy(notesView = next)
                    }
                }
                is DesktopCommand.NavigateTo -> navigator.navigate(command.key)
                is DesktopCommand.OpenDocs -> openExternalUrl(DocsLinks.home)
                is DesktopCommand.OpenLogsFolder -> openLogsFolder()
                is DesktopCommand.SendFeedback -> sendFeedback()
                is DesktopCommand.ShowAbout -> navigator.navigate(NotallyNavKey.Settings)
                is DesktopCommand.CloseActivePane -> {
                    if (drawerState.isOpen) {
                        scope.launch { drawerState.close() }
                    } else {
                        navigator.goBack()
                    }
                }
                is DesktopCommand.Save -> editorCommandBus.emit(EditorCommand.SAVE)
                is DesktopCommand.Undo -> editorCommandBus.emit(EditorCommand.UNDO)
                is DesktopCommand.Redo -> editorCommandBus.emit(EditorCommand.REDO)
                is DesktopCommand.Find -> editorCommandBus.emit(EditorCommand.FIND)
                is DesktopCommand.Export -> editorCommandBus.emit(EditorCommand.EXPORT)
                is DesktopCommand.FocusSearch ->
                    overviewCommandBus.emit(OverviewCommand.FOCUS_SEARCH)
                is DesktopCommand.SelectAll -> overviewCommandBus.emit(OverviewCommand.SELECT_ALL)
                is DesktopCommand.DeleteSelected ->
                    overviewCommandBus.emit(OverviewCommand.DELETE_SELECTED)
            }
        }
    }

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

    val decodeImageDimensions: (java.io.File) -> Pair<Int, Int>? = remember {
        { file -> runCatching { ImageIO.read(file)?.let { it.width to it.height } }.getOrNull() }
    }

    val listDetailStrategy =
        rememberListDetailSceneStrategy<NavKey>(
            splitRatio = windowUiState.splitRatio,
            onSplitRatioChange = { nextRatio ->
                windowStateStore.update { it.copy(splitRatio = nextRatio) }
            },
        )

    // Global shortcuts run in onPreviewKeyEvent so they work even when no input has focus;
    // Escape runs in onKeyEvent (bottom-up) so active search bars/selection/dialogs consume it
    // first.
    val rootFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rootFocusRequester.requestFocus() } }
    val rootKeyModifier =
        Modifier.focusRequester(rootFocusRequester)
            .focusTarget()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val primary = event.isCtrlPressed || event.isMetaPressed
                when {
                    primary && event.isShiftPressed && event.key == Key.N -> {
                        navigator.navigate(NotallyNavKey.EditList(noteId = 0L))
                        true
                    }
                    primary && !event.isShiftPressed && event.key == Key.N -> {
                        navigator.navigate(NotallyNavKey.EditNote(noteId = 0L))
                        true
                    }
                    primary && event.key == Key.Backslash -> {
                        windowStateStore.updateAndFlush {
                            it.copy(isSidebarCollapsed = !it.isSidebarCollapsed)
                        }
                        true
                    }
                    primary && event.key == Key.Comma -> {
                        navigator.navigate(NotallyNavKey.Settings)
                        true
                    }
                    primary && event.key == Key.K -> {
                        commandBus.emit(DesktopCommand.FocusSearch)
                        true
                    }
                    else -> false
                }
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (event.key == Key.Escape) {
                    if (drawerState.isOpen) {
                        scope.launch { drawerState.close() }
                        true
                    } else {
                        navigator.goBack()
                    }
                } else {
                    false
                }
            }

    NotallyXTheme(theme = preferences.theme) {
        BoxWithConstraints(modifier = modifier.fillMaxSize().then(rootKeyModifier)) {
            val usePersistentSidebar = maxWidth >= PERSISTENT_SIDEBAR_BREAKPOINT
            val preferencesState = rememberUpdatedState(preferences)
            val displayConfigState = rememberUpdatedState(displayConfig)
            val usePersistentSidebarState = rememberUpdatedState(usePersistentSidebar)

            val entryProvider =
                remember(
                    navigator,
                    noteDao,
                    labelDao,
                    commonDao,
                    preferencesStore,
                    windowStateStore,
                    drawerState,
                    scope,
                    imageRoot,
                    pathProvider,
                    pdfExporter,
                    filePicker,
                    fileStorage,
                    attachmentStorageHelper,
                    shareHandler,
                    openNote,
                    openList,
                    openExternalUrl,
                    openLogsFolder,
                    sendFeedback,
                    showMessage,
                    decodeImageDimensions,
                    navigationState,
                ) {
                    entryProvider<NavKey> {
                        entry<NotallyNavKey.Notes>(metadata = ListDetailScene.listPane()) {
                            val prefs = preferencesState.value
                            val persistentSidebar = usePersistentSidebarState.value
                            NotesRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfigState.value,
                                isGrid = prefs.notesView == NotesView.GRID,
                                notesSort = prefs.notesSort,
                                imageRoot = imageRoot,
                                showNavigationIcon = !persistentSidebar,
                                userPreferences = prefs,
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
                                onOpenNote = openNote,
                                onOpenList = openList,
                                onOpenDrawer = {
                                    if (usePersistentSidebarState.value) {
                                        windowStateStore.updateAndFlush {
                                            it.copy(isSidebarCollapsed = !it.isSidebarCollapsed)
                                        }
                                    } else {
                                        scope.launch { drawerState.open() }
                                    }
                                },
                                onCreateNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = 0L))
                                },
                                onCreateList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = 0L))
                                },
                            )
                        }

                        entry<NotallyNavKey.Unlabeled>(metadata = ListDetailScene.listPane()) {
                            val prefs = preferencesState.value
                            val persistentSidebar = usePersistentSidebarState.value
                            UnlabeledRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfigState.value,
                                isGrid = prefs.notesView == NotesView.GRID,
                                onToggleGrid = { isGrid ->
                                    preferencesStore.updatePreferences {
                                        it.copy(
                                            notesView =
                                                if (isGrid) NotesView.GRID else NotesView.LIST
                                        )
                                    }
                                },
                                imageRoot = imageRoot,
                                showNavigationIcon = !persistentSidebar,
                                onOpenNote = openNote,
                                onOpenList = openList,
                                onOpenDrawer = {
                                    if (usePersistentSidebarState.value) {
                                        windowStateStore.updateAndFlush {
                                            it.copy(isSidebarCollapsed = !it.isSidebarCollapsed)
                                        }
                                    } else {
                                        scope.launch { drawerState.open() }
                                    }
                                },
                            )
                        }

                        entry<NotallyNavKey.DisplayLabel>(
                            metadata = ListDetailScene.listPane(isTopLevel = false)
                        ) { key ->
                            val prefs = preferencesState.value
                            DisplayLabelRoute(
                                label = key.label,
                                noteDao = noteDao,
                                displayConfig = displayConfigState.value,
                                isGrid = prefs.notesView == NotesView.GRID,
                                onToggleGrid = { isGrid ->
                                    preferencesStore.updatePreferences {
                                        it.copy(
                                            notesView =
                                                if (isGrid) NotesView.GRID else NotesView.LIST
                                        )
                                    }
                                },
                                imageRoot = imageRoot,
                                onOpenNote = openNote,
                                onOpenList = openList,
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.Search>(
                            metadata = ListDetailScene.listPane(isTopLevel = false)
                        ) { key ->
                            val prefs = preferencesState.value
                            SearchRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfigState.value,
                                isGrid = prefs.notesView == NotesView.GRID,
                                onToggleGrid = { isGrid ->
                                    preferencesStore.updatePreferences {
                                        it.copy(
                                            notesView =
                                                if (isGrid) NotesView.GRID else NotesView.LIST
                                        )
                                    }
                                },
                                imageRoot = imageRoot,
                                pathProvider = pathProvider,
                                initialKeyword = key.initialLabel ?: "",
                                initialFolder = key.initialFolder ?: Folder.NOTES,
                                onOpenNote = openNote,
                                onOpenList = openList,
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.Labels>(metadata = ListDetailScene.topLevel()) {
                            LabelsRoute(
                                labelDao = labelDao,
                                commonDao = commonDao,
                                hiddenLabels = preferencesState.value.labelsHiddenInNavigation,
                                onToggleVisibility = { labelValue ->
                                    preferencesStore.updatePreferences { prefs ->
                                        val updated =
                                            if (labelValue in prefs.labelsHiddenInNavigation) {
                                                prefs.labelsHiddenInNavigation - labelValue
                                            } else {
                                                prefs.labelsHiddenInNavigation + labelValue
                                            }
                                        prefs.copy(labelsHiddenInNavigation = updated)
                                    }
                                },
                                onBack = { navigator.goBack() },
                                onLabelClick = { label ->
                                    navigator.navigate(NotallyNavKey.DisplayLabel(label))
                                },
                                onOpenUrl = openExternalUrl,
                            )
                        }

                        entry<NotallyNavKey.Reminders>(metadata = ListDetailScene.listPane()) {
                            RemindersRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfigState.value,
                                imageRoot = imageRoot,
                                showNavigationIcon = !usePersistentSidebarState.value,
                                onOpenNote = openNote,
                                onOpenList = openList,
                                onOpenDrawer = {
                                    if (usePersistentSidebarState.value) {
                                        windowStateStore.updateAndFlush {
                                            it.copy(isSidebarCollapsed = !it.isSidebarCollapsed)
                                        }
                                    } else {
                                        scope.launch { drawerState.open() }
                                    }
                                },
                                onOpenUrl = openExternalUrl,
                            )
                        }

                        entry<NotallyNavKey.Archived>(metadata = ListDetailScene.listPane()) {
                            val prefs = preferencesState.value
                            ArchivedRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfigState.value,
                                isGrid = prefs.notesView == NotesView.GRID,
                                onToggleGrid = { isGrid ->
                                    preferencesStore.updatePreferences {
                                        it.copy(
                                            notesView =
                                                if (isGrid) NotesView.GRID else NotesView.LIST
                                        )
                                    }
                                },
                                imageRoot = imageRoot,
                                onOpenNote = openNote,
                                onOpenList = openList,
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.Deleted>(metadata = ListDetailScene.listPane()) {
                            val prefs = preferencesState.value
                            DeletedRoute(
                                noteDao = noteDao,
                                displayConfig = displayConfigState.value,
                                isGrid = prefs.notesView == NotesView.GRID,
                                onToggleGrid = { isGrid ->
                                    preferencesStore.updatePreferences {
                                        it.copy(
                                            notesView =
                                                if (isGrid) NotesView.GRID else NotesView.LIST
                                        )
                                    }
                                },
                                imageRoot = imageRoot,
                                pathProvider = pathProvider,
                                onBack = { navigator.goBack() },
                            )
                        }

                        entry<NotallyNavKey.Settings>(metadata = ListDetailScene.topLevel()) {
                            val resolvedFilePicker =
                                filePicker ?: org.koin.mp.KoinPlatform.getKoin().get()
                            val resolvedFileStorage =
                                fileStorage ?: org.koin.mp.KoinPlatform.getKoin().get()
                            val appInfo = remember {
                                GlobalContext.getOrNull()?.getOrNull<AppInfo>()
                            }
                            val syncCoordinator = remember {
                                GlobalContext.getOrNull()?.getOrNull<SyncCoordinator>()
                            }
                            val syncStatus = syncCoordinator?.status?.collectAsState()?.value
                            val syncSubtitle = syncStatus?.let { syncStatusTitle(it) }
                            SettingsRoute(
                                database = database,
                                initialPreferences = preferencesState.value,
                                appVersion = appInfo?.versionName.orEmpty(),
                                onPreferencesChanged = { updated ->
                                    preferencesStore.setPreferences(updated)
                                },
                                onResetSettings = {
                                    preferencesStore.resetToDefaults()
                                    scope.launch {
                                        showMessage(getString(Res.string.settings_reset_done))
                                    }
                                },
                                onClearData = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            database.checkpoint()
                                            Folder.entries.forEach { folder ->
                                                noteDao.deleteFrom(folder)
                                            }
                                            labelDao.deleteAll()
                                            listOf("Images", "Files", "Audios").forEach { dir ->
                                                runCatching {
                                                    pathProvider
                                                        ?.getMediaDirectory(dir)
                                                        ?.listFiles()
                                                        ?.forEach { it.delete() }
                                                }
                                            }
                                        }
                                        showMessage(getString(Res.string.data_cleared_done))
                                    }
                                },
                                onViewLogs = openLogsFolder,
                                onSendFeedback = sendFeedback,
                                onOpenSyncSettings = {
                                    navigator.navigate(NotallyNavKey.SyncSettings)
                                },
                                syncStatusSubtitle = syncSubtitle,
                                onOpenUrl = openExternalUrl,
                                onExportSettings = {
                                    scope.launch {
                                        val uri =
                                            resolvedFilePicker.createDocument(
                                                "NotallyX_Settings.json",
                                                "application/json",
                                            ) ?: return@launch
                                        withContext(Dispatchers.IO) {
                                            resolvedFileStorage
                                                .openOutputStream(uri)
                                                ?.bufferedWriter()
                                                ?.use { it.write(preferencesStore.exportToJson()) }
                                        }
                                    }
                                },
                                onImportSettings = {
                                    scope.launch {
                                        val uri =
                                            resolvedFilePicker.pickFile(listOf("application/json"))
                                                ?: return@launch
                                        val jsonContent =
                                            withContext(Dispatchers.IO) {
                                                resolvedFileStorage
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
                            val resolvedFilePicker = filePicker ?: koin.get()
                            val resolvedFileStorage = fileStorage ?: koin.get()
                            SyncSettingsRoute(
                                syncCoordinator = koin.get(),
                                securePreferencesStore = koin.get(),
                                onBack = { navigator.goBack() },
                                onPickLocalFolder = { onPicked ->
                                    scope.launch {
                                        val picked =
                                            resolvedFilePicker.pickDirectory() ?: return@launch
                                        onPicked(
                                            picked.uriString,
                                            resolvedFileStorage.toReadablePath(picked),
                                        )
                                    }
                                },
                                onOpenUrl = openExternalUrl,
                            )
                        }

                        entry<NotallyNavKey.EditNote>(metadata = ListDetailScene.detailPane()) { key
                            ->
                            EditNoteRoute(
                                key = key,
                                noteDao = noteDao,
                                labelDao = labelDao,
                                pdfExporter = pdfExporter,
                                filePicker = filePicker,
                                fileStorage = fileStorage,
                                pathProvider = pathProvider,
                                attachmentStorageHelper = attachmentStorageHelper,
                                shareHandler = shareHandler,
                                userPreferences = preferencesState.value,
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
                                    if (targetType == Type.LIST) {
                                        openList(targetNoteId)
                                    } else {
                                        openNote(targetNoteId)
                                    }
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
                            EditListRoute(
                                key = key,
                                noteDao = noteDao,
                                labelDao = labelDao,
                                pdfExporter = pdfExporter,
                                filePicker = filePicker,
                                fileStorage = fileStorage,
                                pathProvider = pathProvider,
                                attachmentStorageHelper = attachmentStorageHelper,
                                shareHandler = shareHandler,
                                userPreferences = preferencesState.value,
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
                                pathProvider = pathProvider ?: koin.get(),
                                attachmentStorageHelper = attachmentStorageHelper ?: koin.get(),
                                filePicker = filePicker ?: koin.get(),
                                shareHandler = shareHandler ?: koin.get(),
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
                                pathProvider = pathProvider ?: koin.get(),
                                attachmentStorageHelper = attachmentStorageHelper ?: koin.get(),
                                filePicker = filePicker ?: koin.get(),
                                shareHandler = shareHandler ?: koin.get(),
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
                            val prefs = preferencesState.value
                            CommonNoteRemindersRoute(
                                noteId = key.noteId,
                                noteDao = noteDao,
                                dateFormat = prefs.dateFormatNoteView,
                                timeFormat = prefs.timeFormatNoteView,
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
                            CommonPickNoteRoute(
                                excludeNoteId = key.excludeNoteId,
                                noteDao = noteDao,
                                displayConfig = displayConfigState.value,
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
                }

            val mainContent: @Composable () -> Unit = {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    CompositionLocalProvider(
                        LocalNavigator provides navigator,
                        LocalResultEventBus provides navigationState.resultEventBus,
                        LocalDesktopCommandBus provides commandBus,
                        LocalEditorCommandBus provides editorCommandBus,
                        LocalOverviewCommandBus provides overviewCommandBus,
                        LocalDesktopSidebarVisible provides usePersistentSidebar,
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
                                        fadeIn(animationSpec = tween(100)) togetherWith
                                            fadeOut(animationSpec = tween(100))
                                    } else {
                                        EnterTransition.None togetherWith ExitTransition.None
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
                                        fadeIn(animationSpec = tween(100)) togetherWith
                                            fadeOut(animationSpec = tween(100))
                                    } else {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    }
                                },
                                predictivePopTransitionSpec = { _ ->
                                    EnterTransition.None togetherWith ExitTransition.None
                                },
                                onBack = { navigator.goBack() },
                                modifier = Modifier.fillMaxSize(),
                            )
                            DesktopReminderAlertOverlay(
                                alerts = reminderAlerts,
                                onOpenAlert = { alert ->
                                    reminderController?.activateAlert(alert.id)
                                },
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

            if (usePersistentSidebar) {
                Row(modifier = Modifier.fillMaxSize()) {
                    DesktopSidebar(
                        currentTopLevelRoute = navigator.currentTopLevelRoute,
                        currentRoute = navigator.currentRoute,
                        labels = visibleLabels,
                        collapsed = windowUiState.isSidebarCollapsed,
                        showCollapseToggle = true,
                        onToggleCollapse = {
                            windowStateStore.updateAndFlush {
                                it.copy(isSidebarCollapsed = !it.isSidebarCollapsed)
                            }
                        },
                        onNavigate = { target -> navigator.navigate(target) },
                        onCreateNote = { navigator.navigate(NotallyNavKey.EditNote(noteId = 0L)) },
                        onCreateList = { navigator.navigate(NotallyNavKey.EditList(noteId = 0L)) },
                    )
                    VerticalDivider()
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) { mainContent() }
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(modifier = Modifier.width(240.dp)) {
                            DesktopSidebar(
                                currentTopLevelRoute = navigator.currentTopLevelRoute,
                                currentRoute = navigator.currentRoute,
                                labels = visibleLabels,
                                collapsed = false,
                                showCollapseToggle = false,
                                onToggleCollapse = {},
                                onNavigate = { target ->
                                    navigator.navigate(target)
                                    scope.launch { drawerState.close() }
                                },
                                onCreateNote = {
                                    navigator.navigate(NotallyNavKey.EditNote(noteId = 0L))
                                    scope.launch { drawerState.close() }
                                },
                                onCreateList = {
                                    navigator.navigate(NotallyNavKey.EditList(noteId = 0L))
                                    scope.launch { drawerState.close() }
                                },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    mainContent()
                }
            }
        }
    }
}
