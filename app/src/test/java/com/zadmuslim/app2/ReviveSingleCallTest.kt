/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * الإنعاش التلقائي بيتنفّذ **مرة واحدة** في الإقلاع، وبملفات المستخدم الصح.
 *
 * **العيب اللي البوابة دي اتكتبت عشانه (مقيس 2026-12-12، af4471d):** `MainActivity` كان بينادي
 * `CrashRevive.run` (وجوّاه `Revive.run` بقائمة `RepairUi.userStateFiles`)، وبعده بينادي `Revive.run`
 * تاني بقائمة مبنية من `DataStore.dir` — وكانت بتدخّل `data.sums` (مانيفست HMAC) و`derived_pages.idx`
 * كأنها بيانات مستخدم، وبصمة «قبل/بعد» في النداء التاني بتتاخد بعد ما الأول خلص.
 *
 * **تلات حراسات:** عدّاد تنفيذ حقيقي · بوابة نص على `MainActivity` · قاعدة اسم ملف المستخدم.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ReviveSingleCallTest {

    private fun src(name: String): String {
        val f = File("src/main/java/com/zadmuslim/app2", name)
        assertTrue("الملف مش موجود: " + f.path, f.isFile)
        return f.readText()
    }

    /**
     * عدّ **نداءات** المحرك `Revive.run(` بحد كلمة. العدّ النصي العادي بيلقط `CrashRevive.run(` كمان
     * (السلسلة `Revive.run(` جوّاها)، فالبوابة كانت مستحيلة النجاح على كود سليم (مقيس 2026-12-12).
     */
    private fun countEngineCalls(hay: String): Int = Regex("(?<!Crash)Revive\\.run\\(").findAll(hay).count()

    private fun count(hay: String, needle: String): Int {
        var n = 0
        var i = hay.indexOf(needle)
        while (i >= 0) { n++; i = hay.indexOf(needle, i + needle.length) }
        return n
    }

    @Test fun theAutomaticReviveRunsTheEngineExactlyOnce() {
        val ctx = RuntimeEnvironment.getApplication()
        Revive.resetRunsForTest()
        CrashRevive.run(ctx)
        assertEquals("الإنعاش لازم يتنفّذ مرة واحدة في الإقلاع", 1, Revive.runs)
    }

    @Test fun mainActivityHasOneReviveCallAndNoSecondEngineCall() {
        val text = src("MainActivity.kt")
        assertEquals("MainActivity لازم ينادي CrashRevive.run مرة واحدة", 1, count(text, "CrashRevive.run("))
        assertEquals("MainActivity ما بيناديش المحرك مباشرة — ده اللي عمل التنفيذ المزدوج", 0, countEngineCalls(text))
        assertEquals(
            "قائمة ملفات المستخدم بتيجي من RepairUi.userStateFiles، مش من DataStore.dir",
            0,
            count(text, "DataStore.dir.listFiles()"),
        )
        // كاناري: البوابة بتمسك الرجوع لو حد رجّع النداء التاني.
        assertTrue(
            "الكاناري: الفاحص بيدّي نجاح على نص فيه النداء التاني",
            countEngineCalls(text + "\nRevive.run(applicationContext, userData = userFiles)") == 1,
        )
    }

    @Test fun theUserStateListNeverIncludesBookkeepingFiles() {
        assertFalse("مانيفست HMAC مش بيانات مستخدم", RepairUi.isUserStateName("data.sums"))
        assertFalse("فهرس الصفحات المشتق مش بيانات مستخدم", RepairUi.isUserStateName("derived_pages.idx"))
        assertFalse("الباك مش ملف مستخدم", RepairUi.isUserStateName("fatawa_plain.pack"))
        assertTrue("حالة القارئ في enc/ بيانات مستخدم", RepairUi.isUserStateName("lastread"))
        assertTrue("عدّاد الجلسة بيانات مستخدم", RepairUi.isUserStateName("state.seq"))
    }
}
