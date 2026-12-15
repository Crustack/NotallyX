package com.philkes.notallyx.core.ui.extensions

import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.philkes.notallyx.data.model.SpanRepresentation

private fun String.getUrl(start: Int, end: Int): String {
    val sub = if (end <= length) substring(start, end) else substring(start, length)
    return when {
        sub.startsWith("http://") || sub.startsWith("https://") -> sub
        sub.contains("@") && !sub.contains("/") -> "mailto:$sub"
        sub.all { it.isDigit() || it == '+' || it == '-' || it == ' ' } && sub.length >= 7 ->
            "tel:$sub"
        else -> if (sub.contains(".")) "http://$sub" else sub
    }
}

fun AnnotatedString.Builder.setSpan(style: SpanStyle, start: Int, end: Int) {
    val s = start.coerceIn(0, length)
    val e = end.coerceIn(0, length)
    if (s < e) {
        addStyle(style, s, e)
    }
}

fun AnnotatedString.Builder.setSpan(tag: String, annotation: String, start: Int, end: Int) {
    val s = start.coerceIn(0, length)
    val e = end.coerceIn(0, length)
    if (s < e) {
        addStringAnnotation(tag, annotation, s, e)
    }
}

private val BOLD_STYLE = SpanStyle(fontWeight = FontWeight.Bold)
private val ITALIC_STYLE = SpanStyle(fontStyle = FontStyle.Italic)
private val STRIKETHROUGH_STYLE = SpanStyle(textDecoration = TextDecoration.LineThrough)
private val MONOSPACE_STYLE = SpanStyle(fontFamily = FontFamily.Monospace)
private val LINK_STYLE =
    SpanStyle(color = ComposeColor.Blue, textDecoration = TextDecoration.Underline)

fun String.applySpans(representations: List<SpanRepresentation>): AnnotatedString {
    if (representations.isEmpty()) return AnnotatedString(this)
    val textLength = length
    var hasLink = false
    for (i in representations.indices) {
        if (representations[i].link) {
            hasLink = true
            break
        }
    }
    if (!hasLink) {
        val styles = ArrayList<AnnotatedString.Range<SpanStyle>>(representations.size)
        for (i in representations.indices) {
            val span = representations[i]
            val s = span.start.coerceIn(0, textLength)
            val e = span.end.coerceIn(0, textLength)
            if (s < e) {
                if (span.bold) styles.add(AnnotatedString.Range(BOLD_STYLE, s, e))
                if (span.italic) styles.add(AnnotatedString.Range(ITALIC_STYLE, s, e))
                if (span.strikethrough) styles.add(AnnotatedString.Range(STRIKETHROUGH_STYLE, s, e))
                if (span.monospace) styles.add(AnnotatedString.Range(MONOSPACE_STYLE, s, e))
            }
        }
        return AnnotatedString(text = this, spanStyles = styles)
    }
    val builder = AnnotatedString.Builder(this)
    for (span in representations) {
        val start = span.start
        val end = span.end

        if (span.bold) {
            builder.setSpan(BOLD_STYLE, start, end)
        }
        if (span.italic) {
            builder.setSpan(ITALIC_STYLE, start, end)
        }
        if (span.strikethrough) {
            builder.setSpan(STRIKETHROUGH_STYLE, start, end)
        }
        if (span.monospace) {
            builder.setSpan(MONOSPACE_STYLE, start, end)
        }
        if (span.link) {
            val url =
                span.linkData ?: getUrl(start.coerceIn(0, textLength), end.coerceIn(0, textLength))
            builder.setSpan("URL", url, start, end)
            builder.setSpan(LINK_STYLE, start, end)
        }
    }
    return builder.toAnnotatedString()
}

fun String.toAnnotatedString(spans: List<SpanRepresentation>): AnnotatedString = applySpans(spans)

