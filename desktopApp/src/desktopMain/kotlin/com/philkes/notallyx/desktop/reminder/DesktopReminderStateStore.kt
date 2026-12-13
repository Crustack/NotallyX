package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.core.platform.PathProvider
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Persists local per-device Desktop reminder delivery state outside synced note rows. */
interface DesktopReminderStateStore {
    suspend fun load(): DesktopReminderDeliveryState

    suspend fun save(state: DesktopReminderDeliveryState)
}

/**
 * Atomic file-backed [DesktopReminderStateStore] writing to
 * `<PathProvider.getPreferencesDirectory()>/desktop_reminder_state.json`.
 */
class FileDesktopReminderStateStore(
    private val pathProvider: PathProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DesktopReminderStateStore {

    private val json = Json { prettyPrint = true }

    private fun stateFile(): File = File(pathProvider.getPreferencesDirectory(), STATE_FILE_NAME)

    override suspend fun load(): DesktopReminderDeliveryState =
        withContext(ioDispatcher) {
            val file = stateFile()
            if (!file.exists()) {
                return@withContext DesktopReminderDeliveryState()
            }
            try {
                val raw = file.readText(Charsets.UTF_8)
                if (raw.isBlank()) {
                    DesktopReminderDeliveryState()
                } else {
                    decodeState(raw)
                }
            } catch (_: IOException) {
                DesktopReminderDeliveryState()
            } catch (_: SerializationException) {
                DesktopReminderDeliveryState()
            } catch (_: IllegalArgumentException) {
                DesktopReminderDeliveryState()
            } catch (_: SecurityException) {
                DesktopReminderDeliveryState()
            }
        }

    override suspend fun save(state: DesktopReminderDeliveryState) {
        withContext(ioDispatcher) {
            val target = stateFile()
            val parent = target.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            val tmpFile = File(target.parentFile, "$STATE_FILE_NAME.tmp")
            val serialized = encodeState(state)
            try {
                tmpFile.writeText(serialized, Charsets.UTF_8)
                try {
                    Files.move(
                        tmpFile.toPath(),
                        target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(
                        tmpFile.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                }
            } catch (_: IOException) {
                tmpFile.delete()
            } catch (_: SecurityException) {
                tmpFile.delete()
            }
        }
    }

    private fun encodeState(state: DesktopReminderDeliveryState): String {
        val root = buildJsonObject {
            put("schemaVersion", state.schemaVersion)
            if (state.lastSessionTimestampMillis != null) {
                put("lastSessionTimestampMillis", state.lastSessionTimestampMillis)
            } else {
                put("lastSessionTimestampMillis", JsonNull)
            }
            put(
                "deliveredOccurrences",
                buildJsonObject {
                    state.deliveredOccurrences.entries
                        .sortedBy { it.key }
                        .forEach { (key, value) -> put(key, JsonPrimitive(value)) }
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    private fun decodeState(raw: String): DesktopReminderDeliveryState {
        val root = json.parseToJsonElement(raw).jsonObject
        val schemaVersion =
            root["schemaVersion"]?.jsonPrimitive?.intOrNull
                ?: DesktopReminderDeliveryState.CURRENT_SCHEMA_VERSION
        val lastSession =
            root["lastSessionTimestampMillis"]?.let { element ->
                if (element is JsonNull) null else element.jsonPrimitive.longOrNull
            }
        val delivered =
            root["deliveredOccurrences"]
                ?.jsonObject
                ?.entries
                ?.mapNotNull { (k, v) ->
                    val ts = v.jsonPrimitive.longOrNull ?: return@mapNotNull null
                    k to ts
                }
                ?.toMap() ?: emptyMap()
        return DesktopReminderDeliveryState(
            schemaVersion = schemaVersion,
            lastSessionTimestampMillis = lastSession,
            deliveredOccurrences = delivered,
        )
    }

    companion object {
        const val STATE_FILE_NAME = "desktop_reminder_state.json"
    }
}
