package com.philkes.notallyx.core.ui.extensions

import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration

fun TextFieldValue.toggleBold(): TextFieldValue =
    toggleSpanStyle(
        predicate = { it.fontWeight == FontWeight.Bold || (it.fontWeight?.weight ?: 0) >= 700 },
        removeModifier = { it.withoutBold() },
        createStyle = { SpanStyle(fontWeight = FontWeight.Bold) },
    )

fun TextFieldValue.toggleItalic(): TextFieldValue =
    toggleSpanStyle(
        predicate = { it.fontStyle == FontStyle.Italic },
        removeModifier = { it.withoutItalic() },
        createStyle = { SpanStyle(fontStyle = FontStyle.Italic) },
    )

fun TextFieldValue.toggleStrikethrough(): TextFieldValue =
    toggleSpanStyle(
        predicate = { it.textDecoration?.contains(TextDecoration.LineThrough) == true },
        removeModifier = { it.withoutStrikethrough() },
        createStyle = { SpanStyle(textDecoration = TextDecoration.LineThrough) },
    )

fun TextFieldValue.toggleMonospace(): TextFieldValue =
    toggleSpanStyle(
        predicate = { it.fontFamily == FontFamily.Monospace },
        removeModifier = { it.withoutMonospace() },
        createStyle = { SpanStyle(fontFamily = FontFamily.Monospace) },
    )

private fun TextFieldValue.toggleSpanStyle(
    predicate: (SpanStyle) -> Boolean,
    removeModifier: (SpanStyle) -> SpanStyle?,
    createStyle: () -> SpanStyle,
): TextFieldValue {
    val start = selection.min
    val end = selection.max
    if (start >= end) return this

    val text = annotatedString.text
    val coversAll = annotatedString.isFormatCovered(start, end, predicate)
    val currentStyles = annotatedString.spanStyles
    val updatedStyles = currentStyles.removeStyleRange(start, end, removeModifier)

    val finalStyles =
        if (coversAll) {
            updatedStyles
        } else {
            updatedStyles + AnnotatedString.Range(createStyle(), start, end)
        }

    val urlAnnotations = annotatedString.getStringAnnotations("URL", 0, text.length)
    val newAnnotatedString = buildAnnotatedString(text, finalStyles.normalize(), urlAnnotations)
    return copy(annotatedString = newAnnotatedString)
}

fun TextFieldValue.clearFormatting(): TextFieldValue {
    val start = selection.min
    val end = selection.max
    val text = annotatedString.text

    if (start >= end) {
        return copy(annotatedString = AnnotatedString(text))
    }

    val updatedStyles = annotatedString.spanStyles.removeStyleRange(start, end) { null }
    val currentUrls = annotatedString.getStringAnnotations("URL", 0, text.length)
    val updatedUrls = currentUrls.removeAnnotationRange(start, end)

    val newAnnotatedString = buildAnnotatedString(text, updatedStyles.normalize(), updatedUrls)
    return copy(annotatedString = newAnnotatedString)
}

fun TextFieldValue.addOrUpdateLink(
    url: String,
    displayText: String = "",
    range: TextRange? = null,
): TextFieldValue {
    val start = range?.min ?: selection.min
    val end = range?.max ?: selection.max
    val currentText = annotatedString.text
    val textToUse =
        when {
            displayText.isNotEmpty() -> displayText
            start < end -> currentText.substring(start, end)
            else -> url
        }

    val newText = currentText.substring(0, start) + textToUse + currentText.substring(end)
    val newEnd = start + textToUse.length
    val delta = textToUse.length - (end - start)

    val updatedStyles =
        annotatedString.spanStyles.removeStyleRange(start, end) { style ->
            val hasBlue = style.color == ComposeColor.Blue
            val hasUnderline = style.textDecoration?.contains(TextDecoration.Underline) == true
            if (hasBlue || hasUnderline) {
                val newColor = if (hasBlue) ComposeColor.Unspecified else style.color
                val newDecoration =
                    if (hasUnderline) {
                        if (style.textDecoration?.contains(TextDecoration.LineThrough) == true) {
                            TextDecoration.LineThrough
                        } else null
                    } else style.textDecoration
                if (
                    newColor == ComposeColor.Unspecified &&
                        newDecoration == null &&
                        style.fontWeight == null &&
                        style.fontStyle == null &&
                        style.fontFamily == null
                ) {
                    null
                } else {
                    style.copy(color = newColor, textDecoration = newDecoration)
                }
            } else {
                style
            }
        }
    val updatedAnnotations =
        annotatedString
            .getStringAnnotations("URL", 0, currentText.length)
            .removeAnnotationRange(start, end)

    val shiftedStyles = updatedStyles.mapNotNull { r ->
        val s = if (r.start >= end) r.start + delta else r.start
        val e = if (r.end >= end) r.end + delta else r.end
        if (s in 0..newText.length && e in 0..newText.length && s < e) {
            AnnotatedString.Range(r.item, s, e)
        } else null
    }
    val shiftedAnnotations = updatedAnnotations.mapNotNull { r ->
        val s = if (r.start >= end) r.start + delta else r.start
        val e = if (r.end >= end) r.end + delta else r.end
        if (s in 0..newText.length && e in 0..newText.length && s < e) {
            AnnotatedString.Range(r.item, s, e)
        } else null
    }

    val finalStyles =
        shiftedStyles +
            AnnotatedString.Range(
                SpanStyle(
                    color = ComposeColor.Blue,
                    textDecoration = TextDecoration.Underline,
                ),
                start,
                newEnd,
            )
    val finalAnnotations = shiftedAnnotations + AnnotatedString.Range(url, start, newEnd)

    val newAnnotatedString =
        buildAnnotatedString(newText, finalStyles.normalize(), finalAnnotations)
    return copy(
        annotatedString = newAnnotatedString,
        selection = TextRange(newEnd),
    )
}

