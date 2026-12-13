package com.philkes.notallyx.feature.reminder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.ui.components.DocsHelpButton
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.extensions.hasAnyUpcomingNotifications
import com.philkes.notallyx.feature.main.routes.NotesGridScreen
import com.philkes.notallyx.feature.main.sorting.compareLastNotification
import com.philkes.notallyx.feature.main.sorting.compareNextNotification
import com.philkes.notallyx.grid
import com.philkes.notallyx.list
import com.philkes.notallyx.menu
import com.philkes.notallyx.no_reminders_yet
import com.philkes.notallyx.notifications
import com.philkes.notallyx.reminders
import java.io.File
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersRoute(
    noteDao: BaseNoteDao,
    onOpenNote: (Long) -> Unit,
    onOpenList: (Long) -> Unit,
    modifier: Modifier = Modifier,
    displayConfig: NoteCardDisplayConfig = NoteCardDisplayConfig(),
    isGrid: Boolean = false,
    onToggleGrid: ((Boolean) -> Unit)? = null,
    imageRoot: File? = null,
    showNavigationIcon: Boolean = true,
    onOpenDrawer: () -> Unit = {},
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val reminderNotes by
        remember(noteDao) { noteDao.getAllWithReminders() }.collectAsState(initial = emptyList())
    var filterMode by remember { mutableStateOf(FilterOptions.UPCOMING) }
    var localIsGrid by remember(isGrid) { mutableStateOf(isGrid) }

    val filteredItems =
        remember(reminderNotes, filterMode) {
            when (filterMode) {
                FilterOptions.ALL ->
                    reminderNotes.sortedWith { n1, n2 ->
                        val sort =
                            n1.compareNextNotification(n2).takeIf { it != 0 }
                                ?: n1.compareLastNotification(n2)
                        -1 * sort
                    }
                FilterOptions.UPCOMING ->
                    reminderNotes
                        .filter { it.reminders.hasAnyUpcomingNotifications() }
                        .sortedWith { n1, n2 -> n1.compareNextNotification(n2) }
                FilterOptions.ELAPSED ->
                    reminderNotes
                        .filter { !it.reminders.hasAnyUpcomingNotifications() }
                        .sortedWith { n1, n2 -> -1 * n1.compareLastNotification(n2) }
            }
        }

    Scaffold(
        modifier = modifier.fillMaxSize().testTag(TestTags.NAV_REMINDERS),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        if (showNavigationIcon) {
                            PlatformTooltip(text = stringResource(Res.string.menu)) {
                                IconButton(
                                    onClick = onOpenDrawer,
                                    modifier =
                                        Modifier.testTag(TestTags.NAVIGATION).clickableHoverIcon(),
                                ) {
                                    Icon(
                                        Icons.Default.Menu,
                                        contentDescription = stringResource(Res.string.menu),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = stringResource(Res.string.reminders),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                },
                actions = {
                    val viewDesc =
                        stringResource(if (localIsGrid) Res.string.list else Res.string.grid)
                    PlatformTooltip(text = viewDesc) {
                        IconButton(
                            onClick = {
                                val next = !localIsGrid
                                localIsGrid = next
                                onToggleGrid?.invoke(next)
                            },
                            modifier = Modifier.clickableHoverIcon(),
                        ) {
                            Icon(
                                imageVector =
                                    if (localIsGrid) Icons.AutoMirrored.Filled.ViewList
                                    else Icons.Default.GridView,
                                contentDescription = viewDesc,
                            )
                        }
                    }
                    onOpenUrl?.let { open ->
                        DocsHelpButton(onClick = { open(DocsLinks.reminders) })
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NotesGridScreen(
                items = filteredItems,
                isGrid = localIsGrid,
                imageRoot = imageRoot,
                displayConfig = displayConfig,
                backgroundDrawable = Res.drawable.notifications,
                emptyStateText = stringResource(Res.string.no_reminders_yet),
                selectedFilterOption = filterMode,
                onFilterOptionSelected = { filterMode = it },
                onNoteClick = { note, _ ->
                    if (note.type == Type.LIST) {
                        onOpenList(note.id)
                    } else {
                        onOpenNote(note.id)
                    }
                },
                onReminderClick = { note, _ ->
                    if (note.type == Type.LIST) {
                        onOpenList(note.id)
                    } else {
                        onOpenNote(note.id)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