fun AnnotatedString.toSpanRepresentations(): ArrayList<SpanRepresentation> {
    val representations = mutableListOf<SpanRepresentation>()
    spanStyles.forEach { range ->
        val start = range.start.coerceIn(0, text.length)
        val end = range.end.coerceIn(0, text.length)
        if (start < end) {
            val style = range.item
            val isBold =
                style.fontWeight == FontWeight.Bold ||
                    (style.fontWeight != null && style.fontWeight!!.weight >= 700)
            val isItalic = style.fontStyle == FontStyle.Italic
            val isMonospace = style.fontFamily == FontFamily.Monospace
            val isStrikethrough = style.textDecoration?.contains(TextDecoration.LineThrough) == true

            if (isBold || isItalic || isMonospace || isStrikethrough) {
                representations.add(
                    SpanRepresentation(
                        start = start,
                        end = end,
                        bold = isBold,
                        italic = isItalic,
                        monospace = isMonospace,
                        strikethrough = isStrikethrough,
                    )
                )
            }
        }
    }
    getStringAnnotations("URL", 0, text.length).forEach { range ->
        val start = range.start.coerceIn(0, text.length)
        val end = range.end.coerceIn(0, text.length)
        if (start < end) {
            representations.add(
                SpanRepresentation(
                    start = start,
                    end = end,
                    link = true,
                    linkData = range.item,
                )
            )
        }
    }
    return representations.mergeEqualRanges().apply {
        sortWith(compareBy({ it.start }, { it.end }))
    }
}

fun List<SpanRepresentation>.mergeEqualRanges(): ArrayList<SpanRepresentation> {
    val map = LinkedHashMap<Pair<Int, Int>, SpanRepresentation>()
    for (rep in this) {
        val key = Pair(rep.start, rep.end)
        val existing = map[key]
        if (existing == null) {
            map[key] = rep.copy()
        } else {
            if (rep.bold) existing.bold = true
            if (rep.italic) existing.italic = true
            if (rep.monospace) existing.monospace = true
            if (rep.strikethrough) existing.strikethrough = true
            if (rep.link) {
                existing.link = true
                existing.linkData = rep.linkData ?: existing.linkData
            }
        }
    }
    return ArrayList(map.values)
}

fun AnnotatedString.isFormatCovered(
    start: Int,
    end: Int,
    predicate: (SpanStyle) -> Boolean,
): Boolean {
    if (start >= end) return false
    var matching: MutableList<AnnotatedString.Range<SpanStyle>>? = null
    for (range in spanStyles) {
        if (range.start < end && range.end > start && predicate(range.item)) {
            if (range.start <= start && range.end >= end) {
                return true
            }
            if (matching == null) matching = ArrayList()
            matching.add(range)
        }
    }
    val intervals = matching ?: return false
    intervals.sortBy { it.start }
    var coveredUntil = start
    for (range in intervals) {
        if (range.start > coveredUntil) return false
        if (range.end > coveredUntil) {
            coveredUntil = range.end
            if (coveredUntil >= end) return true
        }
    }
    return coveredUntil >= end
}

fun List<AnnotatedString.Range<SpanStyle>>.removeStyleRange(
    selStart: Int,
    selEnd: Int,
    transform: (SpanStyle) -> SpanStyle?,
): List<AnnotatedString.Range<SpanStyle>> {
    val result = mutableListOf<AnnotatedString.Range<SpanStyle>>()
    for (range in this) {
        val rStart = range.start
        val rEnd = range.end
        val style = range.item

        when {
            selEnd <= rStart || selStart >= rEnd -> {
                result.add(range)
            }
            selStart <= rStart && selEnd >= rEnd -> {
                val modified = transform(style)
                if (modified != null) {
                    result.add(AnnotatedString.Range(modified, rStart, rEnd))
                }
            }
            selStart > rStart && selEnd < rEnd -> {
                result.add(AnnotatedString.Range(style, rStart, selStart))
                val modified = transform(style)
                if (modified != null) {
                    result.add(AnnotatedString.Range(modified, selStart, selEnd))
                }
                result.add(AnnotatedString.Range(style, selEnd, rEnd))
            }
            selStart <= rStart && selEnd < rEnd -> {
                val modified = transform(style)
                if (modified != null) {
                    result.add(AnnotatedString.Range(modified, rStart, selEnd))
                }
                result.add(AnnotatedString.Range(style, selEnd, rEnd))
            }
            else -> {
                result.add(AnnotatedString.Range(style, rStart, selStart))
                val modified = transform(style)
                if (modified != null) {
                    result.add(AnnotatedString.Range(modified, selStart, rEnd))
                }
            }
        }
    }
    return result
}

