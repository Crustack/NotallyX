package com.philkes.notallyx.feature.editor

import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.feature.editor.history.ChangeHistory
import com.philkes.notallyx.feature.editor.history.CoalescingHistoryController
import com.philkes.notallyx.feature.editor.listitem.cloneList
import com.philkes.notallyx.feature.editor.listitem.initChildren
import com.philkes.notallyx.feature.editor.listitem.initOrders
import com.philkes.notallyx.feature.editor.listitem.moveWithChildren
import com.philkes.notallyx.feature.editor.listitem.removeWithChildren
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class DesktopEditorLogicTest {

    @Test
    fun coalescingHistory_mergesRapidTypingAndSplitsOnWordBoundaryOrWindow() {
        var now = 1_000L
        var current = "T" to ""
        val controller =
            CoalescingHistoryController<Pair<String, String>>(
                history = ChangeHistory(maxSize = 500),
                coalesceWindowMs = 500L,
                clockMs = { now },
            ) {
                current = it
            }

        // Rapid character typing coalesces into one undo step
        controller.record("T" to "", "T" to "h", coalescingKey = "body")
        now += 50
        controller.record("T" to "h", "T" to "he", coalescingKey = "body")
        now += 50
        controller.record("T" to "he", "T" to "hel", coalescingKey = "body")
        current = "T" to "hel"

        // Word break starts a new undo entry
        now += 50
        controller.record("T" to "hel", "T" to "hel ", coalescingKey = "body", breakBoundary = true)
        current = "T" to "hel "

        // Title edit is recorded under separate key
        now += 50
        controller.record("T" to "hel ", "Title" to "hel ", coalescingKey = "title")
        current = "Title" to "hel "

        assertThat(controller.undo()).isTrue()
        assertThat(current).isEqualTo("T" to "hel ")

        assertThat(controller.undo()).isTrue()
        assertThat(current).isEqualTo("T" to "hel")

        assertThat(controller.undo()).isTrue()
        assertThat(current).isEqualTo("T" to "")
        assertThat(controller.canUndo.value).isFalse()

        assertThat(controller.redo()).isTrue()
        assertThat(current).isEqualTo("T" to "hel")
    }

    @Test
    fun coalescingHistory_evictsOldestBeyondMaxSize() {
        var current = 0
        val controller =
            CoalescingHistoryController<Int>(
                history = ChangeHistory(maxSize = 3),
                coalesceWindowMs = 0L,
            ) {
                current = it
            }

        for (i in 1..5) {
            controller.record(i - 1, i, breakBoundary = true)
            current = i
        }
        var undoCount = 0
        while (controller.undo()) undoCount++
        assertThat(undoCount).isEqualTo(3)
        assertThat(current).isEqualTo(2)
    }

    @Test
    fun checklistHierarchy_moveAndRemovePreserveParentWithChildren() {
        val items =
            mutableListOf(
                ListItem(
                    "Parent A",
                    checked = false,
                    isChild = false,
                    order = 0,
                    children = mutableListOf(),
                    id = 0,
                ),
                ListItem(
                    "Child A1",
                    checked = false,
                    isChild = true,
                    order = 1,
                    children = mutableListOf(),
                    id = 1,
                ),
                ListItem(
                    "Parent B",
                    checked = false,
                    isChild = false,
                    order = 2,
                    children = mutableListOf(),
                    id = 2,
                ),
            )
        initOrders(items)
        initChildren(items)

        val moved = items.cloneList()
        moved.moveWithChildren(fromIndex = 0, toIndex = 2)
        assertThat(moved.map { it.body }).containsExactly("Parent B", "Parent A", "Child A1")
        assertThat(moved[2].isChild).isTrue()

        val afterDelete = moved.cloneList()
        afterDelete.removeWithChildren(1)
        assertThat(afterDelete.map { it.body }).containsExactly("Parent B")
    }
}
