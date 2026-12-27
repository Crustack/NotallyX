package com.philkes.notallyx.feature.settings.sections

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.about
import com.philkes.notallyx.always_show_search_bar
import com.philkes.notallyx.appearance
import com.philkes.notallyx.auto_backup
import com.philkes.notallyx.auto_backup_last
import com.philkes.notallyx.auto_backup_on_save
import com.philkes.notallyx.auto_backups_folder
import com.philkes.notallyx.auto_backups_folder_set
import com.philkes.notallyx.auto_remove_deleted_notes
import com.philkes.notallyx.auto_save_after_idle_time
import com.philkes.notallyx.backup
import com.philkes.notallyx.backup_password
import com.philkes.notallyx.backup_period_days
import com.philkes.notallyx.backup_periodic
import com.philkes.notallyx.behaviour
import com.philkes.notallyx.biometric_lock
import com.philkes.notallyx.biometric_lock_enabled_with_encryption
import com.philkes.notallyx.clear_data
import com.philkes.notallyx.content_density
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.preference.BiometricLock
import com.philkes.notallyx.core.preference.Constants.EMPTY_PATH
import com.philkes.notallyx.core.preference.Constants.MAX_ITEMS_MAX
import com.philkes.notallyx.core.preference.Constants.MAX_LABELS_IN_NAVIGATION_MAX
import com.philkes.notallyx.core.preference.Constants.MAX_TITLE_LINES_MAX
import com.philkes.notallyx.core.preference.Constants.MAX_TITLE_LINES_MIN
import com.philkes.notallyx.core.preference.Constants.NUMBER_PREF_DISABLED
import com.philkes.notallyx.core.preference.Constants.PASSWORD_EMPTY
import com.philkes.notallyx.core.preference.Constants.START_VIEW_DEFAULT
import com.philkes.notallyx.core.preference.Constants.START_VIEW_UNLABELED
import com.philkes.notallyx.core.preference.Constants.TEXT_SIZE_MAX
import com.philkes.notallyx.core.preference.Constants.TEXT_SIZE_MIN
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.DefaultListNoteViewMode
import com.philkes.notallyx.core.preference.ListItemSort
import com.philkes.notallyx.core.preference.NotesView
import com.philkes.notallyx.core.preference.PeriodicBackup.Companion.BACKUP_MAX_MAX
import com.philkes.notallyx.core.preference.PeriodicBackup.Companion.BACKUP_MAX_MIN
import com.philkes.notallyx.core.preference.PeriodicBackup.Companion.BACKUP_PERIOD_DAYS_MAX
import com.philkes.notallyx.core.preference.PeriodicBackup.Companion.BACKUP_PERIOD_DAYS_MIN
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.ui.components.DocsHelpButton
import com.philkes.notallyx.core.ui.components.SectionHeaderItem
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.extensions.formatDate
import com.philkes.notallyx.date_format_note_view
import com.philkes.notallyx.date_format_overview
import com.philkes.notallyx.days
import com.philkes.notallyx.default_list_note_view_mode
import com.philkes.notallyx.disabled
import com.philkes.notallyx.disallow_screenshots
import com.philkes.notallyx.documentation
import com.philkes.notallyx.donate
import com.philkes.notallyx.enabled as enabledRes
import com.philkes.notallyx.enabled
import com.philkes.notallyx.export_backup
import com.philkes.notallyx.export_encryption
import com.philkes.notallyx.export_settings
import com.philkes.notallyx.feature.settings.PlatformBooleanPreferenceRow
import com.philkes.notallyx.feature.settings.PlatformEnumPreferenceRow
import com.philkes.notallyx.feature.settings.PreferenceRow
import com.philkes.notallyx.feature.settings.PreferencesUiModel
import com.philkes.notallyx.feature.settings.SeekBarPreferenceRow
import com.philkes.notallyx.feature.settings.SettingsAction
import com.philkes.notallyx.feature.settings.SettingsCapabilities
import com.philkes.notallyx.feature.settings.SettingsCategory
import com.philkes.notallyx.feature.settings.StepperPreferenceRow
import com.philkes.notallyx.feature.settings.dialogs.displayLabel
import com.philkes.notallyx.feature.settings.displayLabel
import com.philkes.notallyx.general
import com.philkes.notallyx.images_hidden_in_overview_title
import com.philkes.notallyx.import_backup
import com.philkes.notallyx.import_other
import com.philkes.notallyx.import_settings
import com.philkes.notallyx.labels_hidden_in_overview_title
import com.philkes.notallyx.list_item_auto_sort
import com.philkes.notallyx.max_backups
import com.philkes.notallyx.max_items_to_display
import com.philkes.notallyx.max_labels_to_display
import com.philkes.notallyx.max_lines_to_display
import com.philkes.notallyx.max_lines_to_display_title
import com.philkes.notallyx.notes
import com.philkes.notallyx.notes_sorted_by
import com.philkes.notallyx.off
import com.philkes.notallyx.rate
import com.philkes.notallyx.reset_settings
import com.philkes.notallyx.security
import com.philkes.notallyx.send_feedback
import com.philkes.notallyx.settings
import com.philkes.notallyx.source_code
import com.philkes.notallyx.start_view
import com.philkes.notallyx.sync
import com.philkes.notallyx.sync_status_disabled
import com.philkes.notallyx.tap_to_set_up
import com.philkes.notallyx.text_default
import com.philkes.notallyx.text_size_note_editor
import com.philkes.notallyx.text_size_overview
import com.philkes.notallyx.theme
import com.philkes.notallyx.unlabeled
import com.philkes.notallyx.view
import com.philkes.notallyx.view_crash_logs
import com.philkes.notallyx.view_logs
import java.util.Date
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsCategory.displayTitle(): String =
    when (this) {
        SettingsCategory.APPEARANCE -> stringResource(Res.string.appearance)
        SettingsCategory.BEHAVIOR -> stringResource(Res.string.behaviour)
        SettingsCategory.CONTENT_DENSITY -> stringResource(Res.string.content_density)
        SettingsCategory.SYNCHRONIZATION -> stringResource(Res.string.sync)
        SettingsCategory.BACKUP -> stringResource(Res.string.backup)
        SettingsCategory.SECURITY -> stringResource(Res.string.security)
        SettingsCategory.GENERAL -> stringResource(Res.string.general)
        SettingsCategory.ABOUT -> stringResource(Res.string.about)
    }

