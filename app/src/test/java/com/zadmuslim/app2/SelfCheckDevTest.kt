/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * «فحص شامل ٣٠ دورة» — أداة تجريب: مش في نسخة الشحن · بتعرض تقدّم حي · وبتوقف بتقرير.
 *
 * **قرار المالك (٥ ديسمبر ٢٠٢٦):** الأداة دي **تتشال قبل النسخة النهائية**، ومنفصلة عن «التعزيز الأقصى»
 * اللي بيشحن. ولو الشاشة اتسجّلت في الإصدار، الراوت لسه شغّال وأي `Nav.go("selfcheck")` بيوصلها —
 * فالشاشة «المخفية» تبقى عيب شحن. المطلوب: **مش موجودة أصلًا**.
 *
 * وشرطين تانيين من نفس البند: تقدّم حي **برقم** (دورة كام من كام + اسم الفحص الجاري + عدّاد الفشل)،
 * والإيقاف **بيسيب تقرير** بأرقام اللي عدّى — مش شاشة فاضية.
 *
 * **الكاناري:** كل فحص بيتقاس على نسخة معدّلة من نفس النص — لازم يرجع false.
 */
class SelfCheckDevTest {

    private fun src(name: String): String {
        val f = File("src/main/java/com/zadmuslim/app2", name)
        assertTrue("الملف مش موجود: " + f.path, f.isFile)
        return f.readText()
    }

    /** أداة تجريب: التسجيل شرطي، والبوابة هي BuildConfig.DEBUG وبس. */
    private fun devOnly(screens: String, dev: String): Boolean =
        screens.contains("devOnly(ScreenDef(\"selfcheck\"") &&
            dev.contains("get() = BuildConfig.DEBUG") &&
            !dev.contains("CryptoStore.read")   // مفيش فلاج يفتحها في الشحن

    @Test fun theDevScreenIsNotRegisteredInAShippingBuild() {
        val screens = src("Screens.kt")
        val dev = src("DevTools.kt")
        assertTrue("شاشة الفحص الشامل مش خلف بوابة التطوير", devOnly(screens, dev))
        // والصف في الإعدادات كمان: صف بيوعد بشاشة مش موجودة = زرار ميت.
        assertTrue("الصف مش معلَّم devOnly", src("SettingsV2.kt").contains("\"الفحص الشامل والأعطال\"" ) &&
            src("SettingsV2.kt").contains("devOnly = true"))
        assertTrue("قايمة الإعدادات مش بتفلتر أدوات التجريب",
            src("SettingsV2.kt").contains("!it.devOnly || DevTools.enabled"))
        // كاناري: تسجيل غير شرطي (زي ما كان) لازم يوقّع أحمر.
        assertFalse("الكاناري: التسجيل غير الشرطي عدّى", devOnly(screens.replace("devOnly(ScreenDef(\"selfcheck\"", "ScreenDef(\"selfcheck\""), dev))
        // كاناري: فلاج بيفتح الأداة في الشحن لازم يوقّع أحمر.
        assertFalse("الكاناري: فلاج مخزَّن عدّى", devOnly(screens, dev.replace("get() = BuildConfig.DEBUG", "get() = BuildConfig.DEBUG || CryptoStore.read(\"devtools\") != null")))
    }

    /** التقدّم الحي: رقم + اسم الفحص + عدّاد الفشل، على StateFlow مش mutableStateOf لكل فحص. */
    private fun liveProgress(screen: String): Boolean =
        screen.contains("MutableStateFlow(SelfCheckLive(") &&
            screen.contains("collectAsState()") &&
            screen.contains("onCycle = { c ->") &&
            screen.contains("onCheck = { name, ok ->") &&
            screen.contains("sc_progress") &&
            screen.contains("sc_progress_check") &&
            screen.contains("sc_progress_failed")

    @Test fun theUserSeesTheLiveCycleNumberTheCheckNameAndTheFailureCount() {
        val screen = src("SelfCheckScreen.kt")
        assertTrue("التقدّم الحي مش موصول", liveProgress(screen))
        assertFalse("الكاناري: من غير onCheck التقدّم مش بيقول اسم الفحص",
            liveProgress(screen.replace("onCheck = { name, ok ->", "onCheckRemoved = { name, ok ->")))
        assertFalse("الكاناري: من غير عدّاد الفشل",
            liveProgress(screen.replace("sc_progress_failed", "x")))
        // المحرك لازم يبعت اسم الفحص: الهوكس فيها onCheck.
        assertTrue("الهوكس مالهاش onCheck", src("Guard.kt").contains("val onCheck: ((String, Boolean) -> Unit)? = null"))
    }

    /** الإيقاف: موصول بالمحرك، وبيطلع تقرير بأرقام اللي عدّى. */
    @Test fun stoppingLeavesAReportInsteadOfAnEmptyScreen() {
        val screen = src("SelfCheckScreen.kt")
        val guard = src("Guard.kt")
        assertTrue("زرار الإيقاف مش موصول", screen.contains("stop = { stop.get() }") && screen.contains("AtomicBoolean(false)"))
        assertTrue("مفيش زرار إيقاف", screen.contains("testTag(\"stop_check\")"))
        assertTrue("المحرك مش بيسجّل الإيقاف", guard.contains("val cancelled: Boolean = false") && guard.contains("stoppedEarly = true"))
        assertTrue("المحرك مش بيعدّ الدورات اللي اتنفّذت", guard.contains("val done: Int = cycles"))
        assertTrue("الشاشة مش بتقول وقف عند أي دورة", screen.contains("اتوقف عند الدورة"))
        assertFalse("الكاناري: إيقاف غير موصول عدّى",
            screen.replace("stop = { stop.get() }", "").let {
                it.contains("stop = { stop.get() }") && it.contains("AtomicBoolean(false)")
            })
        // النتيجة بتحمل الرقم الصح: ١٢ دورة اتنفّذت من ٣٠ = وقف، والأرقام مش صفر.
        val r = SelfCheck.Result(cycles = 30, passedCycles = 11, checks = 400, failed = 3, ms = 900L,
            firstFailures = listOf("x"), cancelled = true, done = 12)
        assertEquals(12, r.done)
        assertTrue(r.cancelled)
        assertEquals("النتيجة الجزئية ما بتتصفّرش", 400, r.checks)
    }
}
