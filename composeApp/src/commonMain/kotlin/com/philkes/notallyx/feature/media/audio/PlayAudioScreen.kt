package com.philkes.notallyx.feature.media.audio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.back
import com.philkes.notallyx.close
import com.philkes.notallyx.core.common.extensions.formatElapsedTime
import com.philkes.notallyx.core.ui.dialog.ConfirmDialog
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.delete
import com.philkes.notallyx.delete_audio_recording_forever
import com.philkes.notallyx.open_externally
import com.philkes.notallyx.pause
import com.philkes.notallyx.play
import com.philkes.notallyx.save
import com.philkes.notallyx.save_to_device
import com.philkes.notallyx.share
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

data class PlayAudioActions(
    val onPlayPauseClick: () -> Unit = {},
    val onSeek: (Long) -> Unit = {},
    val onBackClick: () -> Unit = {},
    val onShareClick: () -> Unit = {},
    val onSaveClick: () -> Unit = {},
    val onDeleteClick: () -> Unit = {},
    val onDismissDeleteConfirm: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onOpenExternalClick: (() -> Unit)? = null,
)

@Composable
fun PlayAudioScreen(
    state: PlayAudioUiState,
    onAction: (PlayAudioAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayAudioScreen(
        currentPosition = state.currentPosition,
        duration = state.duration,
        isPlaying = state.isPlaying,
        errorMessage = state.errorMessage,
        showDeleteConfirmDialog = state.activeDialog is PlayAudioDialogState.ConfirmDelete,
        actions =
            PlayAudioActions(
                onPlayPauseClick = { onAction(PlayAudioAction.PlayPauseClicked) },
                onSeek = { onAction(PlayAudioAction.Seek(it)) },
                onBackClick = { onAction(PlayAudioAction.BackClicked) },
                onShareClick = { onAction(PlayAudioAction.ShareClicked) },
                onSaveClick = { onAction(PlayAudioAction.SaveClicked) },
                onDeleteClick = { onAction(PlayAudioAction.DeleteClicked) },
                onDismissDeleteConfirm = { onAction(PlayAudioAction.DismissDialog) },
                onConfirmDelete = { onAction(PlayAudioAction.ConfirmDelete) },
            ),
        modifier = modifier,
    )
}

/** Stateless composable displaying audio playback controls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayAudioScreen(
    currentPosition: Long,
    duration: Long?,
    modifier: Modifier = Modifier,
    titleText: String = "",
    isPlaying: Boolean = false,
    errorMessage: String? = null,
    showDeleteConfirmDialog: Boolean = false,
    actions: PlayAudioActions = PlayAudioActions(),
) {
    var isSeeking by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(currentPosition.toFloat()) }

    LaunchedEffect(currentPosition, isSeeking) {
        if (!isSeeking) {
            sliderPosition = currentPosition.toFloat()
        }
    }

    val maxDuration = duration?.toFloat()?.coerceAtLeast(1f) ?: 1f

    Scaffold(
        modifier = modifier.fillMaxSize().testTag(TestTags.PLAY_AUDIO_SCREEN),
        topBar = {
            TopAppBar(
                title = { Text(text = titleText) },
                navigationIcon = {
                    IconButton(onClick = actions.onBackClick) {
                        Icon(
                            painter = painterResource(Res.drawable.close),
                            contentDescription = stringResource(Res.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = actions.onShareClick) {
                        Icon(
                            painter = painterResource(Res.drawable.share),
                            contentDescription = stringResource(Res.string.share),
                        )
                    }
                    IconButton(onClick = actions.onSaveClick) {
                        Icon(
                            painter = painterResource(Res.drawable.save),
                            contentDescription = stringResource(Res.string.save_to_device),
                        )
                    }
                    IconButton(onClick = actions.onDeleteClick) {
                        Icon(
                            painter = painterResource(Res.drawable.delete),
                            contentDescription = stringResource(Res.string.delete),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            if (errorMessage != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    if (actions.onOpenExternalClick != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = actions.onOpenExternalClick,
                            modifier = Modifier.testTag(TestTags.PLAY_AUDIO_OPEN_EXTERNAL_BUTTON),
                        ) {
                            Text(text = stringResource(Res.string.open_externally))
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.weight(1f))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Slider(
                            value = sliderPosition.coerceIn(0f, maxDuration),
                            onValueChange = {
                                isSeeking = true
                                sliderPosition = it
                            },
                            onValueChangeFinished = {
                                isSeeking = false
                                actions.onSeek(sliderPosition.toLong())
                            },
                            valueRange = 0f..maxDuration,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                            Text(
                                text = formatElapsedTime((sliderPosition / 1000).toLong()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = duration?.let { formatElapsedTime(it / 1000) } ?: "-",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    Button(
                        onClick = actions.onPlayPauseClick,
                        modifier = Modifier.padding(bottom = 32.dp),
                    ) {
                        Text(
                            text =
                                stringResource(if (isPlaying) Res.string.pause else Res.string.play)
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirmDialog) {
        ConfirmDialog(
            message = stringResource(Res.string.delete_audio_recording_forever),
            positiveButtonText = stringResource(Res.string.delete),
            onDismissRequest = actions.onDismissDeleteConfirm,
            onConfirm = actions.onConfirmDelete,
        )
    }
}

@Preview
@Composable
private fun PlayAudioScreenPreview() {
    NotallyXTheme {
        PlayAudioScreen(
            currentPosition = 30000L,
            duration = 120000L,
        )
    }
}
