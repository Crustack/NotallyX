package com.philkes.notallyx.desktop

import com.philkes.notallyx.core.platform.PathProvider
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DesktopWindowState(
    val widthDp: Float = DEFAULT_WIDTH_DP,
    val heightDp: Float = DEFAULT_HEIGHT_DP,
    val positionX: Float? = null,
    val positionY: Float? = null,
    val isMaximized: Boolean = false,
    val isSidebarCollapsed: Boolean = false,
    val splitRatio: Float = DEFAULT_SPLIT_RATIO,
) {
    companion object {
        const val DEFAULT_WIDTH_DP = 1160f
        const val DEFAULT_HEIGHT_DP = 760f
        const val MIN_WIDTH_DP = 400f
        const val MIN_HEIGHT_DP = 300f
        const val DEFAULT_SPLIT_RATIO = 0.42f
        const val MIN_SPLIT_RATIO = 0.28f
        const val MAX_SPLIT_RATIO = 0.62f
        const val MIN_VISIBLE_INTERSECTION_PX = 100
    }
}

class DesktopWindowStateStore(
    private val pathProvider: PathProvider,
    private val screenBoundsProvider: () -> List<Rectangle> = ::activeScreenBounds,
    initialState: DesktopWindowState? = null,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        isLenient = true
    }

    private val stateFile: File
        get() = File(pathProvider.getPreferencesDirectory(), FILE_NAME)

    private val _state = MutableStateFlow(sanitize(initialState ?: loadFromDisk()))
    val state: StateFlow<DesktopWindowState> = _state.asStateFlow()

    fun update(transform: (DesktopWindowState) -> DesktopWindowState) {
        _state.value = sanitize(transform(_state.value))
    }

    fun updateAndFlush(transform: (DesktopWindowState) -> DesktopWindowState) {
        update(transform)
        flush()
    }

    fun flush() {
        runCatching {
            stateFile.parentFile?.mkdirs()
            stateFile.writeText(json.encodeToString(_state.value))
        }
    }

    private fun loadFromDisk(): DesktopWindowState {
        return runCatching {
                if (stateFile.exists()) {
                    json.decodeFromString<DesktopWindowState>(stateFile.readText())
                } else {
                    DesktopWindowState()
                }
            }
            .getOrDefault(DesktopWindowState())
    }

    internal fun sanitize(raw: DesktopWindowState): DesktopWindowState {
        val width =
            if (raw.widthDp.isFinite()) {
                raw.widthDp.coerceAtLeast(DesktopWindowState.MIN_WIDTH_DP)
            } else {
                DesktopWindowState.DEFAULT_WIDTH_DP
            }
        val height =
            if (raw.heightDp.isFinite()) {
                raw.heightDp.coerceAtLeast(DesktopWindowState.MIN_HEIGHT_DP)
            } else {
                DesktopWindowState.DEFAULT_HEIGHT_DP
            }
        val splitRatio =
            if (raw.splitRatio.isFinite()) {
                raw.splitRatio.coerceIn(
                    DesktopWindowState.MIN_SPLIT_RATIO,
                    DesktopWindowState.MAX_SPLIT_RATIO,
                )
            } else {
                DesktopWindowState.DEFAULT_SPLIT_RATIO
            }

        val hasFinitePosition =
            raw.positionX != null &&
                raw.positionY != null &&
                raw.positionX.isFinite() &&
                raw.positionY.isFinite()
        val positionValid =
            if (!hasFinitePosition) {
                false
            } else {
                val screens = screenBoundsProvider()
                if (screens.isEmpty()) {
                    true
                } else {
                    val windowRect =
                        Rectangle(
                            raw.positionX!!.toInt(),
                            raw.positionY!!.toInt(),
                            width.toInt(),
                            height.toInt(),
                        )
                    screens.any { screen ->
                        val intersection = screen.intersection(windowRect)
                        !intersection.isEmpty &&
                            intersection.width >= DesktopWindowState.MIN_VISIBLE_INTERSECTION_PX &&
                            intersection.height >= DesktopWindowState.MIN_VISIBLE_INTERSECTION_PX
                    }
                }
            }

        return raw.copy(
            widthDp = width,
            heightDp = height,
            positionX = if (positionValid) raw.positionX else null,
            positionY = if (positionValid) raw.positionY else null,
            splitRatio = splitRatio,
        )
    }

    companion object {
        const val FILE_NAME = "desktop_window_state.json"

        fun activeScreenBounds(): List<Rectangle> {
            return runCatching {
                    if (GraphicsEnvironment.isHeadless()) {
                        emptyList()
                    } else {
                        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map {
                            it.defaultConfiguration.bounds
                        }
                    }
                }
                .getOrDefault(emptyList())
        }
    }
}
