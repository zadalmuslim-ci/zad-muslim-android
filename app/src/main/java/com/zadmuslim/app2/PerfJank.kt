/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Activity
import androidx.metrics.performance.FrameData
import androidx.metrics.performance.JankStats
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * عدّاد التقطيع داخل التطبيق: كل إطار، على أي شاشة، بيتحسب في ميزانية ١٦٫٧ مللي.
 *
 * ليه ده مش زي `Perf.record`: العتبة اللي هناك ٣٠٠ مللي، يعني بتشوف التجميد الواضح بس
 * ومش شايفة تقطيع ١٧-٣٣ مللي — وهو اللي المستخدم بيحسّه «مش ناعم». العدّاد ده بيحسب
 * كل إطار في هيستوجرام بدقة مللي، فبيطلّع p50/p90/p99 ونسبة التقطيع من غير ما يمسك
 * مئات الأرقام في الذاكرة.
 *
 * تكلفة الإطار الواحد: بحث في خريطة + ٤ عدّادات + خانة في مصفوفة. صفر تخصيص بعد أول
 * إطار لكل شاشة، صفر قراءة/كتابة ملف، ومفيش أي نداء شبكة.
 *
 * التشغيل: [attach] من `MainActivity.onCreate`، و[detach] من `onDestroy`،
 * و[screen] كل ما الشاشة تتغيّر.
 */
object PerfJank {

    /** ميزانية الإطار على ٦٠ هرتز. */
    const val BUDGET_MS = 16.7

    /** إطار «وحش» — فوق ٣٢ مللي يعني فاتت دورتين. */
    const val BAD_MS = 32.0

    /** هيستوجرام بدقة مللي واحد: خانة ٠ = أقل من ١ مللي … خانة ٣٩٩ = ٣٩٩ مللي فأكتر. */
    private const val BUCKETS = 400

    class Screen(val name: String) {
        val frames = AtomicInteger()
        val janky = AtomicInteger()
        val bad = AtomicInteger()
        val maxMs = AtomicLong()
        private val buckets = IntArray(BUCKETS)

        fun add(ms: Double) {
            frames.incrementAndGet()
            if (ms > BUDGET_MS) janky.incrementAndGet()
            if (ms > BAD_MS) bad.incrementAndGet()
            val b = ms.toInt().coerceIn(0, BUCKETS - 1)
            synchronized(buckets) { buckets[b]++ }
            var cur = maxMs.get()
            val v = (ms * 100).toLong()
            while (v > cur && !maxMs.compareAndSet(cur, v)) cur = maxMs.get()
        }

        /** مئين بالمللي. بيرجّع null لو مفيش إطار واحد — مش صفر. */
        fun percentile(q: Double): Double? {
            val total = frames.get()
            if (total <= 0) return null
            val want = (total * q).toInt().coerceAtLeast(1)
            var seen = 0
            synchronized(buckets) {
                for (i in buckets.indices) {
                    seen += buckets[i]
                    if (seen >= want) return i.toDouble()
                }
            }
            return (BUCKETS - 1).toDouble()
        }

        fun line(): String {
            val n = frames.get()
            if (n <= 0) return "$name: مش مقيس (صفر إطار)"
            val jp = 100.0 * janky.get() / n
            val bp = 100.0 * bad.get() / n
            return "$name: إطارات=$n · تقطيع=${janky.get()} (${fmt(jp)}%) · >${BAD_MS.toInt()}مللي=${bad.get()} (${fmt(bp)}%)" +
                " · p50=${percentile(0.50)} · p90=${percentile(0.90)} · p99=${percentile(0.99)} · أقصى=${fmt(maxMs.get() / 100.0)}مللي"
        }
    }

    private val screens = ConcurrentHashMap<String, Screen>()

    @Volatile
    private var stats: JankStats? = null

    @Volatile
    private var trackedWindow: android.view.Window? = null

    @Volatile
    private var current: String = "startup"

    /** يتنادى من `onCreate` لكل نشاط. لو النشاط اتغيّر (دوران)، الملتقط القديم يتقفل ويتعمل
     *  واحد جديد على النافذة الجديدة — من غير `onDestroy` ده بيشيل تسريب النشاط القديم. */
    fun attach(activity: Activity) {
        val w = activity.window ?: return
        if (stats != null && trackedWindow === w) {
            stats?.isTrackingEnabled = true
            return
        }
        // 2026-12-13 (سقوط مقيس في مصفوفة الـEmulator): `JankStats.createAndTrack` بيرمي
        // IllegalStateException لو النافذة لسه بلا DecorView، و`onCreate` بيسبق تركيب الديكور.
        // الدليل بالحرف: window.peekDecorView() is null: JankStats can only be created with a Window
        // that has a non-null DecorView. التأجيل بدل الرمي — والنداء من أي مكان يبقى آمن.
        if (w.peekDecorView() == null) {
            w.decorView.post { attach(activity) }
            return
        }
        stats?.isTrackingEnabled = false
        trackedWindow = w
        stats = JankStats.createAndTrack(w) { frame -> onFrame(frame) }
    }

    /** من `onDestroy`: من غير كده الملتقط بيفضل شايل النشاط. */
    fun detach() {
        stats?.isTrackingEnabled = false
        stats = null
    }

    /** اسم الشاشة الحالية. بيتنادى من مكان واحد في التنقل. */
    fun screen(name: String) {
        if (name.isNotEmpty()) current = name
    }

    fun currentScreen(): String = current

    /** internal عشان التست على الـJVM ينادي إطار من غير Android runtime. */
    internal fun onFrame(frame: FrameData) {
        val ms = frame.frameDurationUiNanos / 1_000_000.0
        screens.getOrPut(current) { Screen(current) }.add(ms)
    }

    /** تقرير نصي — للقراءة، مش للتحليل الآلي. */
    fun report(): String {
        if (screens.isEmpty()) return "مفيش إطار واحد اتقاس"
        return screens.values.sortedByDescending { it.janky.get() }.joinToString("\n") { it.line() }
    }

    /** نسخة للجداول: اسم الشاشة وكل رقم في عمود. */
    fun rows(): List<String> = screens.values.sortedBy { it.name }.map { s ->
        val n = s.frames.get().coerceAtLeast(1)
        listOf(
            s.name,
            s.frames.get().toString(),
            fmt(100.0 * s.janky.get() / n),
            s.bad.get().toString(),
            fmt(s.percentile(0.50) ?: -1.0),
            fmt(s.percentile(0.90) ?: -1.0),
            fmt(s.percentile(0.99) ?: -1.0),
            fmt(s.maxMs.get() / 100.0),
        ).joinToString("\t")
    }

    /**
     * كتابة التقرير على القرص. **ممنوع تنادي عليها من الـmain**: بتعمل I/O.
     * النداء المتوقع من شاشة التشخيص على خيط خلفي، أو من `PeriodicCheck`.
     */
    fun writeReport(file: File): Boolean {
        val header = "screen\tframes\tjank_pct\tover_32ms\tp50_ms\tp90_ms\tp99_ms\tmax_ms\n"
        val ok = Guard.safe("perf-report", false) { AtomicIo.write(file, (header + rows().joinToString("\n") + "\n").toByteArray(Charsets.UTF_8)); true }
        if (!ok) WriteFaults.fail("perf-report")
        return ok
    }

    private fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
}
