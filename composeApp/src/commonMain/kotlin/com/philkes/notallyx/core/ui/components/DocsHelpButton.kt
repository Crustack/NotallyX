package com.philkes.notallyx.core.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.help_outline
import com.philkes.notallyx.open_documentation
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Standardized contextual documentation / help icon button (`?`) used consistently across Android
 * and Desktop screens, section headers, dialogs, and bottom sheets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocsHelpButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(Res.string.open_documentation),
    tooltip: String = contentDescription,
    testTag: String = TestTags.DOCS_HELP_BUTTON,
    iconSize: Dp = 20.dp,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    TooltipBox(
        positionProvider =
            TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(text = tooltip) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = onClick,
            modifier = modifier.testTag(testTag),
        ) {
            Icon(
                painter = painterResource(Res.drawable.help_outline),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Preview(name = "Light Mode", showBackground = true)
@Composable
private fun DocsHelpButtonLightPreview() {
    NotallyXTheme(darkTheme = false) { DocsHelpButton(onClick = {}) }
}

@Preview(name = "Dark Mode", showBackground = true)
@Composable
private fun DocsHelpButtonDarkPreview() {
    NotallyXTheme(darkTheme = true) { DocsHelpButton(onClick = {}) }
}
