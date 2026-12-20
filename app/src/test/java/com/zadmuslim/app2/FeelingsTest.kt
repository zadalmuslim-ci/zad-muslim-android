/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * محتوى «إنت حاسس بإيه؟» — التست بيحرس **الإسناد**، مش العدّ بس.
 *
 * القاعدة اللي الحالة دي اتبنت عليها: ممنوع الربط بكلمات مفتاحية، وكل نص لازم يكون منقولًا من كتاب
 * مشحون وله أساس من كلام ابن القيم. فأي حد يشيل مصدر، أو يفضّي أساس، أو يغيّر آية عن نص المصحف
 * المشحون — التست بيفشل بالاسم.
 */
class FeelingsTest {

    private val js: String = TestPaths.asset(FeelingStates.ASSET).readText()
    private val states = FeelingStates.parse(js)

    /** ترتيب الحالات المتفق عليه — الترتيب جزء من التجربة، مش صدفة. */
    private val order = listOf("qalaq", "hamm", "hayra", "farah", "huzn", "khawf", "dhanb", "wahda", "taab", "mumtann")

    @Test fun everyStateHasAnAyahAHadithAndADuaEachWithItsSource() {
        assertEquals("عدد الحالات المشحونة", FeelingStates.STATES, states.size)
        assertEquals("ترتيب الحالات", order, states.map { it.id })
        for (s in states) {
            assertTrue("حالة بلا اسم: " + s.id, s.name.isNotBlank())
            assertTrue("حالة بلا تلميح: " + s.id, s.hint.isNotBlank())
            assertTrue("حالة بنصوص أقل من " + FeelingStates.MIN_TEXTS + ": " + s.id, s.texts.size >= FeelingStates.MIN_TEXTS)
            for (kind in listOf(FeelingStates.AYAH, FeelingStates.HADITH, FeelingStates.DUA)) {
                assertTrue("الحالة " + s.id + " ملهاش " + kind, s.texts.any { it.kind == kind })
            }
            for (t in s.texts) {
                assertTrue("نص فاضي في " + s.id, t.text.isNotBlank())
                assertTrue("نص بلا كتاب في " + s.id, t.src.isNotBlank())
                assertTrue("نص بلا أساس من كلام ابن القيم في " + s.id, t.basis.isNotBlank())
                assertTrue("أساس قصير أوي (مش جملة) في " + s.id, t.basis.length >= 20)
                assertTrue("موضع مش قابل للتحقق: " + t.anchor, Regex("^[a-z]+/\\d+/\\d+$").matches(t.anchor))
                if (t.kind == FeelingStates.HADITH) {
                    // «مصدره ابن القيم» ≠ «درجة صحته محقَّقة». كل حديث مشحون بيقول تصنيفه، وممنوع
                    // يتقال «صحيح» أو «حسن» بلا تحقيق إسناد.
                    assertTrue("حديث بلا تصنيف إسناد في " + s.id, t.grade.isNotBlank())
                    assertTrue("تصنيف ادّعى صحة بلا تحقيق: " + t.grade, t.grade != "صحيح" && t.grade != "حسن")
                }
                if (t.kind == FeelingStates.AYAH) {
                    assertTrue("آية بلا مرجع في " + s.id, t.ref.isNotBlank())
                } else {
                    assertEquals("غير الآية مالوش مرجع سورة: " + t.kind, "", t.ref)
                }
            }
        }
    }

    /** كل آية لازم تكون **نص المصحف المشحون نفسه** عند المرجع المكتوب — حرف بحرف. */
    @Test fun everyAyahIsTheShippedMushafTextAtItsReference() {
        val quran = zadcore.Quran.parse(TestPaths.asset("quran.js").readText())
        for (s in states) for (t in s.texts) {
            if (t.kind != FeelingStates.AYAH) continue
            val m = Regex("^(.+) (\\d+)(?:-(\\d+))?$").find(t.ref)
            if (m == null) { fail("مرجع مش مفهوم: " + t.ref); continue }
            val name = m.groupValues[1]
            val from = m.groupValues[2].toInt()
            val to = m.groupValues[3].ifEmpty { m.groupValues[2] }.toInt()
            val surah = quran.firstOrNull { it.name == name }
            if (surah == null) { fail("سورة مش موجودة في المصحف: " + name); continue }
            val verses = (from..to).joinToString(" ") { i -> surah.verses[i - 1] }
            assertEquals("الآية مختلفة عن المصحف المشحون: " + t.ref, verses, t.text)
        }
    }

    @Test fun noTextIsRepeatedAcrossStates() {
        val dup = states.flatMap { it.texts }.groupBy { it.text }.filterValues { it.size > 1 }.keys
        assertEquals("نصوص مكرّرة بين الحالات: " + dup, emptySet<String>(), dup)
    }

    @Test fun anEmptyAssetGivesNothingInsteadOfInventing() {
        assertEquals(emptyList<FeelingState>(), FeelingStates.parse(""))
        assertEquals(emptyList<FeelingState>(), FeelingStates.parse("DB.feelings={\"states\":[]}"))
    }
}
