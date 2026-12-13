package com.philkes.notallyx.core.ui.platform

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
actual fun PlatformVerticalScrollContainer(
    scrollState: ScrollState,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier) {
        content()
        if (scrollState.maxValue > 0) {
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(scrollState),
                modifier =
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
actual fun PlatformVerticalScrollContainer(
    listState: LazyListState,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier) {
        content()
        if (listState.canScrollForward || listState.canScrollBackward) {
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                modifier =
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
actual fun PlatformVerticalScrollContainer(
    gridState: LazyGridState,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier) {
        content()
        if (gridState.canScrollForward || gridState.canScrollBackward) {
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(gridState),
                modifier =
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
actual fun PlatformVerticalScrollContainer(
    staggeredGridState: LazyStaggeredGridState,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val adapter = remember(staggeredGridState) { StaggeredGridScrollbarAdapter(staggeredGridState) }
    Box(modifier = modifier) {
        content()
        if (staggeredGridState.canScrollForward || staggeredGridState.canScrollBackward) {
            VerticalScrollbar(
                adapter = adapter,
                modifier =
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
actual fun PlatformHorizontalScrollContainer(
    scrollState: ScrollState,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier) {
        content()
        if (scrollState.maxValue > 0) {
            HorizontalScrollbar(
                adapter = rememberScrollbarAdapter(scrollState),
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
            )
        }
    }
}

private class StaggeredGridScrollbarAdapter(private val state: LazyStaggeredGridState) :
    ScrollbarAdapter {

    private val averageItemHeight: Double
        get() {
            val visible = state.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return 160.0
            val laneCount = (visible.maxOfOrNull { it.lane } ?: 0) + 1
            val totalHeight = visible.sumOf { it.size.height.toDouble() }
            return (totalHeight / visible.size) / laneCount.coerceAtLeast(1)
        }

    override val scrollOffset: Double
        get() {
            val firstIndex = state.firstVisibleItemIndex
            val firstOffset = state.firstVisibleItemScrollOffset
            return (firstIndex * averageItemHeight + firstOffset).coerceAtLeast(0.0)
        }

    override val contentSize: Double
        get() {
            val totalItems = state.layoutInfo.totalItemsCount
            if (totalItems == 0) return viewportSize
            val estimated =
                totalItems * averageItemHeight +
                    state.layoutInfo.beforeContentPadding +
                    state.layoutInfo.afterContentPadding
            return estimated.coerceAtLeast(viewportSize)
        }

    override val viewportSize: Double
        get() = state.layoutInfo.viewportSize.height.toDouble().coerceAtLeast(1.0)

    override suspend fun scrollTo(scrollOffset: Double) {
        val maxOffset = (contentSize - viewportSize).coerceAtLeast(0.0)
        val clamped = scrollOffset.coerceIn(0.0, maxOffset)
        val avg = averageItemHeight.coerceAtLeast(1.0)
        val totalItems = state.layoutInfo.totalItemsCount
        if (totalItems <= 0) return
        val targetIndex = (clamped / avg).toInt().coerceIn(0, totalItems - 1)
        val remainder = (clamped - targetIndex * avg).roundToInt().coerceAtLeast(0)
        state.scrollToItem(index = targetIndex, scrollOffset = remainder)
    }
}
