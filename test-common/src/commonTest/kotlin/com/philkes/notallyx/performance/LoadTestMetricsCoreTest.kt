package com.philkes.notallyx.performance

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadTestMetricsCoreTest {

    private fun sampleSeed() =
        LoadTestDatasetSeeder.SeedSummary(
            totalNotes = 1000,
            activeNotes = 920,
            archivedNotes = 40,
            deletedNotes = 40,
            textNotes = 699,
            checklistNotes = 301,
            shortTextNotes = 347,
            mediumTextNotes = 251,
            longTextNotes = 101,
            notesWithImages = 167,
            totalImageAttachments = 422,
            notesWithFiles = 101,
            totalFileAttachments = 207,
            notesWithReminders = 129,
            totalReminders = 172,
            labelCount = 40,
            dbSizeBytes = 4_500_000L,
            mediaDiskBytes = 800_000L,
            seedDurationMs = 950L,
        )

    private fun desktopEnv() =
        LoadTestMetricsCore.EnvironmentInfo(
            platform = "Desktop",
            deviceOrHost = "Linux x86_64",
            runtimeInfo = "JVM 17",
            buildType = "desktop-load",
            iterations = 3,
        )

    @Test
    fun computeStats_calculatesPercentilesAndAverages() {
        val core = LoadTestMetricsCore()
        listOf(100.0, 400.0, 200.0, 300.0, 500.0).forEach { core.record("open_note", it) }

        val stats = core.computeStats()
        assertEquals(1, stats.size)
        val open = stats.first()
        assertEquals("open_note", open.name)
        assertEquals(100.0, open.minMs, 0.01)
        assertEquals(300.0, open.p50Ms, 0.01)
        assertEquals(500.0, open.p95Ms, 0.01)
        assertEquals(500.0, open.maxMs, 0.01)
        assertEquals(300.0, open.avgMs, 0.01)
    }

    @Test
    fun parseAndroidGfxInfo_extractsFrameMetrics() {
        val sample =
            """
            Total frames rendered: 33
            Janky frames: 26 (78.8%)
            50th percentile: 101ms
            90th percentile: 250ms
            95th percentile: 350ms
            99th percentile: 400ms
            """
                .trimIndent()

        val parsed = LoadTestMetricsCore.parseAndroidGfxInfo("overview_scroll", sample)
        assertNotNull(parsed)
        assertEquals(33, parsed!!.totalFrames)
        assertEquals(26, parsed.jankyFrames)
        assertEquals(78.8, parsed.jankyPercent, 0.01)
        assertEquals(101.0, parsed.p50FrameMs!!, 0.01)
        assertEquals(350.0, parsed.p95FrameMs!!, 0.01)
    }

    @Test
    fun budgetsAndBottleneckDiagnostics_flagWarnFailAndBreakdowns() {
        val core = LoadTestMetricsCore()
        core.record("app_launch_cold_to_first_cards", 1_550.0) // WARN (>1200)
        core.record(LoadTestDatabaseProbes.METRIC_DB_OVERVIEW_QUERY, 180.0) // WARN (>120)
        core.record("short_note__edit_input_latency", 50.0) // PASS
        core.record("long_note_20kb__edit_input_latency", 420.0) // FAIL (>350)

        val evals =
            LoadTestPerformanceBudgets.evaluate(
                core.computeStats(),
                LoadTestPerformanceBudgets.Profile.DESKTOP,
            )
        assertEquals(
            LoadTestPerformanceBudgets.Status.WARN,
            evals["app_launch_cold_to_first_cards"]?.status,
        )
        assertEquals(
            LoadTestPerformanceBudgets.Status.PASS,
            evals["short_note__edit_input_latency"]?.status,
        )
        assertEquals(
            LoadTestPerformanceBudgets.Status.FAIL,
            evals["long_note_20kb__edit_input_latency"]?.status,
        )

        val failureMsg = LoadTestMetricsCore.formatBudgetFailures(evals)
        assertNotNull(failureMsg)
        assertTrue(failureMsg!!.contains("long_note_20kb__edit_input_latency"))

        val md = core.buildMarkdownReport(desktopEnv(), sampleSeed())
        assertTrue(md.contains("Bottleneck Breakdown & Diagnosis:"))
        assertTrue(md.contains("HOTSPOT: rich-text BasicTextField layout"))
        assertTrue(md.contains("FAIL (>350.0)"))
    }

    @Test
    fun baselineComparison_parsesPreviousJsonAndComputesDeltas() {
        val tempDir =
            File(System.getProperty("java.io.tmpdir"), "lt-core-test-${System.nanoTime()}")
        try {
            val baseCore = LoadTestMetricsCore()
            baseCore.record("short_note__open_to_visible", 200.0)
            val baseWritten = baseCore.writeReports(tempDir, desktopEnv(), sampleSeed(), "baseline")

            val newCore = LoadTestMetricsCore()
            newCore.record("short_note__open_to_visible", 150.0)
            val newWritten =
                newCore.writeReports(
                    tempDir,
                    desktopEnv(),
                    sampleSeed(),
                    "current",
                    baselineFile = baseWritten.jsonFile,
                )

            assertNull(LoadTestMetricsCore.formatBudgetFailures(newWritten.budgetEvaluations))
            assertTrue(newWritten.markdown.contains("-50.0 (-25.0%)"))
            assertTrue(newWritten.json.contains("\"deltaPercent\": -25.0"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
