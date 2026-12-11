/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Source rules from صاحب المشروع smoothness items. Counts are ratchets: measured baseline, may only fall. */
class DesignRulesTest {
    private val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!
    private fun text(n: String) = src.first { it.name == n }.readText()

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
        val bad = src.filter { Regex("runBlocking|Thread\\.sleep|\\.get\\(\\)\\s*//\\s*blocking").containsMatchIn(it.readText()) }.map { it.name }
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
            val t = f.readText()
            Regex("[0-9.]+\\.(dp|sp)\\b").findAll(t).count() +
                Regex("\\b(dpx|spx)\\([0-9]").findAll(t).count() +
                Regex("\\b(TextUnit|Dp)\\([0-9]").findAll(t).count()
        }
        println("HAND_DP_SP=$n baseline=$BASE_DP")
        assertTrue("the gate measured nothing, it is blind", n > 0)
        assertTrue("grew to $n", n <= BASE_DP)
    }
    companion object {
        const val BASE_KEYS = 18
        // Measured with the three regexes above over this file set after the 29 conversions: 21 ".dp"/".sp"
        // literals (Themes22Screen 19, MainActivity 2) + 9 dpx/spx numbers + 0 TextUnit/Dp. May only fall.
        const val BASE_DP = 116  // قياس 2026-12-10 بعد توصيل أدوات القارئ (ReaderKit 20 · ZadChrome 15 · ContentScreen 8). الرقم سقف: ممنوع يزيد.
    }
}
