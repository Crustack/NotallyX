package com.philkes.notallyx.feature.editor.bottomsheet

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.philkes.notallyx.Res
import com.philkes.notallyx.add_images
import com.philkes.notallyx.attach_audio
import com.philkes.notallyx.attach_file
import com.philkes.notallyx.feature.editor.NoteActionHandler
import com.philkes.notallyx.record_audio
import com.philkes.notallyx.text_file

/** BottomSheet inside note for adding files, recording audio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBottomSheet(
    actionHandler: NoteActionHandler,
    modifier: Modifier = Modifier,
    backgroundColor: Color? = null,
    allowRecordAudio: Boolean = true,
    allowAttachAudio: Boolean = false,
    onDismissRequest: () -> Unit,
) {
    val actions =
        remember(actionHandler, allowRecordAudio, allowAttachAudio) {
            createAddActions(
                actionHandler = actionHandler,
                allowRecordAudio = allowRecordAudio,
                allowAttachAudio = allowAttachAudio,
            )
        }
    ActionModalBottomSheet(
        actions = actions,
        backgroundColor = backgroundColor,
        modifier = modifier,
        onDismissRequest = onDismissRequest,
    )
}

fun createAddActions(
    actionHandler: NoteActionHandler,
    allowRecordAudio: Boolean = true,
    allowAttachAudio: Boolean = false,
): List<ActionItem> = buildList {
    add(
        ActionItem(
            labelRes = Res.string.add_images,
            drawableRes = Res.drawable.add_images,
        ) {
            actionHandler.addImages()
        }
    )
    add(
        ActionItem(
            labelRes = Res.string.attach_file,
            drawableRes = Res.drawable.text_file,
        ) {
            actionHandler.attachFiles()
        }
    )
    if (allowAttachAudio) {
        add(
            ActionItem(
                labelRes = Res.string.attach_audio,
                drawableRes = Res.drawable.record_audio,
            ) {
                actionHandler.attachAudio()
            }
        )
    }
    if (allowRecordAudio) {
        add(
            ActionItem(
                labelRes = Res.string.record_audio,
                drawableRes = Res.drawable.record_audio,
            ) {
                actionHandler.recordAudio()
            }
        )
    }
}
