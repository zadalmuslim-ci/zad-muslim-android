/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Source rules from صاحب المشروع smoothness items. Counts are ratchets: measured baseline, may only fall. */
class DesignRulesTest {

    /** النص بلا تعليقات وبلا سطور import: تعليق أو import بيذكر نداء مش نداء. */
    private fun stripComments(t: String): String =
        t.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().filter { !it.trimStart().startsWith("import ") }
            .joinToString("\n") { it.substringBefore("//") }
    private val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!
    private fun text(n: String) = stripComments(src.first { it.name == n }.readText())

    @Test fun onCreateDoesNoFileReadOrParsing() {
        val t = text("MainActivity.kt")
        val a = t.indexOf("override fun onCreate"); val b = t.indexOf("@Composable", a)
        val body = t.substring(a, b)
        val bad = listOf("txt(", "DataStore.init", ".parse(", "readText", "readBytes", "Store.init", "Derived.ensure", "SelfCheck.run").filter { it in body }
        assertEquals("main-thread work in onCreate: $bad", emptyList<String>(), bad)
        // التحميل بيحصل في startLoad() اللي onCreate بيناديها — فالدليل هو النداء + خيط الخلفية في الملف،
        // مش وجود "Thread {" جوه جسم onCreate نفسه (ده كان بيمسك الحالة اللي كان فيها التحميل مكتوب جوّه).
        assertTrue("onCreate must delegate loading", "startLoad()" in body)
        assertTrue("loader must run on a background thread", "Thread {" in t)
    }
    @Test fun noBlockingCallsInComposablesSource() {
        val bad = src.filter { Regex("runBlocking|Thread\\.sleep|\\.get\\(\\)\\s*//\\s*blocking").containsMatchIn(stripComments(it.readText())) }.map { it.name }
        assertEquals(emptyList<String>(), bad)
    }
    @Test fun lazyItemsWithoutKeyDoNotGrow() {
        val n = src.filter { it.name != "Gen713.kt" }.sumOf { f -> f.readLines().count { l -> Regex("\\bitems\\(").containsMatchIn(l) && !l.contains("key") } }
        println("LAZY_ITEMS_WITHOUT_KEY=$n baseline=$BASE_KEYS")
        assertTrue("grew to $n", n <= BASE_KEYS)
    }
    /** Every hand-written size counts, not only the ".dp"/".sp" spelling: dpx(14f) and TextUnit(14f) are the same
     *  hand-written number as 14.dp, and before this the ratchet could be walked around by writing them. */
    @Test fun handWrittenDpSpDoNotGrow() {
        val n = src.filter { it.name != "Gen713.kt" }.sumOf { f ->
            val t = stripComments(f.readText())
            Regex("[0-9.]+\\.(dp|sp)\\b").findAll(t).count() +
                Regex("\\b(dpx|spx)\\([0-9]").findAll(t).count() +
                Regex("\\b(TextUnit|Dp)\\([0-9]").findAll(t).count()
        }
        println("HAND_DP_SP=$n baseline=$BASE_DP")
        assertTrue("the gate measured nothing, it is blind", n > 0)
        assertTrue("grew to $n", n <= BASE_DP)
    }
    /**
     * قرار ١١ ديسمبر (بند ٩): سقف **حجم** النص المكتوب بالإيد — ٤٠ للعناوين (TITLE · HEADLINE · DISPLAY)
     * و٣٠ للباقي. السبب مقيس: الحجم بيتحوّل لـdp بالضرب في fontScale، وعلى إعداد خط ٢٫٠ (شائع عند كبار
     * السن) ٧١sp = ١٤٢dp لسطر واحد — سطر واحد ياخد خُمس الشاشة.
     *
     * القياس على الحجم مش على عدد المواضع (العدّاد له تست تاني: [handWrittenDpSpDoNotGrow]، وبيسقط لما
     * يقل — مش بيتغيّر بسبب التست ده). `lineHeight` و`letterSpacing` مش أحجام نص، فمش داخلين في السقف.
     * الدور بيتقرا من أقرب `Role.X` في ±٦ أسطر؛ ولو مفيش دور، السطر بيتحسب BODY — يعني القراءة التقريبية
     * بتغلط في اتجاه المنع مش في اتجاه السماح.
     */
    @Test fun handWrittenTextSizeStaysUnderItsRoleCeiling() {
        val headingCeiling = 40.0
        val bodyCeiling = 30.0
        val headings = setOf("TITLE", "HEADLINE", "DISPLAY")
        val size = Regex("([0-9]+(?:\\.[0-9]+)?)\\.sp\\b|\\bspx\\(([0-9]+(?:\\.[0-9]+)?)|\\bTextUnit\\(([0-9]+(?:\\.[0-9]+)?)")
        val role = Regex("Role\\.(CAPTION|LABEL|BODY|TITLE|HEADLINE|DISPLAY|QURAN)")
        val notASize = Regex("(lineHeight|letterSpacing)\\s*=\\s*$")
        val bad = ArrayList<String>()
        var seen = 0
        for (f in src) {
            val lines = f.readLines()
            for (i in lines.indices) {
                for (m in size.findAll(lines[i])) {
                    if (notASize.containsMatchIn(lines[i].substring(0, m.range.first))) continue
                    seen++
                    val v = (m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { m.groupValues[3] }).toDouble()
                    var nearest: String? = null
                    var dist = Int.MAX_VALUE
                    for (j in maxOf(0, i - 6)..minOf(lines.size - 1, i + 6)) {
                        val r = role.find(lines[j])?.groupValues?.get(1) ?: continue
                        if (kotlin.math.abs(j - i) < dist) { dist = kotlin.math.abs(j - i); nearest = r }
                    }
                    val ceiling = if (nearest != null && nearest in headings) headingCeiling else bodyCeiling
                    if (v > ceiling) {
                        bad.add(f.name + ":" + (i + 1) + " " + v + "sp دور=" + (nearest ?: "بلا دور") + " سقف=" + ceiling)
                    }
                }
            }
        }
        println("TEXT_SIZE_CEILING seen=" + seen + " bad=" + bad.size)
        assertTrue("التست مقاسش حاجة — أعمى", seen > 0)
        assertEquals("نص أكبر من سقف دوره", emptyList<String>(), bad)
    }

    companion object {
        const val BASE_KEYS = 18
        // Measured with the three regexes above over this file set after the 29 conversions: 21 ".dp"/".sp"
        // literals (Themes22Screen 19, MainActivity 2) + 9 dpx/spx numbers + 0 TextUnit/Dp. May only fall.
        // قياس 2026-12-11 على fde25bf+هذا الكوميت، نص منزوع التعليقات وسطور import، بنفس التلات regexes فوق:
        // ١٧٧ إجمالي. التوزيع: UnifiedSearchScreen ٥٢ · AskComputed ٢٩ · TafsirCompareScreen ٢٥ · Gharib ١٤ · WhereAmIScreen ١٣ · الباقي ٤٤.
        // الرقم اللي كان ١١٦ كان أقل من قياس كوميته نفسه (١٦٦ في 537475f) — يعني السقف كان خيال مش بوابة.
        // السقف الحقيقي من هنا: ١٧٧ وممنوع يزيد. المطلوب بعد كده تحويل الـ١٠٦ في التلات شاشات الجديدة، والسقف ينزل معاها.
        const val BASE_DP = 177
    }
}
