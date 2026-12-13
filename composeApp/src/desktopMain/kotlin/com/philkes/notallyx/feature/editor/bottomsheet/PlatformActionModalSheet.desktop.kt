package com.philkes.notallyx.feature.editor.bottomsheet

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalMaterial3Api::class)
@Composable
actual fun PlatformActionModalSheet(
    actions: List<ActionItem>,
    modifier: Modifier,
    title: String?,
    onReset: (() -> Unit)?,
    onHelpClick: (() -> Unit)?,
    backgroundColor: Color?,
    sheetState: SheetState,
    onDismissRequest: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
            ),
    ) {
        Surface(
            modifier = modifier.widthIn(min = 260.dp, max = 360.dp).heightIn(max = 520.dp),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            color = backgroundColor ?: MaterialTheme.colorScheme.surface,
        ) {
            ActionBottomSheetContent(
                actions = actions,
                title = title,
                onReset = onReset,
                onHelpClick = onHelpClick,
                backgroundColor = backgroundColor,
                onDismissRequest = onDismissRequest,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
