/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * بوابة الوصل: الشاشة **بتنده** المحركين فعلًا، والشاشة نفسها **موصولة** بالسجل والإعدادات.
 *
 * العيب اللي البوابة دي اتكتبت عشانه (مقيس 2026-12-12): `object Revive` كان مكتوب ومتست،
 * ومستهلكه الوحيد `ReviveTest.kt` — `grep Revive` على `app/src/main` بره ملفه = صفر.
 * يعني «الإنعاش الفوري» اللي المالك طلبه كان باين إنه خلص وهو مش موصول. التست ده بيمنع رجوعه:
 * لو حد شال النداء أو فصل الشاشة من الإعدادات، البوابة تحمر.
 */
class RepairWiringTest {

    private val main = File("src/main/java/com/zadmuslim/app2")

    private fun src(name: String): String {
        val f = File(main, name)
        assertTrue("الملف مش موجود: " + f.path, f.isFile)
        return f.readText()
    }

    @Test fun theScreenCallsBothEnginesForReal() {
        val s = src("RepairScreen.kt")
        assertTrue("الشاشة مش بتنده الإصلاح", s.contains("RepairPass.run("))
        assertTrue("الشاشة مش بتنده الإنعاش", s.contains("Revive.run("))
        // الإيقاف حقيقي: بيتسلّم للمحرك كـisCancelled، مش زرار شكله إيقاف.
        assertTrue("الإيقاف مش موصول بالمحرك", s.contains("isCancelled ="))
        // السقف بيتبعت صريح من الشاشة، مفيش افتراضي مخفي.
        assertTrue("عدد الدورات مش مبعوت صريح", s.contains("cycles = RepairUi.ENHANCED_CYCLES"))
    }

    @Test fun theScreenIsRegisteredAndReachableFromSettings() {
        assertTrue("الشاشة مش مسجّلة في السجل", src("Screens.kt").contains("ScreenDef(\"repair\""))
        assertTrue("الشاشة مش موصولة من الإعدادات", src("SettingsV2.kt").contains("ZadSetting(\"repair\""))
    }

    @Test fun reviveHasAConsumerOutsideItsOwnFile() {
        // نفس قياس البند REVIVE-UNWIRED: عدد ملفات app/src/main اللي بتذكر Revive غير ملفه.
        val users = main.listFiles { f -> f.name.endsWith(".kt") && f.name != "Revive.kt" }
            ?.filter { it.readText().contains("Revive") }?.map { it.name }?.sorted() ?: emptyList()
        assertTrue("مفيش مستهلك لـRevive في التطبيق: " + users, users.isNotEmpty())
    }
}
