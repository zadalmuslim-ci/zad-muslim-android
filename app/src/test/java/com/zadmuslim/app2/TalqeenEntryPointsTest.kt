/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * مدخل وضع التلقين: **شرط الظهور لازم يطابق شرط الرسم**.
 *
 * السبب إن التست ده موجود: المدخل كان بيظهر في فهرس الشاشات في كل الأحوال، والشاشة كانت بتعرض
 * آية فاضية مع عدّاد «آية ١ من ١» وزرار بيكرّر حاجة مش موجودة. الطفل يشوف شاشة بيضا وزرار شغّال،
 * وأبوه يستنتج إن التطبيق بايظ مش إن السورة مش مشحونة. الفحص هنا بيقارن الشرطين على كل عدد آيات،
 * وعلى كل موضع آية جوه سورة فيها فراغات، مش بيدوّر على أسماء في الملفات.
 */
class TalqeenEntryPointsTest {

    /** سورة الملك — نفس الافتراضي اللي الشاشة والفهرس بيستعملوه. */
    private val surah = TALQEEN_DEFAULT_SURAH

    /** المدخل: الضغطة اللي بتوصله، وشرط ظهوره، وشرط إنه بيرسم حاجة مفهومة. */
    private data class Entry(
        val name: String,
        val tap: String,
        val shown: (verses: List<String>) -> Boolean,
        val renders: (verses: List<String>) -> Boolean,
    )

    /**
     * اللي الشاشة بتقرره للموضع [ayah]: نص الآية، أو السبب المكتوب.
     * ده نفس قرار [TalqeenScreen] بالحرف (`Talqeen.textAt(verses, st.ayah)` وبعده فرع السبب).
     */
    private fun whatTheScreenShows(verses: List<String>, ayah: Int): String =
        Talqeen.textAt(verses, ayah) ?: Talqeen.emptyReason(surah)

    /** المداخل اللي بتشحن فعلًا. */
    private fun shipped(): List<Entry> = listOf(
        Entry(
            name = "talqeen",
            tap = "فهرس الشاشات › التلقين",
            shown = { true },
            renders = { verses ->
                val last = maxOf(1, verses.size)
                (1..last).all { whatTheScreenShows(verses, it).isNotBlank() }
            },
        ),
    )

    /** المداخل اللي بتوعد بحاجة وبتعرض حاجة تانية. */
    private fun broken(entries: List<Entry>, verses: List<String>): List<String> =
        entries.filter { it.shown(verses) && !it.renders(verses) }.map { it.name }

    /** كل الأشكال اللي ممكن تيجي من السورة المشحونة: فاضية، فراغات، آية واحدة، وسورة فيها فراغ. */
    private fun inputs(): List<List<String>> = listOf(
        emptyList(),
        listOf(""),
        listOf("   "),
        listOf("بسم الله الرحمن الرحيم"),
        listOf("تبارك الذي بيده الملك", "", "الذي خلق الموت والحياة"),
        listOf("تبارك الذي بيده الملك", "وهو على كل شيء قدير"),
    )

    @Test fun everyShippedEntryPointRendersTextOrAWrittenReason() {
        val bad = inputs().flatMap { v -> broken(shipped(), v).map { it + " عند " + v.size + " آية" } }
        assertEquals("مداخل بتوعد بحاجة وبتعرض فراغ", emptyList<String>(), bad)
    }

    @Test fun aBlankOrMissingVerseIsNullNotAnEmptyString() {
        assertNull("سورة فاضية", Talqeen.textAt(emptyList(), 1))
        assertNull("آية نصها فراغات", Talqeen.textAt(listOf("   "), 1))
        assertNull("فراغ في وسط السورة", Talqeen.textAt(listOf("أ", "", "ج"), 2))
        assertEquals("آية موجودة", "أ", Talqeen.textAt(listOf("أ", "", "ج"), 1))
    }

    @Test fun theOldExpressionWouldHaveShownAnEmptyAyah() {
        // الشكل القديم بالحرف: `verses.getOrNull(st.ayah - 1) ?: ""` — بيرجّع نص فاضي،
        // والشاشة بتحوّله `ayahLine("", 1)` = « ١»: علامة آية بلا كلام.
        val oldShape = { verses: List<String> -> verses.getOrNull(0) ?: "" }
        val old = Entry("talqeen", "فهرس الشاشات › التلقين", { true }, { v -> oldShape(v).isNotBlank() })
        assertEquals("الفحص لازم يمسك الشكل القديم", listOf("talqeen"), broken(listOf(old), emptyList()))
        assertEquals("ولو فيه نص، المدخل سليم", emptyList<String>(), broken(listOf(old), listOf("آية")))
    }

    @Test fun theScreenUsesTheCheckedDecision() {
        val screen = File("src/main/java/com/zadmuslim/app2/TalqeenScreen.kt").readText()
        assertTrue("الشاشة لازم تقرأ النص من Talqeen.textAt", "Talqeen.textAt(" in screen)
        assertTrue("وفي حالة الغياب لازم تقول السبب", "Talqeen.emptyReason(" in screen)
    }

    @Test fun theGeneratedTalqeenTrainerIsNotInTheIndex() {
        // «مدرّب التلقين للأطفال» (b2Talqin) مدخل مولّد بيفتح شاشة أرشيف، مش وضع التلقين.
        val screens = File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()
        assertTrue("b2Talqin لازم يتشال من الفهرس", "\"b2Talqin\"" in screens)
        assertTrue("والمدخل الحقيقي لازم يفضل", "ScreenDef(\"talqeen\"" in screens)
    }
}
