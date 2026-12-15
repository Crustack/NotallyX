package com.philkes.notallyx.performance

import java.io.File
import java.util.Locale
import kotlin.math.ceil
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Shared latency statistics, budget verdicts, baseline comparison, bottleneck breakdown, and
 * Markdown/JSON report formatter for Android and Desktop load tests.
 */
class LoadTestMetricsCore {

    data class EnvironmentInfo(
        val platform: String,
        val deviceOrHost: String,
        val runtimeInfo: String,
        val buildType: String,
        val iterations: Int,
        val extraSummaryLine: String? = null,
    )

    data class MetricStats(
        val name: String,
        val samplesMs: List<Double>,
        val minMs: Double,
        val p50Ms: Double,
        val p95Ms: Double,
        val maxMs: Double,
        val avgMs: Double,
    )

    data class FrameTimingStats(
        val phase: String,
        val totalFrames: Int,
        val jankyFrames: Int,
        val jankyPercent: Double,
        val p50FrameMs: Double?,
        val p90FrameMs: Double?,
        val p95FrameMs: Double?,
        val p99FrameMs: Double?,
    )

    data class BaselineDiff(
        val baselineP50Ms: Double,
        val deltaMs: Double,
        val deltaPercent: Double,
    )

    data class WrittenReports(
        val markdown: String,
        val json: String,
        val markdownFile: File,
        val jsonFile: File,
        val budgetEvaluations: Map<String, LoadTestPerformanceBudgets.BudgetEvaluation>,
    )

    private val series = linkedMapOf<String, MutableList<Double>>()
    private val frameTimings = mutableListOf<FrameTimingStats>()

    fun record(metricName: String, durationMs: Double) {
        series.getOrPut(metricName) { mutableListOf() }.add(durationMs)
    }

    fun recordFrameTiming(stats: FrameTimingStats) {
        frameTimings.add(stats)
    }

    fun recordedFrameTimings(): List<FrameTimingStats> = frameTimings.toList()

    fun computeStats(): List<MetricStats> = series.map { (name, values) ->
        val sorted = values.sorted()
        MetricStats(
            name = name,
            samplesMs = values.toList(),
            minMs = sorted.first(),
            p50Ms = percentile(sorted, 50.0),
            p95Ms = percentile(sorted, 95.0),
            maxMs = sorted.last(),
            avgMs = sorted.average(),
        )
    }