fun List<AnnotatedString.Range<String>>.removeAnnotationRange(
    selStart: Int,
    selEnd: Int,
): List<AnnotatedString.Range<String>> {
    val result = mutableListOf<AnnotatedString.Range<String>>()
    for (range in this) {
        val rStart = range.start
        val rEnd = range.end
        val item = range.item

        when {
            selEnd <= rStart || selStart >= rEnd -> result.add(range)
            selStart <= rStart && selEnd >= rEnd -> {}
            selStart > rStart && selEnd < rEnd -> {
                result.add(AnnotatedString.Range(item, rStart, selStart))
                result.add(AnnotatedString.Range(item, selEnd, rEnd))
            }
            selStart <= rStart && selEnd < rEnd -> {
                result.add(AnnotatedString.Range(item, selEnd, rEnd))
            }
            else -> {
                result.add(AnnotatedString.Range(item, rStart, selStart))
            }
        }
    }
    return result
}

fun List<AnnotatedString.Range<SpanStyle>>.normalize(): List<AnnotatedString.Range<SpanStyle>> {
    if (size <= 1) return this
    // Fast-path: already non-empty, sorted by start, and no two equal-style ranges overlap or
    // touch.
    var alreadyNormalized = true
    var prevStart = Int.MIN_VALUE
    var maxEnd = Int.MIN_VALUE
    for (i in indices) {
        val r = this[i]
        if (r.start >= r.end || r.start < prevStart) {
            alreadyNormalized = false
            break
        }
        if (r.start <= maxEnd) {
            for (j in i - 1 downTo 0) {
                val prev = this[j]
                if (prev.end >= r.start && prev.item == r.item) {
                    alreadyNormalized = false
                    break
                }
            }
            if (!alreadyNormalized) break
        }
        prevStart = r.start
        if (r.end > maxEnd) maxEnd = r.end
    }
    if (alreadyNormalized) return this

    val grouped = this.filter { it.start < it.end }.groupBy { it.item }
    val result = ArrayList<AnnotatedString.Range<SpanStyle>>(size)
    for ((style, ranges) in grouped) {
        val sorted = ranges.sortedBy { it.start }
        var current: AnnotatedString.Range<SpanStyle>? = null
        for (range in sorted) {
            if (current == null) {
                current = range
            } else if (current.end >= range.start) {
                current = AnnotatedString.Range(style, current.start, maxOf(current.end, range.end))
            } else {
                result.add(current)
                current = range
            }
        }
        if (current != null) {
            result.add(current)
        }
    }
    result.sortBy { it.start }
    return result
}

fun SpanStyle.withoutBold(): SpanStyle? {
    val weight = fontWeight
    if (weight == null || weight.weight < 700) return this
    val newStyle = copy(fontWeight = null)
    return if (newStyle.hasAnyStyle()) newStyle else null
}

fun SpanStyle.withoutItalic(): SpanStyle? {
    if (fontStyle == null) return this
    val newStyle = copy(fontStyle = null)
    return if (newStyle.hasAnyStyle()) newStyle else null
}

fun SpanStyle.withoutMonospace(): SpanStyle? {
    if (fontFamily == null) return this
    val newStyle = copy(fontFamily = null)
    return if (newStyle.hasAnyStyle()) newStyle else null
}

fun SpanStyle.withoutStrikethrough(): SpanStyle? {
    val decoration = textDecoration ?: return this
    if (!decoration.contains(TextDecoration.LineThrough)) return this
    val hasUnderline = decoration.contains(TextDecoration.Underline)
    val newDecoration = if (hasUnderline) TextDecoration.Underline else null
    val newStyle = copy(textDecoration = newDecoration)
    return if (newStyle.hasAnyStyle()) newStyle else null
}

private fun SpanStyle.hasAnyStyle(): Boolean {
    return fontWeight != null ||
        fontStyle != null ||
        textDecoration != null ||
        fontFamily != null ||
        color != ComposeColor.Unspecified ||
        background != ComposeColor.Unspecified ||
        fontSize != androidx.compose.ui.unit.TextUnit.Unspecified ||
        letterSpacing != androidx.compose.ui.unit.TextUnit.Unspecified ||
        shadow != null
}

