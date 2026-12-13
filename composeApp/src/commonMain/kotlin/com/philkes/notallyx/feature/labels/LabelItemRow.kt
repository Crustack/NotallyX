package com.philkes.notallyx.feature.labels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.ui.platform.ContextualActionItem
import com.philkes.notallyx.core.ui.platform.PlatformContextMenu
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.delete
import com.philkes.notallyx.drag_handle
import com.philkes.notallyx.edit
import com.philkes.notallyx.labels_hidden_in_overview_title
import com.philkes.notallyx.rename
import com.philkes.notallyx.visibility
import com.philkes.notallyx.visibility_off
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Composable replacing recycler_label.xml layout. */
@Composable
fun LabelItemRow(
    label: String,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier,
    isVisibleInNavigation: Boolean = true,
    onClick: () -> Unit = {},
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {},
    onToggleVisibility: () -> Unit = {},
) {
    val contextItems =
        listOf(
            ContextualActionItem(
                id = "rename_label",
                label = Res.string.rename,
                icon = Res.drawable.edit,
                onClick = onEdit,
            ),
            ContextualActionItem(
                id = "toggle_label_visibility",
                label = Res.string.labels_hidden_in_overview_title,
                icon =
                    if (isVisibleInNavigation) Res.drawable.visibility_off
                    else Res.drawable.visibility,
                showDividerAfter = true,
                onClick = onToggleVisibility,
            ),
            ContextualActionItem(
                id = "delete_label",
                label = Res.string.delete,
                icon = Res.drawable.delete,
                isDestructive = true,
                onClick = onDelete,
            ),
        )
    PlatformContextMenu(items = contextItems) {
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .clickableHoverIcon()
                    .clickable(onClick = onClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag(TestTags.LABEL_ITEM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(Res.drawable.drag_handle),
                contentDescription = stringResource(Res.string.drag_handle),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp).then(dragHandleModifier),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(start = 8.dp).testTag(TestTags.LABEL_ITEM),
            )
            PlatformTooltip(text = stringResource(Res.string.labels_hidden_in_overview_title)) {
                IconButton(onClick = onToggleVisibility, modifier = Modifier.clickableHoverIcon()) {
                    Icon(
                        painter =
                            painterResource(
                                if (isVisibleInNavigation) Res.drawable.visibility
                                else Res.drawable.visibility_off
                            ),
                        contentDescription =
                            stringResource(Res.string.labels_hidden_in_overview_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            PlatformTooltip(text = stringResource(Res.string.edit)) {
                IconButton(onClick = onEdit, modifier = Modifier.clickableHoverIcon()) {
                    Icon(
                        painter = painterResource(Res.drawable.edit),
                        contentDescription = stringResource(Res.string.edit),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            PlatformTooltip(text = stringResource(Res.string.delete)) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag(TestTags.LABEL_DELETE).clickableHoverIcon(),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.delete),
                        contentDescription = stringResource(Res.string.delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Composable replacing recycler_selectable_label.xml layout. */
@Composable
fun SelectableLabelRow(
    label: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!isChecked) }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = isChecked,
            onCheckedChange = onCheckedChange,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LabelItemRowPreview() {
    NotallyXTheme { LabelItemRow(label = "Personal") }
}

@Preview(showBackground = true)
@Composable
private fun SelectableLabelRowPreview() {
    NotallyXTheme { SelectableLabelRow(label = "Work", isChecked = true, onCheckedChange = {}) }
}
