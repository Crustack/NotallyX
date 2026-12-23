package com.philkes.notallyx.feature.editor.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.PlatformTooltip
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.contentColorFor
import com.philkes.notallyx.core.ui.views.TestTags

fun createSwipeModifier(onSwipeRight: (() -> Unit), onSwipeLeft: (() -> Unit)): Modifier {
    return Modifier.pointerInput(onSwipeRight, onSwipeLeft) {
        var horizontalDragOffset = 0f
        detectHorizontalDragGestures(
            onDragStart = { horizontalDragOffset = 0f },
            onDragEnd = {
                if (horizontalDragOffset > 80f) {
                    onSwipeRight.invoke()
                } else if (horizontalDragOffset < -80f) {
                    onSwipeLeft.invoke()
                }
                horizontalDragOffset = 0f
            },
            onDragCancel = { horizontalDragOffset = 0f },
            onHorizontalDrag = { change, dragAmount ->
                if ((dragAmount > 0) || (dragAmount < 0) || horizontalDragOffset != 0f) {
                    change.consume()
                    horizontalDragOffset += dragAmount
                }
            },
        )
    }
}

enum class DragState {
    NONE,
    PARENT,
    CHILD,
    LAST_CHILD,
}

internal fun resolveChecklistCursorColor(backgroundColor: Color): Color =
    contentColorFor(backgroundColor)

