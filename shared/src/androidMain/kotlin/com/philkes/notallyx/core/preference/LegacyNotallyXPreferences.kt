package com.philkes.notallyx.core.preference

import com.philkes.notallyx.core.common.extensions.deserializeEnums
import com.philkes.notallyx.core.common.extensions.fromCamelCaseToEnumName
import com.philkes.notallyx.data.model.Type
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

object LegacyNotallyXPreferences {
    val HANDLED_LEGACY_KEYS =
        setOf(
            "theme",
            "dateFormatOverview",
            "timeFormatOverview",
            "dateFormatNoteView",
            "timeFormatNoteView",
            "view",
            "notesView",
            "notesSorting",
            "notesSortingDirection",
            "listItemSorting",
            "defaultListNoteViewMode",
            "editNoteActivityBottomAction",
            "editNoteActivityTopActions",
            "maxItemsToDisplayInList.v1",
            "maxItems",
            "maxLinesToDisplayInNote.v1",
            "maxLines",
            "maxLinesToDisplayInTitle",
            "maxTitle",
            "labelsHiddenInNavigation",
            "labelsHidden",
            "labelsHiddenInOverview",
            "labelTagsHiddenInOverview",
            "maxLabelsInNavigation",
            "maxLabels",
            "autoBackup",
            "backupsFolder",
            "autoBackupPeriodDays",
            "maxBackups",
            "periodicBackups",
            "widgets",
            "widgetNoteTypes",
            "textSizeNoteEditor",
            "textSizeOverview",
            "autoSaveAfterIdleTime",
            "autoRemoveDeletedNotesAfterDays",
            "periodicBackupLastExecution",
        )

    val DISTINCT_LEGACY_KEYS =
        setOf(
            "view",
            "autoBackup",
            "maxItemsToDisplayInList.v1",
            "maxLinesToDisplayInNote.v1",
            "maxLinesToDisplayInTitle",
            "labelsHiddenInNavigation",
            "labelsHiddenInOverview",
            "maxLabelsInNavigation",
            "autoBackupPeriodDays",
            "notesSortingDirection",
        )

    fun isLegacyJson(raw: JsonObject): Boolean {
        return raw.keys.any { key ->
            (key in DISTINCT_LEGACY_KEYS) ||
                key.startsWith("widget:") ||
                key.startsWith("widgetNoteType:")
        }
    }

