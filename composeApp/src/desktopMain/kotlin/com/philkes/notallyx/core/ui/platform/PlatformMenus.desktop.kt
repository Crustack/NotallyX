package com.philkes.notallyx.core.ui.platform

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun PlatformActionMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<ContextualActionItem>,
    title: String?,
    modifier: Modifier,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            HorizontalDivider(modifier = Modifier.padding(bottom = 4.dp))
        }
        RenderDropdownActionItems(items = items, onDismissRequest = onDismissRequest)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun PlatformContextMenu(
    items: List<ContextualActionItem>,
    enabled: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled || items.isEmpty()) {
        content()
        return
    }
    var menuExpanded by remember { mutableStateOf(false) }
    var pressOffset by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    Box(
        modifier =
            modifier.onPointerEvent(PointerEventType.Press) { event ->
                if (event.buttons.isSecondaryPressed) {
                    val change = event.changes.firstOrNull()
                    if (change != null) {
                        pressOffset = change.position
                        change.consume()
                    }
                    menuExpanded = true
                }
            }
    ) {
        content()
        if (menuExpanded) {
            val dpOffset =
                with(density) { DpOffset(x = pressOffset.x.toDp(), y = pressOffset.y.toDp()) }
            DropdownMenu(
                expanded = true,
                onDismissRequest = { menuExpanded = false },
                offset = dpOffset,
            ) {
                RenderDropdownActionItems(
                    items = items,
                    onDismissRequest = { menuExpanded = false },
                )
            }
        }
    }
}

@Composable
private fun RenderDropdownActionItems(
    items: List<ContextualActionItem>,
    onDismissRequest: () -> Unit,
) {
    items.forEachIndexed { index, item ->
        val contentColor =
            if (!item.enabled) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            } else if (item.isDestructive) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            }

        DropdownMenuItem(
            text = { Text(text = stringResource(item.label), color = contentColor) },
            leadingIcon =
                item.icon?.let { iconRes ->
                    {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            trailingIcon =
                item.shortcutHint
                    ?.takeIf { it.isNotBlank() }
                    ?.let { hint ->
                        {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
            enabled = item.enabled,
            onClick = {
                onDismissRequest()
                item.onClick()
            },
            modifier =
                Modifier.testTag("ContextAction_${item.id}").clickableHoverIcon(item.enabled),
        )
        if (item.showDividerAfter && index < items.lastIndex) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}
