package com.philkes.notallyx.core.preference.migration

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.datastore.core.DataMigration
import com.philkes.notallyx.core.common.extensions.deserializeEnums
import com.philkes.notallyx.core.common.extensions.fromCamelCaseToEnumName
import com.philkes.notallyx.core.common.extensions.getDefaultSharedPreferences
import com.philkes.notallyx.core.common.extensions.toPreservedByteArray
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.preference.NotesSort
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.PeriodicBackup
import com.philkes.notallyx.core.preference.SortDirection
import com.philkes.notallyx.core.preference.model.UserPreferences
import com.philkes.notallyx.data.model.Type

class SharedPreferencesToUserPreferencesMigration(
    private val context: Context,
    private val sharedPrefsProvider: (() -> SharedPreferences)? = null,
) : DataMigration<UserPreferences> {

    private val sharedPrefs by lazy {
        sharedPrefsProvider?.invoke() ?: context.getDefaultSharedPreferences()
    }

    override suspend fun shouldMigrate(currentData: UserPreferences): Boolean {
        return sharedPrefs.all.isNotEmpty()
    }

    override suspend fun migrate(currentData: UserPreferences): UserPreferences {
        val sp = sharedPrefs
        val all = sp.all

        val widgets = currentData.widgets.toMutableMap()
        val widgetNoteTypes = currentData.widgetNoteTypes.toMutableMap()

        for ((key, value) in all) {
            if (key.startsWith("widget:")) {
                val id = key.substringAfter("widget:").toIntOrNull()
                val noteId = (value as? Number)?.toLong()
                if (id != null && noteId != null) {
                    widgets[id] = noteId
                }
            } else if (key.startsWith("widgetNoteType:")) {
                val id = key.substringAfter("widgetNoteType:").toIntOrNull()
                val typeStr = value as? String
                if (id != null && typeStr != null) {
                    try {
                        widgetNoteTypes[id] = Type.valueOf(typeStr)
                    } catch (_: Exception) {}
                }
            }
        }

        val sortedByName = safeString(all, "notesSorting")
        val sortedBy =
            sortedByName?.let {
                try {
                    NotesSortBy.fromValue(it)
                } catch (_: Exception) {
                    currentData.notesSorting.sortedBy
                }
            } ?: currentData.notesSorting.sortedBy

        val sortDirectionName = safeString(all, "notesSortingDirection")
        val sortDirection =
            sortDirectionName?.let {
                try {
                    SortDirection.valueOf(it)
                } catch (_: Exception) {
                    currentData.notesSorting.sortDirection
                }
            } ?: currentData.notesSorting.sortDirection

        val notesSorting = NotesSort(sortedBy, sortDirection)

        val periodInDays =
            safeInt(all, "autoBackupPeriodDays", currentData.periodicBackups.periodInDays)
        val maxBackups = safeInt(all, "maxBackups", currentData.periodicBackups.maxBackups)
        val periodicBackups = PeriodicBackup(periodInDays, maxBackups)

        val editTopActions =
            safeString(all, "editNoteActivityTopActions")?.let {
                EditAction::class.java.deserializeEnums(it)
            } ?: currentData.editNoteActivityTopActions

        val iv = safeString(all, "encryption_iv")?.toPreservedByteArray ?: currentData.iv
        val databaseEncryptionKey =
            safeString(all, "database_encryption_key")?.toPreservedByteArray
                ?: currentData.databaseEncryptionKey

        return currentData
            .copy(
                theme = getEnum(all, "theme", currentData.theme),
                useDynamicColors =
                    safeBoolean(all, "useDynamicColors", currentData.useDynamicColors),
                textSizeNoteEditor =
                    safeFloat(all, "textSizeNoteEditor", currentData.textSizeNoteEditor),
                textSizeOverview = safeFloat(all, "textSizeOverview", currentData.textSizeOverview),
                dateFormatOverview =
                    getEnum(all, "dateFormatOverview", currentData.dateFormatOverview),
                timeFormatOverview =
                    getEnum(all, "timeFormatOverview", currentData.timeFormatOverview),
                dateFormatNoteView =
                    getEnum(all, "dateFormatNoteView", currentData.dateFormatNoteView),
                timeFormatNoteView =
                    getEnum(all, "timeFormatNoteView", currentData.timeFormatNoteView),
                notesView = getEnum(all, "view", currentData.notesView),
                notesSorting = notesSorting,
                startView = safeString(all, "startView") ?: currentData.startView,
                listItemSorting = getEnum(all, "listItemSorting", currentData.listItemSorting),
                defaultListNoteViewMode =
                    getEnum(all, "defaultListNoteViewMode", currentData.defaultListNoteViewMode),
                maxItems = safeInt(all, "maxItemsToDisplayInList.v1", currentData.maxItems),
                maxLines = safeInt(all, "maxLinesToDisplayInNote.v1", currentData.maxLines),
                maxTitle = safeInt(all, "maxLinesToDisplayInTitle", currentData.maxTitle),
                labelsHidden =
                    safeStringSet(all, "labelsHiddenInNavigation") ?: currentData.labelsHidden,
                labelTagsHiddenInOverview =
                    safeBoolean(
                        all,
                        "labelsHiddenInOverview",
                        currentData.labelTagsHiddenInOverview,
                    ),
                imagesHiddenInOverview =
                    safeBoolean(all, "imagesHiddenInOverview", currentData.imagesHiddenInOverview),
                alwaysShowSearchBar =
                    safeBoolean(all, "alwaysShowSearchBar", currentData.alwaysShowSearchBar),
                maxLabels = safeInt(all, "maxLabelsInNavigation", currentData.maxLabels),
                backupsFolder = safeString(all, "autoBackup") ?: currentData.backupsFolder,
                backupOnSave = safeBoolean(all, "backupOnSave", currentData.backupOnSave),
                periodicBackups = periodicBackups,
                periodicBackupLastExecution =
                    safeLong(
                        all,
                        "periodicBackupLastExecution",
                        currentData.periodicBackupLastExecution,
                    ),
                autoRemoveDeletedNotesAfterDays =
                    safeInt(
                        all,
                        "autoRemoveDeletedNotesAfterDays",
                        currentData.autoRemoveDeletedNotesAfterDays,
                    ),
                autoSaveAfterIdleTime =
                    safeInt(all, "autoSaveAfterIdleTime", currentData.autoSaveAfterIdleTime),
                biometricLock = getEnum(all, "biometricLock", currentData.biometricLock),
                biometricLockEncryptsDb =
                    safeBoolean(
                        all,
                        "biometricLockEncryptsDb",
                        currentData.biometricLockEncryptsDb,
                    ),
                iv = iv,
                databaseEncryptionKey = databaseEncryptionKey,
                secureFlag = safeBoolean(all, "secureFlag", currentData.secureFlag),
                dataInPublicFolder =
                    safeBoolean(all, "dataOnExternalStorage", currentData.dataInPublicFolder),
                editNoteActivityTopActions = editTopActions,
                editNoteActivityBottomAction =
                    getEnum(
                        all,
                        "editNoteActivityBottomAction",
                        currentData.editNoteActivityBottomAction,
                    ),
                dataSchemaId = safeInt(all, "dataSchemaId", currentData.dataSchemaId),
                defaultNoteColor =
                    safeString(all, "defaultNoteColor") ?: currentData.defaultNoteColor,
                widgets = widgets,
                widgetNoteTypes = widgetNoteTypes,
            )
            .sanitized()
    }

    override suspend fun cleanUp() {
        sharedPrefs.edit(commit = true) { clear() }
    }

    private fun safeFloat(all: Map<String, *>, key: String, defaultValue: Float): Float {
        return when (val v = all[key]) {
            is Number -> v.toFloat()
            is String -> v.toFloatOrNull() ?: defaultValue
            else -> defaultValue
        }
    }

    private fun safeInt(all: Map<String, *>, key: String, defaultValue: Int): Int {
        return when (val v = all[key]) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull() ?: v.toDoubleOrNull()?.toInt() ?: defaultValue
            else -> defaultValue
        }
    }

    private fun safeLong(all: Map<String, *>, key: String, defaultValue: Long): Long {
        return when (val v = all[key]) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: v.toDoubleOrNull()?.toLong() ?: defaultValue
            else -> defaultValue
        }
    }

    private fun safeBoolean(all: Map<String, *>, key: String, defaultValue: Boolean): Boolean {
        return when (val v = all[key]) {
            is Boolean -> v
            is String -> v.toBooleanStrictOrNull() ?: defaultValue
            else -> defaultValue
        }
    }

    private fun safeString(all: Map<String, *>, key: String): String? {
        return all[key] as? String
    }

    private fun safeStringSet(all: Map<String, *>, key: String): Set<String>? {
        val raw = all[key] as? Set<*> ?: return null
        return raw.filterIsInstance<String>().toSet()
    }

    private inline fun <reified T : Enum<T>> getEnum(
        all: Map<String, *>,
        key: String,
        defaultValue: T,
    ): T {
        val str = safeString(all, key) ?: return defaultValue
        return try {
            java.lang.Enum.valueOf(T::class.java, str.fromCamelCaseToEnumName())
        } catch (_: Exception) {
            try {
                java.lang.Enum.valueOf(T::class.java, str)
            } catch (_: Exception) {
                defaultValue
            }
        }
    }
}
