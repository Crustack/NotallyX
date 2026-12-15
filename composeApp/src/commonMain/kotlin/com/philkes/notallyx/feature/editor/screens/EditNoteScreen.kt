package com.philkes.notallyx.feature.editor.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.common.extensions.findAllOccurrences
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.preference.EditListAction
import com.philkes.notallyx.core.ui.components.parseNoteColor
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.edit
import com.philkes.notallyx.feature.editor.EditNoteAction
import com.philkes.notallyx.feature.editor.EditNoteUiState
import com.philkes.notallyx.feature.editor.NoteActionHandler
import com.philkes.notallyx.feature.editor.formatting.TextFormattingState
import com.philkes.notallyx.note
import com.philkes.notallyx.text_format
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private class TextLayoutResultHolder {
    var value: TextLayoutResult? = null
}

private val EMPTY_BODY_VALUE = TextFieldValue()

@Composable
fun EditNoteScreen(
    noteState: EditNoteState,
    modifier: Modifier = Modifier,
    preferences: EditNotePreferences = EditNotePreferences(),
    searchState: SearchState = SearchState(),
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    isFormattingMenuVisible: Boolean = false,
    formattingState: TextFormattingState = TextFormattingState(),
    changeHandlers: EditChangeHandlers = object : EditChangeHandlers {},
    clickHandlers: EditClickHandlers = object : EditClickHandlers {},
    bodyValueState: State<TextFieldValue>? = null,
    bottomLeftActions: @Composable RowScope.() -> Unit = {
        IconButton(onClick = { clickHandlers.onFormatClick() }) {
            Icon(
                painter = painterResource(Res.drawable.text_format),
                contentDescription = stringResource(Res.string.edit),
            )
        }
    },
) {
    val scrollState = rememberScrollState()
    val textLayoutResultHolder = remember { TextLayoutResultHolder() }
    val isDesktop = PlatformLayoutConfig.useCompactDesktopControls
    val isReadOnly = noteState.viewMode == NoteViewMode.READ_ONLY

    LaunchedEffect(
        searchState.isActive,
        searchState.query,
        searchState.resultPos,
        searchState.scrollTrigger,
    ) {
        if (
            searchState.isActive && searchState.query.isNotEmpty() && searchState.resultsCount > 0
        ) {
            val titleCount = noteState.title.findAllOccurrences(searchState.query).size
            val bodyResultIndex = searchState.resultPos - titleCount
            if (bodyResultIndex >= 0) {
                val currentBodyText = (bodyValueState?.value ?: noteState.bodyValue).text
                val occurrences = currentBodyText.findAllOccurrences(searchState.query)
                val selectedRange = occurrences.getOrNull(bodyResultIndex)
                val layout = textLayoutResultHolder.value
                if (selectedRange != null && layout != null) {
                    val line = layout.getLineForOffset(selectedRange.first)
                    val lineTop = layout.getLineTop(line).toInt()
                    scrollState.animateScrollTo(lineTop)
                }
            } else {
                scrollState.animateScrollTo(0)
            }
        }
    }

    val keyboardShortcutModifier = Modifier.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val primary = event.isCtrlPressed || event.isMetaPressed
        when {
            event.key == Key.Escape && searchState.isActive -> {
                clickHandlers.onCloseSearch()
                true
            }
            primary && event.key == Key.F -> {
                clickHandlers.onStartSearchClick()
                true
            }
            primary && event.key == Key.S -> {
                clickHandlers.onSaveClick()
                true
            }
            primary && event.key == Key.Z && event.isShiftPressed && !isReadOnly -> {
                clickHandlers.onRedoClick()
                true
            }
            primary && event.key == Key.Y && !isReadOnly -> {
                clickHandlers.onRedoClick()
                true
            }
            primary && event.key == Key.Z && !event.isShiftPressed && !isReadOnly -> {
                clickHandlers.onUndoClick()
                true
            }
            primary && event.key == Key.B && !isReadOnly -> {
                clickHandlers.onBoldClick()
                true
            }
            primary && event.key == Key.I && !isReadOnly -> {
                clickHandlers.onItalicClick()
                true
            }
            primary && event.isShiftPressed && event.key == Key.X && !isReadOnly -> {
                clickHandlers.onStrikethroughClick()
                true
            }
            primary && event.key == Key.E && !isReadOnly -> {
                clickHandlers.onMonospaceClick()
                true
            }
            primary && event.key == Key.K && !isReadOnly -> {
                clickHandlers.onLinkClick()
                true
            }
            else -> false
        }
    }

    EditScreen(
        noteState = noteState,
        modifier = modifier.then(keyboardShortcutModifier),
        preferences = preferences,
        searchState = searchState,
        scrollState = scrollState,
        backgroundColor = backgroundColor,
        canUndo = canUndo,
        canRedo = canRedo,
        isFormattingMenuVisible = isFormattingMenuVisible,
        formattingState = formattingState,
        changeHandlers = changeHandlers,
        clickHandlers = clickHandlers,
        bottomLeftActions = bottomLeftActions,
        content = {
            val bodyDesc = stringResource(Res.string.note)
            val highlightColors = rememberSearchHighlightColors()
            val titleMatchCount =
                remember(searchState.isActive, searchState.query, noteState.title) {
                    if (searchState.isActive && searchState.query.isNotEmpty()) {
                        noteState.title.findAllOccurrences(searchState.query).size
                    } else 0
                }
            val visualTransformation =
                remember(
                    searchState.isActive,
                    searchState.query,
                    searchState.resultPos,
                    titleMatchCount,
                    highlightColors,
                ) {
                    if (searchState.isActive && searchState.query.isNotEmpty()) {
                        SearchHighlightVisualTransformation(
                            query = searchState.query,
                            selectedIndex = searchState.resultPos - titleMatchCount,
                            highlightColor = highlightColors.highlightBg,
                            selectedHighlightColor = highlightColors.selectedBg,
                            highlightTextColor = highlightColors.highlightFg,
                            selectedTextColor = highlightColors.selectedFg,
                        )
                    } else {
                        VisualTransformation.None
                    }
                }

            val bodyFontSize = preferences.textSizeSp.coerceIn(10f, 36f).sp
            val bodyHorizontalPadding = if (isDesktop) 16.dp else 24.dp
            EditNoteBodyField(
                bodyValueState = bodyValueState,
                fallbackBodyValue = noteState.bodyValue,
                isReadOnly = isReadOnly,
                isDesktop = isDesktop,
                bodyDesc = bodyDesc,
                bodyFontSize = bodyFontSize,
                bodyHorizontalPadding = bodyHorizontalPadding,
                visualTransformation = visualTransformation,
                textLayoutResultHolder = textLayoutResultHolder,
                changeHandlers = changeHandlers,
                clickHandlers = clickHandlers,
            )
        },
    )
}

