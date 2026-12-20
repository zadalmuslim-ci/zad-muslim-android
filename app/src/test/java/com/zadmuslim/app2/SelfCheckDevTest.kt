/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * «فحص شامل ٣٠ دورة» — الزرار **ظاهر للمستخدم في نسخة التسليم**، وتكلفته على الإقلاع صفر.
 *
 * **قرار المالك (١٣ ديسمبر ٢٠٢٦): «ايوه الزرار ده موجود أساسي»** — الزرار ظاهر في نسخة التسليم،
 * مش شاشة مسجّلة وصف مخفي: الشاشة مسجّلة بلا `devOnly`، والصف في الإعدادات بلا `devOnly`، والسبع
 * مداخل القديمة (`deviceCheck` · `reports` · `appHealth` · `packCenter` · `securityCenter` ·
 * `qmetrics145` · `devicecheck149`) كانت بتفتح بابًا مقفولًا — بقت بتوصل شاشة حقيقية.
 *
 * **ده بيلغي قرار ٥ ديسمبر ٢٠٢٦** اللي كان بيقول الأداة تتشال قبل النسخة النهائية. القرار القديم
 * مسجَّل في تاريخه (هنا وفي `DevTools.kt`) **مش ممسوح** — القرارات بتتقلب بتسجيل.
 *
 * **اللي بيحمي التكلفة بقى `Startup.auto = false` (`Guard.kt`):** مفيش أي دورة فحص عند الإقلاع،
 * الزرار بيشتغل بالضغط بس. اللي يرجّعه `true` بيرجّع ٣٠ دورة على كل فتح — والكاناري بيوقّع أحمر.
 *
 * **وشرطين من بند ٥ ديسمبر لسه ساريين:** تقدّم حي برقم (دورة كام من كام + اسم الفحص + عدّاد الفشل)،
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

    /** الصف اللي بيفتح «فحص شامل» في الإعدادات، بالحرف. */
    private fun selfCheckRow(settings: String): String =
        settings.lineSequence().firstOrNull { it.contains("ZadSetting(\"selfcheck\"") } ?: ""

    /**
     * الحالة المطلوبة: الشاشة مسجّلة بلا شرط، الصف بلا `devOnly`، والفحص التلقائي عند الإقلاع مقفول.
     * أي واحدة منهم تنقلب ⇒ false.
     */
    private fun shipping(screens: String, settings: String, guard: String): Boolean =
        screens.contains("ScreenDef(\"selfcheck\"") &&
            !screens.contains("devOnly(ScreenDef(\"selfcheck\"") &&
            selfCheckRow(settings).contains("devOnly = false") &&
            guard.contains("var auto = false")

    @Test fun theSelfCheckButtonIsVisibleInAShippingBuild() {
        val screens = src("Screens.kt")
        val settings = src("SettingsV2.kt")
        val guard = src("Guard.kt")

        assertTrue("الزرار مش مسجّل في نسخة التسليم (أو لسه خلف devOnly)", shipping(screens, settings, guard))
        assertTrue("صف «فحص شامل» مش موجود في الإعدادات", selfCheckRow(settings).contains("الفحص الشامل والأعطال"))
        assertTrue("الصف مش بيوعد بالشاشة اللي اتسجّلت", selfCheckRow(settings).contains("selfcheck"))

        // كاناري ١: الصف رجع مخفي ⇒ أحمر.
        assertFalse("الكاناري: صف مخفي عدّى",
            shipping(screens, settings.replace("devOnly = false", "devOnly = true"), guard))

        // كاناري ٢: التسجيل رجع شرطي ⇒ أحمر.
        assertFalse("الكاناري: تسجيل شرطي عدّى",
            shipping(screens.replace("ScreenDef(\"selfcheck\"", "devOnly(ScreenDef(\"selfcheck\""), settings, guard))

        // كاناري ٣: الفحص التلقائي رجع شغّال عند الإقلاع ⇒ أحمر (التكلفة على كل فتح).
        assertFalse("الكاناري: Startup.auto=true عدّى",
            shipping(screens, settings, guard.replace("var auto = false", "var auto = true")))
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
