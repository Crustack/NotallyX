package com.philkes.notallyx.performance

/**
 * Per-metric latency budgets (`warnMs` / `failMs` evaluated against P50) so load test reports
 * immediately flag slow use-cases with PASS / WARN / FAIL verdicts.
 */
object LoadTestPerformanceBudgets {

    enum class Profile {
        DESKTOP,
        ANDROID_DEBUG,
        ANDROID_RELEASE,
    }

    enum class Status {
        PASS,
        WARN,
        FAIL,
    }

    data class Budget(val warnMs: Double, val failMs: Double)

    data class BudgetEvaluation(
        val metricName: String,
        val p50Ms: Double,
        val budget: Budget,
        val status: Status,
    )

    fun profileFor(platform: String, buildType: String): Profile =
        when {
            platform.equals("Desktop", ignoreCase = true) -> Profile.DESKTOP
            buildType.equals("debug", ignoreCase = true) -> Profile.ANDROID_DEBUG
            else -> Profile.ANDROID_RELEASE
        }

    fun budgetsFor(profile: Profile): Map<String, Budget> =
        when (profile) {
            Profile.DESKTOP ->
                mapOf(
                    "app_launch_cold_to_first_cards" to Budget(warnMs = 1_200.0, failMs = 2_500.0),
                    "app_launch_warm_to_first_cards" to Budget(warnMs = 400.0, failMs = 900.0),
                    "short_note__open_to_visible" to Budget(warnMs = 200.0, failMs = 450.0),
                    "short_note__open_to_editable" to Budget(warnMs = 300.0, failMs = 650.0),
                    "short_note__edit_input_latency" to Budget(warnMs = 100.0, failMs = 250.0),
                    "short_note__exit_to_overview" to Budget(warnMs = 250.0, failMs = 550.0),
                    "long_note_20kb__open_to_visible" to Budget(warnMs = 300.0, failMs = 650.0),
                    "long_note_20kb__open_to_editable" to Budget(warnMs = 450.0, failMs = 950.0),
                    "long_note_20kb__edit_input_latency" to Budget(warnMs = 150.0, failMs = 350.0),
                    "long_note_20kb__exit_to_overview" to Budget(warnMs = 350.0, failMs = 700.0),
                    "media_note_6img_4files__open_to_visible" to
                        Budget(warnMs = 300.0, failMs = 650.0),
                    "media_note_6img_4files__open_to_editable" to
                        Budget(warnMs = 550.0, failMs = 1_100.0),
                    "media_note_6img_4files__exit_to_overview" to
                        Budget(warnMs = 300.0, failMs = 650.0),
                    "large_list_80items__open_to_visible" to Budget(warnMs = 300.0, failMs = 650.0),
                    "large_list_80items__open_to_editable" to
                        Budget(warnMs = 400.0, failMs = 850.0),
                    "large_list_80items__edit_input_latency" to
                        Budget(warnMs = 120.0, failMs = 300.0),
                    "large_list_80items__exit_to_overview" to
                        Budget(warnMs = 300.0, failMs = 650.0),
                    "search_1000_notes_query_to_results" to Budget(warnMs = 250.0, failMs = 600.0),
                    LoadTestDatabaseProbes.METRIC_DB_OVERVIEW_QUERY to
                        Budget(warnMs = 120.0, failMs = 300.0),
                    LoadTestDatabaseProbes.METRIC_DB_GET_LONG_NOTE to
                        Budget(warnMs = 25.0, failMs = 80.0),
                    LoadTestDatabaseProbes.METRIC_DB_UPDATE_LONG_NOTE to
                        Budget(warnMs = 40.0, failMs = 120.0),
                    LoadTestDatabaseProbes.METRIC_DB_SEARCH_QUERY to
                        Budget(warnMs = 100.0, failMs = 250.0),
                )
            Profile.ANDROID_RELEASE ->
                mapOf(
                    "app_launch_cold_to_first_cards" to Budget(warnMs = 1_000.0, failMs = 2_000.0),
                    "app_launch_warm_to_first_cards" to Budget(warnMs = 400.0, failMs = 850.0),
                    "short_note__open_to_visible" to Budget(warnMs = 200.0, failMs = 450.0),
                    "short_note__open_to_editable" to Budget(warnMs = 450.0, failMs = 900.0),
                    "short_note__edit_input_latency" to Budget(warnMs = 200.0, failMs = 450.0),
                    "short_note__exit_to_overview" to Budget(warnMs = 250.0, failMs = 550.0),
                    "long_note_20kb__open_to_visible" to Budget(warnMs = 250.0, failMs = 550.0),
                    "long_note_20kb__open_to_editable" to Budget(warnMs = 650.0, failMs = 1_200.0),
                    "long_note_20kb__edit_input_latency" to Budget(warnMs = 350.0, failMs = 700.0),
                    "long_note_20kb__exit_to_overview" to Budget(warnMs = 300.0, failMs = 650.0),
                    "media_note_6img_4files__open_to_visible" to
                        Budget(warnMs = 250.0, failMs = 550.0),
                    "media_note_6img_4files__open_to_editable" to
                        Budget(warnMs = 600.0, failMs = 1_100.0),
                    "media_note_6img_4files__exit_to_overview" to
                        Budget(warnMs = 300.0, failMs = 650.0),
                    "large_list_80items__open_to_visible" to Budget(warnMs = 300.0, failMs = 650.0),
                    "large_list_80items__open_to_editable" to
                        Budget(warnMs = 550.0, failMs = 1_000.0),
                    "large_list_80items__edit_input_latency" to
                        Budget(warnMs = 250.0, failMs = 500.0),
                    "large_list_80items__exit_to_overview" to
                        Budget(warnMs = 300.0, failMs = 650.0),
                    "search_1000_notes_query_to_results" to Budget(warnMs = 250.0, failMs = 600.0),
                    LoadTestDatabaseProbes.METRIC_DB_OVERVIEW_QUERY to
                        Budget(warnMs = 120.0, failMs = 300.0),
                    LoadTestDatabaseProbes.METRIC_DB_GET_LONG_NOTE to
                        Budget(warnMs = 25.0, failMs = 80.0),
                    LoadTestDatabaseProbes.METRIC_DB_UPDATE_LONG_NOTE to
                        Budget(warnMs = 40.0, failMs = 120.0),
                    LoadTestDatabaseProbes.METRIC_DB_SEARCH_QUERY to
                        Budget(warnMs = 100.0, failMs = 250.0),
                )
            // Debug builds on emulator include Compose debug & JIT overhead; budgets remain tight
            // enough to flag genuine UX regressions while distinguishing WARN from hard FAIL.
            Profile.ANDROID_DEBUG ->
                mapOf(
                    "app_launch_cold_to_first_cards" to Budget(warnMs = 1_500.0, failMs = 3_000.0),
                    "app_launch_warm_to_first_cards" to Budget(warnMs = 700.0, failMs = 1_400.0),
                    "short_note__open_to_visible" to Budget(warnMs = 350.0, failMs = 750.0),
                    "short_note__open_to_editable" to Budget(warnMs = 700.0, failMs = 1_400.0),
                    "short_note__edit_input_latency" to Budget(warnMs = 350.0, failMs = 750.0),
                    "short_note__exit_to_overview" to Budget(warnMs = 450.0, failMs = 950.0),
                    "long_note_20kb__open_to_visible" to Budget(warnMs = 400.0, failMs = 850.0),
                    "long_note_20kb__open_to_editable" to Budget(warnMs = 900.0, failMs = 1_800.0),
                    "long_note_20kb__edit_input_latency" to
                        Budget(warnMs = 500.0, failMs = 1_000.0),
                    "long_note_20kb__exit_to_overview" to Budget(warnMs = 500.0, failMs = 1_000.0),
                    "media_note_6img_4files__open_to_visible" to
                        Budget(warnMs = 400.0, failMs = 850.0),
                    "media_note_6img_4files__open_to_editable" to
                        Budget(warnMs = 850.0, failMs = 1_600.0),
                    "media_note_6img_4files__exit_to_overview" to
                        Budget(warnMs = 500.0, failMs = 1_000.0),
                    "large_list_80items__open_to_visible" to Budget(warnMs = 450.0, failMs = 950.0),
                    "large_list_80items__open_to_editable" to
                        Budget(warnMs = 850.0, failMs = 1_600.0),
                    "large_list_80items__edit_input_latency" to
                        Budget(warnMs = 450.0, failMs = 900.0),
                    "large_list_80items__exit_to_overview" to
                        Budget(warnMs = 500.0, failMs = 1_000.0),
                    "search_1000_notes_query_to_results" to Budget(warnMs = 400.0, failMs = 900.0),
                    LoadTestDatabaseProbes.METRIC_DB_OVERVIEW_QUERY to
                        Budget(warnMs = 180.0, failMs = 450.0),
                    LoadTestDatabaseProbes.METRIC_DB_GET_LONG_NOTE to
                        Budget(warnMs = 35.0, failMs = 100.0),
                    LoadTestDatabaseProbes.METRIC_DB_UPDATE_LONG_NOTE to
                        Budget(warnMs = 60.0, failMs = 180.0),
                    LoadTestDatabaseProbes.METRIC_DB_SEARCH_QUERY to
                        Budget(warnMs = 150.0, failMs = 400.0),
                )
        }

    fun evaluate(
        stats: List<LoadTestMetricsCore.MetricStats>,
        profile: Profile,
    ): Map<String, BudgetEvaluation> {
        val budgets = budgetsFor(profile)
        return stats
            .mapNotNull { stat ->
                val budget = budgets[stat.name] ?: return@mapNotNull null
                val status =
                    when {
                        stat.p50Ms > budget.failMs -> Status.FAIL
                        stat.p50Ms > budget.warnMs -> Status.WARN
                        else -> Status.PASS
                    }
                stat.name to BudgetEvaluation(stat.name, stat.p50Ms, budget, status)
            }
            .toMap()
    }
}