@Composable
private fun EditNoteBodyField(
    bodyValueState: State<TextFieldValue>?,
    fallbackBodyValue: TextFieldValue,
    isReadOnly: Boolean,
    isDesktop: Boolean,
    bodyDesc: String,
    bodyFontSize: androidx.compose.ui.unit.TextUnit,
    bodyHorizontalPadding: androidx.compose.ui.unit.Dp,
    visualTransformation: VisualTransformation,
    textLayoutResultHolder: TextLayoutResultHolder,
    changeHandlers: EditChangeHandlers,
    clickHandlers: EditClickHandlers,
) {
    val bodyValue = bodyValueState?.value ?: fallbackBodyValue
    val currentBodyValue by rememberUpdatedState(bodyValue)
    val currentClickHandlers by rememberUpdatedState(clickHandlers)
    BasicTextField(
        value = bodyValue,
        onValueChange = { if (!isReadOnly) changeHandlers.onBodyValueChange(it) },
        readOnly = isReadOnly,
        onTextLayout = { textLayoutResultHolder.value = it },
        visualTransformation = visualTransformation,
        modifier =
            Modifier.fillMaxWidth()
                .then(if (isDesktop) Modifier.defaultMinSize(minHeight = 360.dp) else Modifier)
                .padding(horizontal = bodyHorizontalPadding, vertical = 8.dp)
                .testTag(TestTags.NOTE_BODY_INPUT)
                .pointerInput(isDesktop, isReadOnly) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                        if (
                            up != null &&
                                (up.position - down.position).getDistance() <
                                    viewConfiguration.touchSlop
                        ) {
                            val mods = currentEvent.keyboardModifiers
                            val ctrlOrMeta = mods.isCtrlPressed || mods.isMetaPressed
                            textLayoutResultHolder.value?.let { layout ->
                                val offset = layout.getOffsetForPosition(up.position)
                                val annotated = currentBodyValue.annotatedString
                                val queryStart = (offset - 1).coerceAtLeast(0)
                                val queryEnd = (offset + 1).coerceAtMost(annotated.length)
                                val urlAnnotations =
                                    annotated.getStringAnnotations("URL", queryStart, queryEnd)
                                val link = urlAnnotations.firstOrNull {
                                    offset in it.start until it.end ||
                                        (offset == it.end &&
                                            offset > it.start &&
                                            layout.getBoundingBox(it.end - 1).contains(up.position))
                                }
                                if (link != null) {
                                    val displayText = annotated.text.substring(link.start, link.end)
                                    if (isDesktop && !isReadOnly) {
                                        if (ctrlOrMeta) {
                                            currentClickHandlers.onOpenLinkDirect(link.item)
                                        }
                                    } else {
                                        currentClickHandlers.onLinkClicked(
                                            link.item,
                                            displayText,
                                            TextRange(link.start, link.end),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                .semantics { contentDescription = bodyDesc },
        textStyle =
            MaterialTheme.typography.bodyLarge.copy(
                color = LocalContentColor.current,
                fontSize = bodyFontSize,
            ),
        cursorBrush = SolidColor(LocalContentColor.current),
        decorationBox = { innerTextField ->
            Box {
                if (bodyValue.text.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.note),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = bodyFontSize),
                        color = LocalContentColor.current.copy(alpha = 0.6f),
                    )
                }
                innerTextField()
            }
        },
    )
}

@Composable
fun EditNoteScreen(
    state: EditNoteUiState,
    onAction: (EditNoteAction) -> Unit,
    modifier: Modifier = Modifier,
    bodyValueState: State<TextFieldValue>? = null,
) {
    val noteState =
        remember(
            state.title,
            if (bodyValueState == null) state.bodyValue else EMPTY_BODY_VALUE,
            state.createdTimestamp,
            state.modifiedTimestamp,
            state.images,
            state.mediaRoot,
            state.files,
            state.audios,
            state.labels,
            state.reminders,
            state.pinned,
            state.viewMode,
            state.folder,
            state.type,
            state.isPinnedToStatus,
            state.isLoading,
        ) {
            EditNoteState(
                title = state.title,
                bodyValue = if (bodyValueState == null) state.bodyValue else EMPTY_BODY_VALUE,
                createdTimestamp = state.createdTimestamp,
                modifiedTimestamp = state.modifiedTimestamp,
                images = state.images,
                mediaRoot = state.mediaRoot,
                files = state.files,
                audios = state.audios,
                labels = state.labels,
                reminders = state.reminders,
                pinned = state.pinned,
                viewMode = state.viewMode,
                folder = state.folder,
                type = state.type,
                isPinnedToStatus = state.isPinnedToStatus,
                isLoading = state.isLoading,
            )
        }

    val changeHandlers =
        remember(onAction) {
            object : EditChangeHandlers {
                override fun onTitleChange(title: String) {
                    onAction(EditNoteAction.TitleChanged(title))
                }

                override fun onBodyValueChange(bodyValue: TextFieldValue) {
                    onAction(EditNoteAction.BodyChanged(bodyValue))
                }

                override fun onSearchQueryChange(query: String) {
                    onAction(EditNoteAction.SearchQueryChanged(query))
                }
            }
        }

    val clickHandlers =
        remember(onAction) {
            object : EditClickHandlers {
                override fun onBackClick() {
                    onAction(EditNoteAction.BackClicked)
                }

                override fun onSaveClick() {
                    onAction(EditNoteAction.SaveRequested)
                }

                override fun onStartSearchClick() {
                    onAction(EditNoteAction.StartSearch)
                }

                override fun onAddItemClick() {
                    onAction(EditNoteAction.AddItemClicked)
                }

                override fun onMoreOptionsClick() {
                    onAction(EditNoteAction.MoreOptionsClicked)
                }

                override fun onFormatClick() {
                    onAction(EditNoteAction.ToggleFormattingMenu)
                }

                override fun onCloseFormattingClick() {
                    onAction(EditNoteAction.CloseFormattingMenu)
                }

                override fun onActionClick(action: EditAction) {
                    onAction(EditNoteAction.ActionClicked(action))
                }

                override fun onActionLongClick(action: EditAction) {
                    onAction(EditNoteAction.ActionLongClicked(action))
                }

                override fun onUndoClick() {
                    onAction(EditNoteAction.Undo)
                }

                override fun onRedoClick() {
                    onAction(EditNoteAction.Redo)
                }

                override fun onBoldClick() {
                    onAction(EditNoteAction.ToggleBold)
                }

                override fun onItalicClick() {
                    onAction(EditNoteAction.ToggleItalic)
                }

                override fun onStrikethroughClick() {
                    onAction(EditNoteAction.ToggleStrikethrough)
                }

                override fun onMonospaceClick() {
                    onAction(EditNoteAction.ToggleMonospace)
                }

                override fun onLinkClick() {
                    onAction(EditNoteAction.RequestLinkDialog)
                }

                override fun onLinkClicked(url: String, displayText: String, range: TextRange) {
                    onAction(EditNoteAction.LinkClicked(url, displayText, range))
                }

                override fun onOpenLinkDirect(url: String) {
                    onAction(EditNoteAction.OpenLink(url))
                }

                override fun onClearFormattingClick() {
                    onAction(EditNoteAction.ClearFormatting)
                }

                override fun onImageClick(image: FileAttachment) {
                    onAction(EditNoteAction.ImageClicked(image))
                }

                override fun onFileClick(file: FileAttachment) {
                    onAction(EditNoteAction.FileClicked(file))
                }

                override fun onFileDelete(file: FileAttachment) {
                    onAction(EditNoteAction.FileDelete(file))
                }

                override fun onAudioClick(audio: Audio) {
                    onAction(EditNoteAction.AudioClicked(audio))
                }

                override fun onReminderClick(reminder: Reminder) {
                    onAction(EditNoteAction.ReminderClicked(reminder))
                }

                override fun onNextSearchResult() {
                    onAction(EditNoteAction.NextSearchResult)
                }

                override fun onPrevSearchResult() {
                    onAction(EditNoteAction.PrevSearchResult)
                }

                override fun onCloseSearch() {
                    onAction(EditNoteAction.CloseSearch)
                }
            }
        }

    val actionHandler =
        remember(onAction) {
            object : NoteActionHandler {
                override fun pinToStatus() {
                    onAction(EditNoteAction.PinToStatus)
                }

                override fun recordAudio() {
                    onAction(EditNoteAction.RecordAudio)
                }

                override fun startRecordAudioActivity() {
                    onAction(EditNoteAction.RecordAudio)
                }

                override fun addImages() {
                    onAction(EditNoteAction.AddImages)
                }

                override fun attachFiles() {
                    onAction(EditNoteAction.AttachFiles)
                }

                override fun attachAudio() {
                    onAction(EditNoteAction.AttachAudio)
                }

                override fun addNoteLink() {
                    onAction(EditNoteAction.AddNoteLink)
                }

                override fun updateNoteLink(range: TextRange) {
                    onAction(EditNoteAction.UpdateNoteLink(range))
                }

                override fun viewImage(image: FileAttachment) {
                    onAction(EditNoteAction.ImageClicked(image))
                }

                override fun viewFile(fileAttachment: FileAttachment) {
                    onAction(EditNoteAction.FileClicked(fileAttachment))
                }

                override fun playAudio(audio: Audio) {
                    onAction(EditNoteAction.AudioClicked(audio))
                }

                override fun handleAction(action: EditAction) {
                    onAction(EditNoteAction.ActionClicked(action))
                }

                override fun handleListAction(action: EditListAction) {}
            }
        }

    val backgroundColor = parseNoteColor(state.color)

    Box(modifier = modifier.fillMaxSize()) {
        EditNoteScreen(
            noteState = noteState,
            modifier = Modifier.fillMaxSize(),
            preferences = state.preferences,
            searchState = state.searchState,
            backgroundColor = backgroundColor,
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            isFormattingMenuVisible = state.isFormattingMenuVisible,
            formattingState = state.formattingState,
            changeHandlers = changeHandlers,
            clickHandlers = clickHandlers,
            bodyValueState = bodyValueState,
        )

        EditorDialogs(
            activeDialog = state.activeDialog,
            onDismissRequest = { onAction(EditNoteAction.DismissDialog) },
        )

        EditorBottomSheets(
            activeBottomSheet = state.activeBottomSheet,
            onDismissRequest = { sheet -> onAction(EditNoteAction.DismissBottomSheet(sheet)) },
            actionHandler = actionHandler,
            pinned = state.pinned,
            viewMode = state.viewMode,
            folder = state.folder,
            type = state.type,
            isPinnedToStatus = state.isPinnedToStatus,
            backgroundColor = if (state.color != BaseNote.COLOR_DEFAULT) backgroundColor else null,
            allowRecordAudio = state.preferences.allowRecordAudio,
            allowAttachAudio = state.preferences.allowAttachAudio,
            allowPinToStatus = state.preferences.allowPinToStatus,
        )
    }
}
