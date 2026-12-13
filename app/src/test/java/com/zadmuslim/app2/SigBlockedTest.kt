/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * شهادة غلط ⇒ شاشة واحدة (`sig_blocked`) بمحتوى صفر، وقبلها مفيش تحميل.
 * التست بيحاكي الحالة بـ`SignatureGuard.blockForTest(true)` (مش بإعادة توقيع APK)، وبعدها بيرجّعها.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SigBlockedTest {

    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @After
    fun clear() { SignatureGuard.blockForTest(false) }

    @Test
    fun aWrongCertificateShowsOneScreenAndNoContent() {
        SignatureGuard.blockForTest(true)
        rule.waitForIdle()
        rule.onNodeWithTag("sig_blocked").assertIsDisplayed()
        rule.onNodeWithTag("sig_blocked_why").assertIsDisplayed()
        rule.onNodeWithTag("sig_blocked_exit").assertIsDisplayed()
        assertEquals("الشاشة الفاضية/المحتوى لازم يختفي", 0,
            rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().size)
        assertEquals("مفيش زرار تخطي", 0, rule.onAllNodesWithTag("sig_blocked_skip").fetchSemanticsNodes().size)
    }

    @Test
    fun theSignatureCheckComesBeforeAnyContentState() {
        // ترتيب في الكود: فحص التوقيع أول شرط، وقبله مفيش أي حالة محتوى.
        val t = java.io.File("src/main/java/com/zadmuslim/app2/MainActivity.kt")
        assertTrue("MainActivity مش موجودة في المسار المتوقع", t.isFile)
        val src = t.readText()
        // 2026-12-13 (أمر main): الفحص اتطلع لدالة نقية، والكاناري بيقيس **نفسها**.
        assertTrue(
            "الفحص أعمى — ترتيب مقلوب (حالة المحتوى قبل الحجب) عدّى",
            !signatureBranchComesFirst("if (Data.loadFailed.value) { }\nif (SignatureGuard.blocked) { }\n"),
        )
        assertTrue(
            "الفحص أعمى — كود بلا فرع حجب عدّى",
            !signatureBranchComesFirst("fun x() { }\n"),
        )
        assertTrue("فحص ترتيب الحجب فشل على MainActivity الحقيقية", signatureBranchComesFirst(src))
        // 2026-12-12: كان بيسأل عن "SafeModeBar()" — أي شكل السطر، والنداء الحقيقي SafeModeBar( بوسيط
        // في السطر اللي بعده. فالتست كان مستحيل النجاح على كود سليم. النص بقى أضيق: اسم النداء بس.
        assertTrue("الشريط لازم يبقى موجود", src.contains("SafeModeBar("))
    }

    /** الحجب أول شرط، وقبله مفيش أي حالة محتوى — دالة نقية عشان الكاناري يقيس نفس المنطق. */
    private fun signatureBranchComesFirst(src: String): Boolean {
        val sig = src.indexOf("if (SignatureGuard.blocked)")
        if (sig < 0) return false
        val loadFailed = src.indexOf("if (Data.loadFailed.value)")
        val ready = src.indexOf("!Data.ready.value")
        return (loadFailed < 0 || sig < loadFailed) && (ready < 0 || sig < ready)
    }
}
