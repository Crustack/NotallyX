package com.philkes.notallyx.feature.editor.history

/**
 * Multiplatform [Change] implementation applying before/after values through callbacks, with
 * optional timestamp-based coalescing for rapid typing edits.
 */
class CoalescingValueChange<T>(
    val before: T,
    var after: T,
    var timestampMs: Long,
    val coalescingKey: String? = null,
    private val applyValue: (T) -> Unit,
) : Change {
    override fun undo() {
        applyValue(before)
    }

    override fun redo() {
        applyValue(after)
    }

    override fun toString(): String = "CoalescingValueChange(key=$coalescingKey, ts=$timestampMs)"
}

/**
 * Wraps [ChangeHistory] with idle/word-boundary coalescing so rapid typing collapses into coherent
 * undo steps while respecting [ChangeHistory]'s bounded capacity (`maxSize = 500`).
 */
class CoalescingHistoryController<T>(
    private val history: ChangeHistory = ChangeHistory(maxSize = 500),
    private val coalesceWindowMs: Long = 500L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val applyValue: (T) -> Unit,
) {
    val canUndo = history.canUndo
    val canRedo = history.canRedo

    fun record(
        before: T,
        after: T,
        coalescingKey: String? = null,
        breakBoundary: Boolean = false,
        skipEqualityCheck: Boolean = false,
    ) {
        if (!skipEqualityCheck && (before === after || before == after)) return
        val now = clockMs()
        val top = history.peek()
        if (
            !breakBoundary &&
                coalescingKey != null &&
                top is CoalescingValueChange<*> &&
                top.coalescingKey == coalescingKey &&
                now - top.timestampMs <= coalesceWindowMs &&
                !history.canRedo.value
        ) {
            @Suppress("UNCHECKED_CAST") val typedTop = top as CoalescingValueChange<T>
            typedTop.after = after
            typedTop.timestampMs = now
            return
        }
        history.push(
            CoalescingValueChange(
                before = before,
                after = after,
                timestampMs = now,
                coalescingKey = coalescingKey,
                applyValue = applyValue,
            )
        )
    }

    fun undo(): Boolean {
        if (!history.canUndo.value) return false
        history.undo()
        return true
    }

    fun redo(): Boolean {
        if (!history.canRedo.value) return false
        history.redo()
        return true
    }

    fun reset() {
        history.reset()
    }
}