fun TextFieldValue.removeLink(range: TextRange): TextFieldValue {
    val start = range.min
    val end = range.max
    if (start >= end) return this

    val text = annotatedString.text
    val currentUrls = annotatedString.getStringAnnotations("URL", 0, text.length)
    val updatedUrls = currentUrls.removeAnnotationRange(start, end)

    val updatedStyles =
        annotatedString.spanStyles.removeStyleRange(start, end) { style ->
            val hasBlue = style.color == ComposeColor.Blue
            val hasUnderline = style.textDecoration?.contains(TextDecoration.Underline) == true
            if (hasBlue || hasUnderline) {
                val newColor = if (hasBlue) ComposeColor.Unspecified else style.color
                val newDecoration =
                    if (hasUnderline) {
                        if (style.textDecoration?.contains(TextDecoration.LineThrough) == true) {
                            TextDecoration.LineThrough
                        } else null
                    } else style.textDecoration
                if (
                    newColor == ComposeColor.Unspecified &&
                        newDecoration == null &&
                        style.fontWeight == null &&
                        style.fontStyle == null &&
                        style.fontFamily == null
                ) {
                    null
                } else {
                    style.copy(color = newColor, textDecoration = newDecoration)
                }
            } else {
                style
            }
        }

    val newAnnotatedString = buildAnnotatedString(text, updatedStyles.normalize(), updatedUrls)
    return copy(annotatedString = newAnnotatedString)
}

data class PreservedTextFieldChange(
    val value: TextFieldValue,
    val textChanged: Boolean,
    val spansChanged: Boolean,
    val oldEditStart: Int = 0,
    val oldEditEnd: Int = 0,
    val newEditEnd: Int = 0,
)

fun TextFieldValue.preserveStylesFrom(previousValue: TextFieldValue): TextFieldValue =
    preserveStylesWithDiffFrom(previousValue).value