    fun buildBottleneckDiagnostics(
        statsByName: Map<String, MetricStats>,
        evaluations: Map<String, LoadTestPerformanceBudgets.BudgetEvaluation>,
    ): List<String> {
        val findings = mutableListOf<String>()

        val dbOverview = statsByName[LoadTestDatabaseProbes.METRIC_DB_OVERVIEW_QUERY]?.p50Ms
        val dbLongGet = statsByName[LoadTestDatabaseProbes.METRIC_DB_GET_LONG_NOTE]?.p50Ms
        val dbLongUpdate = statsByName[LoadTestDatabaseProbes.METRIC_DB_UPDATE_LONG_NOTE]?.p50Ms
        val dbListGet = statsByName[LoadTestDatabaseProbes.METRIC_DB_GET_LARGE_LIST]?.p50Ms
        val dbSearch = statsByName[LoadTestDatabaseProbes.METRIC_DB_SEARCH_QUERY]?.p50Ms

        // 1. Cold Launch breakdown (Room query + JSON deserialization vs Compose UI / Coil)
        val coldLaunch = statsByName["app_launch_cold_to_first_cards"]?.p50Ms
        if (coldLaunch != null && dbOverview != null) {
            val uiPortion = (coldLaunch - dbOverview).coerceAtLeast(0.0)
            val dbPct = pct(dbOverview, coldLaunch)
            val uiPct = pct(uiPortion, coldLaunch)
            findings.add(
                "Cold Launch (${fmt(coldLaunch)} ms): Room/JSON active-notes load ~${fmt(dbOverview)} ms (${fmt(dbPct)}%) " +
                    "vs Activity/Compose/Coil first-frame ~${fmt(uiPortion)} ms (${fmt(uiPct)}%)"
            )
        }

        // 2. Long 20KB Note Open & Edit breakdown
        val longOpen = statsByName["long_note_20kb__open_to_visible"]?.p50Ms
        if (longOpen != null && dbLongGet != null) {
            val uiMount = (longOpen - dbLongGet).coerceAtLeast(0.0)
            findings.add(
                "Long 20KB Open (${fmt(longOpen)} ms): Room get(id) ~${fmt(dbLongGet)} ms (${fmt(pct(dbLongGet, longOpen))}%) " +
                    "vs Navigation & Compose editor mount ~${fmt(uiMount)} ms"
            )
        }

        val shortEdit = statsByName["short_note__edit_input_latency"]?.p50Ms
        val longEdit = statsByName["long_note_20kb__edit_input_latency"]?.p50Ms
        if (shortEdit != null && longEdit != null) {
            val extraMs = longEdit - shortEdit
            val ratio = if (shortEdit > 0.0) longEdit / shortEdit else 1.0
            val hint =
                if (extraMs > 100.0) {
                    " -> HOTSPOT: rich-text BasicTextField layout / AnnotatedString span diffing scales heavily with body length"
                } else {
                    " -> healthy scaling"
                }
            findings.add(
                "Long 20KB Edit Input (${fmt(longEdit)} ms vs short ${fmt(shortEdit)} ms): " +
                    "${signedFmt(extraMs)} ms (${fmt(ratio)}x)$hint"
            )
        }

        // 3. Large 80-item Checklist Open & Edit breakdown
        val listOpen = statsByName["large_list_80items__open_to_visible"]?.p50Ms
        if (listOpen != null && dbListGet != null) {
            val uiMount = (listOpen - dbListGet).coerceAtLeast(0.0)
            findings.add(
                "Large 80-Item List Open (${fmt(listOpen)} ms): Room get(id) ~${fmt(dbListGet)} ms " +
                    "vs Compose LazyColumn mount ~${fmt(uiMount)} ms"
            )
        }

        // 4. Exit / Save breakdown (Room write vs overview Flow re-query + Compose re-render)
        val longExit = statsByName["long_note_20kb__exit_to_overview"]?.p50Ms
        if (longExit != null && dbLongUpdate != null) {
            val requery = dbOverview ?: 0.0
            val remainingUi = (longExit - dbLongUpdate - requery).coerceAtLeast(0.0)
            findings.add(
                "Long 20KB Exit/Save (${fmt(longExit)} ms): Room write ~${fmt(dbLongUpdate)} ms + " +
                    "Overview Flow re-query (all active notes) ~${fmt(requery)} ms + UI/nav ~${fmt(remainingUi)} ms"
            )
        }

        // 5. Search breakdown (Room LIKE + in-memory JSON filter vs UI render)
        val searchUi = statsByName["search_1000_notes_query_to_results"]?.p50Ms
        if (searchUi != null && dbSearch != null) {
            val uiRender = (searchUi - dbSearch).coerceAtLeast(0.0)
            findings.add(
                "Search 1,000 Notes (${fmt(searchUi)} ms): Room LIKE/filter ~${fmt(dbSearch)} ms (${fmt(pct(dbSearch, searchUi))}%) " +
                    "vs Compose results render ~${fmt(uiRender)} ms"
            )
        }

        // 6. Scroll jank hotspot (Android gfxinfo)
        val scrollGfx = frameTimings.firstOrNull { it.phase == "overview_scroll_10_swipes" }
        if (
            scrollGfx != null &&
                (scrollGfx.jankyPercent > 20.0 || (scrollGfx.p95FrameMs ?: 0.0) > 32.0)
        ) {
            findings.add(
                "Overview Scroll Jank: ${scrollGfx.jankyFrames}/${scrollGfx.totalFrames} frames janky " +
                    "(${fmt(scrollGfx.jankyPercent)}%), P50=${scrollGfx.p50FrameMs?.let(::fmt) ?: "-"} ms, " +
                    "P95=${scrollGfx.p95FrameMs?.let(::fmt) ?: "-"} ms -> inspect BaseNoteCard recomposition / Coil thumbnail sizing"
            )
        }

        // 7. Summary of WARN / FAIL budget breaches
        val failed =
            evaluations.values.filter { it.status == LoadTestPerformanceBudgets.Status.FAIL }
        val warned =
            evaluations.values.filter { it.status == LoadTestPerformanceBudgets.Status.WARN }
        if (failed.isEmpty() && warned.isEmpty()) {
            findings.add("Budget Verdict: ALL budgeted metrics are within PASS thresholds.")
        } else {
            if (failed.isNotEmpty()) {
                val list =
                    failed.joinToString(", ") {
                        "${it.metricName} (${fmt(it.p50Ms)} > ${fmt(it.budget.failMs)} ms)"
                    }
                findings.add("FAIL Budget Breaches (${failed.size}): $list")
            }
            if (warned.isNotEmpty()) {
                val list =
                    warned.joinToString(", ") {
                        "${it.metricName} (${fmt(it.p50Ms)} > ${fmt(it.budget.warnMs)} ms)"
                    }
                findings.add("WARN Thresholds Exceeded (${warned.size}): $list")
            }
        }

        return findings
    }

