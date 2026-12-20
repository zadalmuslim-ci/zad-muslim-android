/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * الفحص الشامل عند البدء: بيتأكد من عدّاداته ومن أسماء الأعطال، مش بيطبعها وبس.
 *
 * اللي بيتأكد:
 *  ١) `byName` بيجمع لـ`checks` و`failedByName` بيجمع لـ`failed` (نفس اللي `chk()` في Guard.kt بيعمله).
 *  ٢) كل اسم عطل ظاهر، مش فاضي، ومتكرر مرة على الأقل، وجاي من ضمن الفحوصات المسجّلة.
 *  ٣) `score` مشتق من `contentChecks`/`contentFailed` — مش رقم مستقل.
 *  ٤) لو فيه أعطال، `firstFailures` و`failedByName` لازم يكونوا مليانين أسماء — ده اللي التست بيدّعيه.
 * والكاناري بيثبت إن دالة التجميع بترفض اسم عطل مش موجود، يعني التأكيد مش شكلي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class SelfCheckDiagnosticsTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun on() { Startup.auto = true } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun namesAddUp(m: Map<String, Int>, total: Int) = m.values.sum() == total

    @Test fun startupCheckNamesTheFailures() {
        for (i in 0 until 400) { if (StatusReport.startup != null) break; Thread.sleep(100) }
        val r = SelfCheck.last ?: StatusReport.startup
        assertTrue("الفحص الشامل ما خلّصش في ٤٠ ثانية: مفيش نتيجة", r != null)
        val res = r!!
        println("SELFCHECK_DIAG cycles=${res.cycles} passed=${res.passedCycles} checks=${res.checks} failed=${res.failed} score=${res.score}")
        println("SELFCHECK_FAILED_BY_NAME=" + (res.failedByName.entries.joinToString(" | ") { "${it.key}=${it.value}" }.ifEmpty { "none" }))
        println("SELFCHECK_FIRST=" + (res.firstFailures.joinToString(" , ").ifEmpty { "none" }))

        // ١) العدادات متسقة مع الأسماء
        assertTrue("الفحص ما سجّلش أي فحص", res.checks > 0)
        assertEquals("مجموع byName مش مساوي لعدد الفحوصات", res.checks, res.byName.values.sum())
        assertEquals("مجموع failedByName مش مساوي لعدد الأعطال", res.failed, res.failedByName.values.sum())
        assertTrue("فيه اسم عطل مش من ضمن الفحوصات: ${res.failedByName.keys - res.byName.keys}",
            res.byName.keys.containsAll(res.failedByName.keys))

        // ٢) كل اسم عطل ظاهر وسليم
        for ((n, c) in res.failedByName) {
            assertTrue("اسم عطل فاضي", n.isNotBlank())
            assertTrue("عطل $n متكرر $c مرة — لازم ١ على الأقل", c >= 1)
        }

        // ٣) الدورة والتقييم
        assertTrue("cycles=${res.cycles} passedCycles=${res.passedCycles}", res.cycles >= 1 && res.passedCycles in 0..res.cycles)
        assertTrue("contentFailed=${res.contentFailed} أكبر من failed=${res.failed}", res.contentFailed <= res.failed)
        // الرقم اللي التست موجود عشانه: ولا فحص محتوى فاشل. لو الـJVM مش بيحمّل المحتوى، السطر ده بيبقى أحمر
        // وبيكتب أسماء الأعطال فوق — وده أحسن من إنه يفضل أخضر وهو مش بيثبت حاجة.
        assertEquals("فحص المحتوى فشل في ${res.failedByName.keys} — ${res.failedByName.values.sum()} عطل من ${res.checks} فحص",
            0, res.contentFailed)
        assertTrue("score=${res.score} بره ٠–١٠٠", res.score in 0.0..100.0)
        val expected = if (res.contentChecks <= 0) 0.0 else (res.contentChecks - res.contentFailed) * 100.0 / res.contentChecks
        assertEquals("score مش مشتق من العدادات", expected, res.score, 0.0001)

        // ٤) لو فيه أعطال، الأسماء لازم تكون موجودة
        if (res.failed > 0) {
            assertTrue("فيه ${res.failed} عطل ومفيش أسماء في firstFailures", res.firstFailures.isNotEmpty())
            assertTrue("اسم في firstFailures فاضي", res.firstFailures.all { it.isNotBlank() })
            assertTrue("فيه ${res.failed} عطل ومفيش failedByName", res.failedByName.isNotEmpty())
        }

        // ٥) كاناري
        assertTrue("كاناري: دالة التجميع بترفض الأسماء الحقيقية", namesAddUp(res.failedByName, res.failed))
        assertFalse("كاناري: دالة التجميع بتقبل عطل وهمي مش في الأسماء", namesAddUp(res.failedByName + ("عطل_وهمي" to 1), res.failed))
    }
}
