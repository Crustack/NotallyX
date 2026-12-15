package com.philkes.notallyx.feature.main.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import com.philkes.notallyx.Res
import com.philkes.notallyx.archive
import com.philkes.notallyx.content_copy
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.ui.platform.ContextualActionItem
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.BaseNoteOverview
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Header
import com.philkes.notallyx.data.model.Item
import com.philkes.notallyx.delete
import com.philkes.notallyx.delete_all
import com.philkes.notallyx.delete_forever
import com.philkes.notallyx.duplicate
import com.philkes.notallyx.edit
import com.philkes.notallyx.open
import com.philkes.notallyx.pin
import com.philkes.notallyx.restore
import com.philkes.notallyx.unarchive
import com.philkes.notallyx.unpin
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class OverviewCommand {
    FOCUS_SEARCH,
    SELECT_ALL,
    DELETE_SELECTED,
}

class OverviewCommandBus {
    private val _commands = MutableSharedFlow<OverviewCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<OverviewCommand> = _commands.asSharedFlow()

    fun emit(command: OverviewCommand) {
        _commands.tryEmit(command)
    }
}

val LocalOverviewCommandBus = staticCompositionLocalOf<OverviewCommandBus?> { null }

object NoteContextMenuStrings

@Composable fun rememberNoteContextMenuStrings(): NoteContextMenuStrings = NoteContextMenuStrings

fun buildPinnedAndOthersItems(
    notes: List<BaseNote>,
    pinnedHeader: String,
    othersHeader: String,
): List<Item> {
    if (notes.isEmpty()) return emptyList()
    val pinned = notes.filter { it.pinned }
    val others = notes.filterNot { it.pinned }
    if (pinned.isEmpty() || others.isEmpty()) return notes
    return buildList(notes.size + 2) {
        add(Header(pinnedHeader))
        addAll(pinned)
        add(Header(othersHeader))
        addAll(others)
    }
}

fun buildPinnedAndOthersOverviewItems(
    notes: List<BaseNoteOverview>,
    pinnedHeader: String,
    othersHeader: String,
): List<Item> {
    if (notes.isEmpty()) return emptyList()
    val pinned = notes.filter { it.pinned }
    val others = notes.filterNot { it.pinned }
    if (pinned.isEmpty() || others.isEmpty()) return notes
    return buildList(notes.size + 2) {
        add(Header(pinnedHeader))
        addAll(pinned)
        add(Header(othersHeader))
        addAll(others)
    }
}