    fun normalize(raw: JsonObject, ignoredKeys: Set<String> = emptySet()): JsonObject {
        val result = mutableMapOf<String, JsonElement>()

        raw["theme"].parseEnumName<Theme>()?.let { result["theme"] = JsonPrimitive(it) }
        raw["dateFormatOverview"].parseEnumName<DateFormat>()?.let {
            result["dateFormatOverview"] = JsonPrimitive(it)
        }
        raw["timeFormatOverview"].parseEnumName<TimeFormat>()?.let {
            result["timeFormatOverview"] = JsonPrimitive(it)
        }
        raw["dateFormatNoteView"].parseEnumName<DateFormat>()?.let {
            result["dateFormatNoteView"] = JsonPrimitive(it)
        }
        raw["timeFormatNoteView"].parseEnumName<TimeFormat>()?.let {
            result["timeFormatNoteView"] = JsonPrimitive(it)
        }
        (raw["notesView"] ?: raw["view"]).parseEnumName<NotesView>()?.let {
            result["notesView"] = JsonPrimitive(it)
        }
        raw["listItemSorting"].parseEnumName<ListItemSort>()?.let {
            result["listItemSorting"] = JsonPrimitive(it)
        }
        raw["defaultListNoteViewMode"].parseEnumName<DefaultListNoteViewMode>()?.let {
            result["defaultListNoteViewMode"] = JsonPrimitive(it)
        }
        raw["editNoteActivityBottomAction"].parseEnumName<EditAction>()?.let {
            result["editNoteActivityBottomAction"] = JsonPrimitive(it)
        }

        val sortingElement = raw["notesSorting"]
        if (sortingElement is JsonObject) {
            val sortedBy = sortingElement["sortedBy"].parseEnumName<NotesSortBy>()
            val sortDir = sortingElement["sortDirection"].parseEnumName<SortDirection>()
            if (sortedBy != null && sortDir != null) {
                result["notesSorting"] = buildJsonObject {
                    put("sortedBy", sortedBy)
                    put("sortDirection", sortDir)
                }
            }
        } else if (sortingElement is JsonPrimitive && sortingElement !is JsonNull) {
            val sortedBy =
                NotesSortBy.fromValue(sortingElement.content)?.name
                    ?: NotesSortBy.CREATION_DATE.name
            val dir =
                raw["notesSortingDirection"].parseEnumName<SortDirection>()
                    ?: SortDirection.DESC.name
            result["notesSorting"] = buildJsonObject {
                put("sortedBy", sortedBy)
                put("sortDirection", dir)
            }
        }

        val periodicElement = raw["periodicBackups"]
        if (periodicElement is JsonObject) {
            val periodInDays = periodicElement["periodInDays"].toCoercedInt()
            val maxBackups = periodicElement["maxBackups"].toCoercedInt()
            if (periodInDays != null && maxBackups != null) {
                result["periodicBackups"] = buildJsonObject {
                    put("periodInDays", periodInDays)
                    put("maxBackups", maxBackups)
                }
            }
        } else if (raw.containsKey("autoBackupPeriodDays") || raw.containsKey("maxBackups")) {
            result["periodicBackups"] = buildJsonObject {
                val periodInDays = raw["autoBackupPeriodDays"].toCoercedInt() ?: 1
                val maxBackups = raw["maxBackups"].toCoercedInt() ?: 5
                put("periodInDays", periodInDays)
                put("maxBackups", maxBackups)
            }
        }

        raw["textSizeNoteEditor"].toCoercedFloat()?.let {
            result["textSizeNoteEditor"] = JsonPrimitive(it)
        }
        raw["textSizeOverview"].toCoercedFloat()?.let {
            result["textSizeOverview"] = JsonPrimitive(it)
        }
        (raw["maxItems"] ?: raw["maxItemsToDisplayInList.v1"]).toCoercedInt()?.let {
            result["maxItems"] = JsonPrimitive(it)
        }
        (raw["maxLines"] ?: raw["maxLinesToDisplayInNote.v1"]).toCoercedInt()?.let {
            result["maxLines"] = JsonPrimitive(it)
        }
        (raw["maxTitle"] ?: raw["maxLinesToDisplayInTitle"]).toCoercedInt()?.let {
            result["maxTitle"] = JsonPrimitive(it)
        }
        (raw["maxLabels"] ?: raw["maxLabelsInNavigation"]).toCoercedInt()?.let {
            result["maxLabels"] = JsonPrimitive(it)
        }
        raw["autoSaveAfterIdleTime"].toCoercedInt()?.let {
            result["autoSaveAfterIdleTime"] = JsonPrimitive(it)
        }
        raw["autoRemoveDeletedNotesAfterDays"].toCoercedInt()?.let {
            result["autoRemoveDeletedNotesAfterDays"] = JsonPrimitive(it)
        }
        raw["periodicBackupLastExecution"].toCoercedLong()?.let {
            result["periodicBackupLastExecution"] = JsonPrimitive(it)
        }
        (raw["labelsHidden"] ?: raw["labelsHiddenInNavigation"])
            ?.takeIf { it is JsonArray }
            ?.let { arr ->
                val strings =
                    (arr as JsonArray)
                        .filterIsInstance<JsonPrimitive>()
                        .filter { it !is JsonNull }
                        .map { JsonPrimitive(it.content) }
                result["labelsHidden"] = JsonArray(strings)
            }
        (raw["labelTagsHiddenInOverview"] ?: raw["labelsHiddenInOverview"])
            .toCoercedBoolean()
            ?.let { result["labelTagsHiddenInOverview"] = JsonPrimitive(it) }
        (raw["backupsFolder"] ?: raw["autoBackup"])
            ?.takeIf { it is JsonPrimitive && it !is JsonNull }
            ?.let { result["backupsFolder"] = JsonPrimitive((it as JsonPrimitive).content) }

        val topActions = raw["editNoteActivityTopActions"]
        if (topActions is JsonArray) {
            val validActions =
                topActions.mapNotNull { it.parseEnumName<EditAction>() }.map { JsonPrimitive(it) }
            if (validActions.isNotEmpty()) {
                result["editNoteActivityTopActions"] = JsonArray(validActions)
            }
        } else if (topActions is JsonPrimitive && topActions !is JsonNull && topActions.isString) {
            val actions = EditAction::class.java.deserializeEnums(topActions.content)
            result["editNoteActivityTopActions"] = JsonArray(actions.map { JsonPrimitive(it.name) })
        }

        val widgets = mutableMapOf<String, JsonElement>()
        val widgetNoteTypes = mutableMapOf<String, JsonElement>()
        (raw["widgets"] as? JsonObject)?.forEach { (k, v) ->
            val noteId = v.toCoercedLong()
            if (k.toIntOrNull() != null && noteId != null) {
                widgets[k] = JsonPrimitive(noteId)
            }
        }
        (raw["widgetNoteTypes"] as? JsonObject)?.forEach { (k, v) ->
            val typeName = v.parseEnumName<Type>()
            if (k.toIntOrNull() != null && typeName != null) {
                widgetNoteTypes[k] = JsonPrimitive(typeName)
            }
        }

        for ((key, value) in raw) {
            if (value is JsonNull) continue
            if (key.startsWith("widget:")) {
                val id = key.substringAfter("widget:")
                val noteId = value.toCoercedLong()
                if (id.toIntOrNull() != null && noteId != null) {
                    widgets[id] = JsonPrimitive(noteId)
                }
            } else if (key.startsWith("widgetNoteType:")) {
                val id = key.substringAfter("widgetNoteType:")
                val typeName = value.parseEnumName<Type>()
                if (id.toIntOrNull() != null && typeName != null) {
                    widgetNoteTypes[id] = JsonPrimitive(typeName)
                }
            } else if (key !in HANDLED_LEGACY_KEYS && key !in ignoredKeys) {
                result[key] = value
            }
        }

        if (widgets.isNotEmpty()) result["widgets"] = JsonObject(widgets)
        if (widgetNoteTypes.isNotEmpty()) result["widgetNoteTypes"] = JsonObject(widgetNoteTypes)

        return JsonObject(result)
    }

    private fun JsonElement?.toCoercedFloat(): Float? {
        val prim = this as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        return prim.doubleOrNull?.toFloat() ?: prim.content.toFloatOrNull()
    }

    private fun JsonElement?.toCoercedInt(): Int? {
        val prim = this as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        return prim.intOrNull ?: prim.doubleOrNull?.toInt() ?: prim.content.toIntOrNull()
    }

    private fun JsonElement?.toCoercedLong(): Long? {
        val prim = this as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        return prim.longOrNull ?: prim.doubleOrNull?.toLong() ?: prim.content.toLongOrNull()
    }

    private fun JsonElement?.toCoercedBoolean(): Boolean? {
        val prim = this as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        return prim.booleanOrNull ?: prim.content.toBooleanStrictOrNull()
    }

    private inline fun <reified E : Enum<E>> JsonElement?.parseEnumName(): String? {
        val prim = this as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        val str = prim.content
        return try {
            java.lang.Enum.valueOf(E::class.java, str).name
        } catch (_: Exception) {
            try {
                java.lang.Enum.valueOf(E::class.java, str.fromCamelCaseToEnumName()).name
            } catch (_: Exception) {
                null
            }
        }
    }
}
