/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** DriftGuard: zero drift, constant drift, random drift, stop condition, log limits and persistence. */
class DriftGuardTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val COMP_MS = 45_000L
        const val BACK_MS = 20_000L
    }
    private fun entries(driftMs: Long, n: Int, base: Long = 1_800_000_000_000L) =
        (0 until n).map { DriftGuard.Entry(base + it * 86_400_000L, base + it * 86_400_000L + driftMs) }

    @Test fun zeroDriftNoCompensation() {
        val st = DriftGuard.analyze(entries(0, 10))
        assertEquals(0L, st.compMillis); assertFalse(st.stopped); assertEquals("no_drift", st.reason)
    }

    @Test fun constantDriftCompensatesAndImproves() {
        val st = DriftGuard.analyze(entries(COMP_MS, 10))
        assertEquals(COMP_MS, st.compMillis); assertFalse(st.stopped); assertEquals("stable_drift", st.reason)
        // verify improvement: with the trigger moved earlier by comp, a constant 45s late delivery lands exactly on time
        val prayer = 1_800_000_000_000L
        val actual = DriftGuard.adjustTrigger(prayer, st.compMillis) + COMP_MS
        assertEquals(prayer, actual)
    }

    @Test fun constantNegativeDriftCompensatesLater() {
        val st = DriftGuard.analyze(entries(-BACK_MS, 7))
        assertEquals(-BACK_MS, st.compMillis)
        val prayer = 1_800_000_000_000L
        val actual = DriftGuard.adjustTrigger(prayer, st.compMillis) - BACK_MS
        assertEquals(prayer, actual)
    }

    @Test fun randomDriftNoCompensation() {
        val es = (0 until 10).map { DriftGuard.Entry(1_000L + it * 1000, 1_000L + it * 1000 + (if (it % 2 == 0) 90_000L else -70_000L)) }
        val st = DriftGuard.analyze(es)
        assertEquals(0L, st.compMillis); assertFalse(st.stopped); assertEquals("unstable_drift", st.reason)
    }

    @Test fun stopWhenBeyondCap() {
        val st = DriftGuard.analyze(entries(180_000, 10))
        assertEquals(0L, st.compMillis); assertTrue(st.stopped); assertEquals("drift_beyond_cap", st.reason)
    }

    @Test fun fewSamplesNoCompensation() {
        val st = DriftGuard.analyze(entries(COMP_MS, 4))
        assertEquals(0L, st.compMillis); assertEquals("few_samples", st.reason)
    }

    @Test fun keepsLastTenAndPersistsWithReasons() {
        val f = File.createTempFile("drift", ".log"); f.delete()
        val store = DriftGuard.Store(f)
        var st: DriftGuard.State? = null
        for (i in 0 until 12) st = store.recordAndAnalyze(1_800_000_000_000L + i * 86_400_000L, 1_800_000_045_000L + i * 86_400_000L, 1_800_000_100_000L + i)
        assertEquals(10, st!!.entries.size)
        assertEquals(COMP_MS, st.compMillis)
        val (es, as_) = store.load()
        assertEquals(10, es.size)
        assertTrue(as_.isNotEmpty())
        assertEquals(COMP_MS, as_[0].compMillis)
        assertEquals("stable_drift", as_[0].reason)
        f.delete()
    }

    @Test fun stopIsLoggedWithReason() {
        val f = File.createTempFile("drift", ".log"); f.delete()
        val store = DriftGuard.Store(f)
        var st: DriftGuard.State? = null
        for (i in 0 until 6) st = store.recordAndAnalyze(1_800_000_000_000L + i, 1_800_000_300_000L + i, 1_800_000_400_000L + i)
        assertTrue(st!!.stopped)
        val (_, as_) = store.load()
        assertTrue(as_.any { it.reason == "stopped:drift_beyond_cap" })
        f.delete()
    }
}