fun buildNoteContextMenuItems(
    note: BaseNote,
    @Suppress("UNUSED_PARAMETER") strings: NoteContextMenuStrings = NoteContextMenuStrings,
    onOpen: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onDuplicate: (() -> Unit)? = null,
    onArchive: (() -> Unit)? = null,
    onUnarchive: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onDeleteForever: (() -> Unit)? = null,
): List<ContextualActionItem> = buildList {
    when (note.folder) {
        Folder.NOTES -> {
            if (onOpen != null) {
                add(
                    ContextualActionItem(
                        id = "open_${note.id}",
                        label = Res.string.open,
                        icon = Res.drawable.edit,
                        onClick = onOpen,
                    )
                )
            }
            if (onTogglePin != null) {
                add(
                    ContextualActionItem(
                        id = "pin_${note.id}",
                        label = if (note.pinned) Res.string.unpin else Res.string.pin,
                        icon = if (note.pinned) Res.drawable.unpin else Res.drawable.pin,
                        onClick = onTogglePin,
                    )
                )
            }
            if (onDuplicate != null) {
                add(
                    ContextualActionItem(
                        id = "duplicate_${note.id}",
                        label = Res.string.duplicate,
                        icon = Res.drawable.content_copy,
                        onClick = onDuplicate,
                    )
                )
            }
            if (onArchive != null) {
                add(
                    ContextualActionItem(
                        id = "archive_${note.id}",
                        label = Res.string.archive,
                        icon = Res.drawable.archive,
                        showDividerAfter = onDelete != null,
                        onClick = onArchive,
                    )
                )
            }
            if (onDelete != null) {
                add(
                    ContextualActionItem(
                        id = "delete_${note.id}",
                        label = Res.string.delete,
                        icon = Res.drawable.delete,
                        isDestructive = true,
                        onClick = onDelete,
                    )
                )
            }
        }
        Folder.ARCHIVED -> {
            if (onOpen != null) {
                add(
                    ContextualActionItem(
                        id = "open_${note.id}",
                        label = Res.string.open,
                        icon = Res.drawable.edit,
                        onClick = onOpen,
                    )
                )
            }
            if (onUnarchive != null) {
                add(
                    ContextualActionItem(
                        id = "unarchive_${note.id}",
                        label = Res.string.unarchive,
                        icon = Res.drawable.unarchive,
                        showDividerAfter = onDelete != null,
                        onClick = onUnarchive,
                    )
                )
            }
            if (onDelete != null) {
                add(
                    ContextualActionItem(
                        id = "delete_${note.id}",
                        label = Res.string.delete,
                        icon = Res.drawable.delete,
                        isDestructive = true,
                        onClick = onDelete,
                    )
                )
            }
        }
        Folder.DELETED -> {
            if (onRestore != null) {
                add(
                    ContextualActionItem(
                        id = "restore_${note.id}",
                        label = Res.string.restore,
                        icon = Res.drawable.restore,
                        showDividerAfter = onDeleteForever != null,
                        onClick = onRestore,
                    )
                )
            }
            if (onDeleteForever != null) {
                add(
                    ContextualActionItem(
                        id = "delete_forever_${note.id}",
                        label = Res.string.delete_forever,
                        icon = Res.drawable.delete_all,
                        isDestructive = true,
                        onClick = onDeleteForever,
                    )
                )
            }
        }
    }
}

suspend fun duplicateNoteToDb(note: BaseNote, noteDao: BaseNoteDao): Long {
    val fullNote = noteDao.get(note.id) ?: note
    val now = System.currentTimeMillis()
    val duplicated =
        fullNote.copy(
            id = 0L,
            folder = Folder.NOTES,
            pinned = false,
            timestamp = now,
            modifiedTimestamp = now,
            reminders = emptyList(),
        )
    return noteDao.insertSafe(duplicated)
}

fun deleteNoteLocalAttachments(note: BaseNote, pathProvider: PathProvider?) {
    if (pathProvider == null) return
    val imagesDir = runCatching { pathProvider.getMediaDirectory("Images") }.getOrNull()
    val filesDir = runCatching { pathProvider.getMediaDirectory("Files") }.getOrNull()
    val audiosDir = runCatching { pathProvider.getMediaDirectory("Audios") }.getOrNull()
    if (imagesDir != null) {
        note.images.forEach { image -> runCatching { File(imagesDir, image.localName).delete() } }
    }
    if (filesDir != null) {
        note.files.forEach { file -> runCatching { File(filesDir, file.localName).delete() } }
    }
    if (audiosDir != null) {
        note.audios.forEach { audio -> runCatching { File(audiosDir, audio.name).delete() } }
    }
}

fun Modifier.overviewKeyboardShortcuts(
    hasSelection: Boolean,
    onSelectAll: (() -> Unit)? = null,
    onDeleteSelected: (() -> Unit)? = null,
    onClearSelection: (() -> Unit)? = null,
    onFocusSearch: (() -> Unit)? = null,
): Modifier =
    this.onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
        val primary = event.isCtrlPressed || event.isMetaPressed
        when {
            primary && event.key == Key.A && onSelectAll != null -> {
                onSelectAll()
                true
            }
            primary && (event.key == Key.F || event.key == Key.K) && onFocusSearch != null -> {
                onFocusSearch()
                true
            }
            event.key == Key.Escape && hasSelection && onClearSelection != null -> {
                onClearSelection()
                true
            }
            (event.key == Key.Delete || event.key == Key.Backspace) &&
                hasSelection &&
                onDeleteSelected != null -> {
                onDeleteSelected()
                true
            }
            else -> false
        }
    }