@Composable
private fun formatDateTime(
    dateFormat: DateFormat,
    timeFormat: TimeFormat,
): String {
    val dateText = if (dateFormat == DateFormat.NONE) "" else dateFormat.displayLabel()
    val timeText = if (timeFormat == TimeFormat.NONE) "" else timeFormat.displayLabel()
    return when {
        dateFormat == DateFormat.NONE && timeFormat == TimeFormat.NONE -> dateFormat.displayLabel()
        dateFormat == DateFormat.NONE -> timeText
        timeFormat == TimeFormat.NONE -> dateText
        else -> "$dateText $timeText"
    }
}

@Composable
internal fun AppearanceSettingsSection(
    state: PreferencesUiModel,
    capabilities: SettingsCapabilities,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val notesViewOptions = NotesView.entries.map { it to it.displayLabel() }
    val themeOptions = Theme.entries.map { it to it.displayLabel() }

    Column(modifier = modifier) {
        SectionHeaderItem(title = stringResource(Res.string.appearance))
        PlatformEnumPreferenceRow(
            title = stringResource(Res.string.view),
            options = notesViewOptions,
            selected = state.notesView,
            onSelected = { onAction(SettingsAction.SetNotesView(it)) },
            onDialogRequested = { onAction(SettingsAction.ShowNotesViewDialog) },
            modifier = Modifier.testTag(TestTags.SETTINGS_NOTES_VIEW),
        )
        PlatformEnumPreferenceRow(
            title = stringResource(Res.string.theme),
            options = themeOptions,
            selected = state.theme,
            onSelected = { onAction(SettingsAction.SetTheme(it, state.useDynamicColors)) },
            onDialogRequested = { onAction(SettingsAction.ShowThemeDialog) },
            preferDropdown = true,
            modifier = Modifier.testTag(TestTags.SETTINGS_THEME),
        )
        PreferenceRow(
            title = stringResource(Res.string.date_format_overview),
            value = formatDateTime(state.dateFormatOverview, state.timeFormatOverview),
            onClick = { onAction(SettingsAction.ShowDateFormatOverviewDialog) },
        )
        PreferenceRow(
            title = stringResource(Res.string.date_format_note_view),
            value = formatDateTime(state.dateFormatNoteView, state.timeFormatNoteView),
            onClick = { onAction(SettingsAction.ShowDateFormatNoteViewDialog) },
        )
        SeekBarPreferenceRow(
            title = stringResource(Res.string.text_size_note_editor),
            value = state.textSizeNoteEditor,
            valueRange = TEXT_SIZE_MIN..TEXT_SIZE_MAX,
            showPreviewText = true,
            onValueChange = { onAction(SettingsAction.SetTextSizeNoteEditor(it)) },
        )
        SeekBarPreferenceRow(
            title = stringResource(Res.string.text_size_overview),
            value = state.textSizeOverview,
            valueRange = TEXT_SIZE_MIN..TEXT_SIZE_MAX,
            showPreviewText = true,
            onValueChange = { onAction(SettingsAction.SetTextSizeOverview(it)) },
        )
        if (capabilities.supportsAlwaysShowSearchBar) {
            PlatformBooleanPreferenceRow(
                title = stringResource(Res.string.always_show_search_bar),
                checked = state.alwaysShowSearchBar,
                onCheckedChange = { onAction(SettingsAction.SetAlwaysShowSearchBar(it)) },
                onDialogRequested = { onAction(SettingsAction.ShowAlwaysShowSearchBarDialog) },
            )
        }
    }
}

