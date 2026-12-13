package com.philkes.notallyx.core.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.theme.NotallyXTheme

/** Composable replacing recycler_header.xml layout. */
@Composable
fun SectionHeaderItem(
    title: String,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val startPadding = if (PlatformLayoutConfig.useCompactDesktopControls) 16.dp else 20.dp
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = startPadding, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        trailingContent?.invoke()
    }
}

@Preview(showBackground = true)
@Composable
private fun SectionHeaderItemPreview() {
    NotallyXTheme { SectionHeaderItem(title = "Pinned Notes") }
}

@Preview(showBackground = true)
@Composable
private fun SectionHeaderItemWithHelpPreview() {
    NotallyXTheme {
        SectionHeaderItem(
            title = "Synchronization",
            trailingContent = { DocsHelpButton(onClick = {}) },
        )
    }
}
