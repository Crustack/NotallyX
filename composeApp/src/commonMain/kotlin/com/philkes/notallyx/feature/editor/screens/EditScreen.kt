package com.philkes.notallyx.feature.editor.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.philkes.notallyx.Res
import com.philkes.notallyx.audio_recordings
import com.philkes.notallyx.core.preference.DateFormat
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.preference.NotesSortBy
import com.philkes.notallyx.core.preference.TimeFormat
import com.philkes.notallyx.core.ui.components.ImageCountChip
import com.philkes.notallyx.core.ui.components.LabelChip
import com.philkes.notallyx.core.ui.components.ReminderChip
import com.philkes.notallyx.core.ui.dialog.ConfirmDialog
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.contentColorFor
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.creation_date
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.extensions.formatDate
import com.philkes.notallyx.delete
import com.philkes.notallyx.delete_file
import com.philkes.notallyx.feature.editor.formatting.TextFormattingState
import com.philkes.notallyx.feature.media.audio.AudioItemRow
import com.philkes.notallyx.modified_date
import com.philkes.notallyx.next
import com.philkes.notallyx.previous
import com.philkes.notallyx.title
import java.io.File
import java.util.Date
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

interface EditChangeHandlers {
    fun onTitleChange(title: String) {}

    fun onBodyValueChange(bodyValue: TextFieldValue) {}

    fun onItemTextChange(item: ListItem, text: String) {}

    fun onItemTextChange(item: ListItem, text: AnnotatedString) {
        onItemTextChange(item, text.text)
    }

    fun onItemCheckedChange(item: ListItem, checked: Boolean) {}

    fun onItemDelete(item: ListItem) {}

    fun onItemSwipeRight(item: ListItem) {}

    fun onItemSwipeLeft(item: ListItem) {}

    fun onItemMove(fromIndex: Int, toIndex: Int, originalItem: ListItem? = null) {}

    fun onSearchQueryChange(query: String) {}
}

interface EditClickHandlers {
    fun onBackClick() {}

    fun onSaveClick() {
        onBackClick()
    }

    fun onStartSearchClick() {
        onActionClick(EditAction.SEARCH)
    }

    fun onAddItemClick() {}

    fun onAddItemAfter(item: ListItem) {
        onAddItemClick()
    }

    fun onOpenAddSheetClick() {
        onAddItemClick()
    }

    fun onMoreOptionsClick() {}

    fun onFormatClick() {}

    fun onCloseFormattingClick() {}

    fun onActionClick(action: EditAction) {}

    fun onActionLongClick(action: EditAction) {}

    fun onUndoClick() {}

    fun onRedoClick() {}

    fun onBoldClick() {}

    fun onItalicClick() {}

    fun onStrikethroughClick() {}

    fun onMonospaceClick() {}

    fun onLinkClick() {}

    fun onLinkClicked(url: String, displayText: String, range: TextRange) {}

    fun onOpenLinkDirect(url: String) {}

    fun onClearFormattingClick() {}

    fun onImageClick(image: FileAttachment) {}

    fun onFileClick(file: FileAttachment) {}

    fun onFileDelete(file: FileAttachment) {}

    fun onAudioClick(audio: Audio) {}

    fun onReminderClick(reminder: Reminder) = onActionClick(EditAction.REMINDERS)

    fun onNextSearchResult() {}

    fun onPrevSearchResult() {}

    fun onCloseSearch() {}
}