fun TextFieldValue.preserveStylesWithDiffFrom(
    previousValue: TextFieldValue
): PreservedTextFieldChange {
    val oldAnnotated = previousValue.annotatedString
    val oldText = oldAnnotated.text
    val newText = this.text

    if (this.annotatedString === oldAnnotated) {
        return PreservedTextFieldChange(value = this, textChanged = false, spansChanged = false)
    }

    val sameText = newText === oldText || newText == oldText
    if (sameText) {
        val hasOldFormatting =
            oldAnnotated.spanStyles.isNotEmpty() ||
                oldAnnotated.hasStringAnnotations("URL", 0, oldText.length)
        if (!hasOldFormatting) {
            return PreservedTextFieldChange(
                value = this,
                textChanged = false,
                spansChanged = this.annotatedString != oldAnnotated,
            )
        }
        // Selection/composition-only change: reuse oldAnnotated directly (O(1), zero allocation)
        val preservedValue =
            if (this.annotatedString == oldAnnotated) this else copy(annotatedString = oldAnnotated)
        return PreservedTextFieldChange(
            value = preservedValue,
            textChanged = false,
            spansChanged = false,
        )
    }

    // Text changed: compute single-pass prefix/suffix diff once for both span adjustment & undo
    // delta.
    val oldLen = oldText.length
    val newLen = newText.length
    val minLen = minOf(oldLen, newLen)
    var prefixLen = 0
    while (prefixLen < minLen && oldText[prefixLen] == newText[prefixLen]) {
        prefixLen++
    }

    val maxSuffix = minLen - prefixLen
    var suffixLen = 0
    while (
        suffixLen < maxSuffix && oldText[oldLen - 1 - suffixLen] == newText[newLen - 1 - suffixLen]
    ) {
        suffixLen++
    }

    val oldEditStart = prefixLen
    val oldEditEnd = oldLen - suffixLen
    val newEditEnd = newLen - suffixLen

    val oldStyles = oldAnnotated.spanStyles
    val hasUrls = oldAnnotated.hasStringAnnotations("URL", 0, oldLen)
    if (oldStyles.isEmpty() && !hasUrls) {
        return PreservedTextFieldChange(
            value = this,
            textChanged = true,
            spansChanged = false,
            oldEditStart = oldEditStart,
            oldEditEnd = oldEditEnd,
            newEditEnd = newEditEnd,
        )
    }

    val delta = newLen - oldLen
    val newStyles = ArrayList<AnnotatedString.Range<SpanStyle>>(oldStyles.size)
    for (i in oldStyles.indices) {
        val range = oldStyles[i]
        val packed =
            adjustRangePacked(
                range.start,
                range.end,
                oldEditStart,
                oldEditEnd,
                newEditEnd,
                delta,
                newLen,
            )
        if (packed != INVALID_RANGE) {
            val adjStart = unpackStart(packed)
            val adjEnd = unpackEnd(packed)
            if (adjStart == range.start && adjEnd == range.end) {
                newStyles.add(range)
            } else {
                newStyles.add(AnnotatedString.Range(range.item, adjStart, adjEnd))
            }
        }
    }

    val newUrls =
        if (hasUrls) {
            val oldUrls = oldAnnotated.getStringAnnotations("URL", 0, oldLen)
            ArrayList<AnnotatedString.Range<String>>(oldUrls.size).apply {
                for (i in oldUrls.indices) {
                    val range = oldUrls[i]
                    val packed =
                        adjustRangePacked(
                            range.start,
                            range.end,
                            oldEditStart,
                            oldEditEnd,
                            newEditEnd,
                            delta,
                            newLen,
                        )
                    if (packed != INVALID_RANGE) {
                        val adjStart = unpackStart(packed)
                        val adjEnd = unpackEnd(packed)
                        if (adjStart == range.start && adjEnd == range.end) {
                            add(range)
                        } else {
                            add(AnnotatedString.Range(range.item, adjStart, adjEnd))
                        }
                    }
                }
            }
        } else {
            emptyList()
        }

    val updatedAnnotatedString = buildAnnotatedString(newText, newStyles.normalize(), newUrls)
    return PreservedTextFieldChange(
        value = copy(annotatedString = updatedAnnotatedString),
        textChanged = true,
        spansChanged = true,
        oldEditStart = oldEditStart,
        oldEditEnd = oldEditEnd,
        newEditEnd = newEditEnd,
    )
}

private const val INVALID_RANGE = -1L

private fun packRange(start: Int, end: Int): Long =
    (start.toLong() shl 32) or (end.toLong() and 0xFFFF_FFFFL)

private fun unpackStart(packed: Long): Int = (packed ushr 32).toInt()

private fun unpackEnd(packed: Long): Int = packed.toInt()

private fun adjustRangePacked(
    start: Int,
    end: Int,
    oldEditStart: Int,
    oldEditEnd: Int,
    newEditEnd: Int,
    delta: Int,
    maxLength: Int,
): Long {
    val newStart: Int
    val newEnd: Int

    when {
        // Span is entirely before the edit
        end <= oldEditStart -> {
            newStart = start
            newEnd = end
        }
        // Span is entirely after the edit
        start >= oldEditEnd -> {
            newStart = start + delta
            newEnd = end + delta
        }
        // Edit is entirely within the span
        start < oldEditStart && end > oldEditEnd -> {
            newStart = start
            newEnd = end + delta
        }
        // Span is entirely within the replaced/deleted edit
        start >= oldEditStart && end <= oldEditEnd -> {
            return INVALID_RANGE
        }
        // Edit overlaps the end of the span
        start < oldEditStart -> {
            newStart = start
            newEnd = oldEditStart
        }
        // Edit overlaps the start of the span
        else -> {
            newStart = newEditEnd
            newEnd = end + delta
        }
    }

    val clampedStart = newStart.coerceIn(0, maxLength)
    val clampedEnd = newEnd.coerceIn(0, maxLength)
    return if (clampedStart < clampedEnd) packRange(clampedStart, clampedEnd) else INVALID_RANGE
}
