package com.philkes.notallyx.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.disabled
import com.philkes.notallyx.enabled as enabledRes
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun SettingsLayout(
    visibleCategories: List<SettingsCategory>,
    selectedCategory: SettingsCategory,
    onSelectCategory: (SettingsCategory) -> Unit,
    scrollState: ScrollState,
    modifier: Modifier,
    categoryTitle: @Composable (SettingsCategory) -> String,
    categoryContent: @Composable (SettingsCategory) -> Unit,
) {
    Column(
        modifier =
            modifier.fillMaxSize().verticalScroll(scrollState).testTag(TestTags.SETTINGS_LIST)
    ) {
        visibleCategories.forEachIndexed { index, category ->
            if (index > 0) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            }
            categoryContent(category)
        }
    }
}

@Composable
actual fun PlatformBooleanPreferenceRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onDialogRequested: () -> Unit,
    modifier: Modifier,
    subtitle: String?,
    enabled: Boolean,
) {
    val valueText =
        subtitle
            ?: if (checked) stringResource(Res.string.enabledRes)
            else stringResource(Res.string.disabled)
    PreferenceRow(
        title = title,
        value = valueText,
        enabled = enabled,
        onClick = onDialogRequested,
        modifier = modifier,
    )
}

@Composable
actual fun <T> PlatformEnumPreferenceRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    onDialogRequested: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    preferDropdown: Boolean,
) {
    val selectedLabel = options.firstOrNull { it.first == selected }?.second.orEmpty()
    PreferenceRow(
        title = title,
        value = selectedLabel,
        enabled = enabled,
        onClick = onDialogRequested,
        modifier = modifier,
    )
}