internal fun formatAudioDuration(durationMs: Long?): String {
    val totalSeconds = ((durationMs ?: 0L).coerceAtLeast(0L)) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

@Composable
private fun EditScreenImageSection(
    images: List<FileAttachment>,
    mediaRoot: File?,
    onImageClick: (FileAttachment) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { images.size })
    val scope = rememberCoroutineScope()

    LaunchedEffect(images.size) {
        if (images.isNotEmpty() && pagerState.currentPage >= images.size) {
            pagerState.scrollToPage(images.size - 1)
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            modifier =
                Modifier.fillMaxWidth().height(200.dp).semantics {
                    contentDescription = "Image Pager"
                },
        ) { page ->
            AttachedImages(images, page, mediaRoot, onImageClick)
        }

        if (images.size > 1) {
            ImageCountChip(images, pagerState, onImageClick)

            if (PlatformLayoutConfig.useCompactDesktopControls) {
                if (pagerState.currentPage > 0) {
                    PlatformTooltip(
                        text = stringResource(Res.string.previous),
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        (pagerState.currentPage - 1).coerceAtLeast(0)
                                    )
                                }
                            },
                            modifier = Modifier.size(34.dp).clickableHoverIcon(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(Res.string.previous),
                            )
                        }
                    }
                }
                if (pagerState.currentPage < images.lastIndex) {
                    PlatformTooltip(
                        text = stringResource(Res.string.next),
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        (pagerState.currentPage + 1).coerceAtMost(images.lastIndex)
                                    )
                                }
                            },
                            modifier = Modifier.size(34.dp).clickableHoverIcon(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(Res.string.next),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachedImages(
    images: List<FileAttachment>,
    page: Int,
    mediaRoot: File?,
    onImageClick: (FileAttachment) -> Unit,
) {
    val imageAttachment = images.getOrNull(page) ?: return
    val imageFile =
        remember(imageAttachment, mediaRoot) {
            if (mediaRoot != null && imageAttachment.localName.isNotEmpty()) {
                File(mediaRoot, imageAttachment.localName)
            } else null
        }

    if (imageFile?.exists() == true) {
        SubcomposeAsyncImage(
            model = imageFile,
            contentDescription = imageAttachment.originalName,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier.fillMaxWidth().height(200.dp).clickableHoverIcon().clickable {
                    onImageClick(imageAttachment)
                },
            error = {
                ImagePreviewCard(
                    onClick = { onImageClick(imageAttachment) },
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                )
            },
        )
    } else {
        ImagePreviewCard(
            onClick = { onImageClick(imageAttachment) },
            modifier = Modifier.fillMaxWidth().height(200.dp),
        )
    }
}

@Composable
private fun EditScreenAudioSection(
    audios: List<Audio>,
    onAudioClick: (Audio) -> Unit,
    modifier: Modifier = Modifier,
) {
    val horizontalPadding = if (PlatformLayoutConfig.useCompactDesktopControls) 16.dp else 24.dp
    Column(modifier = modifier) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(Res.string.audio_recordings),
            style = MaterialTheme.typography.titleMedium,
            color = LocalContentColor.current,
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp),
        )

        audios.forEach { audio ->
            AudioItemRow(
                dateText = audio.name,
                lengthText = formatAudioDuration(audio.duration),
                contentColor = LocalContentColor.current,
                lengthColor = LocalContentColor.current.copy(alpha = 0.7f),
                onClick = { onAudioClick(audio) },
            )
        }
    }
}

