package com.philkes.notallyx.feature.editor

import com.philkes.notallyx.core.preference.DefaultListNoteViewMode
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.feature.settings.PreferencesUiModel

internal object EditorRouteHelpers {

    val DEFAULT_BUILT_IN_COLORS: Set<String> = buildSet {
        add(BaseNote.COLOR_DEFAULT)
        Color.entries.forEach { add(it.toColorString()) }
    }

    fun buildColorPalette(preferences: PreferencesUiModel, currentColor: String): Set<String> =
        buildSet {
            addAll(DEFAULT_BUILT_IN_COLORS)
            addAll(preferences.customColors)
            if (currentColor.isNotBlank()) add(currentColor)
        }

    fun resolveInitialViewMode(
        existingNote: BaseNote?,
        defaultMode: DefaultListNoteViewMode,
    ): NoteViewMode {
        if (existingNote == null) return NoteViewMode.EDIT
        return when (defaultMode) {
            DefaultListNoteViewMode.READ_ONLY -> NoteViewMode.READ_ONLY
            DefaultListNoteViewMode.EDIT -> NoteViewMode.EDIT
            DefaultListNoteViewMode.LAST_USED -> existingNote.viewMode
        }
    }

    fun availableDesktopNoteActions(): List<EditAction> =
        listOf(
            EditAction.SEARCH,
            EditAction.PIN,
            EditAction.REMINDERS,
            EditAction.LABELS,
            EditAction.CHANGE_COLOR,
            EditAction.DUPLICATE,
            EditAction.EXPORT,
            EditAction.SHARE,
            EditAction.TOGGLE_VIEW_MODE,
            EditAction.CONVERT,
            EditAction.ARCHIVE,
            EditAction.DELETE,
        )

    fun availableDesktopListActions(): List<EditAction> = availableDesktopNoteActions()

    fun updateCustomColorsOnChange(
        prefs: PreferencesUiModel,
        oldColor: String,
        newColor: String,
    ): PreferencesUiModel {
        val updatedCustom =
            (prefs.customColors.filterNot { it.equals(oldColor, ignoreCase = true) } + newColor)
                .filterNot { it in DEFAULT_BUILT_IN_COLORS }
                .distinct()
        val updatedDefault =
            if (prefs.defaultNoteColor.equals(oldColor, ignoreCase = true)) newColor
            else prefs.defaultNoteColor
        return prefs.copy(customColors = updatedCustom, defaultNoteColor = updatedDefault)
    }

    fun updateCustomColorsOnDelete(
        prefs: PreferencesUiModel,
        colorToDelete: String,
        replacementColor: String,
    ): PreferencesUiModel {
        val updatedCustom =
            prefs.customColors.filterNot { it.equals(colorToDelete, ignoreCase = true) }
        val updatedDefault =
            if (prefs.defaultNoteColor.equals(colorToDelete, ignoreCase = true)) replacementColor
            else prefs.defaultNoteColor
        return prefs.copy(customColors = updatedCustom, defaultNoteColor = updatedDefault)
    }
}
