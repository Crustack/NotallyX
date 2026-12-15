package com.philkes.notallyx.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import com.philkes.notallyx.Res
import com.philkes.notallyx.cant_load_image_short
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.ui.extensions.toAnnotatedString
import com.philkes.notallyx.core.ui.platform.ContextualActionItem
import com.philkes.notallyx.core.ui.platform.PlatformContextMenu
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.platform.platformCardPointerSelect
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.theme.contentColorFor
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.created_prefix
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.formatDate
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.empty_list
import com.philkes.notallyx.empty_note
import com.philkes.notallyx.feature.editor.listitem.previewItems
import com.philkes.notallyx.modified_prefix
import java.io.File
import java.util.Date
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.jetbrains.compose.resources.stringResource

val Float.displayTitleSize: Float
    get() = this

val Float.displayBodySize: Float
    get() = this - 2f

val Float.displaySmallerSize: Float
    get() = this - 3f

data class NoteCardDisplayConfig(
    val dateFormat: DateFormat = DateFormat.DD_MM_YY_GER,
    val timeFormat: TimeFormat = TimeFormat.NONE,
    val sortBy: NotesSortBy = NotesSortBy.CREATION_DATE,
    val textSize: Float = 16f,
    val maxTitleLines: Int = 2,
    val maxLines: Int = 10,
    val maxItems: Int = 5,
    val hideLabels: Boolean = false,
    val hideImages: Boolean = false,
)

data class NoteCardStrings(
    val emptyNote: String,
    val emptyList: String,
    val createdPrefix: String,
    val modifiedPrefix: String,
    val cantLoadImageShort: String,
)

@Composable
fun rememberNoteCardStrings(): NoteCardStrings {
    val emptyNote = stringResource(Res.string.empty_note)
    val emptyList = stringResource(Res.string.empty_list)
    val createdPrefix = stringResource(Res.string.created_prefix)
    val modifiedPrefix = stringResource(Res.string.modified_prefix)
    val cantLoadImageShort = stringResource(Res.string.cant_load_image_short)
    return remember(emptyNote, emptyList, createdPrefix, modifiedPrefix, cantLoadImageShort) {
        NoteCardStrings(
            emptyNote = emptyNote,
            emptyList = emptyList,
            createdPrefix = createdPrefix,
            modifiedPrefix = modifiedPrefix,
            cantLoadImageShort = cantLoadImageShort,
        )
    }
}

