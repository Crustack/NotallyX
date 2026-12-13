package com.philkes.notallyx.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LabelOff
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.app_name
import com.philkes.notallyx.archived
import com.philkes.notallyx.collapse_sidebar
import com.philkes.notallyx.core.ui.platform.PlatformShortcutFormatter
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.PlatformVerticalScrollContainer
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.deleted
import com.philkes.notallyx.expand_sidebar
import com.philkes.notallyx.labels
import com.philkes.notallyx.make_list
import com.philkes.notallyx.navigation.NotallyNavKey
import com.philkes.notallyx.notes
import com.philkes.notallyx.reminders
import com.philkes.notallyx.search
import com.philkes.notallyx.settings
import com.philkes.notallyx.take_note
import com.philkes.notallyx.unlabeled
import org.jetbrains.compose.resources.stringResource

@Composable
fun DesktopSidebar(
    currentTopLevelRoute: NotallyNavKey,
    currentRoute: Any,
    labels: List<Label>,
    collapsed: Boolean,
    showCollapseToggle: Boolean,
    onToggleCollapse: () -> Unit,
    onNavigate: (NotallyNavKey) -> Unit,
    onCreateNote: () -> Unit,
    onCreateList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val width = if (collapsed) 68.dp else 228.dp
    val scrollState = rememberScrollState()

    Surface(
        modifier = modifier.width(width).fillMaxHeight().testTag(TestTags.NAV_DRAWER),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp)) {
            // Header row: brand + collapse toggle
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = if (collapsed) 8.dp else 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =
                    if (collapsed) Arrangement.Center else Arrangement.SpaceBetween,
            ) {
                if (!collapsed) {
                    Text(
                        text = stringResource(Res.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showCollapseToggle) {
                    PlatformTooltip(
                        text =
                            stringResource(
                                if (collapsed) Res.string.expand_sidebar
                                else Res.string.collapse_sidebar
                            ),
                        shortcutHint = PlatformShortcutFormatter.formatPrimary("\\"),
                    ) {
                        IconButton(
                            onClick = onToggleCollapse,
                            modifier =
                                Modifier.size(34.dp)
                                    .testTag(TestTags.DESKTOP_SIDEBAR_TOGGLE)
                                    .clickableHoverIcon(),
                        ) {
                            Icon(
                                imageVector =
                                    if (collapsed) Icons.Default.Menu
                                    else Icons.AutoMirrored.Filled.MenuOpen,
                                contentDescription =
                                    stringResource(
                                        if (collapsed) Res.string.expand_sidebar
                                        else Res.string.collapse_sidebar
                                    ),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Quick create buttons in sidebar header
            if (collapsed) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val takeNoteLabel = stringResource(Res.string.take_note)
                    val makeListLabel = stringResource(Res.string.make_list)
                    PlatformTooltip(
                        text = takeNoteLabel,
                        shortcutHint = PlatformShortcutFormatter.formatPrimary("N"),
                    ) {
                        FilledTonalIconButton(
                            onClick = onCreateNote,
                            modifier =
                                Modifier.size(38.dp)
                                    .testTag(TestTags.DESKTOP_CREATE_NOTE_BUTTON)
                                    .clickableHoverIcon(),
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = takeNoteLabel,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    PlatformTooltip(
                        text = makeListLabel,
                        shortcutHint = PlatformShortcutFormatter.formatPrimaryShift("N"),
                    ) {
                        IconButton(
                            onClick = onCreateList,
                            modifier =
                                Modifier.size(38.dp)
                                    .testTag(TestTags.DESKTOP_CREATE_LIST_BUTTON)
                                    .clickableHoverIcon(),
                        ) {
                            Icon(
                                Icons.Default.CheckBox,
                                contentDescription = makeListLabel,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            } else {
                val takeNoteLabel = stringResource(Res.string.take_note)
                val makeListLabel = stringResource(Res.string.make_list)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        PlatformTooltip(
                            text = takeNoteLabel,
                            shortcutHint = PlatformShortcutFormatter.formatPrimary("N"),
                        ) {
                            FilledTonalButton(
                                onClick = onCreateNote,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .height(36.dp)
                                        .testTag(TestTags.DESKTOP_CREATE_NOTE_BUTTON)
                                        .semantics { contentDescription = takeNoteLabel }
                                        .clickableHoverIcon(),
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = takeNoteLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    PlatformTooltip(
                        text = makeListLabel,
                        shortcutHint = PlatformShortcutFormatter.formatPrimaryShift("N"),
                    ) {
                        FilledTonalIconButton(
                            onClick = onCreateList,
                            modifier =
                                Modifier.size(36.dp)
                                    .testTag(TestTags.DESKTOP_CREATE_LIST_BUTTON)
                                    .clickableHoverIcon(),
                        ) {
                            Icon(
                                Icons.Default.CheckBox,
                                contentDescription = makeListLabel,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            // Primary destinations + scrollable inline user labels
            PlatformVerticalScrollContainer(
                scrollState = scrollState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(scrollState),
                    horizontalAlignment =
                        if (collapsed) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    SidebarNavItem(
                        label = stringResource(Res.string.notes),
                        icon = Icons.Default.Description,
                        selected =
                            currentTopLevelRoute == NotallyNavKey.Notes &&
                                currentRoute !is NotallyNavKey.DisplayLabel &&
                                currentRoute !is NotallyNavKey.Search,
                        collapsed = collapsed,
                        onClick = { onNavigate(NotallyNavKey.Notes) },
                    )
                    SidebarNavItem(
                        label = stringResource(Res.string.search),
                        icon = Icons.Default.Search,
                        selected = currentRoute is NotallyNavKey.Search,
                        collapsed = collapsed,
                        onClick = { onNavigate(NotallyNavKey.Search()) },
                    )
                    SidebarNavItem(
                        label = stringResource(Res.string.reminders),
                        icon = Icons.Default.Notifications,
                        selected = currentTopLevelRoute == NotallyNavKey.Reminders,
                        collapsed = collapsed,
                        onClick = { onNavigate(NotallyNavKey.Reminders) },
                    )
                    SidebarNavItem(
                        label = stringResource(Res.string.labels),
                        icon = Icons.AutoMirrored.Filled.Label,
                        selected =
                            currentTopLevelRoute == NotallyNavKey.Labels &&
                                currentRoute !is NotallyNavKey.DisplayLabel,
                        collapsed = collapsed,
                        onClick = { onNavigate(NotallyNavKey.Labels) },
                    )
                    SidebarNavItem(
                        label = stringResource(Res.string.unlabeled),
                        icon = Icons.Default.LabelOff,
                        selected = currentTopLevelRoute == NotallyNavKey.Unlabeled,
                        collapsed = collapsed,
                        onClick = { onNavigate(NotallyNavKey.Unlabeled) },
                    )

                    if (!collapsed && labels.isNotEmpty()) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        labels.forEach { label ->
                            val isSelected =
                                currentRoute is NotallyNavKey.DisplayLabel &&
                                    currentRoute.label == label.value
                            SidebarNavItem(
                                label = label.value,
                                icon = Icons.AutoMirrored.Filled.Label,
                                selected = isSelected,
                                collapsed = false,
                                onClick = { onNavigate(NotallyNavKey.DisplayLabel(label.value)) },
                            )
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            // Bottom-pinned utility destinations
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment =
                    if (collapsed) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                SidebarNavItem(
                    label = stringResource(Res.string.archived),
                    icon = Icons.Default.Archive,
                    selected = currentTopLevelRoute == NotallyNavKey.Archived,
                    collapsed = collapsed,
                    onClick = { onNavigate(NotallyNavKey.Archived) },
                )
                SidebarNavItem(
                    label = stringResource(Res.string.deleted),
                    icon = Icons.Default.Delete,
                    selected = currentTopLevelRoute == NotallyNavKey.Deleted,
                    collapsed = collapsed,
                    onClick = { onNavigate(NotallyNavKey.Deleted) },
                )
                SidebarNavItem(
                    label = stringResource(Res.string.settings),
                    icon = Icons.Default.Settings,
                    selected =
                        currentTopLevelRoute == NotallyNavKey.Settings ||
                            currentRoute is NotallyNavKey.SyncSettings,
                    collapsed = collapsed,
                    onClick = { onNavigate(NotallyNavKey.Settings) },
                )
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    collapsed: Boolean,
    onClick: () -> Unit,
) {
    if (collapsed) {
        PlatformTooltip(text = label) {
            NavigationRailItem(
                selected = selected,
                onClick = onClick,
                icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp)) },
                label = null,
                modifier = Modifier.clickableHoverIcon(),
            )
        }
    } else {
        NavigationDrawerItem(
            icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
            label = {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            selected = selected,
            onClick = onClick,
            modifier =
                Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                    .height(44.dp)
                    .clickableHoverIcon(),
        )
    }
}

@Preview
@Composable
private fun DesktopSidebarPreview() {
    NotallyXTheme {
        DesktopSidebar(
            currentTopLevelRoute = NotallyNavKey.Notes,
            currentRoute = NotallyNavKey.Notes,
            labels = listOf(Label("Work", 0), Label("Personal", 1)),
            collapsed = false,
            showCollapseToggle = true,
            onToggleCollapse = {},
            onNavigate = {},
            onCreateNote = {},
            onCreateList = {},
        )
    }
}
