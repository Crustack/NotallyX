package com.philkes.notallyx.feature.editor.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.add
import com.philkes.notallyx.add_item
import com.philkes.notallyx.core.preference.EditAction
import com.philkes.notallyx.core.ui.components.parseNoteColor
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformVerticalScrollContainer
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.platform.platformDragHandle
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Audio
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.delete
import com.philkes.notallyx.drag_handle
import com.philkes.notallyx.feature.editor.EditListAction
import com.philkes.notallyx.feature.editor.EditListUiState
import com.philkes.notallyx.feature.editor.NoteActionHandler
import com.philkes.notallyx.feature.editor.listitem.dragContainer
import com.philkes.notallyx.feature.editor.listitem.draggableModifier
import com.philkes.notallyx.feature.editor.listitem.rememberListItemDragDropState
import com.philkes.notallyx.item
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private data class ChecklistFocusTarget(
    val itemId: Int,
    val requestId: Long,
    val scrollToItem: Boolean,
)

@Composable
fun EditListScreen(
    noteState: EditNoteState,
    modifier: Modifier = Modifier,
    preferences: EditNotePreferences = EditNotePreferences(),
    searchState: SearchState = SearchState(),
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    changeHandlers: EditChangeHandlers = object : EditChangeHandlers {},
    clickHandlers: EditClickHandlers = object : EditClickHandlers {},
    focusFirstItem: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    var focusTarget by remember { mutableStateOf<ChecklistFocusTarget?>(null) }
    var focusRequestCounter by remember { mutableStateOf(0L) }
    var hasFocusedOnce by rememberSaveable { mutableStateOf(false) }
    var pendingNewItemExistingIds by remember { mutableStateOf<Set<Int>?>(null) }

    val latestItems by rememberUpdatedState(noteState.items)
    val latestCheckedItems by rememberUpdatedState(noteState.checkedItems)
    val listState = rememberLazyListState()
    val isReadOnlyScreen = noteState.viewMode == NoteViewMode.READ_ONLY

    fun requestItemFocus(itemId: Int, scrollToItem: Boolean = true) {
        focusRequestCounter++
        focusTarget =
            ChecklistFocusTarget(
                itemId = itemId,
                requestId = focusRequestCounter,
                scrollToItem = scrollToItem,
            )
    }

    val wrappedClickHandlers =
        remember(clickHandlers) {
            object : EditClickHandlers by clickHandlers {
                override fun onAddItemClick() {
                    pendingNewItemExistingIds =
                        (latestItems.map { it.id } + latestCheckedItems.map { it.id }).toSet()
                    clickHandlers.onAddItemClick()
                }

                override fun onAddItemAfter(item: ListItem) {
                    pendingNewItemExistingIds =
                        (latestItems.map { it.id } + latestCheckedItems.map { it.id }).toSet()
                    clickHandlers.onAddItemAfter(item)
                }
            }
        }

    LaunchedEffect(focusFirstItem, noteState.items) {
        if (focusFirstItem && !hasFocusedOnce && noteState.items.isNotEmpty()) {
            hasFocusedOnce = true
            requestItemFocus(noteState.items.first().id, scrollToItem = false)
        }
    }

    LaunchedEffect(pendingNewItemExistingIds, noteState.items) {
        val previousIds = pendingNewItemExistingIds ?: return@LaunchedEffect
        val addedItem =
            noteState.items.filter { it.id !in previousIds }.maxByOrNull { it.id }
                ?: return@LaunchedEffect
        pendingNewItemExistingIds = null
        requestItemFocus(addedItem.id, scrollToItem = true)
    }

    LaunchedEffect(focusTarget) {
        val target = focusTarget ?: return@LaunchedEffect
        val activeIndex = noteState.items.indexOfFirst { it.id == target.itemId }
        val checkedIndex =
            if (activeIndex < 0) {
                noteState.checkedItems.indexOfFirst { it.id == target.itemId }
            } else {
                -1
            }
        val lazyIndex =
            when {
                activeIndex >= 0 -> activeIndex
                checkedIndex >= 0 -> {
                    val addRowOffset = if (!isReadOnlyScreen) 1 else 0
                    val dividerOffset = 1
                    noteState.items.size + addRowOffset + dividerOffset + checkedIndex
                }
                else -> -1
            }

        if (target.scrollToItem && lazyIndex >= 0) {
            // Wait one frame so LazyColumn's layoutInfo reflects the newly added item before
            // checking whether it is already fully inside the viewport.
            withFrameNanos {}
            val viewportEnd = listState.layoutInfo.viewportEndOffset
            val isFullyVisible =
                viewportEnd > 0 &&
                    listState.layoutInfo.visibleItemsInfo.any { info ->
                        info.index == lazyIndex &&
                            info.offset >= 0 &&
                            (info.offset + info.size) <= viewportEnd
                    }
            if (!isFullyVisible) {
                listState.animateScrollToItem(lazyIndex)
            }
        }

        // Wait for LazyColumn composition & layout to attach the FocusRequester, retrying a few
        // frames so focus is never silently dropped on newly composed or scrolled-in items.
        repeat(6) {
            withFrameNanos {}
            val focused = runCatching {
                focusRequester.requestFocus()
                true
            }
                .getOrDefault(false)
            if (focused) return@LaunchedEffect
        }
    }

    LaunchedEffect(
        searchState.isActive,
        searchState.query,
        searchState.resultPos,
        searchState.scrollTrigger,
    ) {
        if (
            searchState.isActive && searchState.query.isNotEmpty() && searchState.resultsCount > 0
        ) {
            val targetLazyIndex =
                resolveChecklistMatchLazyIndex(
                    activeItems = noteState.items,
                    checkedItems = noteState.checkedItems,
                    query = searchState.query,
                    resultPos = searchState.resultPos,
                    hasAddItemRow = true,
                    hasCheckedDivider = noteState.checkedItems.isNotEmpty(),
                )
            if (targetLazyIndex != null) {
                listState.animateScrollToItem(targetLazyIndex)
            }
        }
    }

    val dragDropState =
        rememberListItemDragDropState(listState, noteState.items) { fromIndex, toIndex, originalItem
            ->
            changeHandlers.onItemMove(fromIndex, toIndex, originalItem)
        }

    val keyboardShortcutModifier = Modifier.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val primary = event.isCtrlPressed || event.isMetaPressed
        when {
            event.key == Key.Escape && searchState.isActive -> {
                wrappedClickHandlers.onCloseSearch()
                true
            }
            primary && event.key == Key.F -> {
                wrappedClickHandlers.onStartSearchClick()
                true
            }
            primary && event.key == Key.S -> {
                wrappedClickHandlers.onSaveClick()
                true
            }
            primary && event.key == Key.Z && event.isShiftPressed && !isReadOnlyScreen -> {
                wrappedClickHandlers.onRedoClick()
                true
            }
            primary && event.key == Key.Y && !isReadOnlyScreen -> {
                wrappedClickHandlers.onRedoClick()
                true
            }
            primary && event.key == Key.Z && !event.isShiftPressed && !isReadOnlyScreen -> {
                wrappedClickHandlers.onUndoClick()
                true
            }
            else -> false
        }
    }

    EditScreen(
        noteState = noteState.copy(type = Type.LIST),
        modifier = modifier.then(keyboardShortcutModifier),
        preferences = preferences,
        searchState = searchState,
        backgroundColor = backgroundColor,
        canUndo = canUndo,
        canRedo = canRedo,
        changeHandlers = changeHandlers,
        clickHandlers = wrappedClickHandlers,
        bottomLeftActions = {},
        content = {
            val isReadOnly = noteState.viewMode == NoteViewMode.READ_ONLY
            val dragHandleDesc = stringResource(Res.string.drag_handle)
            val itemPlaceholder = stringResource(Res.string.item)
            val deleteDesc = stringResource(Res.string.delete)
            PlatformVerticalScrollContainer(
                listState = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(
                    modifier =
                        Modifier.fillMaxSize()
                            .then(
                                if (!isReadOnly) Modifier.dragContainer(dragDropState) else Modifier
                            ),
                    state = listState,
                ) {
                    // Checklist Unchecked Items
                    itemsIndexed(
                        items = noteState.items,
                        key = { index, item -> if (item.id >= 0) item.id else "item_$index" },
                    ) { index, item ->
                        val onSwipeRight = { changeHandlers.onItemSwipeRight(item) }
                        val onSwipeLeft = { changeHandlers.onItemSwipeLeft(item) }
                        val swipeModifier =
                            if (!isReadOnly && dragDropState.draggingItemIndex == null) {
                                createSwipeModifier(onSwipeRight, onSwipeLeft)
                            } else Modifier
                        val draggingIndex = dragDropState.draggingItemIndex
                        val isItemInDragGroup = dragDropState.isItemOrChildDragging(index)
                        val isNextInGroup =
                            index + 1 < noteState.items.size &&
                                dragDropState.isItemOrChildDragging(index + 1)
                        val dragState =
                            when {
                                !isItemInDragGroup -> DragState.NONE
                                index == draggingIndex -> DragState.PARENT
                                isItemInDragGroup && !isNextInGroup -> DragState.LAST_CHILD
                                else -> DragState.CHILD
                            }

                        val itemVisualTransformation =
                            if (searchState.isActive && searchState.query.isNotEmpty()) {
                                createSearchHighlightListItemTransformation(
                                    noteState,
                                    index,
                                    searchState,
                                    item,
                                    isCheckedSection = false,
                                )
                            } else {
                                VisualTransformation.None
                            }

                        ChecklistItemRow(
                            modifier =
                                Modifier.then(swipeModifier)
                                    .then(
                                        if (!isReadOnly) draggableModifier(dragDropState, index)
                                        else Modifier
                                    ),
                            value = item.body,
                            onValueChange = { newText ->
                                changeHandlers.onItemTextChange(
                                    item,
                                    newText,
                                )
                            },
                            isChecked = item.checked,
                            isChild = item.isChild,
                            readOnly = isReadOnly,
                            textSizeSp = preferences.textSizeSp,
                            visualTransformation = itemVisualTransformation,
                            onCheckedChange = { checked ->
                                changeHandlers.onItemCheckedChange(item, checked)
                            },
                            onEnterKey =
                                if (!isReadOnly) ({ wrappedClickHandlers.onAddItemAfter(item) })
                                else null,
                            onBackspaceOnEmpty =
                                if (!isReadOnly) {
                                    {
                                        val prevItem =
                                            if (index > 0) noteState.items[index - 1] else null
                                        if (prevItem != null) {
                                            requestItemFocus(prevItem.id, scrollToItem = true)
                                        }
                                        changeHandlers.onItemDelete(item)
                                    }
                                } else null,
                            onIndent = if (!isReadOnly) onSwipeRight else null,
                            onOutdent = if (!isReadOnly) onSwipeLeft else null,
                            onArrowUp =
                                if (index > 0)
                                    ({
                                        requestItemFocus(
                                            noteState.items[index - 1].id,
                                            scrollToItem = true,
                                        )
                                    })
                                else null,
                            onArrowDown =
                                if (index + 1 < noteState.items.size)
                                    ({
                                        requestItemFocus(
                                            noteState.items[index + 1].id,
                                            scrollToItem = true,
                                        )
                                    })
                                else null,
                            dragHandleModifier =
                                if (!isReadOnly) {
                                    Modifier.platformDragHandle(
                                        key = item.id,
                                        onDragStart = { dragDropState.onDragStartAtIndex(index) },
                                        onDrag = { deltaY ->
                                            dragDropState.onDrag(Offset(0f, deltaY))
                                        },
                                        onDragEnd = { dragDropState.onDragInterrupted() },
                                    )
                                } else Modifier,
                            onDelete = { changeHandlers.onItemDelete(item) },
                            focusRequester =
                                if (item.id == focusTarget?.itemId) focusRequester else null,
                            dragState = dragState,
                            backgroundColor = backgroundColor,
                            dragHandleContentDescription = dragHandleDesc,
                            placeholderText = itemPlaceholder,
                            deleteContentDescription = deleteDesc,
                        )
                    }

                    // Add Item Button
                    if (!isReadOnly) {
                        item(key = "add_item_row") {
                            val compact = PlatformLayoutConfig.useCompactDesktopControls
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .testTag(TestTags.CHECKLIST_ADD_BUTTON)
                                        .clickableHoverIcon()
                                        .clickable { wrappedClickHandlers.onAddItemClick() }
                                        .padding(
                                            horizontal = 10.dp,
                                            vertical = if (compact) 6.dp else 8.dp,
                                        ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.add),
                                    contentDescription = null,
                                    tint = LocalContentColor.current.copy(alpha = 0.7f),
                                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(Res.string.add_item),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = LocalContentColor.current.copy(alpha = 0.7f),
                                )
                            }
                        }
                    }

                    // Checklist Checked Items
                    if (noteState.checkedItems.isNotEmpty()) {
                        item(key = "checked_divider") {
                            HorizontalDivider(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                        itemsIndexed(
                            items = noteState.checkedItems,
                            key = { index, item ->
                                if (item.id >= 0) "checked_${item.id}" else "checked_item_$index"
                            },
                        ) { checkedIndex, item ->
                            val checkedVisualTransformation =
                                if (searchState.isActive && searchState.query.isNotEmpty()) {
                                    createSearchHighlightListItemTransformation(
                                        noteState,
                                        checkedIndex,
                                        searchState,
                                        item,
                                        isCheckedSection = true,
                                    )
                                } else {
                                    VisualTransformation.None
                                }
                            ChecklistItemRow(
                                value = item.body,
                                onValueChange = { newText ->
                                    changeHandlers.onItemTextChange(item, newText)
                                },
                                isChecked = item.checked,
                                onCheckedChange = { checked ->
                                    changeHandlers.onItemCheckedChange(item, checked)
                                },
                                isChild = item.isChild,
                                readOnly = isReadOnly,
                                textSizeSp = preferences.textSizeSp,
                                visualTransformation = checkedVisualTransformation,
                                focusRequester =
                                    if (item.id == focusTarget?.itemId) focusRequester else null,
                                onEnterKey =
                                    if (!isReadOnly) ({ wrappedClickHandlers.onAddItemClick() })
                                    else null,
                                onBackspaceOnEmpty =
                                    if (!isReadOnly) ({ changeHandlers.onItemDelete(item) })
                                    else null,
                                onDelete = { changeHandlers.onItemDelete(item) },
                                backgroundColor = backgroundColor,
                                dragHandleContentDescription = dragHandleDesc,
                                placeholderText = itemPlaceholder,
                                deleteContentDescription = deleteDesc,
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
fun EditListScreen(
    state: EditListUiState,
    onAction: (EditListAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val noteState =
        remember(state) {
            EditNoteState(
                title = state.title,
                items = state.items,
                checkedItems = state.checkedItems,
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
                    onAction(EditListAction.TitleChanged(title))
                }

                override fun onItemTextChange(item: ListItem, text: String) {
                    onAction(EditListAction.ItemTextChanged(item, text))
                }

                override fun onItemCheckedChange(item: ListItem, checked: Boolean) {
                    onAction(EditListAction.ItemChecked(item, checked))
                }

                override fun onItemDelete(item: ListItem) {
                    onAction(EditListAction.ItemDeleted(item))
                }

                override fun onItemSwipeRight(item: ListItem) {
                    onAction(EditListAction.ItemSwipeRight(item))
                }

                override fun onItemSwipeLeft(item: ListItem) {
                    onAction(EditListAction.ItemSwipeLeft(item))
                }

                override fun onItemMove(fromIndex: Int, toIndex: Int, originalItem: ListItem?) {
                    onAction(EditListAction.ItemMove(fromIndex, toIndex, originalItem))
                }

                override fun onSearchQueryChange(query: String) {
                    onAction(EditListAction.SearchQueryChanged(query))
                }
            }
        }

    val clickHandlers =
        remember(onAction) {
            object : EditClickHandlers {
                override fun onBackClick() {
                    onAction(EditListAction.BackClicked)
                }

                override fun onSaveClick() {
                    onAction(EditListAction.SaveRequested)
                }

                override fun onStartSearchClick() {
                    onAction(EditListAction.StartSearch)
                }

                override fun onAddItemClick() {
                    onAction(EditListAction.AddItemClicked)
                }

                override fun onAddItemAfter(item: ListItem) {
                    onAction(EditListAction.AddItemAfter(item))
                }

                override fun onOpenAddSheetClick() {
                    onAction(EditListAction.OpenAddSheetClicked)
                }

                override fun onMoreOptionsClick() {
                    onAction(EditListAction.MoreOptionsClicked)
                }

                override fun onActionClick(action: EditAction) {
                    onAction(EditListAction.ActionClicked(action))
                }

                override fun onActionLongClick(action: EditAction) {
                    onAction(EditListAction.ActionLongClicked(action))
                }

                override fun onUndoClick() {
                    onAction(EditListAction.Undo)
                }

                override fun onRedoClick() {
                    onAction(EditListAction.Redo)
                }

                override fun onImageClick(image: FileAttachment) {
                    onAction(EditListAction.ImageClicked(image))
                }

                override fun onFileClick(file: FileAttachment) {
                    onAction(EditListAction.FileClicked(file))
                }

                override fun onFileDelete(file: FileAttachment) {
                    onAction(EditListAction.FileDelete(file))
                }

                override fun onAudioClick(audio: Audio) {
                    onAction(EditListAction.AudioClicked(audio))
                }

                override fun onReminderClick(reminder: Reminder) {
                    onAction(EditListAction.ReminderClicked(reminder))
                }

                override fun onNextSearchResult() {
                    onAction(EditListAction.NextSearchResult)
                }

                override fun onPrevSearchResult() {
                    onAction(EditListAction.PrevSearchResult)
                }

                override fun onCloseSearch() {
                    onAction(EditListAction.CloseSearch)
                }
            }
        }

    val actionHandler =
        remember(onAction) {
            object : NoteActionHandler {
                override fun pinToStatus() {
                    onAction(EditListAction.PinToStatus)
                }

                override fun recordAudio() {
                    onAction(EditListAction.RecordAudio)
                }

                override fun startRecordAudioActivity() {
                    onAction(EditListAction.RecordAudio)
                }

                override fun addImages() {
                    onAction(EditListAction.AddImages)
                }

                override fun attachFiles() {
                    onAction(EditListAction.AttachFiles)
                }

                override fun attachAudio() {
                    onAction(EditListAction.AttachAudio)
                }

                override fun addNoteLink() {
                    onAction(EditListAction.AddNoteLink)
                }

                override fun updateNoteLink(range: TextRange) {}

                override fun viewImage(image: FileAttachment) {
                    onAction(EditListAction.ImageClicked(image))
                }

                override fun viewFile(fileAttachment: FileAttachment) {
                    onAction(EditListAction.FileClicked(fileAttachment))
                }

                override fun playAudio(audio: Audio) {
                    onAction(EditListAction.AudioClicked(audio))
                }

                override fun handleAction(action: EditAction) {
                    onAction(EditListAction.ActionClicked(action))
                }

                override fun handleListAction(
                    action: com.philkes.notallyx.core.preference.EditListAction
                ) {
                    onAction(EditListAction.ListActionClicked(action))
                }
            }
        }

    val backgroundColor = parseNoteColor(state.color)

    Box(modifier = modifier.fillMaxSize()) {
        EditListScreen(
            noteState = noteState,
            modifier = Modifier.fillMaxSize(),
            preferences = state.preferences,
            searchState = state.searchState,
            backgroundColor = backgroundColor,
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            changeHandlers = changeHandlers,
            clickHandlers = clickHandlers,
            focusFirstItem = state.focusFirstItem,
        )

        EditorDialogs(
            activeDialog = state.activeDialog,
            onDismissRequest = { onAction(EditListAction.DismissDialog) },
        )

        EditorBottomSheets(
            activeBottomSheet = state.activeBottomSheet,
            onDismissRequest = { sheet -> onAction(EditListAction.DismissBottomSheet(sheet)) },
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
