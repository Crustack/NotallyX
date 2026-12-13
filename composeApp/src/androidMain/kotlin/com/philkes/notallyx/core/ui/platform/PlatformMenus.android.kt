package com.philkes.notallyx.core.ui.platform

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.philkes.notallyx.feature.editor.bottomsheet.ActionItem
import com.philkes.notallyx.feature.editor.bottomsheet.ActionModalBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
actual fun PlatformActionMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<ContextualActionItem>,
    title: String?,
    modifier: Modifier,
) {
    if (!expanded) return
    val sheetActions = items.mapIndexed { index, item ->
        ActionItem(
            labelRes = item.label,
            drawableRes = item.icon,
            showDividerAbove = index > 0 && items[index - 1].showDividerAfter,
            onClick = {
                if (item.enabled) {
                    item.onClick()
                }
            },
        )
    }
    ActionModalBottomSheet(
        actions = sheetActions,
        title = title,
        modifier = modifier,
        onDismissRequest = onDismissRequest,
    )
}

@Composable
actual fun PlatformContextMenu(
    items: List<ContextualActionItem>,
    enabled: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    content()
}
