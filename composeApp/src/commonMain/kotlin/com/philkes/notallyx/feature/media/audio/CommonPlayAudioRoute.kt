package com.philkes.notallyx.feature.media.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.philkes.notallyx.Res
import com.philkes.notallyx.audio_playback_unsupported
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.core.ui.platform.ShareHandler
import com.philkes.notallyx.feature.editor.AttachmentStorageHelper
import com.philkes.notallyx.missing_attachment_file
import com.philkes.notallyx.navigation.NotallyNavKey
import java.io.File
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun CommonPlayAudioRoute(
    key: NotallyNavKey.PlayAudio,
    audioPlayer: AudioPlayer,
    pathProvider: PathProvider,
    attachmentStorageHelper: AttachmentStorageHelper,
    filePicker: FilePicker,
    shareHandler: ShareHandler,
    onAudioDeleted: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val audioFile =
        remember(key.audioName, pathProvider) {
            File(
                pathProvider.getMediaDirectory(AttachmentStorageHelper.SUBFOLDER_AUDIOS),
                key.audioName,
            )
        }
    val isPlaying by audioPlayer.isPlaying.collectAsState()
    val currentPosition by audioPlayer.currentPositionMs.collectAsState()
    val playerDuration by audioPlayer.durationMs.collectAsState()
    val errorCode by audioPlayer.errorCode.collectAsState()
    var showDeleteConfirm by remember(key) { mutableStateOf(false) }

    LaunchedEffect(audioFile) { audioPlayer.loadAudio(audioFile) }

    DisposableEffect(audioPlayer) { onDispose { audioPlayer.release() } }

    val effectiveDuration =
        when {
            playerDuration > 0L -> playerDuration
            key.duration != null && key.duration > 0L -> key.duration
            else -> null
        }

    val missingMessage = stringResource(Res.string.missing_attachment_file)
    val unsupportedMessage = stringResource(Res.string.audio_playback_unsupported)
    val errorMessage =
        when {
            !audioFile.exists() -> missingMessage
            errorCode != null -> unsupportedMessage
            else -> null
        }

    val openExternalCallback: (() -> Unit)? =
        if (audioFile.exists()) {
            { shareHandler.openFileExternally(PlatformUri.fromFile(audioFile), "audio/*") }
        } else {
            null
        }

    PlayAudioScreen(
        currentPosition = currentPosition,
        duration = effectiveDuration,
        titleText = key.audioName,
        isPlaying = isPlaying,
        errorMessage = errorMessage,
        showDeleteConfirmDialog = showDeleteConfirm,
        actions =
            PlayAudioActions(
                onPlayPauseClick = { if (isPlaying) audioPlayer.pause() else audioPlayer.play() },
                onSeek = { positionMs -> audioPlayer.seekTo(positionMs) },
                onBackClick = {
                    audioPlayer.release()
                    onBackClick()
                },
                onShareClick = {
                    if (audioFile.exists()) {
                        shareHandler.shareFile(PlatformUri.fromFile(audioFile), "audio/*")
                    }
                },
                onSaveClick = {
                    if (!audioFile.exists()) return@PlayAudioActions
                    scope.launch {
                        val targetUri =
                            filePicker.createDocument(key.audioName, "audio/*") ?: return@launch
                        attachmentStorageHelper.saveAttachmentCopy(audioFile, targetUri)
                    }
                },
                onDeleteClick = { showDeleteConfirm = true },
                onDismissDeleteConfirm = { showDeleteConfirm = false },
                onConfirmDelete = {
                    showDeleteConfirm = false
                    audioPlayer.release()
                    onAudioDeleted(key.audioName)
                    onBackClick()
                },
                onOpenExternalClick = openExternalCallback,
            ),
        modifier = modifier,
    )
}
