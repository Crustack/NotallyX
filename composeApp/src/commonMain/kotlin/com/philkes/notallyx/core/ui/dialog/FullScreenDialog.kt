package com.philkes.notallyx.core.ui.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformModalSheetDialog
import com.philkes.notallyx.core.ui.platform.PlatformVerticalScrollContainer

@Composable
internal fun FullScreenDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER")
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    title: @Composable (RowScope.() -> Unit)? = null,
    buttons: @Composable (RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    PlatformModalSheetDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        FullScreenDialogContent(
            title = title,
            buttons = buttons,
            content = content,
        )
    }
}

@Composable
internal fun FullScreenDialogContent(
    modifier: Modifier = Modifier,
    title: @Composable (RowScope.() -> Unit)? = null,
    buttons: @Composable (RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isDesktop = PlatformLayoutConfig.useCompactDesktopControls
    val scrollState = rememberScrollState()

    if (isDesktop) {
        Column(modifier = modifier.fillMaxWidth().padding(20.dp)) {
            if (title != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    content = title,
                )
            }

            PlatformVerticalScrollContainer(
                scrollState = scrollState,
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(scrollState),
                    content = content,
                )
            }

            if (buttons != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    content = buttons,
                )
            }
        }
    } else {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .safeDrawingPadding()
                        .padding(horizontal = 12.dp, vertical = 16.dp)
            ) {
                if (title != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        content = title,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f).verticalScroll(scrollState),
                    content = content,
                )

                if (buttons != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        content = buttons,
                    )
                }
            }
        }
    }
}
