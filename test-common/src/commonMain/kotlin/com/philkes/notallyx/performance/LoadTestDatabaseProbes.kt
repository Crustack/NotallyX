package com.philkes.notallyx.performance

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.data.model.Folder
import kotlinx.coroutines.flow.first

/**
 * Shared DB-layer sub-phase probes that isolate Room SQLite + JSON `TypeConverter` deserialization
 * latency from Compose UI rendering/layout latency on the exact same seeded dataset.
 */
object LoadTestDatabaseProbes {

    const val METRIC_DB_OVERVIEW_QUERY = "db_overview_query_active_notes"
    const val METRIC_DB_FULL_QUERY = "db_full_query_active_notes"
    const val METRIC_DB_GET_LONG_NOTE = "db_get_single_long_note"
    const val METRIC_DB_GET_LARGE_LIST = "db_get_single_large_list"
    const val METRIC_DB_UPDATE_LONG_NOTE = "db_update_single_long_note"
    const val METRIC_DB_SEARCH_QUERY = "db_search_keyword_query"

    suspend fun runAll(
        database: NotallyDatabase,
        metrics: LoadTestMetricsCore,
        iterations: Int,
    ) {
        val dao = database.getBaseNoteDao()
        val count = iterations.coerceAtLeast(1)

        val longNote = dao.getByTitle(LoadTestBenchmarkSpec.TITLE_LONG_NOTE).firstOrNull()
        val largeList = dao.getByTitle(LoadTestBenchmarkSpec.TITLE_LARGE_LIST).firstOrNull()

        repeat(count) { i ->
            // 1. Exact overview query run on app startup and re-triggered on every note save
            val overviewStart = System.nanoTime()
            dao.getOverviewByFolder(Folder.NOTES).first()
            metrics.record(METRIC_DB_OVERVIEW_QUERY, elapsedMs(overviewStart))

            // 1b. Legacy full SELECT * query for direct comparison
            val fullStart = System.nanoTime()
            dao.getByFolder(Folder.NOTES).first()
            metrics.record(METRIC_DB_FULL_QUERY, elapsedMs(fullStart))

            // 2. Single 20KB rich-text note read + JSON span deserialization
            if (longNote != null) {
                val getLongStart = System.nanoTime()
                val loaded = dao.get(longNote.id)
                metrics.record(METRIC_DB_GET_LONG_NOTE, elapsedMs(getLongStart))

                // 3. Single 20KB rich-text note write (save/exit DB cost)
                if (loaded != null) {
                    val updateStart = System.nanoTime()
                    dao.insert(loaded.copy(modifiedTimestamp = loaded.modifiedTimestamp + 1L))
                    metrics.record(METRIC_DB_UPDATE_LONG_NOTE, elapsedMs(updateStart))
                }
            }

            // 4. Single 80-item checklist read + JSON ListItem deserialization
            if (largeList != null) {
                val getListStart = System.nanoTime()
                dao.get(largeList.id)
                metrics.record(METRIC_DB_GET_LARGE_LIST, elapsedMs(getListStart))
            }

            // 5. Full-text search query (SQL LIKE + in-memory keyword match)
            val (query, _) =
                LoadTestBenchmarkSpec.SEARCH_QUERIES[i % LoadTestBenchmarkSpec.SEARCH_QUERIES.size]
            val searchStart = System.nanoTime()
            dao.getByKeyword(query, Folder.NOTES, "").first()
            metrics.record(METRIC_DB_SEARCH_QUERY, elapsedMs(searchStart))
        }
    }

    private fun elapsedMs(startNanos: Long): Double = (System.nanoTime() - startNanos) / 1_000_000.0
}
