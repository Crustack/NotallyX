package com.philkes.notallyx.feature.editor.bottomsheet

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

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
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = backgroundColor ?: MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        ActionBottomSheetContent(
            actions = actions,
            title = title,
            onReset = onReset,
            onHelpClick = onHelpClick,
            backgroundColor = backgroundColor,
            onDismissRequest = onDismissRequest,
        )
    }
}
