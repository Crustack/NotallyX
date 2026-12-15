package com.philkes.notallyx.core.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.core.ui.theme.NotallyXTheme

private val LabelChipShape = RoundedCornerShape(8.dp)

/** Composable replacing label.xml layout. */
@Composable
fun LabelChip(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = LocalContentColor.current,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    onClick: (() -> Unit)? = null,
) {
    val baseModifier =
        modifier.border(1.dp, borderColor.copy(alpha = 0.5f), LabelChipShape).let {
            if (onClick != null) it.clip(LabelChipShape).clickable(onClick = onClick) else it
        }

    Box(modifier = baseModifier) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LabelChipPreview() {
    NotallyXTheme { LabelChip(text = "Work") }
}
