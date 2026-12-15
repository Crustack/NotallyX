package com.philkes.notallyx.performance

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.philkes.notallyx.core.common.extensions.getCurrentFilesDirectory
import com.philkes.notallyx.core.common.extensions.getCurrentImagesDirectory
import com.philkes.notallyx.core.database.NotallyDatabase
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/** Android-specific wiring for the shared [LoadTestDatasetSeeder]. */
fun createAndroidLoadTestSeeder(
    context: Context,
    database: NotallyDatabase,
): LoadTestDatasetSeeder =
    LoadTestDatasetSeeder(
        database = database,
        imagesDir = context.getCurrentImagesDirectory(),
        filesDir = context.getCurrentFilesDirectory(),
        dbFile = context.getDatabasePath(NotallyDatabase.DATABASE_NAME),
        generateJpegImage = ::generateAndroidPatternedJpeg,
    )

private fun generateAndroidPatternedJpeg(target: File, seed: Int) {
    val width = 800
    val height = 600
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val rng = Random(seed * 997)

    val c1 = AndroidColor.rgb(40 + rng.nextInt(180), 40 + rng.nextInt(180), 40 + rng.nextInt(180))
    val c2 = AndroidColor.rgb(40 + rng.nextInt(180), 40 + rng.nextInt(180), 40 + rng.nextInt(180))
    val bgPaint =
        Paint().apply {
            shader =
                LinearGradient(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    c1,
                    c2,
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    repeat(60) {
        shapePaint.color =
            AndroidColor.argb(140, rng.nextInt(256), rng.nextInt(256), rng.nextInt(256))
        canvas.drawCircle(
            rng.nextFloat() * width,
            rng.nextFloat() * height,
            15f + rng.nextFloat() * 70f,
            shapePaint,
        )
    }
    val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 48f
        }
    canvas.drawText("NotallyX Load Img #$seed", 60f, height / 2f, textPaint)

    FileOutputStream(target).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out) }
    bitmap.recycle()
}

/**
 * Android reporter adapter around the shared [LoadTestMetricsCore] adding `dumpsys gfxinfo` frame
 * capture, Logcat output, Instrumentation status reporting, and `/sdcard/Download` persistence.
 */
class AndroidLoadTestMetrics(private val context: Context) {

    val core = LoadTestMetricsCore()

    fun record(metricName: String, durationMs: Double) = core.record(metricName, durationMs)

    fun resetGfxInfo(device: UiDevice) {
        runCatching { device.executeShellCommand("dumpsys gfxinfo ${context.packageName} reset") }
    }

    fun captureGfxInfo(device: UiDevice, phase: String): LoadTestMetricsCore.FrameTimingStats? {
        val raw =
            runCatching { device.executeShellCommand("dumpsys gfxinfo ${context.packageName}") }
                .getOrNull() ?: return null
        val stats = LoadTestMetricsCore.parseAndroidGfxInfo(phase, raw) ?: return null
        core.recordFrameTiming(stats)
        return stats
    }

    fun emitReport(
        device: UiDevice,
        seedSummary: LoadTestDatasetSeeder.SeedSummary,
        iterations: Int,
        buildType: String,
        baselineFile: File? = null,
    ): LoadTestMetricsCore.WrittenReports {
        val env =
            LoadTestMetricsCore.EnvironmentInfo(
                platform = "Android",
                deviceOrHost = "${Build.MANUFACTURER} ${Build.MODEL}",
                runtimeInfo = "API ${Build.VERSION.SDK_INT}",
                buildType = buildType,
                iterations = iterations,
            )
        val outDir =
            (context.getExternalFilesDir("load-test") ?: File(context.filesDir, "load-test"))
        val written =
            core.writeReports(
                outputDir = outDir,
                env = env,
                seed = seedSummary,
                baselineFile = baselineFile,
            )

        // Copy reports to /sdcard/Download/notallyx-load-test so they survive Test Orchestrator's
        // clearPackageData=true cleanup and can be pulled with `adb pull`.
        val persistentDir = "/sdcard/Download/notallyx-load-test"
        runCatching {
            device.executeShellCommand("mkdir -p $persistentDir")
            device.executeShellCommand(
                "cp ${written.markdownFile.absolutePath} $persistentDir/load-test-report.md"
            )
            device.executeShellCommand(
                "cp ${written.jsonFile.absolutePath} $persistentDir/load-test-report.json"
            )
        }

        written.markdown.lines().forEach { line -> Log.i(LoadTestMetricsCore.TAG, line) }
        Log.i(
            LoadTestMetricsCore.TAG,
            "Markdown report saved to: $persistentDir/load-test-report.md",
        )
        Log.i(LoadTestMetricsCore.TAG, "JSON report saved to: $persistentDir/load-test-report.json")

        val bundle = Bundle()
        bundle.putString("load_test_report_md", "$persistentDir/load-test-report.md")
        bundle.putString("load_test_report_json", "$persistentDir/load-test-report.json")
        bundle.putInt("dataset_total_notes", seedSummary.totalNotes)
        bundle.putLong("dataset_db_size_kb", seedSummary.dbSizeBytes / 1024L)
        core.computeStats().forEach { stat ->
            val verdict = written.budgetEvaluations[stat.name]?.status?.name ?: "-"
            bundle.putString(
                "metric_${stat.name}_ms",
                "p50=${LoadTestMetricsCore.fmt(stat.p50Ms)} min=${LoadTestMetricsCore.fmt(stat.minMs)} " +
                    "max=${LoadTestMetricsCore.fmt(stat.maxMs)} verdict=$verdict",
            )
        }
        core.recordedFrameTimings().forEach { gfx ->
            bundle.putString(
                "gfx_${gfx.phase}",
                "frames=${gfx.totalFrames} janky=${gfx.jankyFrames}(${LoadTestMetricsCore.fmt(gfx.jankyPercent)}%) " +
                    "p95=${gfx.p95FrameMs?.let(LoadTestMetricsCore::fmt) ?: "n/a"}ms",
            )
        }
        InstrumentationRegistry.getInstrumentation().sendStatus(Activity.RESULT_OK, bundle)
        return written
    }
}
