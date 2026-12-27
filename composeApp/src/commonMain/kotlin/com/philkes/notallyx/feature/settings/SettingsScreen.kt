package com.philkes.notallyx.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.philkes.notallyx.Res
import com.philkes.notallyx.ascending
import com.philkes.notallyx.auto_sort_by_checked
import com.philkes.notallyx.auto_sort_by_checked_timestamp
import com.philkes.notallyx.backup_password
import com.philkes.notallyx.backup_password_hint
import com.philkes.notallyx.cancel
import com.philkes.notallyx.color
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.BiometricLock
import com.philkes.notallyx.core.preference.DefaultListNoteViewMode
import com.philkes.notallyx.core.preference.ListItemSort
import com.philkes.notallyx.core.preference.NotesSort
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.preference.SortDirection
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.ui.dialog.ConfirmDialog
import com.philkes.notallyx.core.ui.dialog.IconListDialog
import com.philkes.notallyx.core.ui.dialog.ListDialog
import com.philkes.notallyx.core.ui.dialog.ProgressDialog
import com.philkes.notallyx.core.ui.dialog.SelectionItem
import com.philkes.notallyx.core.ui.dialog.SingleSelectionDialog
import com.philkes.notallyx.core.ui.dialog.TextInputDialog
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.count
import com.philkes.notallyx.creation_date
import com.philkes.notallyx.dark
import com.philkes.notallyx.descending
import com.philkes.notallyx.disabled
import com.philkes.notallyx.edit
import com.philkes.notallyx.enabled
import com.philkes.notallyx.feature.settings.dialogs.DateTimeFormatDialog
import com.philkes.notallyx.feature.settings.dialogs.EncryptDatabaseDialog
import com.philkes.notallyx.feature.settings.dialogs.ExportPasswordDialog
import com.philkes.notallyx.feature.settings.dialogs.ImportNotesDialog
import com.philkes.notallyx.feature.settings.dialogs.NotesSortDialog
import com.philkes.notallyx.feature.settings.sections.AboutSettingsSection
import com.philkes.notallyx.feature.settings.sections.AppearanceSettingsSection
import com.philkes.notallyx.feature.settings.sections.BackupSettingsSection
import com.philkes.notallyx.feature.settings.sections.BehaviorSettingsSection
import com.philkes.notallyx.feature.settings.sections.ContentDensitySettingsSection
import com.philkes.notallyx.feature.settings.sections.GeneralSettingsSection
import com.philkes.notallyx.feature.settings.sections.SecuritySettingsSection
import com.philkes.notallyx.feature.settings.sections.SyncSettingsSection
import com.philkes.notallyx.feature.settings.sections.displayTitle
import com.philkes.notallyx.follow_system
import com.philkes.notallyx.grid
import com.philkes.notallyx.import_backup_password_hint
import com.philkes.notallyx.importing_backup
import com.philkes.notallyx.last_used
import com.philkes.notallyx.light
import com.philkes.notallyx.list
import com.philkes.notallyx.modified_date
import com.philkes.notallyx.no_auto_sort
import com.philkes.notallyx.ok
import com.philkes.notallyx.read_only
import com.philkes.notallyx.super_dark
import com.philkes.notallyx.theme
import com.philkes.notallyx.theme_use_dynamic_colors
import com.philkes.notallyx.title
import org.jetbrains.compose.resources.stringResource

@Composable
fun NotesView.displayLabel(): String =
    when (this) {
        NotesView.GRID -> stringResource(Res.string.grid)
        NotesView.LIST -> stringResource(Res.string.list)
    }

@Composable
fun Theme.displayLabel(): String =
    when (this) {
        Theme.LIGHT -> stringResource(Res.string.light)
        Theme.DARK -> stringResource(Res.string.dark)
        Theme.SUPER_DARK -> stringResource(Res.string.super_dark)
        Theme.FOLLOW_SYSTEM -> stringResource(Res.string.follow_system)
    }

@Composable
fun ListItemSort.displayLabel(): String =
    when (this) {
        ListItemSort.NO_AUTO_SORT -> stringResource(Res.string.no_auto_sort)
        ListItemSort.AUTO_SORT_BY_CHECKED -> stringResource(Res.string.auto_sort_by_checked)
        ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP ->
            stringResource(Res.string.auto_sort_by_checked_timestamp)
    }

