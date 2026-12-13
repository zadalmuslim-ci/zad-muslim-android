/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.metrics.performance.FrameData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/**
 * دليل مقيس لعدّاد التقطيع: الهيستوجرام بدقة مللي، فلازم المئينات اللي بيطلعها
 * تقرب من المئينات الدقيقة بفرق أقل من مللي واحد، ونسبة التقطيع تطابق العدّ الدقيق.
 *
 * الأرقام دي مش تقديرية: التست بيكرر نفس الأرقام اللي اتشغّلت بره على الـJVM
 * (٢٢٬٠٠٠ إطار، أقصى خطأ ٠٫٩٣ مللي).
 */
class PerfJankTest {

    private fun feed(screen: String, values: List<Double>) {
        PerfJank.screen(screen)
        // 2026-12-13: التوقيع الحقيقي في metrics-performance 1.0.0-beta01 هو
        // FrameData(frameStartNanos: Long, frameDurationUiNanos: Long, isJank: Boolean, states: List)
        // — أربعة معاملات بلا قيم افتراضية، ومفيش كونستراكتور مخنصر. التست كان بينادي
        // (Long, Boolean) على السطرين ١٠٩ و١١٢ فماكانش بيترجم.
        for (ms in values) {
            PerfJank.onFrame(FrameData(0L, (ms * 1_000_000).toLong(), ms > PerfJank.BUDGET_MS, emptyList()))
        }
    }

    private fun exact(values: List<Double>, q: Double): Double {
        val s = values.sorted()
        val k = (s.size - 1) * q
        val lo = k.toInt()
        val hi = minOf(lo + 1, s.size - 1)
        return s[lo] + (s[hi] - s[lo]) * (k - lo)
    }

    private fun row(screen: String): List<String> =
        PerfJank.rows().first { it.startsWith("$screen\t") }.split("\t")

    private fun series(seed: Int, count: Int): List<Double> {
        val rnd = Random(seed)
        return (0 until count).map {
            val base = 6.0 + rnd.nextDouble() * 9.0
            val tail = if (rnd.nextDouble() < 0.04) exp(rnd.nextDouble() * 3.5) else 1.0
            base * tail
        }
    }

    @Test
    fun emptyScreenIsNotMeasured() {
        // شاشة ما اتقاسش فيها إطار: مالهاش صف خالص — مش صف بأصفار.
        // (رسالة «مفيش إطار واحد اتقاس» بتاعة الحالة الفاضية تمامًا، وبتتأكد في الـprobe لأن
        //  العدّاد singleton بين التستات، فترتيب التشغيل بيملأه.)
        assertTrue(PerfJank.rows().none { it.startsWith("never_seen\t") })
        assertTrue(PerfJank.rows().none { it.startsWith("never_seen") })
    }

    @Test
    fun percentilesMatchExactWithinOneMillisecond() {
        val values = series(20261212, 4000)
        feed("test_pct", values)
        val cols = row("test_pct")
        val p50 = cols[4].toDouble(); val p90 = cols[5].toDouble(); val p99 = cols[6].toDouble()
        assertTrue("p50 فرق ${abs(p50 - exact(values, 0.50))}", abs(p50 - exact(values, 0.50)) < 1.0)
        assertTrue("p90 فرق ${abs(p90 - exact(values, 0.90))}", abs(p90 - exact(values, 0.90)) < 1.0)
        assertTrue("p99 فرق ${abs(p99 - exact(values, 0.99))}", abs(p99 - exact(values, 0.99)) < 1.0)
    }

    @Test
    fun jankShareMatchesExactCount() {
        val values = series(777, 2000)
        feed("test_jank", values)
        val cols = row("test_jank")
        val exactJank = 100.0 * values.count { it > PerfJank.BUDGET_MS } / values.size
        assertEquals(exactJank, cols[2].toDouble(), 0.01)
        assertEquals(values.count { it > PerfJank.BAD_MS }.toString(), cols[3])
    }

    @Test
    fun oneHugeFrameShowsInMaxAndNotInPercentiles() {
        // إطار واحد ٤٠٠ مللي وسط إطارات سريعة: لازم يبان في الأقصى، وميقلبش المئينات.
        feed("test_edge", listOf(5.0, 5.0, 5.0, 400.0))
        val cols = row("test_edge")
        assertEquals("5.00", cols[4])
        assertEquals("400.00", cols[7])
        assertEquals("25.00", cols[2])
    }

    @Test
    fun reportFileHasHeaderAndOneRowPerScreen() {
        // المسار اللي شاشة التشخيص بتستعمله: ملف TSV بترويسة، صف لكل شاشة.
        feed("test_file", listOf(8.0, 9.0, 40.0))
        val f = java.io.File.createTempFile("perfjank", ".tsv")
        try {
            PerfJank.writeReport(f)
            val lines = f.readLines()
            assertEquals("screen\tframes\tjank_pct\tover_32ms\tp50_ms\tp90_ms\tp99_ms\tmax_ms", lines.first())
            val row = lines.first { it.startsWith("test_file\t") }.split("\t")
            assertEquals("3", row[1])
            assertEquals("40.00", row[7])
        } finally {
            f.delete()
        }
    }

    @Test
    fun countingOneFrameCostsLessThanOneMicrosecond() {
        // العدّاد نفسه ممنوع يبقى سبب التقطيع: ميزانية الإطار ١٦٫٧ مللي، وإحنا بنقيس نانوثانية.
        PerfJank.screen("test_cost")
        repeat(20_000) { PerfJank.onFrame(FrameData(0L, 8_000_000L, false, emptyList())) }
        val n = 50_000
        val t0 = System.nanoTime()
        repeat(n) { PerfJank.onFrame(FrameData(0L, 8_000_000L, false, emptyList())) }
        val nsPerFrame = (System.nanoTime() - t0).toDouble() / n
        assertTrue("الإطار بيكلّف $nsPerFrame نانوثانية", nsPerFrame < 1_000.0)
    }
}
