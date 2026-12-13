package com.philkes.notallyx.feature.editor

import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.feature.editor.screens.SearchState
import com.philkes.notallyx.feature.editor.screens.countChecklistMatches
import com.philkes.notallyx.feature.editor.screens.resolveChecklistMatchLazyIndex
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class EditorSearchAndStateHelpersTest {

    @Test
    fun `countChecklistMatches does not match phrases spanning adjacent checklist items`() {
        val items =
            listOf(
                ListItem(
                    body = "first item foo",
                    checked = false,
                    isChild = false,
                    order = 0,
                    children = mutableListOf(),
                ),
                ListItem(
                    body = "bar second item",
                    checked = false,
                    isChild = false,
                    order = 1,
                    children = mutableListOf(),
                ),
            )

        assertThat(countChecklistMatches(items, "foo bar")).isEqualTo(0)
        assertThat(countChecklistMatches(items, "foo")).isEqualTo(1)
        assertThat(countChecklistMatches(items, "item")).isEqualTo(2)
    }

    @Test
    fun `resolveChecklistMatchLazyIndex maps matches in unchecked and checked sections accurately`() {
        val active =
            listOf(
                ListItem(
                    body = "milk",
                    checked = false,
                    isChild = false,
                    order = 0,
                    children = mutableListOf(),
                ),
                ListItem(
                    body = "oat milk",
                    checked = false,
                    isChild = false,
                    order = 1,
                    children = mutableListOf(),
                ),
            )
        val checked =
            listOf(
                ListItem(
                    body = "almond milk",
                    checked = true,
                    isChild = false,
                    order = 2,
                    children = mutableListOf(),
                ),
                ListItem(
                    body = "bread",
                    checked = true,
                    isChild = false,
                    order = 3,
                    children = mutableListOf(),
                ),
            )

        // active: indices 0, 1; add_item_row: index 2; checked_divider: index 3; checked: indices
        // 4, 5
        assertThat(resolveChecklistMatchLazyIndex(active, checked, "milk", resultPos = 0))
            .isEqualTo(0)
        assertThat(resolveChecklistMatchLazyIndex(active, checked, "milk", resultPos = 1))
            .isEqualTo(1)
        assertThat(resolveChecklistMatchLazyIndex(active, checked, "milk", resultPos = 2))
            .isEqualTo(4)
        assertThat(resolveChecklistMatchLazyIndex(active, checked, "milk", resultPos = 3)).isNull()
    }

    @Test
    fun `SearchState scrollTrigger distinguishes repeated navigation on single match`() {
        val initial =
            SearchState(
                isActive = true,
                query = "needle",
                resultsCount = 1,
                resultPos = 0,
                scrollTrigger = 1,
            )
        val afterNext =
            initial.copy(
                resultPos = (initial.resultPos + 1) % initial.resultsCount,
                scrollTrigger = initial.scrollTrigger + 1,
            )

        assertThat(afterNext.resultPos).isEqualTo(0)
        assertThat(afterNext).isNotEqualTo(initial)
        assertThat(afterNext.scrollTrigger).isEqualTo(2)
    }
}