    fun buildMarkdownReport(
        env: EnvironmentInfo,
        seed: LoadTestDatasetSeeder.SeedSummary,
        baselineP50Ms: Map<String, Double> = emptyMap(),
    ): String {
        val stats = computeStats()
        val profile = LoadTestPerformanceBudgets.profileFor(env.platform, env.buildType)
        val evaluations = LoadTestPerformanceBudgets.evaluate(stats, profile)
        val statsByName = stats.associateBy { it.name }
        val diffs = computeBaselineDiffs(stats, baselineP50Ms)
        val hasBaseline = diffs.isNotEmpty()

        return buildString {
            appendLine(
                "================ NotallyX ${env.platform} Load Test Report ================"
            )
            appendLine(
                "Target: ${env.deviceOrHost} (${env.runtimeInfo}) | Build: ${env.buildType} | Budget Profile: $profile | Iterations: ${env.iterations}"
            )
            appendLine(
                "Dataset: ${seed.totalNotes} notes (${seed.activeNotes} active, ${seed.archivedNotes} archived, ${seed.deletedNotes} deleted) | " +
                    "${seed.textNotes} text (${seed.shortTextNotes} short, ${seed.mediumTextNotes} medium, ${seed.longTextNotes} long) + ${seed.checklistNotes} checklists"
            )
            appendLine(
                "Rich Data: ${seed.notesWithImages} notes w/ images (${seed.totalImageAttachments} refs), " +
                    "${seed.notesWithFiles} notes w/ files (${seed.totalFileAttachments} refs), " +
                    "${seed.labelCount} labels, ${seed.notesWithReminders} notes w/ reminders (${seed.totalReminders} total)"
            )
            appendLine(
                "Storage: SQLite DB = ${fmt(seed.dbSizeBytes / 1024.0 / 1024.0)} MB, Media on disk = ${fmt(seed.mediaDiskBytes / 1024.0 / 1024.0)} MB, Seed time = ${seed.seedDurationMs} ms"
            )
            env.extraSummaryLine?.let { appendLine(it) }
            appendLine()

            if (hasBaseline) {
                appendLine(
                    String.format(
                        Locale.US,
                        "%-42s | %3s | %8s | %8s | %8s | %8s | %-18s | %-18s",
                        "Metric (ms)",
                        "N",
                        "Min",
                        "P50",
                        "P95",
                        "Max",
                        "Budget",
                        "vs Baseline",
                    )
                )
                appendLine("-".repeat(130))
            } else {
                appendLine(
                    String.format(
                        Locale.US,
                        "%-42s | %3s | %8s | %8s | %8s | %8s | %-20s",
                        "Metric (ms)",
                        "N",
                        "Min",
                        "P50",
                        "P95",
                        "Max",
                        "Budget Verdict",
                    )
                )
                appendLine("-".repeat(112))
            }

            stats.forEach { s ->
                val eval = evaluations[s.name]
                val verdict =
                    when (eval?.status) {
                        LoadTestPerformanceBudgets.Status.PASS ->
                            "PASS (<=${fmt(eval.budget.warnMs)})"
                        LoadTestPerformanceBudgets.Status.WARN ->
                            "WARN (>${fmt(eval.budget.warnMs)})"
                        LoadTestPerformanceBudgets.Status.FAIL ->
                            "FAIL (>${fmt(eval.budget.failMs)})"
                        null -> "-"
                    }
                if (hasBaseline) {
                    val diffStr =
                        diffs[s.name]?.let { d ->
                            "${signedFmt(d.deltaMs)} (${signedFmt(d.deltaPercent)}%)"
                        } ?: "-"
                    appendLine(
                        String.format(
                            Locale.US,
                            "%-42s | %3d | %8.1f | %8.1f | %8.1f | %8.1f | %-18s | %-18s",
                            s.name,
                            s.samplesMs.size,
                            s.minMs,
                            s.p50Ms,
                            s.p95Ms,
                            s.maxMs,
                            verdict,
                            diffStr,
                        )
                    )
                } else {
                    appendLine(
                        String.format(
                            Locale.US,
                            "%-42s | %3d | %8.1f | %8.1f | %8.1f | %8.1f | %-20s",
                            s.name,
                            s.samplesMs.size,
                            s.minMs,
                            s.p50Ms,
                            s.p95Ms,
                            s.maxMs,
                            verdict,
                        )
                    )
                }
            }

            if (frameTimings.isNotEmpty()) {
                appendLine()
                appendLine(
                    String.format(
                        Locale.US,
                        "%-34s | %6s | %13s | %7s | %7s | %7s | %7s",
                        "Frame Timing (dumpsys gfxinfo)",
                        "Frames",
                        "Janky (%)",
                        "P50 ms",
                        "P90 ms",
                        "P95 ms",
                        "P99 ms",
                    )
                )
                appendLine("-".repeat(104))
                frameTimings.forEach { g ->
                    appendLine(
                        String.format(
                            Locale.US,
                            "%-34s | %6d | %5d (%5.1f%%) | %7s | %7s | %7s | %7s",
                            g.phase,
                            g.totalFrames,
                            g.jankyFrames,
                            g.jankyPercent,
                            g.p50FrameMs?.let { fmt(it) } ?: "-",
                            g.p90FrameMs?.let { fmt(it) } ?: "-",
                            g.p95FrameMs?.let { fmt(it) } ?: "-",
                            g.p99FrameMs?.let { fmt(it) } ?: "-",
                        )
                    )
                }
            }

            val diagnostics = buildBottleneckDiagnostics(statsByName, evaluations)
            if (diagnostics.isNotEmpty()) {
                appendLine()
                appendLine("Bottleneck Breakdown & Diagnosis:")
                diagnostics.forEach { line -> appendLine("  * $line") }
            }
            appendLine(
                "==========================================================================="
            )
        }
    }

