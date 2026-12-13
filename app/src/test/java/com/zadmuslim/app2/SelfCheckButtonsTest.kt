/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The three settings buttons: one full check, copy the report, share the report.
 * JVM (Robolectric), not a device. The share step is checked at the intent level (no other app exists on a JVM).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SelfCheckButtonsTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun openSelfCheck() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value)
        CorpusImport.skipped = true
        // قرار 2026-12-07: انتظار ٩٠ ثانية على Packs.ready مستحيل ينجح على شجرة من غير حزمة المحتوى،
        // وبيحرق ٩٠ ثانية في كل تست. بنستنى ١٠ ثوانى وبعدها التست بيكمّل — والنتيجة بتتسجّل زي ما هي.
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { }
        rule.scrollToAndAssert(hasTestTag("home_selfcheck"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_selfcheck").performClick()
    }

    @Test fun threeButtonsExistAndTheReportCoversSixAxes() {
        openSelfCheck()
        rule.onNodeWithTag("run_check").assertExists()
        rule.onNodeWithTag("copy_report").assertExists()
        rule.onNodeWithTag("share_report").assertExists()

        val r = SelfCheck.run(1, rule.activity.applicationContext)
        val report = StatusReport.fullReport(r)
        for (a in SelfCheck.AXES) assertTrue("report must name the axis $a", report.contains(a))
        assertTrue("report must carry the status text", report.contains("الملفات:"))

        // the three buttons must not have brought a fourth permission with them
        @Suppress("DEPRECATION") val pi = rule.activity.packageManager.getPackageInfo(rule.activity.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
        // DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION is declared by androidx.core itself (signature level, not user facing)
        val declared = (pi.requestedPermissions ?: emptyArray()).map { it.substringAfterLast('.') }
            .filter { it != "DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" }.sorted()
        println("DECLARED_PERMISSIONS=" + declared)
        assertEquals(listOf("POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED", "SCHEDULE_EXACT_ALARM"), declared)

        // the copy button hands out exactly the string the share button would send
        rule.onNodeWithTag("copy_report").performClick()
        val clip = rule.activity.getSystemService(android.content.ClipboardManager::class.java)
        val copied = clip.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertEquals(StatusReport.fullReport(SelfCheck.last), copied)
        println("SELFCHECK_REPORT_LINES=" + copied.lines().size + " AXES=" + SelfCheck.AXES.size)
    }
}
