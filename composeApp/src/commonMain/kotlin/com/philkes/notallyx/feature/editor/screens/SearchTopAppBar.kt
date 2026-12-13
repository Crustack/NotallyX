package com.philkes.notallyx.feature.editor.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.arrow_back
import com.philkes.notallyx.arrow_downward
import com.philkes.notallyx.arrow_upward
import com.philkes.notallyx.back
import com.philkes.notallyx.clear_search
import com.philkes.notallyx.close
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.contentColorFor
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.navigation.LocalBackButtonVisibility
import com.philkes.notallyx.next
import com.philkes.notallyx.previous
import com.philkes.notallyx.search
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchTopAppBar(
    searchState: SearchState,
    onQueryChange: (String) -> Unit,
    onNextResult: () -> Unit,
    onPrevResult: () -> Unit,
    onCloseSearch: () -> Unit,
    backgroundColor: Color,
) {
    val contentColor = contentColorFor(backgroundColor)
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(searchState.isActive) {
        if (searchState.isActive) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    TopAppBar(
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val searchHint = stringResource(Res.string.search)
                BasicTextField(
                    value = searchState.query,
                    onValueChange = onQueryChange,
                    modifier =
                        Modifier.weight(1f)
                            .focusRequester(focusRequester)
                            .testTag(TestTags.IN_NOTE_SEARCH_INPUT)
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown)
                                    return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.Escape -> {
                                        onCloseSearch()
                                        true
                                    }
                                    Key.Enter -> {
                                        if (event.isShiftPressed) onPrevResult() else onNextResult()
                                        true
                                    }
                                    else -> false
                                }
                            }
                            .semantics { contentDescription = searchHint },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = contentColor),
                    singleLine = true,
                    cursorBrush = SolidColor(contentColor),
                    decorationBox = { innerTextField ->
                        Box {
                            if (searchState.query.isEmpty()) {
                                Text(
                                    text = searchHint,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = contentColor.copy(alpha = 0.6f),
                                )
                            }
                            innerTextField()
                        }
                    },
                )

                if (searchState.query.isNotEmpty()) {
                    PlatformTooltip(text = stringResource(Res.string.clear_search)) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier =
                                Modifier.size(36.dp)
                                    .testTag(TestTags.IN_NOTE_SEARCH_CLEAR)
                                    .clickableHoverIcon(),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.close),
                                contentDescription = stringResource(Res.string.clear_search),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    val countText =
                        if (searchState.resultsCount > 0) {
                            "${searchState.resultPos + 1}/${searchState.resultsCount}"
                        } else {
                            "0/0"
                        }

                    Text(
                        text = countText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }

                PlatformTooltip(
                    text = stringResource(Res.string.previous),
                    shortcutHint = "Shift+Enter",
                ) {
                    IconButton(
                        onClick = onPrevResult,
                        enabled = searchState.resultsCount > 0,
                        modifier = Modifier.clickableHoverIcon(searchState.resultsCount > 0),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.arrow_upward),
                            contentDescription = stringResource(Res.string.previous),
                        )
                    }
                }

                PlatformTooltip(
                    text = stringResource(Res.string.next),
                    shortcutHint = "Enter",
                ) {
                    IconButton(
                        onClick = onNextResult,
                        enabled = searchState.resultsCount > 0,
                        modifier = Modifier.clickableHoverIcon(searchState.resultsCount > 0),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.arrow_downward),
                            contentDescription = stringResource(Res.string.next),
                        )
                    }
                }
            }
        },
        navigationIcon = {
            val showBack = LocalBackButtonVisibility.current
            PlatformTooltip(
                text = stringResource(if (showBack) Res.string.back else Res.string.close),
                shortcutHint = "Esc",
            ) {
                IconButton(onClick = onCloseSearch, modifier = Modifier.clickableHoverIcon()) {
                    Icon(
                        painter =
                            painterResource(
                                if (showBack) Res.drawable.arrow_back else Res.drawable.close
                            ),
                        contentDescription = stringResource(Res.string.back),
                    )
                }
            }
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = backgroundColor,
                navigationIconContentColor = contentColor,
                actionIconContentColor = contentColor,
                titleContentColor = contentColor,
            ),
    )
}