    fun buildJsonReport(
        env: EnvironmentInfo,
        seed: LoadTestDatasetSeeder.SeedSummary,
        baselineP50Ms: Map<String, Double> = emptyMap(),
    ): String {
        val stats = computeStats()
        val profile = LoadTestPerformanceBudgets.profileFor(env.platform, env.buildType)
        val evaluations = LoadTestPerformanceBudgets.evaluate(stats, profile)
        val statsByName = stats.associateBy { it.name }
        val diffs = computeBaselineDiffs(stats, baselineP50Ms)
        val diagnostics = buildBottleneckDiagnostics(statsByName, evaluations)

        val jsonObj = buildJsonObject {
            put("platform", env.platform)
            put("target", env.deviceOrHost)
            put("runtime", env.runtimeInfo)
            put("buildType", env.buildType)
            put("budgetProfile", profile.name)
            put("iterations", env.iterations)
            env.extraSummaryLine?.let { put("extraSummary", it) }
            put(
                "dataset",
                buildJsonObject {
                    put("totalNotes", seed.totalNotes)
                    put("activeNotes", seed.activeNotes)
                    put("archivedNotes", seed.archivedNotes)
                    put("deletedNotes", seed.deletedNotes)
                    put("textNotes", seed.textNotes)
                    put("checklistNotes", seed.checklistNotes)
                    put("notesWithImages", seed.notesWithImages)
                    put("totalImageAttachments", seed.totalImageAttachments)
                    put("notesWithFiles", seed.notesWithFiles)
                    put("totalFileAttachments", seed.totalFileAttachments)
                    put("notesWithReminders", seed.notesWithReminders)
                    put("totalReminders", seed.totalReminders)
                    put("labelCount", seed.labelCount)
                    put("dbSizeBytes", seed.dbSizeBytes)
                    put("mediaDiskBytes", seed.mediaDiskBytes)
                    put("seedDurationMs", seed.seedDurationMs)
                },
            )
            put(
                "metrics",
                buildJsonArray {
                    stats.forEach { s ->
                        val eval = evaluations[s.name]
                        val diff = diffs[s.name]
                        add(
                            buildJsonObject {
                                put("name", s.name)
                                put("count", s.samplesMs.size)
                                put("minMs", s.minMs)
                                put("p50Ms", s.p50Ms)
                                put("p95Ms", s.p95Ms)
                                put("maxMs", s.maxMs)
                                put("avgMs", s.avgMs)
                                put(
                                    "budgetStatus",
                                    eval?.status?.name?.let(::JsonPrimitive) ?: JsonNull,
                                )
                                put(
                                    "budgetWarnMs",
                                    eval?.budget?.warnMs?.let(::JsonPrimitive) ?: JsonNull,
                                )
                                put(
                                    "budgetFailMs",
                                    eval?.budget?.failMs?.let(::JsonPrimitive) ?: JsonNull,
                                )
                                if (diff != null) {
                                    put("baselineP50Ms", diff.baselineP50Ms)
                                    put("deltaMs", diff.deltaMs)
                                    put("deltaPercent", diff.deltaPercent)
                                }
                                put(
                                    "samplesMs",
                                    buildJsonArray {
                                        s.samplesMs.forEach { add(JsonPrimitive(it)) }
                                    },
                                )
                            }
                        )
                    }
                },
            )
            put(
                "frameTimings",
                buildJsonArray {
                    frameTimings.forEach { g ->
                        add(
                            buildJsonObject {
                                put("phase", g.phase)
                                put("totalFrames", g.totalFrames)
                                put("jankyFrames", g.jankyFrames)
                                put("jankyPercent", g.jankyPercent)
                                put("p50FrameMs", g.p50FrameMs?.let(::JsonPrimitive) ?: JsonNull)
                                put("p90FrameMs", g.p90FrameMs?.let(::JsonPrimitive) ?: JsonNull)
                                put("p95FrameMs", g.p95FrameMs?.let(::JsonPrimitive) ?: JsonNull)
                                put("p99FrameMs", g.p99FrameMs?.let(::JsonPrimitive) ?: JsonNull)
                            }
                        )
                    }
                },
            )
            put(
                "bottleneckDiagnostics",
                buildJsonArray { diagnostics.forEach { add(JsonPrimitive(it)) } },
            )
        }
        return PRETTY_JSON.encodeToString(JsonObject.serializer(), jsonObj)
    }

