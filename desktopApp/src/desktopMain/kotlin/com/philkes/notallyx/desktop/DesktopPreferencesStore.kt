package com.philkes.notallyx.desktop

import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.feature.settings.PreferencesUiModel
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

class DesktopPreferencesStore(
    private val pathProvider: PathProvider,
    initialPreferences: PreferencesUiModel? = null,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        isLenient = true
    }

    private val preferencesFile: File
        get() = File(pathProvider.getPreferencesDirectory(), PREFERENCES_FILE_NAME)

    private val _preferences = MutableStateFlow(initialPreferences ?: loadPreferences())
    val preferences: StateFlow<PreferencesUiModel> = _preferences.asStateFlow()

    private fun loadPreferences(): PreferencesUiModel {
        return try {
            if (preferencesFile.exists()) {
                sanitize(json.decodeFromString<PreferencesUiModel>(preferencesFile.readText()))
            } else {
                PreferencesUiModel()
            }
        } catch (_: Exception) {
            PreferencesUiModel()
        }
    }

    fun updatePreferences(update: (PreferencesUiModel) -> PreferencesUiModel) {
        val newPrefs = sanitize(update(_preferences.value))
        _preferences.value = newPrefs
        savePreferencesDirectly(newPrefs)
    }

    fun setPreferences(newPrefs: PreferencesUiModel) {
        val sanitized = sanitize(newPrefs)
        _preferences.value = sanitized
        savePreferencesDirectly(sanitized)
    }

    fun exportToJson(): String {
        return json.encodeToString(PreferencesUiModel.serializer(), _preferences.value)
    }

    fun importFromJson(jsonString: String): Result<PreferencesUiModel> {
        return runCatching {
            val rawObj = json.parseToJsonElement(jsonString).jsonObject
            val nonNullEntries = rawObj.filterValues { it !is JsonNull }
            val currentJson =
                json
                    .encodeToJsonElement(PreferencesUiModel.serializer(), _preferences.value)
                    .jsonObject
            val merged = buildJsonObject {
                currentJson.forEach { (k, v) -> put(k, v) }
                nonNullEntries.forEach { (k, v) -> put(k, v) }
            }
            val decoded =
                try {
                    json.decodeFromJsonElement<PreferencesUiModel>(merged)
                } catch (_: Exception) {
                    var acc = _preferences.value
                    for ((k, v) in nonNullEntries) {
                        val candidate = runCatching {
                            val base =
                                json
                                    .encodeToJsonElement(
                                        PreferencesUiModel.serializer(),
                                        acc,
                                    )
                                    .jsonObject
                            val patched = JsonObject(base.toMutableMap().apply { put(k, v) })
                            json.decodeFromJsonElement<PreferencesUiModel>(patched)
                        }
                            .getOrNull()
                        if (candidate != null) {
                            acc = candidate
                        }
                    }
                    acc
                }
            val sanitized = sanitize(decoded)
            setPreferences(sanitized)
            sanitized
        }
    }

    fun savePreferencesDirectly(prefs: PreferencesUiModel = _preferences.value) {
        try {
            preferencesFile.parentFile?.mkdirs()
            preferencesFile.writeText(json.encodeToString(prefs))
        } catch (_: Exception) {}
    }

    private fun sanitize(prefs: PreferencesUiModel): PreferencesUiModel =
        prefs.copy(
            textSizeNoteEditor =
                if (prefs.textSizeNoteEditor.isFinite()) prefs.textSizeNoteEditor.coerceIn(10f, 36f)
                else DEFAULT_TEXT_SIZE,
            textSizeOverview =
                if (prefs.textSizeOverview.isFinite()) prefs.textSizeOverview.coerceIn(10f, 36f)
                else DEFAULT_TEXT_SIZE,
            maxTitle = prefs.maxTitle.coerceIn(1, 10),
            maxLines = prefs.maxLines.coerceIn(0, 100),
            maxItems = prefs.maxItems.coerceIn(0, 100),
            maxLabels = prefs.maxLabels.coerceIn(0, 100),
            autoSaveAfterIdleTime =
                if (prefs.autoSaveAfterIdleTime < 0) -1
                else prefs.autoSaveAfterIdleTime.coerceIn(1, 3600),
            autoRemoveDeletedNotesAfterDays =
                prefs.autoRemoveDeletedNotesAfterDays.coerceIn(0, 3650),
        )

    companion object {
        const val PREFERENCES_FILE_NAME = "desktop_preferences.json"
        private const val DEFAULT_TEXT_SIZE = 16f
    }
}
