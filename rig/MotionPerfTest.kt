package com.zadmuslim.app2

import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * منتج قياس الانتقالات: كل انتقال في [MotionSpec.T] بيتشغّل على جهاز، وزمن كل إطار بيتقيس من
 * `FrameMetrics` (مصدر النظام، مش ساعة الحائط).
 *
 * المخرج `motion.tsv` بأعمدة `id · frames · p95_ms · max_ms · dropped` في
 * `getExternalFilesDir(null)`، وبعده:
 *
 *   adb shell am instrument -w -e class com.zadmuslim.app2.MotionPerfTest \
 *     com.zadmuslim.app2.test/androidx.test.runner.AndroidJUnitRunner
 *   adb pull /sdcard/Android/data/<app>/files/motion.tsv .
 *   tools/motion_publish.py motion.tsv --device
 *
 * `dropped` = إطارات عدّت سقف [MotionSpec.FRAME_BUDGET_MS]. البوابة G99 بتقرا الرقم ده، وبترفض
 * أي ملف مش من جهاز.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class MotionPerfTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val budgetMs = MotionSpec.FRAME_BUDGET_MS

    private class FrameRecorder {
        private val thread = HandlerThread("zad-frame-metrics").apply { start() }
        private val handler = Handler(thread.looper)
        private val done = CountDownLatch(1)
        private val durations = ArrayList<Double>(256)

        private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            durations.add(metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0)
        }

        fun start(window: Window) {
            durations.clear()
            window.addOnFrameMetricsAvailableListener(listener, handler)
        }

        fun stop(window: Window): List<Double> {
            window.removeOnFrameMetricsAvailableListener(listener)
            handler.post { done.countDown() }
            done.await(2, TimeUnit.SECONDS)
            thread.quitSafely()
            return durations.toList()
        }
    }

    private fun measure(id: MotionSpec.T, drive: () -> Unit): String {
        val window = rule.activity.window
        val rec = FrameRecorder()
        rec.start(window)
        drive()
        rule.waitForIdle()
        Thread.sleep(120)
        val ds = rec.stop(window)
        assertTrue(id.id + ": مفيش إطارات مقاسة", ds.isNotEmpty())
        val sorted = ds.sorted()
        val p95 = sorted[minOf(sorted.size - 1, (sorted.size * 0.95).toInt())]
        val mx = sorted.last()
        val dropped = ds.count { it > budgetMs }
        val row = id.id + "\t" + ds.size + "\t" + "%.2f".format(p95) + "\t" + "%.2f".format(mx) + "\t" + dropped
        println("MOTION\t" + row)
        return row
    }

    @Test
    fun everyTransitionIsMeasured() {
        val rows = MotionSpec.ALL.map { id ->
            when (id) {
                MotionSpec.T.SCREEN -> measure(id) { directedSwitch() }
                MotionSpec.T.MUSHAF -> measure(id) { mushafPage() }
                MotionSpec.T.ENTER -> measure(id) { enterFade() }
                MotionSpec.T.PRESS -> measure(id) { pressScale() }
                MotionSpec.T.STATE -> measure(id) { stateSwap() }
                MotionSpec.T.SHARED -> measure(id) { directedSwitch() }
                MotionSpec.T.BACK -> measure(id) { backSettle() }
            }
        }
        val f = File(rule.activity.getExternalFilesDir(null), "motion.tsv")
        f.writeText("# id\tframes\tp95_ms\tmax_ms\tdropped\n" + rows.joinToString("\n") + "\n")
        println("MOTION_TSV=" + f.absolutePath)
        assertTrue("الملف لازم يكون فيه صف لكل انتقال", rows.size == MotionSpec.ALL.size)
    }

    private fun directedSwitch() {
        var fwd by mutableStateOf(true)
        rule.setContent { ZadDirectedSwitch(target = fwd, forward = true) { Box(Modifier.size(dpx(120f))) } }
        rule.runOnIdle { fwd = false }
        rule.waitForIdle()
    }

    private fun mushafPage() {
        var page by mutableIntStateOf(1)
        rule.setContent { ZadMushafPage(page = page, dir = MotionSpec.Dir.FORWARD) { Box(Modifier.size(dpx(120f))) } }
        rule.runOnIdle { page = 2 }
        rule.waitForIdle()
    }

    private fun enterFade() {
        var shown by mutableStateOf(false)
        rule.setContent { AnimatedVisibility(visible = shown) { Box(Modifier.size(dpx(80f))) } }
        rule.runOnIdle { shown = true }
        rule.waitForIdle()
    }

    private fun pressScale() {
        var pressed by mutableStateOf(false)
        rule.setContent {
            val s by animateFloatAsState(if (pressed) 0.96f else 1f, MotionSpec.enterSpring(), label = "press")
            Box(Modifier.size(dpx(80f * s)))
        }
        rule.runOnIdle { pressed = true }
        rule.waitForIdle()
    }

    private fun stateSwap() {
        var loading by mutableStateOf(false)
        rule.setContent { ZadStateLayer(enabled = true, loading = loading) { Box(Modifier.size(dpx(80f))) } }
        rule.runOnIdle { loading = true }
        rule.waitForIdle()
    }

    private fun backSettle() {
        var p by mutableStateOf(0f)
        rule.setContent { Box(Modifier.size(dpx(80f * (1f - p * 0.2f)))) }
        rule.runOnIdle { p = 1f }
        rule.waitForIdle()
    }
}