@Composable
internal fun BehaviorSettingsSection(
    state: PreferencesUiModel,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val notesText =
        "${stringResource(Res.string.notes)} (${stringResource(Res.string.text_default)})"
    val unlabeledText = stringResource(Res.string.unlabeled)
    val startViewValueText =
        when (state.startView) {
            START_VIEW_DEFAULT -> notesText
            START_VIEW_UNLABELED -> unlabeledText
            else -> state.startView
        }
    val offText = stringResource(Res.string.off)
    val daySingular = pluralStringResource(Res.plurals.days, 1)
    val dayPlural = pluralStringResource(Res.plurals.days, 2)
    val listSortOptions = ListItemSort.entries.map { it to it.displayLabel() }
    val viewModeOptions = DefaultListNoteViewMode.entries.map { it to it.displayLabel() }

    Column(modifier = modifier) {
        SectionHeaderItem(title = stringResource(Res.string.behaviour))
        PreferenceRow(
            title = stringResource(Res.string.notes_sorted_by),
            value = state.notesSort.displayLabel(),
            modifier = Modifier.testTag(TestTags.SETTINGS_SORTING),
            onClick = { onAction(SettingsAction.ShowNotesSortDialog) },
        )
        PlatformEnumPreferenceRow(
            title = stringResource(Res.string.list_item_auto_sort),
            options = listSortOptions,
            selected = state.listItemSorting,
            onSelected = { onAction(SettingsAction.SetListItemSorting(it)) },
            onDialogRequested = { onAction(SettingsAction.ShowListItemSortingDialog) },
            preferDropdown = true,
        )
        PreferenceRow(
            title = stringResource(Res.string.start_view),
            value = startViewValueText,
            onClick = { onAction(SettingsAction.ShowStartViewDialog) },
        )
        PlatformEnumPreferenceRow(
            title = stringResource(Res.string.default_list_note_view_mode),
            options = viewModeOptions,
            selected = state.defaultListNoteViewMode,
            onSelected = { onAction(SettingsAction.SetDefaultListNoteViewMode(it)) },
            onDialogRequested = { onAction(SettingsAction.ShowDefaultListNoteViewModeDialog) },
        )
        StepperPreferenceRow(
            title = stringResource(Res.string.auto_save_after_idle_time),
            value = state.autoSaveAfterIdleTime,
            valueRange = NUMBER_PREF_DISABLED..Int.MAX_VALUE,
            labelFormatter = { v -> if (v == -1) offText else "${v}s" },
            onValueChange = { onAction(SettingsAction.SetAutoSaveAfterIdleTime(it)) },
        )
        StepperPreferenceRow(
            title = stringResource(Res.string.auto_remove_deleted_notes),
            value = state.autoRemoveDeletedNotesAfterDays,
            valueRange = 0..Int.MAX_VALUE,
            labelFormatter = { v ->
                if (v == 0) offText else "$v ${if (v == 1) daySingular else dayPlural}"
            },
            onValueChange = { onAction(SettingsAction.UpdateAutoRemoveDays(it)) },
        )
    }
}

