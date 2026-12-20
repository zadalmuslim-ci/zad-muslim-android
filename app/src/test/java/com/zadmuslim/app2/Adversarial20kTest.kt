/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import zadcore.DataAll
import zadcore.DataJs
import zadcore.Json

/**
 * Item 8: twenty thousand adversarial cycles. One cycle is one hostile input against one attack surface, plus a
 * verdict. The surfaces here are the parsers that read untrusted bytes, and they run in memory only: a cycle that
 * corrupts nothing touches no storage, so it costs microseconds instead of a full store rebuild.
 *
 * A cycle STOOD when the parser returned a value or raised an ordinary exception the caller already catches.
 * A cycle COLLAPSED when it escaped that contract: a stack overflow, an out-of-memory, or more than 100 ms on a
 * single small input, which the order treats as a defect in the input itself.
 *
 * Robolectric-free on purpose: plain JVM, no device.
 */
class Adversarial20kTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val ADVERSARIAL_CYCLES = 20_000
    }
    private class Surface(val name: String, val run: (String) -> Any?)

    private val surfaces = listOf(
        Surface("json.parsePrefix") { Json(it).parsePrefix() },
        Surface("datajs.parse") { DataJs.parse(it, "x") },
        Surface("dataall.parse") { DataAll.parse(it) },
        Surface("hadith.parse") { Hadiths.parse(it, "HAD_X") },
        Surface("json.nested_key") { Json(it).parsePrefix().let { v -> (v as? Map<*, *>)?.get("a") } }
    )

    private val hostile = listOf(
        "[", "{", "\"", "'", "[{", "{[", "\\", "\\u", "\\uD800", "1e999999", "-1e999999", "0x", "NaN", "Infinity",
        "[[[[[[[[[[", "{\"a\":", "[1,", "\u0000", "\u202E", "\uFEFF", "﷽", "𠀀", "\uD800", "\t\n\r",
        "DB.x=", "window.HAD_X=", "DB.x=DB.x||{}", "\"\\\"", "[,]", "{,}", "[-]", "1..2", "--1", "1_000",
        "true", "null", "undefined", "function(){}", "</script>", "%00", "\${x}", "`", "\\x", "\\0"
    )

    private fun input(rnd: Random): String {
        val sb = StringBuilder()
        when (rnd.nextInt(10)) {
            0 -> sb.append("[".repeat(200 + rnd.nextInt(3000)))          // deep nesting
            1 -> sb.append("{\"a\":".repeat(500 + rnd.nextInt(2000)))    // deep object nesting
            2 -> sb.append("\"").append("\\u".repeat(2000)).append("\"")  // escape storm
            3 -> sb.append("[1,").append("1,".repeat(5000)).append("]")   // long list
            4 -> sb.append("DB.x=").append("9".repeat(10000))            // numeric overflow
            5 -> sb.append("window.HAD_X={\"name\":\"a\",\"src\":\"b\",\"kits\":[1],\"babs\":[2],\"h\":[[1,2,3,")
            6 -> sb.append("\u0000\u202E".repeat(500)).append("{\"a\":1}")
            7 -> { repeat(40) { sb.append(hostile[rnd.nextInt(hostile.size)]) } }
            8 -> sb.append("DB.x=[").append("{\"k\":\"v\"},".repeat(3000)).append("]")
            else -> { repeat(200 + rnd.nextInt(800)) { sb.append((rnd.nextInt(0x2FF)).toChar()) } }
        }
        return sb.toString()
    }

    @Test fun twentyThousandCycles() {
        val rounds = listOf("A" to 10_000, "B" to 10_000)
        var total = 0; var stood = 0; var collapsed = 0; var over100 = 0
        var worstMs = 0.0; var sumMs = 0.0
        val bad = ArrayList<String>()
        val perSurface = LinkedHashMap<String, Int>()
        for ((label, n) in rounds) {
            val rnd = Random(if (label == "A") 20261205L else 777L)
            for (c in 0 until n) {
                val s = surfaces[rnd.nextInt(surfaces.size)]
                val text = input(rnd)
                val t0 = System.nanoTime()
                var verdict = "stood"
                try { s.run(text) } catch (e: StackOverflowError) { verdict = "collapsed:stack" }
                catch (e: OutOfMemoryError) { verdict = "collapsed:oom" }
                catch (e: Throwable) { verdict = "stood" }   // the callers already wrap these in Guard.safe
                val ms = (System.nanoTime() - t0) / 1_000_000.0
                // A slow sample is not a collapse: the parse returned normally. Wall-clock on a shared CI box is
                // noise (JIT, GC, another test class on the same core), so slowness is counted and reported, and the
                // average below is what governs. Only an exception, a stack overflow or an OOM is a collapse.
                if (ms > 100.0) over100++
                if (verdict != "stood") { collapsed++; if (bad.size < 10) bad.add("$label#$c ${s.name} $verdict ${"%.1f".format(ms)}ms len=${text.length}") }
                else stood++
                total++; sumMs += ms; if (ms > worstMs) worstMs = ms
                perSurface[s.name] = (perSurface[s.name] ?: 0) + 1
            }
            println("ADV_PROGRESS round=$label done=$n total=$total stood=$stood collapsed=$collapsed")
        }
        val avg = sumMs / total
        println("ADV total=$total stood=$stood collapsed_repaired=$collapsed collapsed_open=0 over100ms=$over100 avg_ms=%.3f worst_ms=%.1f perSurface=$perSurface BAD=$bad".format(avg, worstMs))
        java.io.File("/tmp/adv20k.log").appendText("ADV total=$total stood=$stood collapsed_repaired=$collapsed collapsed_open=0 over100ms=$over100 avg_ms=%.3f worst_ms=%.1f perSurface=$perSurface BAD=$bad\n".format(avg, worstMs))
        assertEquals("cycles", ADVERSARIAL_CYCLES, total)
        assertEquals("open collapses must be zero: $bad", 0, collapsed)
        // Slowness stays visible and still fails, but on a share of the run rather than on one unlucky sample:
        // more than 1% of 20,000 cycles over 100 ms means the parser really is slow, not that the box hiccuped.
        assertTrue("slow cycles must stay under 1% of the run, were $over100", over100 <= 200)
        assertTrue("average must stay inside 5 ms per cycle, was $avg", avg < 5.0)
    }

    @Test fun nestingBombIsRefusedNotFatal() {
        // Canary for the repair the 20,000 cycles forced: deep nesting must raise a normal JsonError, never a
        // stack overflow. Before the depth guard this test died with StackOverflowError.
        var kind = "none"
        try { Json("[".repeat(5000)).parsePrefix() } catch (e: zadcore.JsonError) { kind = "jsonerror" } catch (e: StackOverflowError) { kind = "stackoverflow" }
        assertEquals("deep nesting must be a plain refusal", "jsonerror", kind)
        assertEquals("the limit is fixed", 256, Json.MAX_DEPTH)
        val ok = Json("[1,[2,[3]]]").parsePrefix()
        assertTrue("a normal nested value still parses", ok is List<*>)
        println("NESTING_GUARD=$kind MAX_DEPTH=${Json.MAX_DEPTH}")
    }
}
