/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class StartupTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun on() { Startup.auto = true } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun startupFullCheckRunsAutomaticallyAndStatusIsReadable() {
        for (i in 0 until 200) { if (StatusReport.startup != null) break; Thread.sleep(100) }
        val s = StatusReport.startup!!; println("STARTUP_CHECK cycles=${s.cycles} passed=${s.passedCycles} checks=${s.checks} failed=${s.failed} ms=${s.ms} score=${s.score}")
        assertEquals(30, s.cycles)
        // The checks below ask the platform, not the content: a debug Robolectric JVM is unsigned, debuggable,
        // has no sealed keys and cannot meet a phone-speed threshold. They fail here by construction and pass on a
        // signed release device. Every other check must be green: any new failure is a content or logic defect and
        // this assertion names it.
        // 2026-12-11 (قرار المالك): perm_declared اتشالت من القائمة — الفحص بقى بيشتق من AppPermissions.kt
        // وبقى بيعدّي، وكان وجوده هنا هو اللي بيخفي إنه كان بيفشل على صلاحية صحيحة (٤ في المانيفست و٣ متوقعة).
        val env = setOf("signature", "sec_signature_scheme", "sec_keys_sealed", "pack_key", "sec_debuggable",
            "sec_exported", "sec_allow_backup", "sec_storage_clean", "speed_open_small")
        val notEnv = s.failedByName.filterKeys { it !in env }
        assertEquals("content checks must all pass, failed=${notEnv}", emptyMap<String, Int>(), notEnv)
        assertEquals("the only failures allowed here are the platform checks", emptySet<String>(), s.failedByName.keys - env)
        // The load runs on its own thread: the home list only exists once Data.ready flips and Compose recomposes.
        // Scrolling before that finds no scrollable node at all, which is a timing defect in the test, not the app.
        rule.waitUntil(30000) { rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home_selfcheck")); rule.onNodeWithTag("home_selfcheck").performClick()
        rule.onNodeWithTag("status_report").assertExists()
        val txt = StatusReport.text()
        assertTrue("the report must state the cycle count: $txt", txt.contains("من 30 دورة"))
        assertTrue("the report must state a score: $txt", Regex("[0-9]+\\.[0-9]٪").containsMatchIn(txt))
    }
}
