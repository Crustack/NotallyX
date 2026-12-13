package com.philkes.notallyx.feature.editor.bottomsheet

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@OptIn(ExperimentalMaterial3Api::class)
@Composable
expect fun PlatformActionModalSheet(
    actions: List<ActionItem>,
    modifier: Modifier = Modifier,
    title: String? = null,
    onReset: (() -> Unit)? = null,
    onHelpClick: (() -> Unit)? = null,
    backgroundColor: Color? = null,
    sheetState: SheetState,
    onDismissRequest: () -> Unit,
)
