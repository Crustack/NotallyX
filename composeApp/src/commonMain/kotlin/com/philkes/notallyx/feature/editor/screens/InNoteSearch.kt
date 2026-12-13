package com.philkes.notallyx.feature.editor.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.philkes.notallyx.core.common.extensions.findAllOccurrences
import com.philkes.notallyx.data.model.ListItem

internal class SearchHighlightVisualTransformation(
    private val query: String,
    private val selectedIndex: Int,
    private val highlightColor: Color = Color(0xFFFFF59D),
    private val selectedHighlightColor: Color = Color(0xFFFFC107),
    private val highlightTextColor: Color = Color.Unspecified,
    private val selectedTextColor: Color = Color.Unspecified,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (query.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val rawText = text.text
        val occurrences = rawText.findAllOccurrences(query)
        if (occurrences.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val builder = AnnotatedString.Builder(text)
        occurrences.forEachIndexed { index, (start, end) ->
            val isSelected = index == selectedIndex
            val bgColor = if (isSelected) selectedHighlightColor else highlightColor
            val fgColor = if (isSelected) selectedTextColor else highlightTextColor
            builder.addStyle(
                style = SpanStyle(background = bgColor, color = fgColor),
                start = start,
                end = end,
            )
        }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
internal fun rememberSearchHighlightColors(): SearchHighlightColors {
    val scheme = MaterialTheme.colorScheme
    return SearchHighlightColors(
        highlightBg = scheme.tertiaryContainer,
        highlightFg = scheme.onTertiaryContainer,
        selectedBg = scheme.primary,
        selectedFg = scheme.onPrimary,
    )
}

internal data class SearchHighlightColors(
    val highlightBg: Color,
    val highlightFg: Color,
    val selectedBg: Color,
    val selectedFg: Color,
)

@Composable
internal fun createSearchHighlightListItemTransformation(
    noteState: EditNoteState,
    index: Int,
    searchState: SearchState,
    item: ListItem,
    isCheckedSection: Boolean = false,
): SearchHighlightVisualTransformation {
    val titleCount = noteState.title.findAllOccurrences(searchState.query).size
    val priorCount =
        titleCount +
            if (!isCheckedSection) {
                noteState.items.take(index).sumOf {
                    it.body.findAllOccurrences(searchState.query).size
                }
            } else {
                noteState.items.sumOf { it.body.findAllOccurrences(searchState.query).size } +
                    noteState.checkedItems.take(index).sumOf {
                        it.body.findAllOccurrences(searchState.query).size
                    }
            }
    val countInThisItem = item.body.findAllOccurrences(searchState.query).size
    val selectedInThisItem =
        if (
            searchState.resultPos >= priorCount &&
                searchState.resultPos < priorCount + countInThisItem
        ) {
            searchState.resultPos - priorCount
        } else {
            -1
        }
    val colors = rememberSearchHighlightColors()
    return SearchHighlightVisualTransformation(
        query = searchState.query,
        selectedIndex = selectedInThisItem,
        highlightColor = colors.highlightBg,
        selectedHighlightColor = colors.selectedBg,
        highlightTextColor = colors.highlightFg,
        selectedTextColor = colors.selectedFg,
    )
}
