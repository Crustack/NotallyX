package com.philkes.notallyx.desktop.performance

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.desktop.DesktopNavDisplay
import com.philkes.notallyx.desktop.test.DesktopComposeUiTestBase
import com.philkes.notallyx.notes
import com.philkes.notallyx.performance.LoadTestBenchmarkSpec
import com.philkes.notallyx.performance.LoadTestDatabaseProbes
import com.philkes.notallyx.performance.LoadTestDatasetSeeder
import com.philkes.notallyx.performance.LoadTestMetricsCore
import com.philkes.notallyx.search
import java.awt.Color as AwtColor
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end Desktop load & latency benchmark against a realistic ~1,000-note library.
 *
 * Reuses the exact same [LoadTestDatasetSeeder], [LoadTestBenchmarkSpec], and [LoadTestMetricsCore]
 * from `:test-common` as Android's `AppLoadBenchmarkTest` so Desktop and Android results share
 * identical datasets, scenarios, and metric names.
 *
 * Run the full 1,000-note Desktop benchmark:
 * ```
 * ./gradlew :desktopApp:desktopLoadTest
 * ```
 *
 * Optional overrides:
 * ```
 * ./gradlew :desktopApp:desktopLoadTest -PloadTestNotesCount=2000 -PloadTestIterations=5
 * ```
 *
 * During regular `:desktopApp:desktopTest` CI runs (when `notallyx.loadTest.full` is not set), runs
 * a fast 50-note / 1-iteration smoke pass so benchmark wiring stays regression-tested without
 * slowing down CI.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopAppLoadBenchmarkTest : DesktopComposeUiTestBase() {

    @Test
    fun benchmarkDesktopAppUnderLoad() {
        val isFullRun = System.getProperty(PROP_FULL)?.equals("true", ignoreCase = true) == true
        val noteCount =
            System.getProperty(PROP_NOTE_COUNT)?.toIntOrNull()
                ?: if (isFullRun) LoadTestBenchmarkSpec.DEFAULT_NOTE_COUNT
                else LoadTestBenchmarkSpec.SMOKE_NOTE_COUNT
        val iterations =
            System.getProperty(PROP_ITERATIONS)?.toIntOrNull()
                ?: if (isFullRun) LoadTestBenchmarkSpec.DEFAULT_ITERATIONS
                else LoadTestBenchmarkSpec.SMOKE_ITERATIONS
        val outputDir =
            System.getProperty(PROP_OUTPUT_DIR)?.takeIf { it.isNotBlank() }?.let { File(it) }
                ?: File(tempDir, "load-test-reports")
        val baselineFile =
            System.getProperty(PROP_BASELINE)?.takeIf { it.isNotBlank() }?.let { File(it) }
        val enforceBudgets =
            System.getProperty(PROP_ENFORCE_BUDGETS)?.equals("true", ignoreCase = true) == true

        val metrics = LoadTestMetricsCore()

        // 1. Seed realistic library (notes, checklists, 40 labels, real JPEGs, real files,
        // reminders)
        val seeder =
            LoadTestDatasetSeeder(
                database = database,
                imagesDir = pathProvider.getMediaDirectory("Images"),
                filesDir = pathProvider.getMediaDirectory("Files"),
                dbFile = pathProvider.getDatabaseFile(NotallyDatabase.DATABASE_NAME),
                generateJpegImage = ::generateDesktopPatternedJpeg,
            )
        val seedSummary = runBlocking { withContext(Dispatchers.IO) { seeder.seed(noteCount) } }
        println(
            "[${LoadTestMetricsCore.TAG}] Seeded ${seedSummary.totalNotes} notes " +
                "(${seedSummary.activeNotes} active) in ${seedSummary.seedDurationMs} ms"
        )

        // Simulate a cold Desktop startup by closing Room/Koin and reopening the seeded DB from
        // disk
        restartDesktopApp()
        val heapAfterSeedMb = usedHeapMb()

        val launchCount = iterations.coerceAtLeast(1)

        // 2. Cold & warm launch measurements (final launch stays open for scroll/edit/search)
        for (launchIdx in 1..launchCount) {
            val isFinalLaunch = launchIdx == launchCount
            runDesktopComposeUiTest(width = WINDOW_WIDTH, height = WINDOW_HEIGHT) {
                val launchStartNanos = System.nanoTime()
                setContent {
                    DesktopNavDisplay(database = database, preferencesStore = preferencesStore)
                }

                waitUntilOverviewCardsVisible(timeoutMs = 20_000L)
                val firstCardsMs = elapsedMs(launchStartNanos)

                waitForIdle()
                val overviewIdleMs = elapsedMs(launchStartNanos)

                if (launchIdx == 1) {
                    metrics.record("app_launch_cold_to_first_cards", firstCardsMs)
                    metrics.record("app_launch_cold_to_idle", overviewIdleMs)
                } else {
                    metrics.record("app_launch_warm_to_first_cards", firstCardsMs)
                    metrics.record("app_launch_warm_to_idle", overviewIdleMs)
                }
                metrics.record("app_launch_all_to_first_cards", firstCardsMs)
                metrics.record("app_launch_all_to_idle", overviewIdleMs)

                if (isFinalLaunch) {
                    // 3. Overview scroll fluidity across active notes
                    benchmarkOverviewScroll(metrics)

                    // 4. Open -> editable -> edit input -> exit for all 4 shared note archetypes
                    LoadTestBenchmarkSpec.NOTE_SCENARIOS.forEach { scenario ->
                        benchmarkNoteOpenEditExit(metrics, scenario, iterations)
                    }

                    // 5. Global search under load
                    benchmarkSearch(metrics, iterations)
                }
            }
        }

        // Run isolated Room DB sub-phase probes to separate SQLite/JSON cost from Compose UI cost
        runBlocking {
            withContext(Dispatchers.IO) {
                LoadTestDatabaseProbes.runAll(database, metrics, iterations)
            }
        }

        val heapAfterRunMb = usedHeapMb()
        val env =
            LoadTestMetricsCore.EnvironmentInfo(
                platform = "Desktop",
                deviceOrHost = "${System.getProperty("os.name")} ${System.getProperty("os.arch")}",
                runtimeInfo =
                    "JVM ${System.getProperty("java.version")} (${WINDOW_WIDTH}x${WINDOW_HEIGHT})",
                buildType = if (isFullRun) "desktop-load" else "desktop-smoke",
                iterations = iterations,
                extraSummaryLine =
                    "JVM Heap: afterSeed=${LoadTestMetricsCore.fmt(heapAfterSeedMb)} MB, " +
                        "afterRun=${LoadTestMetricsCore.fmt(heapAfterRunMb)} MB",
            )

        val written =
            metrics.writeReports(
                outputDir = outputDir,
                env = env,
                seed = seedSummary,
                baselineFile = baselineFile,
            )
        println(written.markdown)
        println(
            "[${LoadTestMetricsCore.TAG}] Markdown report saved to: ${written.markdownFile.absolutePath}"
        )
        println(
            "[${LoadTestMetricsCore.TAG}] JSON report saved to: ${written.jsonFile.absolutePath}"
        )

        assertTrue(
            "Expected Desktop load test markdown report to exist",
            written.markdownFile.exists(),
        )
        assertTrue("Expected Desktop load test JSON report to exist", written.jsonFile.exists())
        if (enforceBudgets) {
            val failureMsg = LoadTestMetricsCore.formatBudgetFailures(written.budgetEvaluations)
            assertNull(failureMsg ?: "", failureMsg)
        }
    }

    private fun ComposeUiTest.benchmarkOverviewScroll(metrics: LoadTestMetricsCore) {
        waitForIdle()
        val scrollStart = System.nanoTime()
        val grid = onNodeWithTag(TestTags.NOTES_GRID)
        repeat(5) {
            grid.performTouchInput { swipeUp(durationMillis = 250L) }
            waitForIdle()
        }
        repeat(5) {
            grid.performTouchInput { swipeDown(durationMillis = 250L) }
            waitForIdle()
        }
        metrics.record("overview_scroll_10_swipes_total", elapsedMs(scrollStart))

        grid.performScrollToNode(hasText(LoadTestBenchmarkSpec.TITLE_SHORT_NOTE))
        waitForIdle()
    }

    private fun ComposeUiTest.benchmarkNoteOpenEditExit(
        metrics: LoadTestMetricsCore,
        scenario: LoadTestBenchmarkSpec.NoteScenario,
        iterations: Int,
    ) {
        for (iter in 1..iterations) {
            onNodeWithTag(TestTags.NOTES_GRID).performScrollToNode(hasText(scenario.title))
            waitForIdle()

            // --- OPEN: click note card -> editor content loaded ---
            val openStartNanos = System.nanoTime()
            onNodeWithText(scenario.title, useUnmergedTree = true).performClick()
            waitUntilEditorContentLoaded(scenario, timeoutMs = 15_000L)
            val openToVisibleMs = elapsedMs(openStartNanos)

            // --- EDITABLE: focus input + type real probe token + verify reflected ---
            val probeToken = " [LT${iter}]"
            val editStartNanos = System.nanoTime()
            val editableNode = focusAndTypeIntoEditor(scenario, probeToken)
            waitUntilNodeContainsText(editableNode, probeToken, timeoutMs = 10_000L)
            val editableDoneNanos = System.nanoTime()

            val openToEditableMs = (editableDoneNanos - openStartNanos) / 1_000_000.0
            val editInputMs = (editableDoneNanos - editStartNanos) / 1_000_000.0

            waitForIdle()

            // --- EXIT: Save & Close -> editor dismissed & overview ready ---
            val exitStartNanos = System.nanoTime()
            onNodeWithTag(TestTags.SAVE_AND_CLOSE_BUTTON).performClick()
            waitUntil(timeoutMillis = 15_000L) {
                onAllNodesWithTag(TestTags.NOTE_TITLE_INPUT).fetchSemanticsNodes().isEmpty() &&
                    onAllNodesWithTag(TestTags.NOTE_CARD).fetchSemanticsNodes().isNotEmpty()
            }
            val exitToOverviewMs = elapsedMs(exitStartNanos)
            waitForIdle()
            val exitToIdleMs = elapsedMs(exitStartNanos)

            metrics.record("${scenario.key}__open_to_visible", openToVisibleMs)
            metrics.record("${scenario.key}__open_to_editable", openToEditableMs)
            metrics.record("${scenario.key}__edit_input_latency", editInputMs)
            metrics.record("${scenario.key}__exit_to_overview", exitToOverviewMs)
            metrics.record("${scenario.key}__exit_to_idle", exitToIdleMs)
        }
    }

    private fun ComposeUiTest.focusAndTypeIntoEditor(
        scenario: LoadTestBenchmarkSpec.NoteScenario,
        probeToken: String,
    ): SemanticsNodeInteraction {
        return when (scenario.type) {
            Type.NOTE -> {
                val bodyNode = onNodeWithTag(TestTags.NOTE_BODY_INPUT)
                if (scenario.needsBodyScroll) {
                    runCatching { bodyNode.performScrollTo() }
                }
                bodyNode.performTouchInput { click(Offset(x = 24f, y = 24f)) }
                bodyNode.performTextInput(probeToken)
                bodyNode
            }
            Type.LIST -> {
                val firstItem = onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT).onFirst()
                firstItem.performClick()
                firstItem.performTextInput(probeToken)
                firstItem
            }
        }
    }

    private fun ComposeUiTest.benchmarkSearch(metrics: LoadTestMetricsCore, iterations: Int) {
        val queries = LoadTestBenchmarkSpec.SEARCH_QUERIES
        openDrawerAndNavigate(Res.string.search)
        waitUntil(timeoutMillis = 10_000L) {
            onAllNodesWithTag(TestTags.SEARCH_INPUT).fetchSemanticsNodes().isNotEmpty()
        }

        for (i in 0 until iterations) {
            val (query, expectedText) = queries[i % queries.size]
            val searchInput = onNodeWithTag(TestTags.SEARCH_INPUT)

            val searchStart = System.nanoTime()
            searchInput.performTextReplacement(query)
            waitUntil(timeoutMillis = 10_000L) {
                onAllNodes(
                        hasTestTag(TestTags.NOTE_CARD) and hasText(expectedText, substring = true)
                    )
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            metrics.record("search_1000_notes_query_to_results", elapsedMs(searchStart))

            if (
                onAllNodesWithTag(TestTags.SEARCH_CLEAR_BUTTON).fetchSemanticsNodes().isNotEmpty()
            ) {
                onNodeWithTag(TestTags.SEARCH_CLEAR_BUTTON).performClick()
            } else {
                searchInput.performTextReplacement("")
            }
            waitForIdle()
        }

        openDrawerAndNavigate(Res.string.notes)
        waitUntilOverviewCardsVisible(timeoutMs = 10_000L)
    }

    private fun ComposeUiTest.waitUntilOverviewCardsVisible(timeoutMs: Long) {
        waitUntil(timeoutMillis = timeoutMs) {
            onAllNodesWithTag(TestTags.NOTES_GRID).fetchSemanticsNodes().isNotEmpty() &&
                onAllNodesWithTag(TestTags.NOTE_CARD).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun ComposeUiTest.waitUntilEditorContentLoaded(
        scenario: LoadTestBenchmarkSpec.NoteScenario,
        timeoutMs: Long,
    ) {
        waitUntil(timeoutMillis = timeoutMs) {
            val titleNodes = onAllNodesWithTag(TestTags.NOTE_TITLE_INPUT).fetchSemanticsNodes()
            val titleLoaded = titleNodes.any { node ->
                node.config
                    .getOrNull(SemanticsProperties.EditableText)
                    ?.text
                    ?.contains(scenario.title) == true
            }
            if (!titleLoaded) return@waitUntil false

            when (scenario.type) {
                Type.NOTE ->
                    onAllNodesWithTag(TestTags.NOTE_BODY_INPUT).fetchSemanticsNodes().isNotEmpty()
                Type.LIST ->
                    onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)
                        .fetchSemanticsNodes()
                        .isNotEmpty()
            }
        }
    }

    private fun ComposeUiTest.waitUntilNodeContainsText(
        node: SemanticsNodeInteraction,
        expectedSubstring: String,
        timeoutMs: Long,
    ) {
        waitUntil(timeoutMillis = timeoutMs) {
            runCatching {
                    val editableText =
                        node
                            .fetchSemanticsNode()
                            .config
                            .getOrNull(SemanticsProperties.EditableText)
                            ?.text
                    editableText?.contains(expectedSubstring) == true
                }
                .getOrDefault(false)
        }
    }

    private fun generateDesktopPatternedJpeg(target: File, seed: Int) {
        val width = 800
        val height = 600
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON,
            )
            val rng = Random(seed * 997)
            val c1 = AwtColor(40 + rng.nextInt(180), 40 + rng.nextInt(180), 40 + rng.nextInt(180))
            val c2 = AwtColor(40 + rng.nextInt(180), 40 + rng.nextInt(180), 40 + rng.nextInt(180))
            g.paint = GradientPaint(0f, 0f, c1, width.toFloat(), height.toFloat(), c2)
            g.fillRect(0, 0, width, height)

            repeat(60) {
                g.color = AwtColor(rng.nextInt(256), rng.nextInt(256), rng.nextInt(256), 140)
                val radius = 15 + rng.nextInt(70)
                val x = rng.nextInt(width) - radius
                val y = rng.nextInt(height) - radius
                g.fillOval(x, y, radius * 2, radius * 2)
            }
            g.color = AwtColor.WHITE
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 42)
            g.drawString("NotallyX Load Img #$seed", 60, height / 2)
        } finally {
            g.dispose()
        }
        ImageIO.write(image, "jpg", target)
    }

    private fun elapsedMs(startNanos: Long): Double = (System.nanoTime() - startNanos) / 1_000_000.0

    private fun usedHeapMb(): Double {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    }

    companion object {
        private const val WINDOW_WIDTH = 1280
        private const val WINDOW_HEIGHT = 800
        private const val PROP_FULL = "notallyx.loadTest.full"
        private const val PROP_NOTE_COUNT = "notallyx.loadTest.notesCount"
        private const val PROP_ITERATIONS = "notallyx.loadTest.iterations"
        private const val PROP_OUTPUT_DIR = "notallyx.loadTest.outputDir"
        private const val PROP_BASELINE = "notallyx.loadTest.baseline"
        private const val PROP_ENFORCE_BUDGETS = "notallyx.loadTest.enforceBudgets"
    }
}
