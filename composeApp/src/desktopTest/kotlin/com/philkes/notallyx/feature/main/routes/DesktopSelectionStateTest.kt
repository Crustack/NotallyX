package com.philkes.notallyx.feature.main.routes

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class DesktopSelectionStateTest {

    private val ordered = listOf(10L, 20L, 30L, 40L, 50L)

    @Test
    fun toggle_addsRemovesAndClearsAnchorWhenEmpty() {
        val s1 = DesktopSelectionState().toggle(20L)
        assertThat(s1.selectedIds).containsExactly(20L)
        assertThat(s1.anchorId).isEqualTo(20L)

        val s2 = s1.toggle(40L)
        assertThat(s2.selectedIds).containsExactlyInAnyOrder(20L, 40L)
        assertThat(s2.anchorId).isEqualTo(40L)

        val s3 = s2.toggle(20L).toggle(40L)
        assertThat(s3.selectedIds).isEmpty()
        assertThat(s3.anchorId).isNull()
    }

    @Test
    fun selectRange_supportsForwardBackwardAndEmptyAnchor() {
        val forward = DesktopSelectionState().toggle(20L).selectRange(40L, ordered)
        assertThat(forward.selectedIds).containsExactlyInAnyOrder(20L, 30L, 40L)
        assertThat(forward.anchorId).isEqualTo(20L)

        val backward = DesktopSelectionState().toggle(40L).selectRange(10L, ordered)
        assertThat(backward.selectedIds).containsExactlyInAnyOrder(10L, 20L, 30L, 40L)

        val noAnchor = DesktopSelectionState().selectRange(30L, ordered)
        assertThat(noAnchor.selectedIds).containsExactly(30L)
        assertThat(noAnchor.anchorId).isEqualTo(30L)
    }

    @Test
    fun selectAll_clear_andPruneWorkConsistently() {
        val all = DesktopSelectionState().selectAll(ordered)
        assertThat(all.selectedIds).containsExactlyInAnyOrderElementsOf(ordered)

        val pruned = all.prune(setOf(10L, 30L))
        assertThat(pruned.selectedIds).containsExactlyInAnyOrder(10L, 30L)
        assertThat(pruned.anchorId).isEqualTo(10L)

        val cleared = pruned.clear()
        assertThat(cleared.isActive).isFalse()
        assertThat(cleared.anchorId).isNull()
    }
}
