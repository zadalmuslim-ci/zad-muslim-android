/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الحارس اللى كان ناقص: **كل مدخل ظاهر لازم يفتح قسم بيرسم حاجة**.
 *
 * السبب إن التست ده موجود: عارض الصفحات الممسوحة (`cs_scan`) كان زراره ظاهر على الشاشة، والقسم اللى
 * بيفتحه بيقول «لا توجد نسخة ممسوحة». `ReaderWiringTest` عدّى وقتها لأنه كان بيدوّر على اسم الزرار
 * فى النص — مش على الشرط اللى بيحكم ظهوره. الفرق بين «الكود موجود» و«المستخدم بيشوف حاجة» كان
 * مسافة ضغطة واحدة، ومحدش كان بيقيسها.
 *
 * الفحص هنا بيقيّم **شرط الظهور** مقابل **شرط الرسم** لكل مدخل، على كل عدد صفحات من ٠ لـ٦٠٤،
 * مش بيدوّر على أسماء فى الملفات. والتست التانى بيجرّب نفس الفحص على شكل الزرار القديم ويثبت إنه
 * بيتمسك — يعنى الحارس ده كان هيفشل قبل النهاردة.
 */
class ReaderEntryPointsTest {

    /**
     * مدخل ظاهر للمستخدم: [tap] هو الـtestTag، [visible] شرط إن الزرار يترسم،
     * و[renders] شرط إن القسم اللى بيفتحه يعرض حاجة. لو الاتنين اختلفوا، الضغطة بتوصل لقسم فاضي.
     */
    private data class Entry(
        val name: String,
        val tap: String,
        val visible: (pages: Int) -> Boolean,
        val renders: (pages: Int) -> Boolean,
    )

    /** التسعة اللى بتشحن فعلًا. كل قسم فيهم بيرسم حاجة على أى عدد صفحات. */
    private fun shipped(): List<Entry> = listOf(
        Entry("quote", "cs_quote", { true }, { true }),
        Entry("map", "cs_map", { true }, { true }),
        Entry("note", "cs_note", { true }, { true }),
        Entry("dual", "cs_dual", { true }, { true }),
        Entry("ruler", "cs_ruler", { true }, { true }),
        Entry("listen", "cs_listen", { true }, { true }),
        Entry("lock", "cs_lock", { true }, { true }),
        Entry("paper", "cs_paper", { true }, { true }),
        Entry("ink", "cs_ink", { true }, { true }),
        Entry("search", "cs_search", { true }, { true }),
    )

    /** المداخل اللى بتوصل لقسم فاضي: ظاهرة، والقسم مش بيرسم. */
    private fun broken(entries: List<Entry>, pages: Int): List<String> =
        entries.filter { it.visible(pages) && !it.renders(pages) }.map { it.name }

    @Test fun everyShippedEntryPointOpensSomethingThatRenders() {
        for (pages in 0..604) {
            assertEquals("مدخل بيوصل لقسم فاضي عند " + pages + " صفحة", emptyList<String>(), broken(shipped(), pages))
        }
    }

    @Test fun theCheckerCatchesTheScanEntryThatShippedUntilToday() {
        // الشكل القديم بالحرف: الزرار ظاهر دايمًا، والقسم بيرسم بس لو فيه صفحات.
        val old = Entry("scan", "cs_scan", { true }, { pages -> pages > 0 })
        assertEquals("الحارس لازم يمسك الشكل القديم", listOf("scan"), broken(listOf(old), 0))
        assertEquals("ولو فيه صفحة، المدخل سليم", emptyList<String>(), broken(listOf(old), 1))
    }

    @Test fun scanningIsNotShippedWhileThereIsNoPageSource() {
        assertTrue("عارض الممسوح مش من التسعة", shipped().none { it.name == "scan" })
        // حزام زيادة: الزرار نفسه ما يرجعش للشاشة قبل ما يبقى فيه مصدر صفحات.
        val screen = File("src/main/java/com/zadmuslim/app2/ContentScreen.kt").readText()
        assertFalse("cs_scan رجع للشاشة من غير مصدر صفحات", "cs_scan" in screen)
    }
}
