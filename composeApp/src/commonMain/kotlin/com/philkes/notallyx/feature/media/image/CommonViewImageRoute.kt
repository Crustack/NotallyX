package com.philkes.notallyx.feature.media.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.platform.PlatformUri
import com.philkes.notallyx.core.ui.platform.FilePicker
import com.philkes.notallyx.core.ui.platform.ShareHandler
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.dao.BaseNoteDao
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.feature.editor.AttachmentStorageHelper
import com.philkes.notallyx.navigation.NotallyNavKey
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CommonViewImageRoute(
    key: NotallyNavKey.ViewImage,
    noteDao: BaseNoteDao,
    pathProvider: PathProvider,
    attachmentStorageHelper: AttachmentStorageHelper,
    filePicker: FilePicker,
    shareHandler: ShareHandler,
    onDeletedImages: (List<String>) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val images = remember(key) { mutableStateListOf<FileAttachment>() }
    val deletedImageNames = remember(key) { mutableStateListOf<String>() }
    var deleteConfirmPosition by remember(key) { mutableStateOf<Int?>(null) }
    val imagesDir =
        remember(pathProvider) {
            pathProvider.getMediaDirectory(AttachmentStorageHelper.SUBFOLDER_IMAGES)
        }

    LaunchedEffect(key) {
        val loaded =
            if (key.noteId != null && key.noteId > 0L) {
                withContext(Dispatchers.IO) { noteDao.get(key.noteId)?.images.orEmpty() }
            } else {
                key.imageUris.map { name ->
                    FileAttachment(localName = name, originalName = name, mimeType = "image/*")
                }
            }
        images.clear()
        images.addAll(loaded)
    }

    fun finishRoute() {
        if (deletedImageNames.isNotEmpty()) {
            onDeletedImages(deletedImageNames.toList())
        }
        onBackClick()
    }

    ViewImageScreen(
        images = images,
        initialPage = key.initialIndex.coerceAtLeast(0),
        imageToDeletePosition = deleteConfirmPosition,
        resolveImageModel = { attachment ->
            File(imagesDir, attachment.localName).takeIf { it.exists() }
        },
        onBackClick = ::finishRoute,
        onShareClick = { position ->
            val image = images.getOrNull(position) ?: return@ViewImageScreen
            val file = File(imagesDir, image.localName)
            if (file.exists()) {
                shareHandler.shareFile(PlatformUri.fromFile(file), image.mimeType)
            }
        },
        onSaveClick = { position ->
            val image = images.getOrNull(position) ?: return@ViewImageScreen
            val file = File(imagesDir, image.localName)
            if (!file.exists()) return@ViewImageScreen
            scope.launch {
                val targetUri =
                    filePicker.createDocument(
                        image.originalName.ifBlank { image.localName },
                        image.mimeType,
                    ) ?: return@launch
                attachmentStorageHelper.saveAttachmentCopy(file, targetUri)
            }
        },
        onDeleteClick = { position ->
            if (position in images.indices) {
                deleteConfirmPosition = position
            }
        },
        onDismissDeleteConfirm = { deleteConfirmPosition = null },
        onConfirmDelete = { position ->
            val removed = images.getOrNull(position)
            deleteConfirmPosition = null
            if (removed != null) {
                images.removeAt(position)
                deletedImageNames.add(removed.localName)
                if (images.isEmpty()) {
                    finishRoute()
                }
            }
        },
        modifier = modifier.testTag(TestTags.VIEW_IMAGE_SCREEN),
    )
}