/** Composable replacing recycler_list_item.xml layout. */
@Composable
fun ChecklistItemRow(
    value: String,
    onValueChange: (String) -> Unit,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showDragHandle: Boolean = true,
    isChild: Boolean = false,
    showDelete: Boolean = true,
    readOnly: Boolean = false,
    textSizeSp: Float = 16f,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    focusRequester: FocusRequester? = null,
    onEnterKey: (() -> Unit)? = null,
    onBackspaceOnEmpty: (() -> Unit)? = null,
    onIndent: (() -> Unit)? = null,
    onOutdent: (() -> Unit)? = null,
    onArrowUp: (() -> Unit)? = null,
    onArrowDown: (() -> Unit)? = null,
    dragHandleModifier: Modifier = Modifier,
    onDelete: () -> Unit = {},
    onSwipeRight: (() -> Unit)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    dragState: DragState = DragState.NONE,
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    dragHandleContentDescription: String = "Drag Handle",
    placeholderText: String = "Item",
    deleteContentDescription: String = "Delete",
) {
    val swipeModifier =
        if (onSwipeRight != null && onSwipeLeft != null) {
            createSwipeModifier(onSwipeRight, onSwipeLeft)
        } else Modifier

    val shadowElevation by
        animateDpAsState(
            targetValue = if (dragState != DragState.NONE) 4.dp else 0.dp,
            label = "shadowElevation",
        )

    val primaryColor = MaterialTheme.colorScheme.primary
    val borderModifier =
        if (dragState != DragState.NONE) {
            Modifier.drawWithContent {
                drawContent()
                drawDragHighlights(dragState, primaryColor)
            }
        } else Modifier

    val contentColor = resolveChecklistCursorColor(backgroundColor)
    val textSelectionColors =
        remember(contentColor) {
            TextSelectionColors(
                handleColor = contentColor,
                backgroundColor = contentColor.copy(alpha = 0.3f),
            )
        }
    Surface(
        modifier =
            modifier.fillMaxWidth().then(borderModifier).testTag(TestTags.CHECKLIST_ITEM_ROW),
        shape = RoundedCornerShape(0.dp),
        shadowElevation = shadowElevation,
        color = backgroundColor,
        contentColor = contentColor,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextSelectionColors provides textSelectionColors,
            LocalMinimumInteractiveComponentSize provides 0.dp,
        ) {
            val compact = PlatformLayoutConfig.useCompactDesktopControls
            val rowControlHeight = if (compact) 32.dp else 36.dp
            val textVerticalPadding = if (compact) 4.dp else 6.dp
            val iconSize = if (compact) 18.dp else 20.dp

            Row(
                modifier =
                    Modifier.fillMaxWidth().then(swipeModifier).padding(start = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (isChild) {
                    Spacer(modifier = Modifier.width(20.dp))
                }

                if (showDragHandle && !readOnly) {
                    Box(
                        modifier =
                            Modifier.size(width = 28.dp, height = rowControlHeight)
                                .then(dragHandleModifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = dragHandleContentDescription,
                            modifier = Modifier.size(iconSize),
                        )
                    }
                }

                Checkbox(
                    checked = isChecked,
                    onCheckedChange = onCheckedChange,
                    modifier =
                        Modifier.size(width = 32.dp, height = rowControlHeight)
                            .semantics { contentDescription = value }
                            .testTag(TestTags.CHECKLIST_ITEM_CHECKBOX),
                    colors =
                        CheckboxDefaults.colors(
                            checkedColor = contentColor,
                            uncheckedColor = contentColor,
                            checkmarkColor = backgroundColor,
                        ),
                )

                Box(modifier = Modifier.weight(1f).padding(start = 2.dp, end = 4.dp)) {
                    val clampedTextSize = textSizeSp.coerceIn(10f, 36f)
                    val textStyle =
                        MaterialTheme.typography.bodyLarge.copy(
                            fontSize = clampedTextSize.sp,
                            lineHeight = (clampedTextSize * 1.35f).coerceAtLeast(22f).sp,
                            textDecoration =
                                if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                            color =
                                if (isChecked) contentColor.copy(alpha = 0.75f) else contentColor,
                        )

                    var allowNextNewline by remember { mutableStateOf(false) }

                    val textFieldModifier =
                        Modifier.fillMaxWidth()
                            .testTag(TestTags.CHECKLIST_ITEM_INPUT)
                            .then(
                                if (focusRequester != null) Modifier.focusRequester(focusRequester)
                                else Modifier
                            )
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type != KeyEventType.KeyDown) {
                                    return@onPreviewKeyEvent false
                                }
                                val isEnterKey =
                                    keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter
                                when {
                                    !readOnly && isEnterKey && keyEvent.isShiftPressed -> {
                                        allowNextNewline = true
                                        false
                                    }
                                    !readOnly &&
                                        isEnterKey &&
                                        !keyEvent.isShiftPressed &&
                                        onEnterKey != null -> {
                                        onEnterKey()
                                        true
                                    }
                                    !readOnly &&
                                        keyEvent.key == Key.Backspace &&
                                        value.isEmpty() &&
                                        onBackspaceOnEmpty != null -> {
                                        onBackspaceOnEmpty()
                                        true
                                    }
                                    !readOnly &&
                                        keyEvent.key == Key.Tab &&
                                        keyEvent.isShiftPressed &&
                                        onOutdent != null -> {
                                        onOutdent()
                                        true
                                    }
                                    !readOnly &&
                                        keyEvent.key == Key.Tab &&
                                        !keyEvent.isShiftPressed &&
                                        onIndent != null -> {
                                        onIndent()
                                        true
                                    }
                                    keyEvent.key == Key.DirectionUp && onArrowUp != null -> {
                                        onArrowUp()
                                        true
                                    }
                                    keyEvent.key == Key.DirectionDown && onArrowDown != null -> {
                                        onArrowDown()
                                        true
                                    }
                                    else -> false
                                }
                            }

                    BasicTextField(
                        value = value,
                        onValueChange = { newText ->
                            if (!readOnly) {
                                val singleNewlineTyped =
                                    onEnterKey != null &&
                                        newText.length == value.length + 1 &&
                                        newText.count { it == '\n' } ==
                                            value.count { it == '\n' } + 1
                                if (singleNewlineTyped && !allowNextNewline) {
                                    onEnterKey()
                                } else {
                                    allowNextNewline = false
                                    onValueChange(newText)
                                }
                            }
                        },
                        readOnly = readOnly,
                        modifier = textFieldModifier,
                        textStyle = textStyle,
                        singleLine = false,
                        visualTransformation = visualTransformation,
                        cursorBrush = SolidColor(contentColor),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { onEnterKey?.invoke() }),
                        decorationBox = { innerTextField ->
                            Box(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .heightIn(min = rowControlHeight)
                                        .padding(vertical = textVerticalPadding),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (value.isEmpty()) {
                                    Text(
                                        text = placeholderText,
                                        style = textStyle,
                                        color = contentColor.copy(alpha = 0.5f),
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                }

                if (showDelete && !readOnly) {
                    PlatformTooltip(text = deleteContentDescription) {
                        IconButton(
                            onClick = onDelete,
                            modifier =
                                Modifier.size(rowControlHeight)
                                    .testTag(TestTags.CHECKLIST_ITEM_DELETE)
                                    .clickableHoverIcon(),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = deleteContentDescription,
                                modifier = Modifier.size(iconSize),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ContentDrawScope.drawDragHighlights(
    isDragging: DragState,
    primaryColor: Color,
) {
    val strokeWidth = 1.5.dp.toPx()
    val halfStroke = strokeWidth / 2f
    val width = size.width
    val height = size.height

    val showTop = isDragging == DragState.PARENT
    val showBottom = isDragging == DragState.LAST_CHILD
    val showLeft = true
    val showRight = true

    if (showTop) {
        drawLine(
            color = primaryColor,
            start = Offset(0f, halfStroke),
            end = Offset(width, halfStroke),
            strokeWidth = strokeWidth,
        )
    }
    if (showBottom) {
        drawLine(
            color = primaryColor,
            start = Offset(0f, height - halfStroke),
            end = Offset(width, height - halfStroke),
            strokeWidth = strokeWidth,
        )
    }
    if (showLeft) {
        drawLine(
            color = primaryColor,
            start = Offset(halfStroke, 0f),
            end = Offset(halfStroke, height),
            strokeWidth = strokeWidth,
        )
    }
    if (showRight) {
        drawLine(
            color = primaryColor,
            start = Offset(width - halfStroke, 0f),
            end = Offset(width - halfStroke, height),
            strokeWidth = strokeWidth,
        )
    }
}
