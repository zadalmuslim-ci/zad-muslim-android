/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Diagnostic only: how long Packs.init actually takes on this box (JVM, not a device). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class PacksTimingProbeTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val PACK_INIT_BUDGET_MS = 60_000L
    }
    @Test fun measurePackInit() {
        val ctx = RuntimeEnvironment.getApplication()
        val t0 = System.currentTimeMillis()
        Packs.init(ctx)
        val t1 = System.currentTimeMillis()
        println("PROBE pack_init_ms=${t1-t0} ready=${Packs.ready} corpusReady=${Packs.corpusReady} mode=${Packs.mode}")
        org.junit.Assert.assertTrue("packs never became ready", Packs.ready)
        org.junit.Assert.assertTrue("pack init took ${t1-t0} ms, over the 60 s budget", t1-t0 < PACK_INIT_BUDGET_MS)
    }
}
