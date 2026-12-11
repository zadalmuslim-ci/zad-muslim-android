/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Diagnostic: runs the app's own startup check and prints every failing check by name. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class SelfCheckDiagnosticsTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun on() { Startup.auto = true } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun startupCheckNamesTheFailures() {
        for (i in 0 until 400) { if (StatusReport.startup != null) break; Thread.sleep(100) }
        val r = SelfCheck.last ?: StatusReport.startup
        println("SELFCHECK_DIAG cycles=${r?.cycles} passed=${r?.passedCycles} checks=${r?.checks} failed=${r?.failed} score=${r?.score}")
        println("SELFCHECK_FAILED_BY_NAME=" + (r?.failedByName?.entries?.joinToString(" | ") { "${it.key}=${it.value}" } ?: "none"))
        println("SELFCHECK_FIRST=" + (r?.firstFailures?.joinToString(" , ") ?: "none"))
    }
}
