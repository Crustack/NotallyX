package com.philkes.notallyx.performance

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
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
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.philkes.notallyx.R
import com.philkes.notallyx.app.BuildConfig
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.feature.main.MainActivity
import com.philkes.notallyx.test.UiTestBase
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android load & latency benchmark against a realistic ~1,000-note library.
 *
 * Uses the shared [LoadTestDatasetSeeder], [LoadTestBenchmarkSpec], and [LoadTestMetricsCore] from
 * `:test-common` so Android and Desktop measurements use identical data and metric names.
 *
 * Run on a connected device or emulator with:
 * ```
 * ./gradlew :app:connectedDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.class=com.philkes.notallyx.performance.AppLoadBenchmarkTest
 * ```
 *
 * Optional runner arguments:
 * - `-Pandroid.testInstrumentationRunnerArguments.loadTestNotesCount=1000`
 * - `-Pandroid.testInstrumentationRunnerArguments.loadTestIterations=3`
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class AppLoadBenchmarkTest : UiTestBase() {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private var seeder: LoadTestDatasetSeeder? = null

    @After
    override fun tearDown() {
        seeder?.cleanup()
        super.tearDown()
    }

    @Test
    fun benchmarkAppUnderLoad_1000Notes() {
        val args = InstrumentationRegistry.getArguments()
        val noteCount =
            args.getString(ARG_NOTE_COUNT)?.toIntOrNull()
                ?: LoadTestBenchmarkSpec.DEFAULT_NOTE_COUNT
        val iterations =
            args.getString(ARG_ITERATIONS)?.toIntOrNull()
                ?: LoadTestBenchmarkSpec.DEFAULT_ITERATIONS
        val baselineFile =
            args.getString(ARG_BASELINE)?.takeIf { it.isNotBlank() }?.let { File(it) }
        val enforceBudgets =
            args.getString(ARG_ENFORCE_BUDGETS)?.equals("true", ignoreCase = true) == true

        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val metrics = AndroidLoadTestMetrics(context)

        val datasetSeeder = createAndroidLoadTestSeeder(context, database).also { seeder = it }
        val seedSummary = runBlocking {
            withContext(Dispatchers.IO) { datasetSeeder.seed(noteCount) }
        }
        Log.i(
            LoadTestMetricsCore.TAG,
            "Seeded ${seedSummary.totalNotes} notes (${seedSummary.activeNotes} active) in ${seedSummary.seedDurationMs} ms",
        )

        var activeScenario: ActivityScenario<MainActivity>? = null
        try {
            // 1. Measure app launch -> notes overview ready across `iterations` launches
            val launchCount = iterations.coerceAtLeast(1)
            for (launchIdx in 1..launchCount) {
                metrics.resetGfxInfo(device)
                val launchStartNanos = SystemClock.elapsedRealtimeNanos()
                val scenario = ActivityScenario.launch(MainActivity::class.java)
                activeScenario = scenario

                waitUntilOverviewCardsVisible(timeoutMs = 20_000L)
                val firstCardsMs = elapsedMs(launchStartNanos)

                composeTestRule.waitForIdle()
                val overviewIdleMs = elapsedMs(launchStartNanos)

                if (launchIdx == 1) {
                    metrics.record("app_launch_cold_to_first_cards", firstCardsMs)
                    metrics.record("app_launch_cold_to_idle", overviewIdleMs)
                    metrics.captureGfxInfo(device, "overview_cold_launch")
                } else {
                    metrics.record("app_launch_warm_to_first_cards", firstCardsMs)
                    metrics.record("app_launch_warm_to_idle", overviewIdleMs)
                }
                metrics.record("app_launch_all_to_first_cards", firstCardsMs)
                metrics.record("app_launch_all_to_idle", overviewIdleMs)

                if (launchIdx < launchCount) {
                    scenario.close()
                    activeScenario = null
                    SystemClock.sleep(250L)
                }
            }

            // 2. Measure overview scroll fluidity across active notes
            benchmarkOverviewScroll(device, metrics)

            // 3. Measure open -> editable -> edit input -> exit for all 4 shared note archetypes
            LoadTestBenchmarkSpec.NOTE_SCENARIOS.forEach { noteScenario ->
                benchmarkNoteOpenEditExit(
                    device = device,
                    metrics = metrics,
                    scenario = noteScenario,
                    iterations = iterations,
                )
            }

            // 4. Measure search under 1,000-note load
            benchmarkSearch(device, metrics, iterations)

            // 5. Run isolated Room DB sub-phase probes to separate SQLite/JSON cost from Compose UI
            runBlocking {
                withContext(Dispatchers.IO) {
                    LoadTestDatabaseProbes.runAll(database, metrics.core, iterations)
                }
            }

            // 6. Emit full report with budget verdicts, baseline diffs & bottleneck diagnosis
            val written =
                metrics.emitReport(
                    device = device,
                    seedSummary = seedSummary,
                    iterations = iterations,
                    buildType = BuildConfig.BUILD_TYPE,
                    baselineFile = baselineFile,
                )
            assertTrue("Expected load test report file to exist", written.markdownFile.exists())
            if (enforceBudgets) {
                val failureMsg = LoadTestMetricsCore.formatBudgetFailures(written.budgetEvaluations)
                assertNull(failureMsg ?: "", failureMsg)
            }
        } finally {
            activeScenario?.close()
        }
    }

    private fun benchmarkOverviewScroll(device: UiDevice, metrics: AndroidLoadTestMetrics) {
        composeTestRule.waitForIdle()
        metrics.resetGfxInfo(device)

        val scrollStart = SystemClock.elapsedRealtimeNanos()
        val grid = composeTestRule.onNodeWithTag(TestTags.NOTES_GRID)
        repeat(5) {
            grid.performTouchInput { swipeUp(durationMillis = 250L) }
            composeTestRule.waitForIdle()
        }
        repeat(5) {
            grid.performTouchInput { swipeDown(durationMillis = 250L) }
            composeTestRule.waitForIdle()
        }
        val scrollTotalMs = elapsedMs(scrollStart)
        metrics.record("overview_scroll_10_swipes_total", scrollTotalMs)
        metrics.captureGfxInfo(device, "overview_scroll_10_swipes")

        grid.performScrollToNode(hasText(LoadTestBenchmarkSpec.TITLE_SHORT_NOTE))
        composeTestRule.waitForIdle()
    }

    private fun benchmarkNoteOpenEditExit(
        device: UiDevice,
        metrics: AndroidLoadTestMetrics,
        scenario: LoadTestBenchmarkSpec.NoteScenario,
        iterations: Int,
    ) {
        val backDesc = context.getString(R.string.back)

        for (iter in 1..iterations) {
            composeTestRule
                .onNodeWithTag(TestTags.NOTES_GRID)
                .performScrollToNode(hasText(scenario.title))
            composeTestRule.waitForIdle()

            val cardTitleNode = composeTestRule.onNodeWithText(scenario.title).fetchSemanticsNode()
            val tapX = (cardTitleNode.positionOnScreen.x + cardTitleNode.size.width / 2f).toInt()
            val tapY = (cardTitleNode.positionOnScreen.y + cardTitleNode.size.height / 2f).toInt()

            metrics.resetGfxInfo(device)

            // --- OPEN: real screen tap -> editor content rendered ---
            val openStartNanos = SystemClock.elapsedRealtimeNanos()
            assertTrue(
                "Failed to tap note card '${scenario.title}' at ($tapX, $tapY)",
                device.click(tapX, tapY),
            )

            waitUntilEditorContentLoaded(scenario, timeoutMs = 15_000L)
            val openToVisibleMs = elapsedMs(openStartNanos)

            // --- EDITABLE: focus input + type real probe text + verify text reflected ---
            val probeToken = " [LT${iter}]"
            val editStartNanos = SystemClock.elapsedRealtimeNanos()
            val editableNode = focusAndTypeIntoEditor(scenario, probeToken)
            waitUntilNodeContainsText(editableNode, probeToken, timeoutMs = 10_000L)
            val editableDoneNanos = SystemClock.elapsedRealtimeNanos()

            val openToEditableMs = (editableDoneNanos - openStartNanos) / 1_000_000.0
            val editInputMs = (editableDoneNanos - editStartNanos) / 1_000_000.0

            composeTestRule.waitForIdle()

            // --- EXIT: tap Back -> save & return to overview ---
            val backNode =
                composeTestRule.onNodeWithContentDescription(backDesc).fetchSemanticsNode()
            val backX = (backNode.positionOnScreen.x + backNode.size.width / 2f).toInt()
            val backY = (backNode.positionOnScreen.y + backNode.size.height / 2f).toInt()

            val exitStartNanos = SystemClock.elapsedRealtimeNanos()
            assertTrue("Failed to tap back button at ($backX, $backY)", device.click(backX, backY))

            waitUntilOverviewCardsVisible(timeoutMs = 15_000L)
            val exitToOverviewMs = elapsedMs(exitStartNanos)
            composeTestRule.waitForIdle()
            val exitToIdleMs = elapsedMs(exitStartNanos)

            metrics.record("${scenario.key}__open_to_visible", openToVisibleMs)
            metrics.record("${scenario.key}__open_to_editable", openToEditableMs)
            metrics.record("${scenario.key}__edit_input_latency", editInputMs)
            metrics.record("${scenario.key}__exit_to_overview", exitToOverviewMs)
            metrics.record("${scenario.key}__exit_to_idle", exitToIdleMs)

            if (iter == 1) {
                metrics.captureGfxInfo(device, "${scenario.key}_run1")
            } else if (iter == iterations) {
                metrics.captureGfxInfo(device, "${scenario.key}_warm")
            }
        }
    }

    private fun focusAndTypeIntoEditor(
        scenario: LoadTestBenchmarkSpec.NoteScenario,
        probeToken: String,
    ): SemanticsNodeInteraction {
        return when (scenario.type) {
            Type.NOTE -> {
                val bodyNode = composeTestRule.onNodeWithTag(TestTags.NOTE_BODY_INPUT)
                if (scenario.needsBodyScroll) {
                    runCatching { bodyNode.performScrollTo() }
                }
                bodyNode.performTouchInput { click(Offset(x = 24f, y = 24f)) }
                bodyNode.performTextInput(probeToken)
                bodyNode
            }
            Type.LIST -> {
                val firstItem =
                    composeTestRule.onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT).onFirst()
                firstItem.performClick()
                firstItem.performTextInput(probeToken)
                firstItem
            }
        }
    }

    private fun benchmarkSearch(
        device: UiDevice,
        metrics: AndroidLoadTestMetrics,
        iterations: Int,
    ) {
        val searchLabel = context.getString(R.string.search)
        val queries = LoadTestBenchmarkSpec.SEARCH_QUERIES

        composeTestRule.waitUntil(10_000L) {
            composeTestRule
                .onAllNodes(hasContentDescription(searchLabel))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription(searchLabel).performClick()
        composeTestRule.waitUntil(10_000L) {
            composeTestRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }

        metrics.resetGfxInfo(device)
        for (i in 0 until iterations) {
            val (query, expectedText) = queries[i % queries.size]
            val searchInput = composeTestRule.onAllNodes(hasSetTextAction()).onFirst()

            val searchStart = SystemClock.elapsedRealtimeNanos()
            searchInput.performTextReplacement(query)
            composeTestRule.waitUntil(10_000L) {
                composeTestRule
                    .onAllNodes(
                        hasTestTag(TestTags.NOTE_CARD) and hasText(expectedText, substring = true)
                    )
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            val searchMs = elapsedMs(searchStart)
            metrics.record("search_1000_notes_query_to_results", searchMs)

            searchInput.performTextReplacement("")
            composeTestRule.waitForIdle()
        }
        metrics.captureGfxInfo(device, "search_1000_notes")
        device.pressBack()
        composeTestRule.waitForIdle()
        if (
            composeTestRule.onAllNodesWithTag(TestTags.NOTES_GRID).fetchSemanticsNodes().isEmpty()
        ) {
            device.pressBack()
        }
        waitUntilOverviewCardsVisible(timeoutMs = 10_000L)
    }

    private fun waitUntilOverviewCardsVisible(timeoutMs: Long) {
        composeTestRule.waitUntil(timeoutMs) {
            composeTestRule
                .onAllNodesWithTag(TestTags.NOTES_GRID)
                .fetchSemanticsNodes()
                .isNotEmpty() &&
                composeTestRule
                    .onAllNodesWithTag(TestTags.NOTE_CARD)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
        }
    }

    private fun waitUntilEditorContentLoaded(
        scenario: LoadTestBenchmarkSpec.NoteScenario,
        timeoutMs: Long,
    ) {
        composeTestRule.waitUntil(timeoutMs) {
            val titleNodes =
                composeTestRule.onAllNodesWithTag(TestTags.NOTE_TITLE_INPUT).fetchSemanticsNodes()
            val titleLoaded = titleNodes.any { node ->
                node.config
                    .getOrNull(SemanticsProperties.EditableText)
                    ?.text
                    ?.contains(scenario.title) == true
            }
            if (!titleLoaded) return@waitUntil false

            when (scenario.type) {
                Type.NOTE ->
                    composeTestRule
                        .onAllNodesWithTag(TestTags.NOTE_BODY_INPUT)
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                Type.LIST ->
                    composeTestRule
                        .onAllNodesWithTag(TestTags.CHECKLIST_ITEM_INPUT)
                        .fetchSemanticsNodes()
                        .isNotEmpty()
            }
        }
    }

    private fun waitUntilNodeContainsText(
        node: SemanticsNodeInteraction,
        expectedSubstring: String,
        timeoutMs: Long,
    ) {
        composeTestRule.waitUntil(timeoutMs) {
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

    private fun elapsedMs(startNanos: Long): Double =
        (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000.0

    companion object {
        private const val ARG_NOTE_COUNT = "loadTestNotesCount"
        private const val ARG_ITERATIONS = "loadTestIterations"
        private const val ARG_BASELINE = "loadTestBaseline"
        private const val ARG_ENFORCE_BUDGETS = "loadTestEnforceBudgets"
    }
}
