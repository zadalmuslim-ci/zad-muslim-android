/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * بوابة الوصل للإنعاش التلقائي بعد وقوع.
 *
 * **العيب اللي البوابة دي اتكتبت عشانه (مقيس 2026-12-12):** `MainActivity` كان فيه **صفر** ذكر لـ`Revive`.
 * يعني شاشة الإصلاح بتنادي الإنعاش لما المستخدم يدوس، لكن التطبيق نفسه لما يقع مكانش بيعمل حاجة.
 * الإصلاح العميق ([DataStore.deepRepair]) بيعيد البصمة بس، ومش بينعش.
 *
 * **وكاناري مقصود:** الفاحص بياخد النص، وبيتقاس على نسخة اتشال منها النداء — لازم يرجع `false`.
 * تست بيدّي نجاح على نص مش متوصل أسوأ من مفيش تست.
 */
class CrashReviveTest {

    private fun src(name: String): String {
        val f = File("src/main/java/com/zadmuslim/app2", name)
        assertTrue("الملف مش موجود: " + f.path, f.isFile)
        return f.readText()
    }

    /** الفاحص: النداء موجود، وقبلـه قرار الإقلاع غير النضيف (يعني النداء جوّه الفرع الصح). */
    private fun wired(text: String): Boolean {
        val call = text.indexOf("CrashRevive.run(")
        val decision = text.indexOf("CrashRevive.shouldReviveAfter(")
        return call > 0 && decision in 1 until call
    }

    @Test fun theUncleanBootDecisionIsTheOneTheTreeAlreadyUses() {
        assertTrue("وقوع في الإقلاع اللي فات ⇒ إنعاش", CrashRevive.shouldReviveAfter("boom", 0))
        assertTrue("مهمة اتقتلت في نصها ⇒ إنعاش", CrashRevive.shouldReviveAfter(null, 3))
        assertFalse("إقلاع نضيف ⇒ مفيش إنعاش تلقائي", CrashRevive.shouldReviveAfter(null, 0))
        // مصدر واحد: القرار هو DataStore.deepPassNeeded نفسه، مش نسخة تانية بتفرق عنه يوم.
        assertEquals(DataStore.deepPassNeeded(true, 0), CrashRevive.shouldReviveAfter("boom", 0))
        assertEquals(DataStore.deepPassNeeded(false, 7), CrashRevive.shouldReviveAfter(null, 7))
    }

    @Test fun mainActivityRunsTheAutomaticReviveAfterAnUncleanBoot() {
        val text = src("MainActivity.kt")
        assertTrue("MainActivity مش بينده الإنعاش التلقائي", wired(text))
        assertFalse(
            "الكاناري: الفاحص بيدّي نجاح من غير النداء",
            wired(text.replace("CrashRevive.run(", "removedCall(")),
        )
        assertFalse(
            "الكاناري: الفاحص بيدّي نجاح من غير قرار الإقلاع",
            wired(text.replace("CrashRevive.shouldReviveAfter(", "removedDecision(")),
        )
    }

    @Test fun theCrashItselfIsCaughtOnEveryThread() {
        // المسار اللي الإنعاش التلقائي بيعتمد عليه: معالج عام (أي خيط: الرئيسي والكوروتينات وCompose)
        // + أثر على القرص بيقراه الإقلاع اللي بعده.
        val heal = src("SelfHeal.kt")
        assertTrue("مفيش معالج عام للاستثناءات", heal.contains("setDefaultUncaughtExceptionHandler"))
        assertTrue("مفيش أثر عطل على القرص", heal.contains("crash.marker"))
        assertTrue("SelfHeal.install مش متنادي من الإقلاع", src("MainActivity.kt").contains("SelfHeal.install("))
    }

    @Test fun theUserCanSeeThatTheAutomaticReviveRan() {
        assertTrue("مفيش سطر للمستخدم في شاشة الفحص الشامل", src("SelfCheckScreen.kt").contains("CrashRevive.lastLine()"))
    }
}
