package com.philkes.notallyx.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.window.core.layout.WindowSizeClass
import com.philkes.notallyx.core.ui.platform.PlatformLayoutConfig
import com.philkes.notallyx.core.ui.platform.resizeHorizontalHoverIcon
import com.philkes.notallyx.core.ui.views.TestTags

val LocalBackButtonVisibility = compositionLocalOf { true }

/**
 * A [Scene] that displays a list and a detail [NavEntry] side-by-side in an adaptive split (default
 * 42% list, 58% detail) on wide screens (screenWidthDp >= 600). On Desktop, supports interactive
 * divider resizing and subtle crossfade transitions.
 */
data class ListDetailScene<T : Any>(
    override val key: Any,
    override val previousEntries: List<NavEntry<T>>,
    val listEntry: NavEntry<T>,
    val detailEntry: NavEntry<T>,
    val splitRatio: Float = DEFAULT_SPLIT_RATIO,
    val onSplitRatioChange: ((Float) -> Unit)? = null,
) : Scene<T> {
    override val entries: List<NavEntry<T>> = listOf(listEntry, detailEntry)

    override val content: @Composable (() -> Unit) = {
        val clampedRatio = splitRatio.coerceIn(MIN_SPLIT_RATIO, MAX_SPLIT_RATIO)
        val currentRatio by rememberUpdatedState(clampedRatio)
        val currentCallback by rememberUpdatedState(onSplitRatioChange)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val totalWidthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)
            Row(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.weight(clampedRatio).fillMaxHeight()) {
                    listEntry.Content()
                }
                if (currentCallback != null) {
                    Box(
                        modifier =
                            Modifier.fillMaxHeight()
                                .width(6.dp)
                                .testTag(TestTags.SPLIT_PANE_DIVIDER)
                                .resizeHorizontalHoverIcon()
                                .draggable(
                                    orientation = Orientation.Horizontal,
                                    state =
                                        rememberDraggableState { deltaPx ->
                                            val next =
                                                (currentRatio + deltaPx / totalWidthPx).coerceIn(
                                                    MIN_SPLIT_RATIO,
                                                    MAX_SPLIT_RATIO,
                                                )
                                            currentCallback?.invoke(next)
                                        },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        VerticalDivider(
                            color = DividerDefaults.color.copy(alpha = 0.5f),
                            thickness = 1.dp,
                        )
                    }
                } else {
                    VerticalDivider(
                        color = DividerDefaults.color.copy(alpha = 0.5f),
                        thickness = 1.dp,
                    )
                }
                CompositionLocalProvider(LocalBackButtonVisibility provides false) {
                    Column(modifier = Modifier.weight(1f - clampedRatio).fillMaxHeight()) {
                        AnimatedContent(
                            targetState = detailEntry,
                            contentKey = { entry -> entry.contentKey },
                            transitionSpec = {
                                if (PlatformLayoutConfig.useSubtleTransitions) {
                                    fadeIn(animationSpec = tween(120)) togetherWith
                                        fadeOut(animationSpec = tween(120))
                                } else {
                                    slideInHorizontally(initialOffsetX = { it }) togetherWith
                                        slideOutHorizontally(targetOffsetX = { -it })
                                }
                            },
                        ) { entry ->
                            entry.Content()
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val DEFAULT_SPLIT_RATIO = 0.42f
        const val MIN_SPLIT_RATIO = 0.28f
        const val MAX_SPLIT_RATIO = 0.62f

        fun listPane(isTopLevel: Boolean = true) = metadata {
            put(ListKey, true)
            if (isTopLevel) put(TopLevelKey, true)
        }

        fun detailPane() = metadata { put(DetailKey, true) }

        fun topLevel() = metadata { put(TopLevelKey, true) }
    }

    object ListKey : NavMetadataKey<Boolean>

    object DetailKey : NavMetadataKey<Boolean>

    object TopLevelKey : NavMetadataKey<Boolean>
}

@Composable
fun <T : Any> rememberListDetailSceneStrategy(
    splitRatio: Float = ListDetailScene.DEFAULT_SPLIT_RATIO,
    onSplitRatioChange: ((Float) -> Unit)? = null,
): ListDetailSceneStrategy<T> {
    val windowAdaptiveInfo = currentWindowAdaptiveInfoV2()
    val isExpanded =
        remember(windowAdaptiveInfo) {
            windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
                WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND
            )
        }

    return remember(isExpanded, splitRatio, onSplitRatioChange) {
        ListDetailSceneStrategy(
            isExpanded = isExpanded,
            splitRatio = splitRatio,
            onSplitRatioChange = onSplitRatioChange,
        )
    }
}

class ListDetailSceneStrategy<T : Any>(
    val isExpanded: Boolean,
    val splitRatio: Float = ListDetailScene.DEFAULT_SPLIT_RATIO,
    val onSplitRatioChange: ((Float) -> Unit)? = null,
) : SceneStrategy<T> {

    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        if (!isExpanded) {
            return null
        }

        val detailEntry =
            entries.lastOrNull()?.takeIf { it.metadata.contains(ListDetailScene.DetailKey) }
                ?: return null
        val listEntry =
            entries.findLast { it.metadata.contains(ListDetailScene.ListKey) } ?: return null

        val sceneKey = listEntry.contentKey

        return ListDetailScene(
            key = sceneKey,
            previousEntries = entries.dropLast(1),
            listEntry = listEntry,
            detailEntry = detailEntry,
            splitRatio = splitRatio,
            onSplitRatioChange = onSplitRatioChange,
        )
    }
}
