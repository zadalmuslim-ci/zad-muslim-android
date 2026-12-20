/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** مفتاح الحديث = ترتيب الصف داخل الكتاب (idx)، مش رقم الحديث: الرقم مكرر فى ٧ كتب من ١١.
 *  الفحص: كل صف idx = موضعه، ومفيش مفتاح مكرر جوه أى فصل (kit,bab) — ده اللي كان بيكسر LazyColumn. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class HadithKeyTest {
    @Test fun keysAreUniquePerChapterAndRepeatsAreLabelled() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Packs.init(app)
        BookPack.newReader = TestPacks.open(File(TestPaths.asset("oi_new6.pack").path), "oi_new6")
        val books = listOf(
            Triple("bukhari", "HAD_BUKHARI", "data/had_bukhari.js"),
            Triple("muslim", "HAD_MUSLIM", "data/had_muslim.js"),
            Triple("tirmidhi", "HAD_TIRMIDHI", "data/had_tirmidhi.js"))
        var rows = 0
        var groups = 0
        var labelled = 0
        for ((id, v, f) in books) {
            val b = Hadiths.load(v, f) ?: throw AssertionError("$id لم يُقرأ")
            b.hadiths.forEachIndexed { i, r -> assertEquals("$id idx", i, r.idx) }
            val byGroup = HashMap<Long, HashSet<Int>>()
            for (r in b.hadiths) {
                val g = byGroup.getOrPut(r.kit.toLong() * 100000L + r.bab) { HashSet() }
                assertTrue("$id مفتاح مكرر فى الفصل ${r.kit}/${r.bab}", g.add(r.idx))
                if (r.num in b.dupNums) labelled++
            }
            groups += byGroup.size
            rows += b.hadiths.size
        }
        println("HADKEY rows=$rows groups=$groups labelled=$labelled")
        assertEquals("مجموع صفوف الكتب الثلاثة", 19550, rows)
        assertTrue("لازم يبقى فيه صفوف معلَّمة «مكرر في المصدر»", labelled > 0)
    }
}