@Composable
internal fun ContentDensitySettingsSection(
    state: PreferencesUiModel,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SectionHeaderItem(title = stringResource(Res.string.content_density))
        SeekBarPreferenceRow(
            title = stringResource(Res.string.max_lines_to_display_title),
            value = state.maxTitle.toFloat(),
            valueRange = MAX_TITLE_LINES_MIN.toFloat()..MAX_TITLE_LINES_MAX.toFloat(),
            onValueChange = { onAction(SettingsAction.SetMaxTitle(it.roundToInt())) },
        )
        SeekBarPreferenceRow(
            title = stringResource(Res.string.max_items_to_display),
            value = state.maxItems.toFloat(),
            valueRange = 0f..MAX_ITEMS_MAX.toFloat(),
            onValueChange = { onAction(SettingsAction.SetMaxItems(it.roundToInt())) },
        )
        SeekBarPreferenceRow(
            title = stringResource(Res.string.max_lines_to_display),
            value = state.maxLines.toFloat(),
            valueRange = 0f..MAX_ITEMS_MAX.toFloat(),
            onValueChange = { onAction(SettingsAction.SetMaxLines(it.roundToInt())) },
        )
        StepperPreferenceRow(
            title = stringResource(Res.string.max_labels_to_display),
            value = state.maxLabels,
            valueRange = 0..MAX_LABELS_IN_NAVIGATION_MAX,
            onValueChange = { onAction(SettingsAction.SetMaxLabels(it)) },
        )
        PlatformBooleanPreferenceRow(
            title = stringResource(Res.string.labels_hidden_in_overview_title),
            checked = state.labelTagsHiddenInOverview,
            onCheckedChange = { onAction(SettingsAction.SetLabelTagsHidden(it)) },
            onDialogRequested = { onAction(SettingsAction.ShowLabelTagsHiddenDialog) },
        )
        PlatformBooleanPreferenceRow(
            title = stringResource(Res.string.images_hidden_in_overview_title),
            checked = state.imagesHiddenInOverview,
            onCheckedChange = { onAction(SettingsAction.SetImagesHidden(it)) },
            onDialogRequested = { onAction(SettingsAction.ShowImagesHiddenDialog) },
        )
    }
}

@Composable
internal fun SyncSettingsSection(
    syncStatusSubtitle: String?,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SectionHeaderItem(
            title = stringResource(Res.string.sync),
            trailingContent = {
                DocsHelpButton(
                    onClick = { onAction(SettingsAction.OpenDocs(DocsLinks.sync)) },
                    testTag = TestTags.SETTINGS_SYNC_HELP_BUTTON,
                )
            },
        )
        PreferenceRow(
            title = stringResource(Res.string.sync),
            value = syncStatusSubtitle ?: stringResource(Res.string.sync_status_disabled),
            modifier = Modifier.testTag(TestTags.SETTINGS_SYNC),
            onClick = { onAction(SettingsAction.OpenSyncSettings) },
        )
    }
}