    fun writeReports(
        outputDir: File,
        env: EnvironmentInfo,
        seed: LoadTestDatasetSeeder.SeedSummary,
        filePrefix: String = "load-test-report",
        baselineFile: File? = null,
    ): WrittenReports {
        if (!outputDir.exists()) outputDir.mkdirs()
        val baselineP50Ms = baselineFile?.let(::loadBaselineP50s) ?: emptyMap()
        val stats = computeStats()
        val profile = LoadTestPerformanceBudgets.profileFor(env.platform, env.buildType)
        val evaluations = LoadTestPerformanceBudgets.evaluate(stats, profile)
        val markdown = buildMarkdownReport(env, seed, baselineP50Ms)
        val json = buildJsonReport(env, seed, baselineP50Ms)
        val mdFile = File(outputDir, "$filePrefix.md").apply { writeText(markdown) }
        val jsonFile = File(outputDir, "$filePrefix.json").apply { writeText(json) }
        return WrittenReports(
            markdown = markdown,
            json = json,
            markdownFile = mdFile,
            jsonFile = jsonFile,
            budgetEvaluations = evaluations,
        )
    }

    private fun computeBaselineDiffs(
        stats: List<MetricStats>,
        baselineP50Ms: Map<String, Double>,
    ): Map<String, BaselineDiff> {
        if (baselineP50Ms.isEmpty()) return emptyMap()
        return stats
            .mapNotNull { s ->
                val base = baselineP50Ms[s.name] ?: return@mapNotNull null
                val delta = s.p50Ms - base
                val pctDelta = if (base > 0.0) (delta / base) * 100.0 else 0.0
                s.name to
                    BaselineDiff(baselineP50Ms = base, deltaMs = delta, deltaPercent = pctDelta)
            }
            .toMap()
    }

