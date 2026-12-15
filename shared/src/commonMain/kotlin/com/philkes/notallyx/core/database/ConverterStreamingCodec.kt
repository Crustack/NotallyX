package com.philkes.notallyx.core.database

import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.data.model.SpanRepresentation
import java.util.Calendar
import java.util.Date
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Serializable
internal data class FileAttachmentDto(
    val localName: String? = null,
    val name: String? = null,
    val originalName: String? = null,
    val mimeType: String? = null,
)

@Serializable
internal data class AudioDto(
    val name: String? = null,
    val duration: Long? = null,
    val timestamp: Long? = null,
)

@Serializable
internal data class SpanDto(
    val bold: Boolean = false,
    val link: Boolean = false,
    val linkData: String? = null,
    val italic: Boolean = false,
    val monospace: Boolean = false,
    val strikethrough: Boolean = false,
    val start: Int? = null,
    val end: Int? = null,
)

@Serializable
internal data class ListItemDto(
    val body: String? = null,
    val checked: Boolean = false,
    val isChild: Boolean = false,
    val order: Int? = null,
    val checkedTimestamp: Long? = null,
)

@Serializable
internal data class RepetitionDto(
    val value: Int? = null,
    val unit: String? = null,
    val occurrence: Int? = null,
    val dayOfWeek: Int? = null,
)

@Serializable
internal data class ReminderDto(
    val id: Long? = null,
    val dateTime: Long? = null,
    val repetition: RepetitionDto? = null,
    val isNotificationVisible: Boolean = false,
)

/**
 * Streaming `kotlinx.serialization` codec backing [Converters]. Kept separate from [Converters] so
 * Room's KSP processor does not evaluate `.serializer()` initializers on the `@ColumnTypeConverter`
 * holder class.
 */
internal object ConverterStreamingCodec {

    @OptIn(ExperimentalSerializationApi::class)
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val stringListSerializer = ListSerializer(String.serializer())
    private val fileAttachmentListSerializer = ListSerializer(FileAttachment.serializer())
    private val fileDtoListSerializer = ListSerializer(FileAttachmentDto.serializer())
    private val audioDtoListSerializer = ListSerializer(AudioDto.serializer())
    private val spanDtoListSerializer = ListSerializer(SpanDto.serializer())
    private val listItemDtoListSerializer = ListSerializer(ListItemDto.serializer())
    private val reminderDtoListSerializer = ListSerializer(ReminderDto.serializer())

    fun encodeLabels(labels: List<String>): String =
        json.encodeToString(stringListSerializer, labels)

    fun decodeLabels(raw: String): List<String> = json.decodeFromString(stringListSerializer, raw)

    fun encodeFiles(files: List<FileAttachment>): String =
        json.encodeToString(fileAttachmentListSerializer, files)

    fun decodeFiles(raw: String): List<FileAttachment> =
        json.decodeFromString(fileDtoListSerializer, raw).map { dto ->
            val localName =
                dto.localName
                    ?: dto.name
                    ?: throw IllegalArgumentException("Missing localName/name")
            val originalName = dto.originalName ?: localName.substringAfterLast("/")
            val mimeType = dto.mimeType ?: throw IllegalArgumentException("Missing mimeType")
            FileAttachment(localName, originalName, mimeType)
        }

    fun encodeAudios(audios: List<Audio>): String =
        json.encodeToString(
            audioDtoListSerializer,
            audios.map { audio ->
                AudioDto(
                    name = audio.name,
                    duration = audio.duration,
                    timestamp = audio.timestamp,
                )
            },
        )

    fun decodeAudios(raw: String): List<Audio> =
        json.decodeFromString(audioDtoListSerializer, raw).map { dto ->
            val name = dto.name ?: throw IllegalArgumentException("Missing audio name")
            val timestamp =
                dto.timestamp ?: throw IllegalArgumentException("Missing audio timestamp")
            Audio(name, dto.duration, timestamp)
        }

