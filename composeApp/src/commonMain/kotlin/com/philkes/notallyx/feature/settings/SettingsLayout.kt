package com.philkes.notallyx.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun SettingsLayout(
    visibleCategories: List<SettingsCategory>,
    selectedCategory: SettingsCategory,
    onSelectCategory: (SettingsCategory) -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    categoryTitle: @Composable (SettingsCategory) -> String,
    categoryContent: @Composable (SettingsCategory) -> Unit,
)

@Composable
expect fun PlatformBooleanPreferenceRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onDialogRequested: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
)

@Composable
expect fun <T> PlatformEnumPreferenceRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    onDialogRequested: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    preferDropdown: Boolean = false,
)
