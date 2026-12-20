/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * One number, measured: how long the user-visible "full check" takes on a JVM with the shipped data.
 * The number is printed as SELFCHECK_MS= so it can be read from the XML instead of guessed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SelfCheckTimingTest {
    @Test fun runThirtyCycles() {
        Startup.auto = false
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val init = DataStore.init(ctx)
        println("DATASTORE restored=${init.restored.size} served=${init.servedFromOriginal.size} unrecoverable=${init.unrecoverable.size}")
        val t0 = System.nanoTime()
        val r = SelfCheck.run(30, ctx)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("SELFCHECK_MS=$ms cycles=${r.cycles} passedCycles=${r.passedCycles} checks=${r.checks} failed=${r.failed} contentChecks=${r.contentChecks}")
        assertTrue("cycles must be 30 but was ${r.cycles}", r.cycles == 30)
    }
}
