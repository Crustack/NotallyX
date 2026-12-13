package com.philkes.notallyx.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.philkes.notallyx.Res
import com.philkes.notallyx.back
import com.philkes.notallyx.clear_data
import com.philkes.notallyx.clear_data_confirm
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.Constants.START_VIEW_DEFAULT
import com.philkes.notallyx.core.preference.Constants.START_VIEW_UNLABELED
import com.philkes.notallyx.core.preference.DefaultListNoteViewMode
import com.philkes.notallyx.core.preference.ListItemSort
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.ui.components.DocsHelpButton
import com.philkes.notallyx.core.ui.dialog.SelectionItem
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.delete
import com.philkes.notallyx.notes
import com.philkes.notallyx.reset_settings
import com.philkes.notallyx.reset_settings_confirm
import com.philkes.notallyx.settings
import com.philkes.notallyx.start_view
import com.philkes.notallyx.text_default
import com.philkes.notallyx.unlabeled
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoute(
    database: NotallyDatabase,
    modifier: Modifier = Modifier,
    initialPreferences: PreferencesUiModel = PreferencesUiModel(),
    capabilities: SettingsCapabilities =
        if (PlatformLayoutConfig.useCompactDesktopControls) SettingsCapabilities.DesktopDefault
        else SettingsCapabilities.AndroidDefault,
    appVersion: String = "",
    onPreferencesChanged: ((PreferencesUiModel) -> Unit)? = null,
    onExportSettings: (() -> Unit)? = null,
    onImportSettings: (() -> Unit)? = null,
    onResetSettings: (() -> Unit)? = null,
    onClearData: (() -> Unit)? = null,
    onViewLogs: (() -> Unit)? = null,
    onSendFeedback: (() -> Unit)? = null,
    onOpenSyncSettings: (() -> Unit)? = null,
    syncStatusSubtitle: String? = null,
    onOpenUrl: ((String) -> Unit)? = null,
    onBack: () -> Unit = {},
) {
    val labelDao = remember(database) { database.getLabelDao() }
    val allLabels by remember(labelDao) { labelDao.getAll() }.collectAsState(initial = emptyList())
    var preferences by remember(initialPreferences) { mutableStateOf(initialPreferences) }
    var activeDialog by remember { mutableStateOf<SettingsDialogState?>(null) }

    val notesDefaultLabel =
        "${stringResource(Res.string.notes)} (${stringResource(Res.string.text_default)})"
    val unlabeledLabel = stringResource(Res.string.unlabeled)
    val startViewTitle = stringResource(Res.string.start_view)
    val resetSettingsTitle = stringResource(Res.string.reset_settings)
    val resetSettingsConfirm = stringResource(Res.string.reset_settings_confirm)
    val clearDataTitle = stringResource(Res.string.clear_data)
    val clearDataConfirm = stringResource(Res.string.clear_data_confirm)
    val deleteLabel = stringResource(Res.string.delete)

    fun updatePreferences(newPrefs: PreferencesUiModel) {
        preferences = newPrefs
        onPreferencesChanged?.invoke(newPrefs)
    }

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.BackClicked -> onBack()
            is SettingsAction.DismissDialog -> activeDialog = null
            is SettingsAction.SetNotesView -> {
                updatePreferences(preferences.copy(notesView = action.notesView))
            }
            is SettingsAction.ShowNotesViewDialog -> {
                updatePreferences(
                    preferences.copy(
                        notesView =
                            if (preferences.notesView == NotesView.GRID) NotesView.LIST
                            else NotesView.GRID
                    )
                )
            }
            is SettingsAction.SetTheme -> {
                updatePreferences(
                    preferences.copy(
                        theme = action.theme,
                        useDynamicColors = action.dynamicColors,
                    )
                )
            }
            is SettingsAction.ShowThemeDialog -> {
                activeDialog =
                    SettingsDialogState.Theme(
                        initialTheme = preferences.theme,
                        initialUseDynamicColors = preferences.useDynamicColors,
                        onConfirm = { theme, dynamicColors ->
                            updatePreferences(
                                preferences.copy(
                                    theme = theme,
                                    useDynamicColors = dynamicColors,
                                )
                            )
                            activeDialog = null
                        },
                    )
            }
            is SettingsAction.SetTextSizeNoteEditor -> {
                updatePreferences(preferences.copy(textSizeNoteEditor = action.textSize))
            }
            is SettingsAction.SetTextSizeOverview -> {
                updatePreferences(preferences.copy(textSizeOverview = action.textSize))
            }
            is SettingsAction.SetAlwaysShowSearchBar -> {
                updatePreferences(preferences.copy(alwaysShowSearchBar = action.enabled))
            }
            is SettingsAction.ShowAlwaysShowSearchBarDialog -> {
                updatePreferences(
                    preferences.copy(alwaysShowSearchBar = !preferences.alwaysShowSearchBar)
                )
            }
            is SettingsAction.ShowNotesSortDialog -> {
                activeDialog =
                    SettingsDialogState.NotesSort(
                        currentSort = preferences.notesSort,
                        onConfirm = { sort ->
                            updatePreferences(preferences.copy(notesSort = sort))
                            activeDialog = null
                        },
                    )
            }
            is SettingsAction.ShowDateFormatOverviewDialog -> {
                activeDialog =
                    SettingsDialogState.DateTimeFormat(
                        initialDate = preferences.dateFormatOverview,
                        initialTime = preferences.timeFormatOverview,
                        onConfirm = { date, time ->
                            updatePreferences(
                                preferences.copy(
                                    dateFormatOverview = date,
                                    timeFormatOverview = time,
                                )
                            )
                            activeDialog = null
                        },
                    )
            }
            is SettingsAction.ShowDateFormatNoteViewDialog -> {
                activeDialog =
                    SettingsDialogState.DateTimeFormat(
                        initialDate = preferences.dateFormatNoteView,
                        initialTime = preferences.timeFormatNoteView,
                        onConfirm = { date, time ->
                            updatePreferences(
                                preferences.copy(
                                    dateFormatNoteView = date,
                                    timeFormatNoteView = time,
                                )
                            )
                            activeDialog = null
                        },
                    )
            }
            is SettingsAction.SetListItemSorting -> {
                updatePreferences(preferences.copy(listItemSorting = action.sorting))
            }
            is SettingsAction.ShowListItemSortingDialog -> {
                updatePreferences(
                    preferences.copy(
                        listItemSorting =
                            when (preferences.listItemSorting) {
                                ListItemSort.NO_AUTO_SORT -> ListItemSort.AUTO_SORT_BY_CHECKED
                                ListItemSort.AUTO_SORT_BY_CHECKED ->
                                    ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP
                                ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP ->
                                    ListItemSort.NO_AUTO_SORT
                            }
                    )
                )
            }
            is SettingsAction.ShowStartViewDialog -> {
                val items = buildList {
                    add(SelectionItem(START_VIEW_DEFAULT, notesDefaultLabel))
                    add(SelectionItem(START_VIEW_UNLABELED, unlabeledLabel))
                    allLabels.forEach { label -> add(SelectionItem(label.value, label.value)) }
                }
                activeDialog =
                    SettingsDialogState.SingleSelection(
                        title = startViewTitle,
                        items = items,
                        selectedItem = preferences.startView,
                        onConfirm = { selected ->
                            updatePreferences(preferences.copy(startView = selected))
                            activeDialog = null
                        },
                    )
            }
            is SettingsAction.SetStartView -> {
                updatePreferences(preferences.copy(startView = action.startView))
            }
            is SettingsAction.SetDefaultListNoteViewMode -> {
                updatePreferences(preferences.copy(defaultListNoteViewMode = action.mode))
            }
            is SettingsAction.ShowDefaultListNoteViewModeDialog -> {
                updatePreferences(
                    preferences.copy(
                        defaultListNoteViewMode =
                            when (preferences.defaultListNoteViewMode) {
                                DefaultListNoteViewMode.READ_ONLY -> DefaultListNoteViewMode.EDIT
                                DefaultListNoteViewMode.EDIT -> DefaultListNoteViewMode.LAST_USED
                                DefaultListNoteViewMode.LAST_USED ->
                                    DefaultListNoteViewMode.READ_ONLY
                            }
                    )
                )
            }
            is SettingsAction.SetAutoSaveAfterIdleTime -> {
                updatePreferences(preferences.copy(autoSaveAfterIdleTime = action.seconds))
            }
            is SettingsAction.UpdateAutoRemoveDays -> {
                updatePreferences(preferences.copy(autoRemoveDeletedNotesAfterDays = action.days))
            }
            is SettingsAction.SetMaxTitle -> {
                updatePreferences(preferences.copy(maxTitle = action.maxTitle))
            }
            is SettingsAction.SetMaxItems -> {
                updatePreferences(preferences.copy(maxItems = action.maxItems))
            }
            is SettingsAction.SetMaxLines -> {
                updatePreferences(preferences.copy(maxLines = action.maxLines))
            }
            is SettingsAction.SetMaxLabels -> {
                updatePreferences(preferences.copy(maxLabels = action.maxLabels))
            }
            is SettingsAction.SetLabelTagsHidden -> {
                updatePreferences(preferences.copy(labelTagsHiddenInOverview = action.hidden))
            }
            is SettingsAction.ShowLabelTagsHiddenDialog -> {
                updatePreferences(
                    preferences.copy(
                        labelTagsHiddenInOverview = !preferences.labelTagsHiddenInOverview
                    )
                )
            }
            is SettingsAction.SetImagesHidden -> {
                updatePreferences(preferences.copy(imagesHiddenInOverview = action.hidden))
            }
            is SettingsAction.ShowImagesHiddenDialog -> {
                updatePreferences(
                    preferences.copy(imagesHiddenInOverview = !preferences.imagesHiddenInOverview)
                )
            }
            is SettingsAction.SetSecureFlag -> {
                updatePreferences(preferences.copy(secureFlag = action.enabled))
            }
            is SettingsAction.ShowSecureFlagDialog -> {
                updatePreferences(preferences.copy(secureFlag = !preferences.secureFlag))
            }
            is SettingsAction.SetDataInPublicFolder -> {
                updatePreferences(preferences.copy(dataInPublicFolder = action.enabled))
            }
            is SettingsAction.ShowDataInPublicFolderDialog -> {
                updatePreferences(
                    preferences.copy(dataInPublicFolder = !preferences.dataInPublicFolder)
                )
            }
            is SettingsAction.RequestExportSettings -> {
                onExportSettings?.invoke()
            }
            is SettingsAction.RequestImportSettings -> {
                onImportSettings?.invoke()
            }
            is SettingsAction.RequestResetSettings -> {
                activeDialog =
                    SettingsDialogState.Confirm(
                        title = resetSettingsTitle,
                        message = resetSettingsConfirm,
                        positiveButtonText = resetSettingsTitle,
                        onConfirm = {
                            if (onResetSettings != null) {
                                onResetSettings()
                            } else {
                                updatePreferences(PreferencesUiModel())
                            }
                            activeDialog = null
                        },
                    )
            }
            is SettingsAction.RequestClearData -> {
                activeDialog =
                    SettingsDialogState.Confirm(
                        title = clearDataTitle,
                        message = clearDataConfirm,
                        positiveButtonText = deleteLabel,
                        onConfirm = {
                            onClearData?.invoke()
                            activeDialog = null
                        },
                    )
            }
            is SettingsAction.ViewLogs -> {
                onViewLogs?.invoke()
            }
            is SettingsAction.ShowSendFeedbackDialog -> {
                onSendFeedback?.invoke()
            }
            is SettingsAction.OpenSyncSettings -> {
                onOpenSyncSettings?.invoke()
            }
            is SettingsAction.OpenDocumentation -> {
                onOpenUrl?.invoke(DocsLinks.home)
            }
            is SettingsAction.OpenDocs -> {
                onOpenUrl?.invoke(action.url)
            }
            is SettingsAction.OpenSourceCode -> {
                onOpenUrl?.invoke("https://github.com/Crustack/NotallyX")
            }
            is SettingsAction.Donate -> {
                onOpenUrl?.invoke("https://ko-fi.com/crustack")
            }
            else -> {}
        }
    }

    val effectivePreferences =
        remember(preferences, appVersion) {
            if (appVersion.isNotBlank() && preferences.appVersion.isBlank()) {
                preferences.copy(appVersion = appVersion)
            } else {
                preferences
            }
        }

    val uiState =
        SettingsUiState(
            preferences = effectivePreferences,
            labels = allLabels,
            activeDialog = activeDialog,
            isBiometricsAvailable = false,
            syncStatusSubtitle = syncStatusSubtitle,
            capabilities = capabilities,
        )

    Scaffold(
        modifier = modifier.fillMaxSize().testTag(TestTags.NAV_SETTINGS),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.settings),
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    PlatformTooltip(text = stringResource(Res.string.back)) {
                        IconButton(onClick = onBack, modifier = Modifier.clickableHoverIcon()) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.back),
                            )
                        }
                    }
                },
                actions = {
                    DocsHelpButton(
                        onClick = { onAction(SettingsAction.OpenDocs(DocsLinks.settings)) }
                    )
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SettingsScreen(
                state = uiState,
                onAction = ::onAction,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
