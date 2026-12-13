package com.philkes.notallyx.feature.labels

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.add_label
import com.philkes.notallyx.back
import com.philkes.notallyx.core.ui.components.DocsHelpButton
import com.philkes.notallyx.core.ui.platform.DocsLinks
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.create_new_label
import com.philkes.notallyx.data.dao.CommonDao
import com.philkes.notallyx.data.dao.LabelDao
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.label
import com.philkes.notallyx.labels as labelsRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelsRoute(
    labelDao: LabelDao,
    modifier: Modifier = Modifier,
    commonDao: CommonDao? = null,
    hiddenLabels: Set<String> = emptySet(),
    onToggleVisibility: ((String) -> Unit)? = null,
    onBack: () -> Unit = {},
    onLabelClick: (String) -> Unit = {},
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val labels by remember(labelDao) { labelDao.getAll() }.collectAsState(initial = emptyList())
    var newLabelText by remember { mutableStateOf("") }
    var activeDialog by remember { mutableStateOf<LabelDialogState?>(null) }

    fun addLabel() {
        val trimmed = newLabelText.trim()
        if (trimmed.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                labelDao.insert(Label(value = trimmed, order = labels.size))
            }
            newLabelText = ""
            focusManager.clearFocus()
        }
    }

    val labelDataList =
        remember(labels, hiddenLabels) {
            labels.map {
                LabelData(
                    value = it.value,
                    visibleInNavigation = it.value !in hiddenLabels,
                    order = it.order,
                )
            }
        }

    val state =
        remember(labelDataList, activeDialog) {
            LabelsUiState(
                labels = labelDataList,
                activeDialog = activeDialog,
            )
        }

    Scaffold(
        modifier = modifier.fillMaxSize().testTag(TestTags.NAV_LABELS),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(Res.string.labelsRes),
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    PlatformTooltip(text = stringResource(Res.string.back)) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.clickableHoverIcon(),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.back),
                            )
                        }
                    }
                },
                actions = {
                    onOpenUrl?.let { open -> DocsHelpButton(onClick = { open(DocsLinks.labels) }) }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newLabelText,
                    onValueChange = { newLabelText = it },
                    placeholder = { Text(stringResource(Res.string.create_new_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addLabel() }),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(Res.drawable.label),
                            contentDescription = null,
                        )
                    },
                    modifier =
                        Modifier.weight(1f)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                    addLabel()
                                    true
                                } else false
                            }
                            .testTag(TestTags.ADD_LABEL_INPUT),
                )
                Spacer(modifier = Modifier.width(8.dp))
                PlatformTooltip(text = stringResource(Res.string.add_label)) {
                    IconButton(
                        onClick = { addLabel() },
                        modifier = Modifier.testTag(TestTags.ADD_LABEL_BUTTON).clickableHoverIcon(),
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(Res.string.add_label),
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize().weight(1f)) {
                LabelsScreen(
                    state = state,
                    onAction = { action ->
                        when (action) {
                            is LabelsAction.LabelClicked -> onLabelClick(action.label.value)
                            is LabelsAction.RequestAddLabel -> activeDialog = LabelDialogState.Add
                            is LabelsAction.RequestEditLabel ->
                                activeDialog = LabelDialogState.Edit(action.label.value)
                            is LabelsAction.RequestDeleteLabel ->
                                activeDialog = LabelDialogState.Delete(action.label.value)
                            is LabelsAction.DismissDialog -> activeDialog = null
                            is LabelsAction.ConfirmAddLabel -> {
                                scope.launch(Dispatchers.IO) {
                                    labelDao.insert(
                                        Label(value = action.value, order = labels.size)
                                    )
                                }
                                activeDialog = null
                            }
                            is LabelsAction.ConfirmEditLabel -> {
                                scope.launch(Dispatchers.IO) {
                                    if (commonDao != null) {
                                        commonDao.updateLabel(
                                            oldValue = action.oldLabel,
                                            newValue = action.newLabel,
                                        )
                                    } else {
                                        labelDao.update(
                                            oldValue = action.oldLabel,
                                            newValue = action.newLabel,
                                        )
                                    }
                                }
                                activeDialog = null
                            }
                            is LabelsAction.ConfirmDeleteLabel -> {
                                scope.launch(Dispatchers.IO) {
                                    if (commonDao != null) {
                                        commonDao.deleteLabel(action.label)
                                    } else {
                                        labelDao.delete(action.label)
                                    }
                                }
                                activeDialog = null
                            }
                            is LabelsAction.ReorderLabels -> {
                                scope.launch(Dispatchers.IO) {
                                    val updated =
                                        action.reorderedLabels.mapIndexed { index, labelData ->
                                            Label(value = labelData.value, order = index)
                                        }
                                    labelDao.update(updated)
                                }
                            }
                            is LabelsAction.ToggleVisibility -> {
                                onToggleVisibility?.invoke(action.label.value)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
