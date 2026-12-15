package com.philkes.notallyx.performance

import com.philkes.notallyx.data.model.Type

/**
 * Shared load-test benchmark specification used identically by both Android (`:app`) and Desktop
 * (`:desktopApp`) load tests so reports and metric names are directly comparable across platforms.
 */
object LoadTestBenchmarkSpec {

    const val DEFAULT_NOTE_COUNT = 1_000
    const val DEFAULT_ITERATIONS = 3
    const val SMOKE_NOTE_COUNT = 50
    const val SMOKE_ITERATIONS = 1

    const val TITLE_SHORT_NOTE = "BENCH_SHORT_NOTE"
    const val TITLE_LONG_NOTE = "BENCH_LONG_NOTE"
    const val TITLE_MEDIA_NOTE = "BENCH_MEDIA_NOTE"
    const val TITLE_LARGE_LIST = "BENCH_LARGE_LIST"

    data class NoteScenario(
        val key: String,
        val title: String,
        val type: Type,
        val needsBodyScroll: Boolean = false,
    )

    val NOTE_SCENARIOS: List<NoteScenario> =
        listOf(
            NoteScenario(key = "short_note", title = TITLE_SHORT_NOTE, type = Type.NOTE),
            NoteScenario(key = "long_note_20kb", title = TITLE_LONG_NOTE, type = Type.NOTE),
            NoteScenario(
                key = "media_note_6img_4files",
                title = TITLE_MEDIA_NOTE,
                type = Type.NOTE,
                needsBodyScroll = true,
            ),
            NoteScenario(key = "large_list_80items", title = TITLE_LARGE_LIST, type = Type.LIST),
        )

    /** Pairs of (search query, expected matching card title/substring). */
    val SEARCH_QUERIES: List<Pair<String, String>> =
        listOf(
            "BENCH_MEDIA_NOTE" to TITLE_MEDIA_NOTE,
            "BENCH_LONG_NOTE" to TITLE_LONG_NOTE,
            "Quarterly" to "Quarterly",
        )
}
