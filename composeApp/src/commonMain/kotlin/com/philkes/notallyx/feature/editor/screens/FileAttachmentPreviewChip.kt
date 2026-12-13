package com.philkes.notallyx.feature.editor.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.cant_load_file
import com.philkes.notallyx.cant_load_image
import com.philkes.notallyx.core.ui.platform.ContextualActionItem
import com.philkes.notallyx.core.ui.platform.PlatformContextMenu
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.delete
import com.philkes.notallyx.open
import com.philkes.notallyx.text_file
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Composable replacing recycler_preview_file.xml layout. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FileAttachmentPreviewChip(
    fileName: String,
    modifier: Modifier = Modifier,
    showIcon: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val contextItems = buildList {
        if (onClick != null) {
            add(
                ContextualActionItem(
                    id = "open_file",
                    label = Res.string.open,
                    onClick = onClick,
                )
            )
        }
        if (onLongClick != null) {
            add(
                ContextualActionItem(
                    id = "delete_file",
                    label = Res.string.delete,
                    icon = Res.drawable.delete,
                    isDestructive = true,
                    onClick = onLongClick,
                )
            )
        }
    }
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        PlatformContextMenu(items = contextItems, enabled = contextItems.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(20),
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.05f),
                modifier =
                    if (onClick != null || onLongClick != null) {
                        modifier
                            .clickableHoverIcon()
                            .combinedClickable(
                                onClick = onClick ?: {},
                                onLongClick = onLongClick,
                            )
                    } else modifier,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    if (showIcon) {
                        Icon(
                            painter = painterResource(Res.drawable.text_file),
                            contentDescription = null,
                            tint = LocalContentColor.current,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = fileName.ifEmpty { stringResource(Res.string.cant_load_file) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalContentColor.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Composable replacing recycler_preview_image.xml layout. */
@Composable
internal fun ImagePreviewCard(
    modifier: Modifier = Modifier,
    errorMessage: String = stringResource(Res.string.cant_load_image),
    onClick: () -> Unit = {},
) {
    Box(
        modifier = modifier.fillMaxWidth().padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