@Composable
internal fun BackupSettingsSection(
    state: PreferencesUiModel,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backupsFolderText =
        if (state.backupsFolder == EMPTY_PATH) {
            stringResource(Res.string.tap_to_set_up)
        } else {
            state.backupsFolder
        }
    val periodicBackupsEnabled =
        state.periodicBackups.periodInDays > 0 && state.backupsFolder != EMPTY_PATH

    Column(modifier = modifier) {
        SectionHeaderItem(
            title = stringResource(Res.string.backup),
            trailingContent = {
                DocsHelpButton(
                    onClick = { onAction(SettingsAction.OpenDocs(DocsLinks.backups)) },
                    testTag = TestTags.SETTINGS_BACKUP_HELP_BUTTON,
                )
            },
        )
        PreferenceRow(
            title = stringResource(Res.string.import_backup),
            onClick = { onAction(SettingsAction.RequestImportBackup) },
        )
        PreferenceRow(
            title = stringResource(Res.string.import_other),
            onClick = { onAction(SettingsAction.ShowImportOtherDialog) },
        )
        PreferenceRow(
            title = stringResource(Res.string.export_backup),
            onClick = { onAction(SettingsAction.RequestExportBackup) },
        )

        SectionHeaderItem(title = stringResource(Res.string.auto_backup))
        PreferenceRow(
            title = stringResource(Res.string.auto_backups_folder),
            value = backupsFolderText,
            onClick = { onAction(SettingsAction.ClickBackupsFolder) },
        )
        PreferenceRow(
            title = stringResource(Res.string.auto_backup_on_save),
            value =
                if (state.backupsFolder == EMPTY_PATH)
                    stringResource(Res.string.auto_backups_folder_set)
                else if (state.backupOnSave) stringResource(Res.string.enabled)
                else stringResource(Res.string.disabled),
            enabled = state.backupsFolder != EMPTY_PATH,
            onClick = { onAction(SettingsAction.ShowBackupOnSaveDialog) },
        )
        PreferenceRow(
            title = stringResource(Res.string.backup_periodic),
            value =
                if (state.backupsFolder == EMPTY_PATH)
                    stringResource(Res.string.auto_backups_folder_set)
                else if (periodicBackupsEnabled) stringResource(Res.string.enabled)
                else stringResource(Res.string.disabled),
            enabled = state.backupsFolder != EMPTY_PATH,
            onClick = { onAction(SettingsAction.ShowPeriodicBackupsDialog) },
        )
        if (state.periodicBackupLastExecution != -1L) {
            val lastBackupFormatted =
                Date(state.periodicBackupLastExecution)
                    .formatDate(
                        state.dateFormatOverview,
                        state.timeFormatOverview,
                        ensureFullFormat = true,
                    )
            Text(
                text = "${stringResource(Res.string.auto_backup_last)}: $lastBackupFormatted",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        StepperPreferenceRow(
            title = stringResource(Res.string.backup_period_days),
            value = state.periodicBackups.periodInDays,
            valueRange = BACKUP_PERIOD_DAYS_MIN..BACKUP_PERIOD_DAYS_MAX,
            enabled = periodicBackupsEnabled,
            onValueChange = { onAction(SettingsAction.SetPeriodicBackupsPeriodInDays(it)) },
        )
        StepperPreferenceRow(
            title = stringResource(Res.string.max_backups),
            value = state.periodicBackups.maxBackups,
            valueRange = BACKUP_MAX_MIN..BACKUP_MAX_MAX,
            enabled = periodicBackupsEnabled,
            onValueChange = { onAction(SettingsAction.SetPeriodicBackupsMax(it)) },
        )
    }
}

@Composable
internal fun SecuritySettingsSection(
    state: PreferencesUiModel,
    isBiometricsAvailable: Boolean,
    capabilities: SettingsCapabilities,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val biometricLockText =
        if (
            NotallyDatabase.FEATURE_FLAG_BIOMETRIC_ENCRYPTS_DB &&
                state.biometricLock == BiometricLock.ENABLED &&
                state.biometricLockEncryptsDb
        ) {
            stringResource(Res.string.biometric_lock_enabled_with_encryption)
        } else {
            state.biometricLock.displayLabel()
        }

    Column(modifier = modifier) {
        SectionHeaderItem(
            title = stringResource(Res.string.security),
            trailingContent = {
                DocsHelpButton(
                    onClick = { onAction(SettingsAction.OpenDocs(DocsLinks.securityPrivacy)) },
                    testTag = TestTags.SETTINGS_SECURITY_HELP_BUTTON,
                )
            },
        )
        if (capabilities.supportsBiometrics && isBiometricsAvailable) {
            PreferenceRow(
                modifier = Modifier.testTag(TestTags.SETTINGS_BIOMETRIC_LOCK),
                title = stringResource(Res.string.biometric_lock),
                value = biometricLockText,
                onClick = { onAction(SettingsAction.ShowBiometricLockDialog) },
            )
        }
        if (capabilities.supportsBackupPassword) {
            PreferenceRow(
                title = stringResource(Res.string.backup_password),
                value =
                    if (state.backupPassword != PASSWORD_EMPTY) "••••••••"
                    else stringResource(Res.string.tap_to_set_up),
                onClick = { onAction(SettingsAction.ShowBackupPasswordDialog) },
            )
        }
        if (capabilities.supportsExportEncryption) {
            PreferenceRow(
                title = stringResource(Res.string.export_encryption),
                value =
                    stringResource(
                        if (state.isExportEncryptionEnabled) Res.string.enabledRes
                        else Res.string.disabled
                    ),
                onClick = { onAction(SettingsAction.ShowExportEncryptionDialog) },
            )
        }
        if (capabilities.supportsSecureFlag) {
            PlatformBooleanPreferenceRow(
                title = stringResource(Res.string.disallow_screenshots),
                checked = state.secureFlag,
                onCheckedChange = { onAction(SettingsAction.SetSecureFlag(it)) },
                onDialogRequested = { onAction(SettingsAction.ShowSecureFlagDialog) },
            )
        }
    }
}

@Composable
internal fun GeneralSettingsSection(
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SectionHeaderItem(title = stringResource(Res.string.settings))
        PreferenceRow(
            title = stringResource(Res.string.import_settings),
            onClick = { onAction(SettingsAction.RequestImportSettings) },
        )
        PreferenceRow(
            title = stringResource(Res.string.export_settings),
            onClick = { onAction(SettingsAction.RequestExportSettings) },
        )
        PreferenceRow(
            title = stringResource(Res.string.reset_settings),
            onClick = { onAction(SettingsAction.RequestResetSettings) },
        )
        PreferenceRow(
            title = stringResource(Res.string.clear_data),
            onClick = { onAction(SettingsAction.RequestClearData) },
        )
    }
}

@Composable
internal fun AboutSettingsSection(
    state: PreferencesUiModel,
    capabilities: SettingsCapabilities,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SectionHeaderItem(title = stringResource(Res.string.about))
        if (capabilities.supportsSendFeedback) {
            PreferenceRow(
                title = stringResource(Res.string.send_feedback),
                onClick = { onAction(SettingsAction.ShowSendFeedbackDialog) },
            )
        }
        if (capabilities.supportsPlayStoreRating) {
            PreferenceRow(
                title = stringResource(Res.string.rate),
                onClick = { onAction(SettingsAction.RateApp) },
            )
        }
        PreferenceRow(
            title = stringResource(Res.string.donate),
            onClick = { onAction(SettingsAction.Donate) },
        )
        if (capabilities.supportsViewLogs) {
            PreferenceRow(
                title = stringResource(Res.string.view_logs),
                onClick = { onAction(SettingsAction.ViewLogs) },
            )
        }
        if (capabilities.supportsCrashLogs) {
            PreferenceRow(
                title = stringResource(Res.string.view_crash_logs),
                onClick = { onAction(SettingsAction.ShowCrashesDialog) },
            )
        }
        PreferenceRow(
            title = stringResource(Res.string.documentation),
            onClick = { onAction(SettingsAction.OpenDocumentation) },
        )
        PreferenceRow(
            title = stringResource(Res.string.source_code),
            onClick = { onAction(SettingsAction.OpenSourceCode) },
        )
        if (state.appVersion.isNotEmpty()) {
            Text(
                text = "v${state.appVersion}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            )
        }
    }
}