fun buildAnnotatedString(
    text: String,
    spanStyles: List<AnnotatedString.Range<SpanStyle>>,
    urlAnnotations: List<AnnotatedString.Range<String>> = emptyList(),
): AnnotatedString {
    val textLen = text.length
    if (urlAnnotations.isEmpty()) {
        if (spanStyles.isEmpty()) return AnnotatedString(text)
        var allValid = true
        for (i in spanStyles.indices) {
            val r = spanStyles[i]
            if (r.start < 0 || r.end > textLen || r.start >= r.end) {
                allValid = false
                break
            }
        }
        if (allValid) {
            return AnnotatedString(text = text, spanStyles = spanStyles)
        }
        val clamped = ArrayList<AnnotatedString.Range<SpanStyle>>(spanStyles.size)
        for (i in spanStyles.indices) {
            val r = spanStyles[i]
            val s = r.start.coerceIn(0, textLen)
            val e = r.end.coerceIn(0, textLen)
            if (s < e) {
                clamped.add(AnnotatedString.Range(r.item, s, e))
            }
        }
        return AnnotatedString(text = text, spanStyles = clamped)
    }
    val builder = AnnotatedString.Builder(text)
    for (range in spanStyles) {
        val s = range.start.coerceIn(0, textLen)
        val e = range.end.coerceIn(0, textLen)
        if (s < e) {
            builder.addStyle(range.item, s, e)
        }
    }
    for (range in urlAnnotations) {
        val s = range.start.coerceIn(0, textLen)
        val e = range.end.coerceIn(0, textLen)
        if (s < e) {
            builder.addStringAnnotation("URL", range.item, s, e)
        }
    }
    return builder.toAnnotatedString()
}

fun AnnotatedString.toHtml(): String {
    if (text.isEmpty()) return ""

    val sortedStyles = spanStyles.filter { it.start < it.end }
    val sortedUrls = getStringAnnotations("URL", 0, text.length).filter { it.start < it.end }

    val lines = text.split('\n')
    val sb = StringBuilder()
    var lineStart = 0

    for (line in lines) {
        val lineEnd = lineStart + line.length
        sb.append("<p dir=\"ltr\">")
        if (line.isEmpty()) {
            sb.append("<br>")
        } else {
            val boundaries = java.util.TreeSet<Int>()
            boundaries.add(lineStart)
            boundaries.add(lineEnd)
            for (range in sortedStyles) {
                if (range.start in lineStart..lineEnd) boundaries.add(range.start)
                if (range.end in lineStart..lineEnd) boundaries.add(range.end)
            }
            for (range in sortedUrls) {
                if (range.start in lineStart..lineEnd) boundaries.add(range.start)
                if (range.end in lineStart..lineEnd) boundaries.add(range.end)
            }

            var curr = lineStart
            for (boundary in boundaries) {
                if (boundary > curr) {
                    val segmentText = text.substring(curr, boundary)
                    val activeStyles =
                        sortedStyles.filter { it.start < boundary && it.end > curr }.map { it.item }
                    val activeUrl =
                        sortedUrls.firstOrNull { it.start < boundary && it.end > curr }?.item

                    val isBold = activeStyles.any {
                        it.fontWeight == FontWeight.Bold || (it.fontWeight?.weight ?: 0) >= 700
                    }
                    val isItalic = activeStyles.any { it.fontStyle == FontStyle.Italic }
                    val isStrike = activeStyles.any {
                        it.textDecoration?.contains(TextDecoration.LineThrough) == true
                    }
                    val isMonospace = activeStyles.any { it.fontFamily == FontFamily.Monospace }

                    var formatted = segmentText.escapeHtml()
                    if (isMonospace) formatted = "<tt>$formatted</tt>"
                    if (isStrike) formatted = "<s>$formatted</s>"
                    if (isItalic) formatted = "<i>$formatted</i>"
                    if (isBold) formatted = "<b>$formatted</b>"
                    if (activeUrl != null) formatted = "<a href=\"$activeUrl\">$formatted</a>"

                    sb.append(formatted)
                    curr = boundary
                }
            }
        }
        sb.append("</p>")
        lineStart = lineEnd + 1
    }

    return sb.toString()
}

private fun String.escapeHtml(): String {
    return buildString(length) {
        for (c in this@escapeHtml) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }
}
