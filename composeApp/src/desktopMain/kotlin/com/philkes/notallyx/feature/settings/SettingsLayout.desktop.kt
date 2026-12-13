package com.philkes.notallyx.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformVerticalScrollContainer
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags

private val TWO_PANE_SETTINGS_BREAKPOINT = 700.dp

private fun SettingsCategory.icon(): ImageVector =
    when (this) {
        SettingsCategory.APPEARANCE -> Icons.Default.Palette
        SettingsCategory.BEHAVIOR -> Icons.Default.Tune
        SettingsCategory.CONTENT_DENSITY -> Icons.Default.ViewAgenda
        SettingsCategory.SYNCHRONIZATION -> Icons.Default.CloudSync
        SettingsCategory.BACKUP -> Icons.Default.Backup
        SettingsCategory.SECURITY -> Icons.Default.Security
        SettingsCategory.GENERAL -> Icons.Default.Settings
        SettingsCategory.ABOUT -> Icons.Default.Info
    }

@Composable
actual fun SettingsLayout(
    visibleCategories: List<SettingsCategory>,
    selectedCategory: SettingsCategory,
    onSelectCategory: (SettingsCategory) -> Unit,
    scrollState: ScrollState,
    modifier: Modifier,
    categoryTitle: @Composable (SettingsCategory) -> String,
    categoryContent: @Composable (SettingsCategory) -> Unit,
) {
    val effectiveSelected =
        if (selectedCategory in visibleCategories) selectedCategory
        else visibleCategories.firstOrNull() ?: SettingsCategory.APPEARANCE

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (maxWidth >= TWO_PANE_SETTINGS_BREAKPOINT) {
            val navScrollState = rememberScrollState()
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier =
                        Modifier.width(220.dp)
                            .fillMaxHeight()
                            .testTag(TestTags.SETTINGS_CATEGORY_LIST),
                ) {
                    PlatformVerticalScrollContainer(
                        scrollState = navScrollState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier =
                                Modifier.fillMaxSize()
                                    .verticalScroll(navScrollState)
                                    .padding(vertical = 8.dp)
                        ) {
                            visibleCategories.forEach { category ->
                                val title = categoryTitle(category)
                                NavigationDrawerItem(
                                    icon = {
                                        Icon(
                                            imageVector = category.icon(),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    selected = category == effectiveSelected,
                                    onClick = { onSelectCategory(category) },
                                    modifier =
                                        Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                                            .height(44.dp)
                                            .testTag("SettingsCategory_${category.name}")
                                            .clickableHoverIcon(),
                                )
                            }
                        }
                    }
                }

                VerticalDivider()

                PlatformVerticalScrollContainer(
                    scrollState = scrollState,
                    modifier =
                        Modifier.weight(1f).fillMaxHeight().testTag(TestTags.SETTINGS_DETAIL_PANE),
                ) {
                    Box(
                        modifier =
                            Modifier.fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            modifier =
                                Modifier.widthIn(max = PlatformLayoutConfig.maxSettingsContentWidth)
                                    .fillMaxWidth()
                                    .testTag(TestTags.SETTINGS_LIST)
                        ) {
                            categoryContent(effectiveSelected)
                        }
                    }
                }
            }
        } else {
            PlatformVerticalScrollContainer(
                scrollState = scrollState,
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxSize().verticalScroll(scrollState).padding(end = 12.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier =
                            Modifier.widthIn(max = PlatformLayoutConfig.maxSettingsContentWidth)
                                .fillMaxWidth()
                                .testTag(TestTags.SETTINGS_LIST)
                    ) {
                        visibleCategories.forEachIndexed { index, category ->
                            if (index > 0) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            }
                            categoryContent(category)
                        }
                    }
                }
            }
        }
    }
}

@Composable
actual fun PlatformBooleanPreferenceRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onDialogRequested: () -> Unit,
    modifier: Modifier,
    subtitle: String?,
    enabled: Boolean,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickableHoverIcon(enabled)
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.clickableHoverIcon(enabled),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
actual fun <T> PlatformEnumPreferenceRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    onDialogRequested: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    preferDropdown: Boolean,
) {
    val selectedLabel = options.firstOrNull { it.first == selected }?.second.orEmpty()
    val useSegmented =
        !preferDropdown && options.size in 2..3 && options.all { it.second.length <= 16 }

    if (useSegmented) {
        Row(
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.weight(1f).padding(end = 16.dp),
            )
            SingleChoiceSegmentedButtonRow {
                options.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = value == selected,
                        onClick = { if (enabled) onSelected(value) },
                        enabled = enabled,
                        shape =
                            SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = options.size,
                            ),
                        modifier = Modifier.clickableHoverIcon(enabled),
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    } else {
        var expanded by remember { mutableStateOf(false) }
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .clickableHoverIcon(enabled)
                    .clickable(enabled = enabled) { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.weight(1f).padding(end = 16.dp),
            )
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { if (enabled) expanded = it },
                modifier = Modifier.width(220.dp),
            ) {
                OutlinedTextField(
                    value = selectedLabel,
                    onValueChange = {},
                    readOnly = true,
                    enabled = enabled,
                    singleLine = true,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier =
                        Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .clickableHoverIcon(enabled),
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    options.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                expanded = false
                                onSelected(value)
                            },
                            modifier = Modifier.clickableHoverIcon(),
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopSettingsLayoutPreview() {
    NotallyXTheme {
        SettingsLayout(
            visibleCategories = SettingsCapabilities.DesktopDefault.visibleCategories(false),
            selectedCategory = SettingsCategory.APPEARANCE,
            onSelectCategory = {},
            scrollState = rememberScrollState(),
            categoryTitle = { it.name },
        ) { category ->
            Text(text = category.name, modifier = Modifier.padding(16.dp))
        }
    }
}
