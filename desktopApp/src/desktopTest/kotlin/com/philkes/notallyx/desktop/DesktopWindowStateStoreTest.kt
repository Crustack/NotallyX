package com.philkes.notallyx.desktop

import com.philkes.notallyx.core.platform.DesktopPathProvider
import java.awt.Rectangle
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test

class DesktopWindowStateStoreTest {

    private lateinit var tempDir: File
    private lateinit var pathProvider: DesktopPathProvider

    @Before
    fun setUp() {
        tempDir =
            File(System.getProperty("java.io.tmpdir"), "notallyx-window-state-${System.nanoTime()}")
                .apply { mkdirs() }
        pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun defaultsAndClamping_enforceMinSizeAndSplitBounds() {
        val store =
            DesktopWindowStateStore(
                pathProvider = pathProvider,
                screenBoundsProvider = { listOf(Rectangle(0, 0, 1920, 1080)) },
            )
        assertThat(store.state.value.widthDp).isEqualTo(DesktopWindowState.DEFAULT_WIDTH_DP)
        assertThat(store.state.value.heightDp).isEqualTo(DesktopWindowState.DEFAULT_HEIGHT_DP)
        assertThat(store.state.value.splitRatio).isEqualTo(DesktopWindowState.DEFAULT_SPLIT_RATIO)

        store.update { it.copy(widthDp = 100f, heightDp = 50f, splitRatio = 0.95f) }
        assertThat(store.state.value.widthDp).isEqualTo(DesktopWindowState.MIN_WIDTH_DP)
        assertThat(store.state.value.heightDp).isEqualTo(DesktopWindowState.MIN_HEIGHT_DP)
        assertThat(store.state.value.splitRatio).isEqualTo(DesktopWindowState.MAX_SPLIT_RATIO)

        store.update { it.copy(splitRatio = 0.05f) }
        assertThat(store.state.value.splitRatio).isEqualTo(DesktopWindowState.MIN_SPLIT_RATIO)
    }

    @Test
    fun offScreenPosition_resetsToCenteredNull() {
        val store =
            DesktopWindowStateStore(
                pathProvider = pathProvider,
                screenBoundsProvider = { listOf(Rectangle(0, 0, 1920, 1080)) },
                initialState =
                    DesktopWindowState(
                        widthDp = 1160f,
                        heightDp = 760f,
                        positionX = 3500f,
                        positionY = 200f,
                    ),
            )
        assertThat(store.state.value.positionX).isNull()
        assertThat(store.state.value.positionY).isNull()
    }

    @Test
    fun validPositionAndSidebarState_persistAcrossReload() {
        val screens = listOf(Rectangle(0, 0, 1920, 1080))
        val first =
            DesktopWindowStateStore(
                pathProvider = pathProvider,
                screenBoundsProvider = { screens },
            )
        first.updateAndFlush {
            it.copy(
                widthDp = 1280f,
                heightDp = 820f,
                positionX = 120f,
                positionY = 80f,
                isSidebarCollapsed = true,
                splitRatio = 0.50f,
            )
        }

        val reloaded =
            DesktopWindowStateStore(
                pathProvider = pathProvider,
                screenBoundsProvider = { screens },
            )
        assertThat(reloaded.state.value.widthDp).isEqualTo(1280f)
        assertThat(reloaded.state.value.heightDp).isEqualTo(820f)
        assertThat(reloaded.state.value.positionX).isEqualTo(120f)
        assertThat(reloaded.state.value.positionY).isEqualTo(80f)
        assertThat(reloaded.state.value.isSidebarCollapsed).isTrue()
        assertThat(reloaded.state.value.splitRatio).isEqualTo(0.50f)
    }
}
