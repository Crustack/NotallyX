package com.philkes.notallyx.feature.editor.bottomsheet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.ui.components.DocsHelpButton
import com.philkes.notallyx.core.ui.platform.PlatformVerticalScrollContainer
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.reset_settings
import com.philkes.notallyx.undo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun ActionBottomSheetContent(
    actions: List<ActionItem>,
    modifier: Modifier = Modifier,
    title: String? = null,
    onReset: (() -> Unit)? = null,
    onHelpClick: (() -> Unit)? = null,
    backgroundColor: Color? = null,
    onDismissRequest: () -> Unit = {},
) {
    val scrollState = rememberScrollState()
    PlatformVerticalScrollContainer(scrollState = scrollState, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .then(
                        if (backgroundColor != null) Modifier.background(backgroundColor)
                        else Modifier
                    )
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 16.dp)
                    .verticalScroll(scrollState)
        ) {
            title?.let {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    onHelpClick?.let { helpClick -> DocsHelpButton(onClick = helpClick) }
                    onReset?.let { reset ->
                        IconButton(onClick = { reset() }) {
                            Icon(
                                painter = painterResource(Res.drawable.undo),
                                contentDescription = stringResource(Res.string.reset_settings),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            actions.forEach { action ->
                if (action.showDividerAbove) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f),
                    )
                }

                val itemLabel = action.label ?: action.labelRes?.let { stringResource(it) } ?: ""

                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .semantics { selected = action.isSelected }
                            .clickableHoverIcon()
                            .clickable {
                                action.onClick()
                                onDismissRequest()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val iconRes = action.drawableRes
                    if (iconRes != null) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = itemLabel,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                    }

                    Text(
                        text = itemLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (action.isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionModalBottomSheet(
    actions: List<ActionItem>,
    modifier: Modifier = Modifier,
    title: String? = null,
    onReset: (() -> Unit)? = null,
    onHelpClick: (() -> Unit)? = null,
    backgroundColor: Color? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    onDismissRequest: () -> Unit,
) {
    PlatformActionModalSheet(
        actions = actions,
        modifier = modifier,
        title = title,
        onReset = onReset,
        onHelpClick = onHelpClick,
        backgroundColor = backgroundColor,
        sheetState = sheetState,
        onDismissRequest = onDismissRequest,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionBottomSheet(
    actions: List<ActionItem>,
    modifier: Modifier = Modifier,
    title: String? = null,
    onReset: (() -> Unit)? = null,
    onHelpClick: (() -> Unit)? = null,
    backgroundColor: Color? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    onDismissRequest: () -> Unit,
) {
    ActionModalBottomSheet(
        actions = actions,
        modifier = modifier,
        title = title,
        onReset = onReset,
        onHelpClick = onHelpClick,
        backgroundColor = backgroundColor,
        sheetState = sheetState,
        onDismissRequest = onDismissRequest,
    )
}

typealias Action = ActionItem