@Composable
fun DefaultListNoteViewMode.displayLabel(): String =
    when (this) {
        DefaultListNoteViewMode.READ_ONLY -> stringResource(Res.string.read_only)
        DefaultListNoteViewMode.EDIT -> stringResource(Res.string.edit)
        DefaultListNoteViewMode.LAST_USED -> stringResource(Res.string.last_used)
    }

@Composable
fun BiometricLock.displayLabel(): String =
    when (this) {
        BiometricLock.DISABLED -> stringResource(Res.string.disabled)
        BiometricLock.ENABLED -> stringResource(Res.string.enabled)
    }

@Composable
fun NotesSort.displayLabel(): String {
    val sortByName =
        when (sortedBy) {
            NotesSortBy.TITLE -> stringResource(Res.string.title)
            NotesSortBy.CREATION_DATE -> stringResource(Res.string.creation_date)
            NotesSortBy.MODIFIED_DATE -> stringResource(Res.string.modified_date)
            NotesSortBy.COLOR -> stringResource(Res.string.color)
        }
    val directionName =
        when (sortDirection) {
            SortDirection.ASC -> stringResource(Res.string.ascending)
            SortDirection.DESC -> stringResource(Res.string.descending)
        }
    return "$sortByName ($directionName)"
}

/** Composable replacing fragment_settings.xml layout. */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    initialCategory: SettingsCategory = SettingsCategory.APPEARANCE,
    onAction: (SettingsAction) -> Unit = {},
) {
    val visibleCategories =
        remember(state.capabilities, state.isBiometricsAvailable) {
            state.capabilities.visibleCategories(state.isBiometricsAvailable)
        }
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }

    SettingsLayout(
        visibleCategories = visibleCategories,
        selectedCategory = selectedCategory,
        onSelectCategory = { selectedCategory = it },
        scrollState = scrollState,
        modifier = modifier,
        categoryTitle = { it.displayTitle() },
    ) { category ->
        when (category) {
            SettingsCategory.APPEARANCE ->
                AppearanceSettingsSection(
                    state = state.preferences,
                    capabilities = state.capabilities,
                    onAction = onAction,
                )
            SettingsCategory.BEHAVIOR ->
                BehaviorSettingsSection(state = state.preferences, onAction = onAction)
            SettingsCategory.CONTENT_DENSITY ->
                ContentDensitySettingsSection(state = state.preferences, onAction = onAction)
            SettingsCategory.SYNCHRONIZATION ->
                SyncSettingsSection(
                    syncStatusSubtitle = state.syncStatusSubtitle,
                    onAction = onAction,
                )
            SettingsCategory.BACKUP ->
                BackupSettingsSection(state = state.preferences, onAction = onAction)
            SettingsCategory.SECURITY ->
                SecuritySettingsSection(
                    state = state.preferences,
                    isBiometricsAvailable = state.isBiometricsAvailable,
                    capabilities = state.capabilities,
                    onAction = onAction,
                )
            SettingsCategory.GENERAL -> GeneralSettingsSection(onAction = onAction)
            SettingsCategory.ABOUT ->
                AboutSettingsSection(
                    state = state.preferences,
                    capabilities = state.capabilities,
                    onAction = onAction,
                )
        }
    }

    when (val dialogState = state.activeDialog) {
        is SettingsDialogState.SingleSelection<*> -> {
            @Suppress("UNCHECKED_CAST")
            val s = dialogState as SettingsDialogState.SingleSelection<Any>
            SingleSelectionDialog(
                title = s.title,
                items = s.items,
                selectedItem = s.selectedItem,
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onConfirm = s.onConfirm,
            )
        }
        is SettingsDialogState.Theme -> {
            if (state.capabilities.supportsDynamicColors) {
                PreferenceEnumWithToggleDialog(
                    title = stringResource(Res.string.theme),
                    items = Theme.entries.map { SelectionItem(it, it.displayLabel()) },
                    selectedItem = dialogState.initialTheme,
                    toggleLabel = stringResource(Res.string.theme_use_dynamic_colors),
                    initialToggleValue = dialogState.initialUseDynamicColors,
                    onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                    onConfirm = dialogState.onConfirm,
                )
            } else {
                SingleSelectionDialog(
                    title = stringResource(Res.string.theme),
                    items = Theme.entries.map { SelectionItem(it, it.displayLabel()) },
                    selectedItem = dialogState.initialTheme,
                    onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                    onConfirm = { newTheme ->
                        dialogState.onConfirm(newTheme, dialogState.initialUseDynamicColors)
                    },
                )
            }
        }
        is SettingsDialogState.DateTimeFormat -> {
            DateTimeFormatDialog(
                initialDateFormat = dialogState.initialDate,
                initialTimeFormat = dialogState.initialTime,
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onConfirm = dialogState.onConfirm,
            )
        }
        is SettingsDialogState.NotesSort -> {
            NotesSortDialog(
                currentSort = dialogState.currentSort,
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onConfirm = dialogState.onConfirm,
            )
        }
        is SettingsDialogState.BooleanPref -> {
            PreferenceBooleanDialog(
                title = dialogState.title,
                message = dialogState.message,
                initialValue = dialogState.initialValue,
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onConfirm = dialogState.onConfirm,
            )
        }
        is SettingsDialogState.BackupPassword -> {
            TextInputDialog(
                title = stringResource(Res.string.backup_password),
                initialValue = dialogState.password,
                message = stringResource(Res.string.backup_password_hint),
                isPassword = true,
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onConfirm = dialogState.onConfirm,
            )
        }
        is SettingsDialogState.ExportPassword -> {
            ExportPasswordDialog(
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onConfirm = dialogState.onConfirm,
            )
        }
        is SettingsDialogState.ImportNotesPassword -> {
            ImportNotesDialog(
                title = stringResource(Res.string.backup_password),
                initialText = dialogState.initialPassword,
                message = stringResource(Res.string.import_backup_password_hint),
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onConfirm = dialogState.onConfirm,
            )
        }
        is SettingsDialogState.IconList -> {
            IconListDialog(
                title = dialogState.title,
                items = dialogState.items,
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onItemClick = dialogState.onItemClick,
                onHelpClick =
                    dialogState.helpUrl?.let { url -> { onAction(SettingsAction.OpenDocs(url)) } },
            )
        }
        is SettingsDialogState.ListSelection -> {
            ListDialog(
                title = dialogState.title,
                items = dialogState.items,
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onItemClick = dialogState.onItemClick,
            )
        }
        is SettingsDialogState.Confirm -> {
            ConfirmDialog(
                title = dialogState.title,
                message = dialogState.message,
                positiveButtonText =
                    dialogState.positiveButtonText.ifEmpty { stringResource(Res.string.ok) },
                negativeButtonText =
                    dialogState.negativeButtonText.ifEmpty { stringResource(Res.string.cancel) },
                neutralButtonText = dialogState.neutralButtonText,
                onNeutralButtonClick = dialogState.onNeutralButtonClick,
                onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                onConfirm = dialogState.onConfirm,
            )
        }
        is SettingsDialogState.EncryptDatabase -> {
            if (NotallyDatabase.FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB) {
                EncryptDatabaseDialog(
                    onDismissRequest = { onAction(SettingsAction.DismissDialog) },
                    onContinue = dialogState.onContinue,
                )
            }
        }
        null -> {}
    }

    val importProgress = state.importProgress
    if (importProgress?.inProgress == true) {
        val countText =
            stringResource(Res.string.count, importProgress.current, importProgress.total)
        val msg =
            if (importProgress.countSuffix != null) {
                "$countText ${importProgress.countSuffix}"
            } else {
                countText
            }
        val progressValue =
            if (importProgress.indeterminate || importProgress.total == 0) null
            else importProgress.current.toFloat() / importProgress.total.toFloat()

        ProgressDialog(
            title = stringResource(Res.string.importing_backup),
            message = msg,
            progress = progressValue,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    NotallyXTheme { SettingsScreen(state = SettingsUiState()) }
}