/** Composable replacing recycler_base_note.xml layout. Exactly 1 BaseNoteCard composable. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BaseNoteCard(
    baseNote: BaseNote,
    modifier: Modifier = Modifier,
    isGrid: Boolean = false,
    config: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    imageRoot: File? = null,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    onReminderClick: (() -> Unit)? = null,
    onToggleSelect: (() -> Unit)? = null,
    onCtrlClick: (() -> Unit)? = null,
    onShiftClick: (() -> Unit)? = null,
    contextMenuItems: List<ContextualActionItem> = emptyList(),
    cardStrings: NoteCardStrings? = null,
) {
    val isDesktop = PlatformLayoutConfig.useCompactDesktopControls
    val interactionSource = if (isDesktop) remember { MutableInteractionSource() } else null
    val isHovered =
        if (interactionSource != null) {
            val hovered by interactionSource.collectIsHoveredAsState()
            hovered
        } else {
            false
        }
    val surfaceColor = MaterialTheme.colorScheme.surface
    val backgroundColor =
        remember(baseNote.color, surfaceColor) { parseNoteColorPure(baseNote.color, surfaceColor) }
    val contentColor = remember(backgroundColor) { contentColorFor(backgroundColor) }
    val isDefaultColor = baseNote.color == BaseNote.COLOR_DEFAULT
    val stroke =
        when {
            isSelected ->
                BorderStroke(
                    if (isDesktop) 2.5.dp else 3.dp,
                    if (isDesktop) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                )
            isDesktop && isHovered -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            isDefaultColor -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            else -> null
        }
    val elevation = if (isDesktop && isHovered && !isSelected) 2.dp else 0.dp
    val showHoverCheckbox =
        isDesktop && onToggleSelect != null && (isHovered || isSelected || isSelectionMode)

    PlatformContextMenu(items = contextMenuItems, enabled = contextMenuItems.isNotEmpty()) {
        Card(
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .then(
                        if (interactionSource != null) Modifier.hoverable(interactionSource)
                        else Modifier
                    )
                    .clickableHoverIcon()
                    .platformCardPointerSelect(
                        enabled = onCtrlClick != null || onShiftClick != null,
                        onCtrlClick = { onCtrlClick?.invoke() },
                        onShiftClick = { onShiftClick?.invoke() },
                    )
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            colors =
                CardDefaults.cardColors(
                    containerColor = backgroundColor,
                    contentColor = contentColor,
                ),
            elevation = CardDefaults.cardElevation(defaultElevation = elevation),
            border = stroke,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Image Preview
                    if (baseNote.images.isNotEmpty() && !config.hideImages) {
                        val firstImageName = baseNote.images[0].localName
                        val imageFile =
                            remember(imageRoot, firstImageName) {
                                if (imageRoot != null) File(imageRoot, firstImageName) else null
                            }
                        ImagePreview(
                            imageFile = imageFile,
                            imageCount = baseNote.images.size,
                            isGrid = isGrid,
                            cantLoadText = cardStrings?.cantLoadImageShort,
                        )
                    }

                    val contentPadding = if (isGrid) 10.dp else 12.dp
                    Column(modifier = Modifier.fillMaxWidth().padding(contentPadding)) {
                        // Title and Reminder
                        val titleText =
                            if (baseNote.title.isNotEmpty()) {
                                baseNote.title
                            } else if (baseNote.hasNoContents() && baseNote.images.isEmpty()) {
                                if (baseNote.type == Type.LIST) {
                                    cardStrings?.emptyList ?: stringResource(Res.string.empty_list)
                                } else {
                                    cardStrings?.emptyNote ?: stringResource(Res.string.empty_note)
                                }
                            } else ""
                        val hasReminder = baseNote.reminders.isNotEmpty()

                        if (titleText.isNotEmpty() || hasReminder) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                if (titleText.isNotEmpty()) {
                                    Text(
                                        text = titleText,
                                        fontSize = config.textSize.displayTitleSize.sp,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = LocalContentColor.current,
                                        maxLines = config.maxTitleLines,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }

                                if (hasReminder) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (isGrid) {
                                        ReminderIconBadge(
                                            baseNote = baseNote,
                                            onClick = onReminderClick,
                                        )
                                    } else {
                                        ReminderChip(
                                            baseNote = baseNote,
                                            dateFormat = config.dateFormat,
                                            timeFormat = config.timeFormat,
                                            textSize = config.textSize,
                                            onClick = onReminderClick,
                                        )
                                    }
                                }
                            }
                        }

                        // Body text for Note
                        if (baseNote.type == Type.NOTE && baseNote.body.isNotEmpty()) {
                            val showBody = config.maxLines >= 1 || baseNote.title.isEmpty()
                            if (showBody) {
                                if (titleText.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                val effectiveMaxLines =
                                    if (config.maxLines >= 1) config.maxLines else 1
                                if (baseNote.spans.isEmpty()) {
                                    Text(
                                        text = baseNote.body,
                                        fontSize = config.textSize.displayBodySize.sp,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LocalContentColor.current,
                                        maxLines = effectiveMaxLines,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    val annotatedBody =
                                        remember(
                                            baseNote.body,
                                            baseNote.spans,
                                            effectiveMaxLines,
                                        ) {
                                            val maxChars =
                                                (effectiveMaxLines * 100).coerceIn(300, 1_200)
                                            if (baseNote.body.length <= maxChars) {
                                                baseNote.body.toAnnotatedString(baseNote.spans)
                                            } else {
                                                val previewText =
                                                    baseNote.body.substring(0, maxChars)
                                                val clampedSpans =
                                                    baseNote.spans.mapNotNull { span ->
                                                        if (span.start >= maxChars) null
                                                        else {
                                                            val end =
                                                                span.end.coerceAtMost(maxChars)
                                                            if (end > span.start) {
                                                                if (end == span.end) span
                                                                else span.copy(end = end)
                                                            } else null
                                                        }
                                                    }
                                                previewText.toAnnotatedString(clampedSpans)
                                            }
                                        }
                                    Text(
                                        text = annotatedBody,
                                        fontSize = config.textSize.displayBodySize.sp,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LocalContentColor.current,
                                        maxLines = effectiveMaxLines,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        // Checklist for List
                        if (baseNote.type == Type.LIST && baseNote.items.isNotEmpty()) {
                            val forceShowFirstItem = config.maxItems < 1 && baseNote.title.isEmpty()
                            val displayLimit = if (forceShowFirstItem) 1 else config.maxItems
                            val displayedItems =
                                remember(baseNote.items, displayLimit) {
                                    baseNote.items.previewItems(displayLimit)
                                }

                            if (displayedItems.isNotEmpty()) {
                                if (titleText.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    displayedItems.forEach { item ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(vertical = 2.dp),
                                        ) {
                                            if (item.isChild) {
                                                Spacer(modifier = Modifier.width(13.dp))
                                            }
                                            Icon(
                                                imageVector =
                                                    if (item.checked) Icons.Default.CheckBox
                                                    else Icons.Default.CheckBoxOutlineBlank,
                                                contentDescription = null,
                                                tint = LocalContentColor.current,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = item.body,
                                                fontSize = config.textSize.displayBodySize.sp,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = LocalContentColor.current,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (baseNote.items.size > displayedItems.size) {
                                        Text(
                                            text = "+${baseNote.items.size - displayedItems.size}",
                                            fontSize = config.textSize.displaySmallerSize.sp,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LocalContentColor.current,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Metadata Footnote
                        val showDate =
                            config.dateFormat != DateFormat.NONE ||
                                config.timeFormat != TimeFormat.NONE
                        val dateTimestamp: Long?
                        val datePrefix: String?
                        if (showDate) {
                            when (config.sortBy) {
                                NotesSortBy.CREATION_DATE -> {
                                    dateTimestamp = baseNote.timestamp
                                    datePrefix =
                                        cardStrings?.createdPrefix
                                            ?: stringResource(Res.string.created_prefix)
                                }
                                NotesSortBy.MODIFIED_DATE -> {
                                    dateTimestamp = baseNote.modifiedTimestamp
                                    datePrefix =
                                        cardStrings?.modifiedPrefix
                                            ?: stringResource(Res.string.modified_prefix)
                                }
                                else -> {
                                    dateTimestamp = null
                                    datePrefix = null
                                }
                            }
                        } else {
                            dateTimestamp = null
                            datePrefix = null
                        }

                        val timestampText =
                            remember(
                                dateTimestamp,
                                datePrefix,
                                config.dateFormat,
                                config.timeFormat,
                            ) {
                                if (dateTimestamp != null) {
                                    val formattedDate =
                                        Date(dateTimestamp)
                                            .formatDate(config.dateFormat, config.timeFormat)
                                    "$datePrefix $formattedDate".trim()
                                } else null
                            }

                        val labels = if (config.hideLabels) emptyList() else baseNote.labels
                        val attachmentCount = baseNote.files.size + baseNote.audios.size

                        val hasFootnote =
                            attachmentCount > 0 || labels.isNotEmpty() || timestampText != null
                        if (hasFootnote) {
                            val hasContentAbove =
                                titleText.isNotEmpty() ||
                                    (baseNote.type == Type.NOTE &&
                                        baseNote.body.isNotEmpty() &&
                                        (config.maxLines >= 1 || baseNote.title.isEmpty())) ||
                                    (baseNote.type == Type.LIST && baseNote.items.isNotEmpty())
                            if (hasContentAbove) {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            NoteFootnoteRow(
                                attachmentCount = attachmentCount,
                                labels = labels,
                                timestampText = timestampText,
                            )
                        }
                    }
                }
                if (showHoverCheckbox && onToggleSelect != null) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                        modifier =
                            Modifier.align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(24.dp)
                                .testTag(TestTags.NOTE_CARD_SELECT_CHECKBOX)
                                .clickableHoverIcon(),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AttachmentSummaryBadge(
    count: Int,
    modifier: Modifier = Modifier,
    contentColor: Color = LocalContentColor.current.copy(alpha = 0.7f),
) {
    if (count <= 0) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Description,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = count.toString(),
            fontSize = 12.sp,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
        )
    }
}

@Composable
internal fun NoteFootnoteRow(
    attachmentCount: Int,
    labels: List<String>,
    timestampText: String?,
    modifier: Modifier = Modifier,
    contentColor: Color = LocalContentColor.current,
) {
    val hasAttachments = attachmentCount > 0
    val hasLabels = labels.isNotEmpty()
    val hasTimestamp = !timestampText.isNullOrBlank()

    if (!hasAttachments && !hasLabels && !hasTimestamp) return

    if (!hasAttachments && !hasLabels && !timestampText.isNullOrBlank()) {
        Text(
            text = timestampText,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.7f),
            modifier = modifier.fillMaxWidth(),
        )
        return
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasAttachments) {
            AttachmentSummaryBadge(
                count = attachmentCount,
                contentColor = contentColor.copy(alpha = 0.7f),
            )
        }
        if (hasLabels) {
            labels.forEach { label -> LabelChip(text = label, textColor = contentColor) }
        }
        if (hasTimestamp) {
            Text(
                text = timestampText,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun ImagePreview(
    imageFile: File?,
    imageCount: Int,
    isGrid: Boolean,
    cantLoadText: String?,
) {
    val isPreview = LocalInspectionMode.current
    if (isPreview) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(8f / 5f)) {
            Image(
                imageVector = Icons.Default.Image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            if (imageCount > 1) {
                ImageCountChip(
                    count = imageCount,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                )
            }
        }
    } else if (imageFile != null) {
        var loadFailed by remember(imageFile) { mutableStateOf(false) }
        if (loadFailed) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = cantLoadText ?: stringResource(Res.string.cant_load_image_short),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalContentColor.current,
                )
            }
        } else {
            val platformContext = LocalPlatformContext.current
            val density = LocalDensity.current
            val targetWidthPx =
                remember(isGrid, density) {
                    with(density) { (if (isGrid) 240.dp else 420.dp).roundToPx() }
                }
            val targetHeightPx = (targetWidthPx * 5) / 8
            val imageRequest =
                remember(imageFile, platformContext, targetWidthPx, targetHeightPx) {
                    ImageRequest.Builder(platformContext)
                        .data(imageFile)
                        .size(targetWidthPx, targetHeightPx)
                        .precision(Precision.INEXACT)
                        .build()
                }
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(8f / 5f)) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    modifier = Modifier.matchParentSize(),
                )
                if (imageCount > 1) {
                    ImageCountChip(
                        count = imageCount,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    )
                }
            }
        }
    } else {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = cantLoadText ?: stringResource(Res.string.cant_load_image_short),
                style = MaterialTheme.typography.bodyMedium,
                color = LocalContentColor.current,
            )
        }
    }
}

private fun BaseNote.hasNoContents() = body.isEmpty() && items.isEmpty()

private fun parseNoteColorPure(colorHex: String, defaultSurface: Color): Color {
    if (colorHex == BaseNote.COLOR_DEFAULT) {
        return defaultSurface
    }
    return try {
        val cleanHex = colorHex.trim().removePrefix("#")
        val hex = cleanHex.toLong(16)
        if (cleanHex.length <= 6) Color(0xFF000000 or hex) else Color(hex)
    } catch (_: Exception) {
        defaultSurface
    }
}

@Composable
fun parseNoteColor(colorHex: String): Color =
    parseNoteColorPure(colorHex, MaterialTheme.colorScheme.surface)

object SampleNotes {
    private val date = Instant.parse("2026-01-02T12:00:00Z")

    val LOREM_IPSUM_NOTE =
        BaseNote(
            id = 0L,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = "Lorem Ipsum Note",
            pinned = false,
            timestamp = date.toEpochMilliseconds(),
            modifiedTimestamp = date.plus(10.minutes).toEpochMilliseconds(),
            labels = listOf("Label1"),
            body =
                "Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed do eiusmod tempor incididunt ut labore et dolore magna aliqua. Ut enim ad minim veniam, quis nostrud exercitation ullamco laboris nisi ut aliquip ex ea commodo consequat.",
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    val LIST_NOTE =
        BaseNote(
            id = 2L,
            type = Type.LIST,
            folder = Folder.NOTES,
            color = com.philkes.notallyx.data.model.Color.CLAY.toColorString(),
            title = "Shopping List",
            pinned = false,
            timestamp = date.plus(1.days).toEpochMilliseconds(),
            modifiedTimestamp = date.plus(1.days).plus(1.minutes).toEpochMilliseconds(),
            labels = emptyList(),
            body = "",
            spans = emptyList(),
            items =
                listOf(
                    ListItem(
                        "Buy groceries",
                        checked = false,
                        isChild = false,
                        order = 0,
                        children = mutableListOf(),
                    ),
                    ListItem(
                        "Clean the house",
                        checked = true,
                        isChild = false,
                        order = 1,
                        children = mutableListOf(),
                    ),
                    ListItem(
                        "Call mom",
                        checked = false,
                        isChild = true,
                        order = 2,
                        children = mutableListOf(),
                    ),
                    ListItem(
                        "Finish project draft",
                        checked = false,
                        isChild = false,
                        order = 3,
                        children = mutableListOf(),
                    ),
                ),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    val RICH_TEXT_NOTE =
        BaseNote(
            id = 3L,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = "Note with Everything",
            pinned = false,
            timestamp = date.plus(2.days).toEpochMilliseconds(),
            modifiedTimestamp = date.plus(2.days).plus(1.minutes).toEpochMilliseconds(),
            labels = listOf("Work", "Personal", "Important", "Ideas", "Project"),
            body =
                "This note contains multiple attachments, labels, and a reminder to demonstrate full UI card features.",
            spans = emptyList(),
            items = emptyList(),
            images =
                listOf(
                    FileAttachment("cat.jpg", "cat.jpg", "image/jpeg"),
                    FileAttachment("cat.jpg", "cat.jpg", "image/jpeg"),
                ),
            files =
                listOf(
                    FileAttachment("file1.pdf", "Specification.pdf", "application/pdf"),
                    FileAttachment("file2.zip", "Project_Archive.zip", "application/zip"),
                ),
            audios = listOf(Audio("audio1.aac", 60000L, 1767355200000L)),
            reminders =
                listOf(
                    Reminder(
                        id = 1L,
                        dateTime = Date(date.plus(2.hours).toEpochMilliseconds()),
                        repetition = null,
                    )
                ),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    val GENERATED_LIST_NOTE =
        BaseNote(
            id = 4L,
            type = Type.LIST,
            folder = Folder.NOTES,
            color = "#F8BBD0",
            title = "List 1",
            pinned = false,
            timestamp = date.plus(3.days).toEpochMilliseconds(),
            modifiedTimestamp = date.plus(3.days).plus(1.minutes).toEpochMilliseconds(),
            labels = listOf("Label1"),
            body = "",
            spans = emptyList(),
            items =
                listOf(
                    ListItem(
                        "Item0",
                        checked = false,
                        isChild = false,
                        order = 0,
                        children = mutableListOf(),
                    ),
                    ListItem(
                        "Item1",
                        checked = false,
                        isChild = false,
                        order = 1,
                        children = mutableListOf(),
                    ),
                    ListItem(
                        "Item2",
                        checked = true,
                        checkedTimestamp = date.plus(3.days).plus(30.seconds).toEpochMilliseconds(),
                        isChild = false,
                        order = 2,
                        children = mutableListOf(),
                    ),
                    ListItem(
                        "Item3",
                        checked = true,
                        isChild = true,
                        order = 3,
                        children = mutableListOf(),
                    ),
                ),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    val ALL = listOf(LOREM_IPSUM_NOTE, LIST_NOTE, RICH_TEXT_NOTE, GENERATED_LIST_NOTE)
}

@Preview
@Composable
private fun LoremIpsumNotePreview() {
    NotallyXTheme { BaseNoteCard(baseNote = SampleNotes.LOREM_IPSUM_NOTE, imageRoot = null) }
}

@Preview
@Composable
private fun ListNotePreview() {
    NotallyXTheme { BaseNoteCard(baseNote = SampleNotes.LIST_NOTE, imageRoot = null) }
}

@Preview
@Composable
private fun RichTextNotePreview() {
    NotallyXTheme { BaseNoteCard(baseNote = SampleNotes.RICH_TEXT_NOTE, imageRoot = null) }
}

@Preview
@Composable
private fun GeneratedListNotePreview() {
    NotallyXTheme { BaseNoteCard(baseNote = SampleNotes.GENERATED_LIST_NOTE, imageRoot = null) }
}

@Preview
@Composable
private fun DarkListNotePreview() {
    NotallyXTheme {
        BaseNoteCard(
            baseNote = SampleNotes.GENERATED_LIST_NOTE.copy(color = "#111111"),
            imageRoot = null,
        )
    }
}

@Preview
@Composable
private fun LoremIpsumNoteSelectedPreview() {
    NotallyXTheme {
        BaseNoteCard(baseNote = SampleNotes.LOREM_IPSUM_NOTE, isSelected = true, imageRoot = null)
    }
}

@Preview
@Composable
private fun NoteWithEverythingMinimalDisplayPreview() {
    NotallyXTheme {
        BaseNoteCard(
            baseNote = SampleNotes.RICH_TEXT_NOTE,
            config =
                NoteCardDisplayConfig(
                    dateFormat = DateFormat.NONE,
                    timeFormat = TimeFormat.NONE,
                    maxItems = 1,
                    maxLines = 1,
                    hideLabels = true,
                    hideImages = true,
                ),
            imageRoot = null,
            isSelected = true,
        )
    }
}