@Composable
internal fun EditScreen(
    noteState: EditNoteState,
    modifier: Modifier = Modifier,
    preferences: EditNotePreferences = EditNotePreferences(),
    searchState: SearchState = SearchState(),
    scrollState: ScrollState = rememberScrollState(),
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    isFormattingMenuVisible: Boolean = false,
    formattingState: TextFormattingState = TextFormattingState(),
    changeHandlers: EditChangeHandlers = object : EditChangeHandlers {},
    clickHandlers: EditClickHandlers = object : EditClickHandlers {},
    bottomLeftActions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    var fileToDelete by remember { mutableStateOf<FileAttachment?>(null) }
    val contentColor = contentColorFor(backgroundColor)
    val textSelectionColors =
        remember(contentColor) {
            TextSelectionColors(
                handleColor = contentColor,
                backgroundColor = contentColor.copy(alpha = 0.3f),
            )
        }
    val headerHorizontalPadding =
        if (PlatformLayoutConfig.useCompactDesktopControls) 16.dp else 12.dp
    val highlightColors = rememberSearchHighlightColors()

    CompositionLocalProvider(LocalTextSelectionColors provides textSelectionColors) {
        EditScreenScaffold(
            noteState = noteState,
            preferences = preferences,
            searchState = searchState,
            scrollState = scrollState,
            backgroundColor = backgroundColor,
            contentColor = contentColor,
            canUndo = canUndo,
            canRedo = canRedo,
            isFormattingMenuVisible = isFormattingMenuVisible,
            formattingState = formattingState,
            changeHandlers = changeHandlers,
            clickHandlers = clickHandlers,
            bottomLeftActions = bottomLeftActions,
            modifier = modifier,
        ) {
            // Image Preview
            if (noteState.images.isNotEmpty()) {
                EditScreenImageSection(
                    images = noteState.images,
                    mediaRoot = noteState.mediaRoot,
                    onImageClick = { clickHandlers.onImageClick(it) },
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = headerHorizontalPadding),
            ) {
                val isReadOnly = noteState.viewMode == NoteViewMode.READ_ONLY
                val titleFontSizeSp = (preferences.textSizeSp * 1.45f).coerceIn(16f, 44f).sp
                val titleDesc = stringResource(Res.string.title)
                val titleVisualTransformation =
                    remember(
                        searchState.isActive,
                        searchState.query,
                        searchState.resultPos,
                        highlightColors,
                    ) {
                        if (searchState.isActive && searchState.query.isNotEmpty()) {
                            SearchHighlightVisualTransformation(
                                query = searchState.query,
                                selectedIndex = searchState.resultPos,
                                highlightColor = highlightColors.highlightBg,
                                selectedHighlightColor = highlightColors.selectedBg,
                                highlightTextColor = highlightColors.highlightFg,
                                selectedTextColor = highlightColors.selectedFg,
                            )
                        } else {
                            VisualTransformation.None
                        }
                    }
                BasicTextField(
                    value = noteState.title,
                    onValueChange = { if (!isReadOnly) changeHandlers.onTitleChange(it) },
                    readOnly = isReadOnly,
                    visualTransformation = titleVisualTransformation,
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(top = 8.dp, bottom = 0.dp)
                            .testTag(TestTags.NOTE_TITLE_INPUT)
                            .semantics { contentDescription = titleDesc },
                    textStyle =
                        MaterialTheme.typography.headlineSmall.copy(
                            color = LocalContentColor.current,
                            fontSize = titleFontSizeSp,
                        ),
                    cursorBrush = SolidColor(LocalContentColor.current),
                    decorationBox = { innerTextField ->
                        Box {
                            if (noteState.title.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.title),
                                    style =
                                        MaterialTheme.typography.headlineSmall.copy(
                                            fontSize = titleFontSizeSp
                                        ),
                                    color = LocalContentColor.current.copy(alpha = 0.6f),
                                )
                            }
                            innerTextField()
                        }
                    },
                )

                val prefixRes =
                    if (preferences.notesSortBy == NotesSortBy.CREATION_DATE)
                        Res.string.creation_date
                    else Res.string.modified_date
                val prefixText = stringResource(prefixRes)

                val targetTimestamp =
                    when (preferences.notesSortBy) {
                        NotesSortBy.CREATION_DATE ->
                            noteState.createdTimestamp ?: noteState.modifiedTimestamp

                        else -> noteState.modifiedTimestamp ?: noteState.createdTimestamp
                    }
                val formattedDateText =
                    remember(
                        targetTimestamp,
                        preferences.dateFormat,
                        preferences.timeFormat,
                        prefixText,
                    ) {
                        if (
                            targetTimestamp != null &&
                                (preferences.dateFormat != DateFormat.NONE ||
                                    preferences.timeFormat != TimeFormat.NONE)
                        ) {
                            val formatted =
                                Date(targetTimestamp)
                                    .formatDate(preferences.dateFormat, preferences.timeFormat)
                            if (formatted.isNotEmpty()) "$prefixText $formatted" else ""
                        } else ""
                    }

                if (formattedDateText.isNotEmpty() || noteState.reminders.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (formattedDateText.isNotEmpty()) {
                            Text(
                                text = formattedDateText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocalContentColor.current.copy(alpha = 0.7f),
                            )
                        }

                        if (noteState.reminders.isNotEmpty()) {
                            Spacer(modifier = Modifier.weight(1f))
                            ReminderChip(
                                reminders = noteState.reminders,
                                dateFormat = preferences.dateFormat,
                                timeFormat = preferences.timeFormat,
                                backgroundColor = backgroundColor,
                                onClick = {
                                    clickHandlers.onReminderClick(noteState.reminders.first())
                                },
                            )
                        }
                    }
                }

                // Files Preview
                if (noteState.files.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            noteState.files,
                            key = { it.localName.ifEmpty { it.originalName } },
                        ) { fileAttachment ->
                            FileAttachmentPreviewChip(
                                fileName = fileAttachment.originalName,
                                onClick = { clickHandlers.onFileClick(fileAttachment) },
                                onLongClick = { fileToDelete = fileAttachment },
                            )
                        }
                    }
                }

                // Labels
                if (noteState.labels.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(noteState.labels, key = { it }) { labelName ->
                            LabelChip(text = labelName)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            )
            Spacer(modifier = Modifier.height(4.dp))

            content()

            // Audio Recordings Section
            if (noteState.audios.isNotEmpty()) {
                EditScreenAudioSection(
                    audios = noteState.audios,
                    onAudioClick = { clickHandlers.onAudioClick(it) },
                )
            }
        }
    }

    fileToDelete?.let { file ->
        ConfirmDialog(
            message = stringResource(Res.string.delete_file, file.originalName),
            positiveButtonText = stringResource(Res.string.delete),
            onDismissRequest = { fileToDelete = null },
            onConfirm = {
                val toDelete = file
                fileToDelete = null
                clickHandlers.onFileDelete(toDelete)
            },
        )
    }
}
