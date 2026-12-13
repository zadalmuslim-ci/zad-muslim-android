/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import java.io.File

/**
 * Alert drift log + self-repair compensation (user request 22:36).
 * Keeps the last 10 alerts (scheduled vs actual, second precision), detects a stable drift pattern,
 * and compensates the SCHEDULING INSTANT only. The computed prayer time itself never changes.
 * Compensation beyond MAX_COMP stops adjusting and asks the UI to notify the user instead of creeping.
 * Every adjustment is appended to the repair log with its reason. Pure logic is JVM-testable.
 */
object DriftGuard {
    const val MAX_ENTRIES = 10
    const val MIN_SAMPLE = 5
    const val STABLE_SPREAD_MS = 30_000L
    const val MAX_COMP_MS = 120_000L
    /** Adjustment lines kept in the log. The drift entries already cap at MAX_ENTRIES. */
    const val MAX_ADJUSTMENTS = 100

    class Entry(val scheduled: Long, val actual: Long) { val drift: Long get() = actual - scheduled }
    class Adjustment(val at: Long, val compMillis: Long, val reason: String)
    class State(val entries: List<Entry>, val compMillis: Long, val stopped: Boolean, val reason: String)

    /** Analyze the last entries. Stable one-sided drift -> compensate by the median; unstable -> 0; beyond cap -> stop. */
    fun analyze(entries: List<Entry>): State {
        val e = entries.takeLast(MAX_ENTRIES)
        if (e.size < MIN_SAMPLE) return State(e, 0, false, "few_samples")
        val ds = e.map { it.drift }.sorted()
        val spread = ds.last() - ds.first()
        if (spread > STABLE_SPREAD_MS) return State(e, 0, false, "unstable_drift")
        val med = ds[ds.size / 2]
        if (med == 0L) return State(e, 0, false, "no_drift")
        if (kotlin.math.abs(med) > MAX_COMP_MS) return State(e, 0, true, "drift_beyond_cap")
        return State(e, med, false, "stable_drift")
    }

    /**
     * اللحظة اللي بتتسلّم لـ`AlarmScheduler`. وقت الصلاة نفسه ما بيتغيّرش أبدًا.
     *
     * **القاعدة الحاكمة (قرار main 2026-12-13): المنبّه ما بيضربش قبل وقت الصلاة المحسوب، بأي مقدار.**
     * النسخة القديمة كانت بتقدّم المنبّه بمقدار `compMillis` لما الجهاز يتأخر — يعني منبّه فجر **قبل**
     * الفجر، والصلاة قبل دخول الوقت غير صحيحة. التعويض بقى في اتجاه واحد بس:
     *  · `compMillis >= 0` (جهاز بيتأخر) ⇒ **صفر تقديم**، المنبّه على الوقت المحسوب بالظبط.
     *  · `compMillis < 0` (جهاز بيضرب بدري) ⇒ بيتأخّر بمقدار |comp| — متأخر مسموح، بدري ممنوع.
     *  · و[now] حارس إضافي: أي لحظة بقت في الماضي بترجع للوقت المحسوب.
     */
    fun adjustTrigger(prayerTimeMillis: Long, compMillis: Long, now: Long = Long.MIN_VALUE): Long {
        if (compMillis >= 0L) return prayerTimeMillis
        val t = prayerTimeMillis - compMillis
        if (now != Long.MIN_VALUE && t <= now) return prayerTimeMillis
        return t
    }

    /** File-backed log: "D|<scheduled>|<actual>" drift lines and "A|<at>|<comp>|<reason>" adjustment lines, last 10 drift entries kept. */
    class Store(private val file: File) {
        fun load(): Pair<List<Entry>, List<Adjustment>> {
            if (!file.isFile) return Pair(emptyList(), emptyList())
            val es = ArrayList<Entry>(); val as_ = ArrayList<Adjustment>()
            for (l in file.readLines()) {
                val p = l.split("|")
                if (p.size == 3 && p[0] == "D") {
                    val s = p[1].toLongOrNull(); val a = p[2].toLongOrNull()
                    if (s != null && a != null) es.add(Entry(s, a))
                } else if (p.size == 4 && p[0] == "A") {
                    val at = p[1].toLongOrNull(); val c = p[2].toLongOrNull()
                    if (at != null && c != null) as_.add(Adjustment(at, c, p[3]))
                }
            }
            return Pair(es.takeLast(MAX_ENTRIES), as_)
        }
        private fun save(es: List<Entry>, as_: List<Adjustment>): Boolean {
            try {
                val sb = StringBuilder()
                for (e in es.takeLast(MAX_ENTRIES)) sb.append("D|").append(e.scheduled).append('|').append(e.actual).append('\n')
                // Adjustments are history, not state: keep the last 100 lines so the file cannot grow forever
                // (one line per fire would be ~1825 lines a year).
                for (a in as_.takeLast(MAX_ADJUSTMENTS)) sb.append("A|").append(a.at).append('|').append(a.compMillis).append('|').append(a.reason).append('\n')
                AtomicIo.writeText(file, sb.toString())
                return true
            } catch (e: Throwable) { ErrLog.log("ERR", "save " + e.javaClass.simpleName); WriteFaults.fail("drift"); return false }

        }
        /** Record one fired alert and re-analyze. The adjustment, if any, is logged with its reason. */
        fun recordAndAnalyze(scheduled: Long, actual: Long, now: Long): State {
            val (es, as_) = load()
            val all = (es + Entry(scheduled, actual)).takeLast(MAX_ENTRIES)
            val st = analyze(all)
            val adj = ArrayList(as_)
            if (st.compMillis != 0L) adj.add(Adjustment(now, st.compMillis, st.reason))
            if (st.stopped) adj.add(Adjustment(now, 0, "stopped:" + st.reason))
            save(all, adj)
            return st
        }
    }
}