    companion object {
        const val TAG = "NotallyXLoadTest"

        private val PRETTY_JSON = Json { prettyPrint = true }

        fun fmt(value: Double): String = String.format(Locale.US, "%.1f", value)

        fun signedFmt(value: Double): String = if (value >= 0.0) "+${fmt(value)}" else fmt(value)

        private fun pct(part: Double, total: Double): Double =
            if (total > 0.0) ((part / total) * 100.0).coerceIn(0.0, 100.0) else 0.0

        internal fun percentile(sorted: List<Double>, p: Double): Double {
            if (sorted.isEmpty()) return 0.0
            val idx = ceil((p / 100.0) * sorted.size).toInt().coerceIn(1, sorted.size) - 1
            return sorted[idx]
        }

        fun loadBaselineP50s(file: File): Map<String, Double> {
            if (!file.exists()) return emptyMap()
            return runCatching {
                    val root = Json.parseToJsonElement(file.readText()).jsonObject
                    val metrics = root["metrics"]?.jsonArray ?: return@runCatching emptyMap()
                    metrics
                        .mapNotNull { elem ->
                            val obj = elem.jsonObject
                            val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                            val p50 =
                                obj["p50Ms"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                            name to p50
                        }
                        .toMap()
                }
                .getOrDefault(emptyMap())
        }

        fun formatBudgetFailures(
            evaluations: Map<String, LoadTestPerformanceBudgets.BudgetEvaluation>
        ): String? {
            val failed =
                evaluations.values.filter { it.status == LoadTestPerformanceBudgets.Status.FAIL }
            if (failed.isEmpty()) return null
            return buildString {
                appendLine("Load test failed ${failed.size} performance budget(s):")
                failed.forEach {
                    appendLine(
                        "  - ${it.metricName}: P50=${fmt(it.p50Ms)} ms exceeded FAIL threshold ${fmt(it.budget.failMs)} ms"
                    )
                }
            }
        }

        fun parseAndroidGfxInfo(phase: String, raw: String): FrameTimingStats? {
            val totalFrames =
                Regex("""Total frames rendered:\s*(\d+)""")
                    .find(raw)
                    ?.groupValues
                    ?.get(1)
                    ?.toIntOrNull() ?: return null
            val jankyMatch = Regex("""Janky frames:\s*(\d+)\s*\(([\d.]+)%\)""").find(raw)
            val jankyFrames = jankyMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val jankyPercent = jankyMatch?.groupValues?.get(2)?.toDoubleOrNull() ?: 0.0
            val p50 =
                Regex("""50th percentile:\s*(\d+)ms""")
                    .find(raw)
                    ?.groupValues
                    ?.get(1)
                    ?.toDoubleOrNull()
            val p90 =
                Regex("""90th percentile:\s*(\d+)ms""")
                    .find(raw)
                    ?.groupValues
                    ?.get(1)
                    ?.toDoubleOrNull()
            val p95 =
                Regex("""95th percentile:\s*(\d+)ms""")
                    .find(raw)
                    ?.groupValues
                    ?.get(1)
                    ?.toDoubleOrNull()
            val p99 =
                Regex("""99th percentile:\s*(\d+)ms""")
                    .find(raw)
                    ?.groupValues
                    ?.get(1)
                    ?.toDoubleOrNull()
            return FrameTimingStats(
                phase = phase,
                totalFrames = totalFrames,
                jankyFrames = jankyFrames,
                jankyPercent = jankyPercent,
                p50FrameMs = p50,
                p90FrameMs = p90,
                p95FrameMs = p95,
                p99FrameMs = p99,
            )
        }
    }
}
