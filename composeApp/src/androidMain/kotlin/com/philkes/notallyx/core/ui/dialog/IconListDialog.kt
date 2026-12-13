package com.philkes.notallyx.core.ui.dialog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.R
import com.philkes.notallyx.core.ui.components.DocsHelpButton
import com.philkes.notallyx.core.ui.theme.NotallyXTheme

@Composable
actual fun IconListDialog(
    title: String,
    items: List<IconListItem>,
    onDismissRequest: () -> Unit,
    onItemClick: (index: Int) -> Unit,
    modifier: Modifier,
    onHelpClick: (() -> Unit)?,
) {
    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismissRequest,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = title, modifier = Modifier.weight(1f))
                onHelpClick?.let { helpClick -> DocsHelpButton(onClick = helpClick) }
            }
        },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                itemsIndexed(items, key = { index, item -> "${item.iconResId}_$index" }) {
                    index,
                    item ->
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable {
                                    onDismissRequest()
                                    onItemClick(index)
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(id = item.iconResId),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun IconListDialogPreview() {
    NotallyXTheme {
        IconListDialog(
            title = "Choose app",
            items =
                listOf(
                    IconListItem(R.drawable.icon_notally, "Notally"),
                    IconListItem(R.drawable.database, "Database"),
                    IconListItem(R.drawable.icon_google_keep, "Google Keep"),
                ),
            onDismissRequest = {},
            onItemClick = {},
        )
    }
}
