package com.philkes.notallyx.feature.main.routes

/**
 * Pure immutable multi-selection state supporting desktop selection semantics: toggle
 * (`Ctrl/Cmd+Click`), contiguous range (`Shift+Click`), select all (`Ctrl/Cmd+A`), clear (`Esc`),
 * and pruning after folder mutations.
 */
data class DesktopSelectionState(
    val selectedIds: Set<Long> = emptySet(),
    val anchorId: Long? = null,
) {
    val isActive: Boolean
        get() = selectedIds.isNotEmpty()

    val count: Int
        get() = selectedIds.size

    fun toggle(id: Long): DesktopSelectionState {
        val next = if (id in selectedIds) selectedIds - id else selectedIds + id
        return DesktopSelectionState(
            selectedIds = next,
            anchorId = if (next.isEmpty()) null else id,
        )
    }

    fun selectRange(targetId: Long, orderedIds: List<Long>): DesktopSelectionState {
        val targetIndex = orderedIds.indexOf(targetId)
        if (targetIndex < 0) return toggle(targetId)
        val anchor = anchorId ?: targetId
        val anchorIndex = orderedIds.indexOf(anchor).let { if (it < 0) targetIndex else it }
        val rangeStart = minOf(anchorIndex, targetIndex)
        val rangeEnd = maxOf(anchorIndex, targetIndex)
        val slice = orderedIds.subList(rangeStart, rangeEnd + 1)
        return DesktopSelectionState(
            selectedIds = selectedIds + slice,
            anchorId = anchor,
        )
    }

    fun selectAll(orderedIds: List<Long>): DesktopSelectionState {
        if (orderedIds.isEmpty()) return clear()
        return DesktopSelectionState(
            selectedIds = orderedIds.toSet(),
            anchorId = anchorId ?: orderedIds.first(),
        )
    }

    fun clear(): DesktopSelectionState = DesktopSelectionState()

    fun prune(validIds: Set<Long>): DesktopSelectionState {
        val remaining = selectedIds.intersect(validIds)
        return DesktopSelectionState(
            selectedIds = remaining,
            anchorId = anchorId?.takeIf { it in remaining },
        )
    }
}