    fun encodeSpans(spans: List<SpanRepresentation>): String =
        json.encodeToString(
            spanDtoListSerializer,
            spans.map { r ->
                SpanDto(
                    bold = r.bold,
                    link = r.link,
                    linkData = r.linkData,
                    italic = r.italic,
                    monospace = r.monospace,
                    strikethrough = r.strikethrough,
                    start = r.start,
                    end = r.end,
                )
            },
        )

    fun decodeSpans(raw: String): List<SpanRepresentation> =
        json.decodeFromString(spanDtoListSerializer, raw).mapNotNull { dto ->
            val start = dto.start ?: return@mapNotNull null
            val end = dto.end ?: return@mapNotNull null
            SpanRepresentation(
                start = start,
                end = end,
                bold = dto.bold,
                link = dto.link,
                linkData = dto.linkData,
                italic = dto.italic,
                monospace = dto.monospace,
                strikethrough = dto.strikethrough,
            )
        }

    fun encodeItems(items: List<ListItem>): String =
        json.encodeToString(
            listItemDtoListSerializer,
            items.map { item ->
                ListItemDto(
                    body = item.body,
                    checked = item.checked,
                    isChild = item.isChild,
                    order = item.order,
                    checkedTimestamp = item.checkedTimestamp,
                )
            },
        )

    fun decodeItems(raw: String): List<ListItem> =
        json.decodeFromString(listItemDtoListSerializer, raw).map { dto ->
            ListItem(
                body = dto.body ?: "",
                checked = dto.checked,
                isChild = dto.isChild,
                order = dto.order,
                children = mutableListOf(),
                checkedTimestamp = dto.checkedTimestamp,
            )
        }

    fun encodeReminders(reminders: List<Reminder>): String =
        json.encodeToString(
            reminderDtoListSerializer,
            reminders.map { reminder ->
                ReminderDto(
                    id = reminder.id,
                    dateTime = reminder.dateTime.time,
                    repetition =
                        reminder.repetition?.let { rep ->
                            RepetitionDto(
                                value = rep.value,
                                unit = rep.unit.name,
                                occurrence = rep.occurrence,
                                dayOfWeek = rep.dayOfWeek,
                            )
                        },
                    isNotificationVisible = reminder.isNotificationVisible,
                )
            },
        )

    fun decodeReminders(raw: String): List<Reminder> =
        json.decodeFromString(reminderDtoListSerializer, raw).map { dto ->
            val id = dto.id ?: throw IllegalArgumentException("Missing reminder id")
            val dateTime =
                dto.dateTime ?: throw IllegalArgumentException("Missing reminder dateTime")
            val repetition = dto.repetition?.let(::dtoToRepetition)
            Reminder(id, Date(dateTime), repetition, dto.isNotificationVisible)
        }

    fun encodeRepetition(repetition: Repetition): String =
        json.encodeToString(
            RepetitionDto.serializer(),
            RepetitionDto(
                value = repetition.value,
                unit = repetition.unit.name,
                occurrence = repetition.occurrence,
                dayOfWeek = repetition.dayOfWeek,
            ),
        )

    fun decodeRepetition(raw: String): Repetition =
        dtoToRepetition(json.decodeFromString(RepetitionDto.serializer(), raw))

    private fun dtoToRepetition(dto: RepetitionDto): Repetition {
        val value =
            (dto.value ?: throw IllegalArgumentException("Missing repetition value")).coerceAtLeast(
                1
            )
        val unit =
            RepetitionTimeUnit.valueOf(
                dto.unit ?: throw IllegalArgumentException("Missing repetition unit")
            )
        val (occurrence, dayOfWeek) = validateRepetitionCustomization(dto.occurrence, dto.dayOfWeek)
        return Repetition(value, unit, occurrence, dayOfWeek)
    }

    internal fun validateRepetitionCustomization(
        occurrence: Int?,
        dayOfWeek: Int?,
    ): Pair<Int?, Int?> {
        if (
            occurrence != null &&
                dayOfWeek != null &&
                (occurrence == -1 || occurrence in 1..4) &&
                dayOfWeek in Calendar.SUNDAY..Calendar.SATURDAY
        ) {
            return Pair(occurrence, dayOfWeek)
        }
        return Pair(null, null)
    }
}
