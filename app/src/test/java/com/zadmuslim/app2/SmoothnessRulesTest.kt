package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة السلاسة — النسخة ٢. عمل بيتكرّر كل recomposition، أو قائمة كسولة بلا هوية، أو تخصيص جوّه عنصر.
 *
 * **ليه:** تدقيق ١٠ ديسمبر لقى عمل برّه `remember` فى composables، وقوائم بلا `key`، وتخصيص جوّه عناصر.
 * أمثلة مقيسة: أسما كانت ٩٩ cast + ٩٩ خريطة فاضية كل recomposition · `babsOf` فى الحديث ٥٦٤٦٦٢ مقارنة
 * فى البناء الواحد على بيانات رياض الصالحين (٤٧١ بابًا × ١٨٩٦ حديثًا) · المكتبة ٣٤٣٠ مقارنة لكل بناء.
 *
 * **القواعد (لكل `@Composable`):**
 *  A  عمل تقيل (`map`/`filter`/`filterKeys`/`sortedBy*`/`sum`/`sumOf`/`toList`/`mapIndexed`) فى
 *     **المستوى الأول من جسم الدالة** برّه `remember`.
 *  B  `items(...)`/`itemsIndexed(...)` بلا `key`، **ما عدا صيغة العدد**: `items(7)` و`items(x.size)` —
 *     هوية العنصر هى الفهرس، و`key` مش محتاجة (حكم المراجعة على الشجرة).
 *  C  `as?` أو `emptyMap()`/`emptyList()`/`mutableStateOf(...)` فى **المستوى الأول من جسم العنصر**.
 *
 * **حدود البوابة (مسجّلة ومختبَرة، مش مسكوت عنها):**
 *  1. العمل **جوّه أى لامبدا** مش مخالفة A: `remember` مش قانونى جوّه لامبدا `LazyListScope` (جسم
 *     `LazyColumn {}`) ولا جوّه لامبدا غير `@Composable` زى `CategoryTemplate(rows) { … }`. الإصلاح
 *     هناك **رفع** العمل برّه الحاوية، مش `remember` جواه. الاختبار `workInsideALambdaIsNotRuleA`
 *     بيثبت إن البوابة ما بتطالبش بحاجة مستحيلة.
 *  2. `key` موجود فى رأس النداء = مقبول، حتى لو `key = { it }` على عنصر ثابت. البوابة بتتحقق من
 *     الوجود مش من جودة المفتاح.
 *  3. ما بتقيسش زمن إطار ولا jank — ده محتاج جهاز (APK + Macrobenchmark).
 *  4. ما بتشوفش التخصيص غير المباشر (دوال مساعدة بتبنى قوائم).
 *  5. بتقرا النص الساكن: `remember` جوّه `if` أو `when` بيتشال كأنه برّه.
 *
 * **الاستثناءات المعلنة** (`baseline`): مفتاح «الملف::الدالة::القاعدة» وعدد مراته وسببه. العدد جزء من
 * المفتاح، فمخالفة زيادة واحدة بتفشل. والمفتاح اللى ما بقاش موجود بيفشل كمان (اللستة بتنقص ومش بتتعفّن).
 *
 * **إزاى تولّد الـbaseline على شجرة مختلفة:** `python3 gate_smooth_v2.py <مجلد المصادر> --emit`
 * بيطبع البلوك جاهز من نفس منطق البوابة، سطر بسطر.
 */
class SmoothnessRulesTest {

    private data class Known(val count: Int, val why: String)
    internal data class Finding(val file: String, val fn: String, val rule: String, val line: Int, val detail: String) {
        override fun toString() = "$file:$line [$fn] rule $rule ($detail)"
    }

    /** استثناءات معلنة: «الملف::الدالة::القاعدة» ← (عدد المرات، السبب). */
    private val baseline: Map<String, Known> = mapOf(
        // فاضى عن قصد: الشجرة عدّت بصفر مخالفات يوم ١٠ ديسمبر ٢٠٢٦. أى مفتاح هنا لازم يبقى له
        // سبب مقيس فى تعليق، وأى مفتاح مالوش مخالفة بيفشل الاختبار التالت (الاستثناء الميت).
    )

    private val heavy = Regex("\\.(map|filter|filterKeys|sortedBy\\w*|sum|sumOf|toList|mapIndexed)\\s*[({]")
    private val lazyStart = Regex("\\b(LazyColumn|LazyRow|LazyVerticalGrid)\\s*[({]")
    private val itemsCall = Regex("\\b(items|itemsIndexed)\\s*\\(")
    private val castInside = Regex("\\bas\\?\\s|emptyMap\\s*\\(|emptyList\\s*\\(|mutableStateOf\\s*\\(")
    private val countForm = Regex("^(\\d+|[\\w.]+\\.(size|count)\\s*(\\(\\s*\\))?)\\s*$")
    private val rememberStart = Regex("\\bremember\\s*[({]")

    /** جسم من أول `{` بعد [from] بموازنة الأقواس. */
    private fun body(text: String, from: Int): String {
        val i = text.indexOf('{', from)
        if (i < 0) return ""
        var depth = 0
        var j = i
        while (j < text.length) {
            if (text[j] == '{') depth++
            else if (text[j] == '}') {
                depth--
                if (depth == 0) break
            }
            j++
        }
        return if (j < text.length) text.substring(i, j + 1) else ""
    }

    /** مؤشر ما بعد القوس اللى بيقفل النداء اللى اتفتح قبله. */
    private fun afterParen(text: String, idxAfterOpen: Int): Int {
        var depth = 0
        var j = idxAfterOpen - 1
        while (j < text.length) {
            if (text[j] == '(') depth++
            else if (text[j] == ')') {
                depth--
                if (depth == 0) return j + 1
            }
            j++
        }
        return idxAfterOpen
    }

    /** عمق الأقواس عند [index] — ١ = المستوى الأول من الجسم. */
    private fun depthAt(text: String, index: Int): Int {
        var d = 0
        for (i in 0 until index) {
            when (text[i]) {
                '{' -> d++
                '}' -> d--
            }
        }
        return d
    }

    /** يشيل بلوكات `remember(...) { ... }` — العمل جواها بيتنفّذ مرة واحدة، فمش مخالفة. */
    private fun stripRemember(b: String): String {
        val sb = StringBuilder()
        var i = 0
        while (true) {
            val m = rememberStart.find(b, i)
            if (m == null) { sb.append(b.substring(i)); break }
            sb.append(b, i, m.range.first)
            var j = m.range.last
            if (b[j] == '(') j = afterParen(b, j + 1)
            while (j < b.length && b[j] != '{') j++
            var depth = 0
            while (j < b.length) {
                if (b[j] == '{') depth++
                else if (b[j] == '}') {
                    depth--
                    if (depth == 0) break
                }
                j++
            }
            i = j + 1
        }
        return sb.toString()
    }

    /** `emptyList()`/`emptyMap()` بعد `?:` احتياطى بيتنفّذ لو النتيجة null بس — مش عمل لكل بناء. */
    private fun isFallback(text: String, index: Int): Boolean {
        val head = text.substring(maxOf(0, index - 8), index)
        return head.contains("?:")
    }

    private fun lineAt(text: String, index: Int): Int = text.substring(0, index).count { it == '\n' } + 1

    /** المسح — مفصول عن قراءة الملفات عشان يتجرّب بحقن عطل. */
    internal fun scan(sources: List<Pair<String, String>>): List<Finding> {
        val out = ArrayList<Finding>()
        for ((file, text) in sources) {
            var m = Regex("@Composable").find(text)
            while (m != null) {
                val fm = Regex("fun\\s+([\\w.]+)\\s*\\(").find(text.substring(m.range.last, minOf(text.length, m.range.last + 400)))
                if (fm == null) { m = Regex("@Composable").find(text, m.range.last); continue }
                val fn = fm.groupValues[1]
                val bodyStart = m.range.last + fm.range.last
                val b = body(text, bodyStart)
                if (b.isNotEmpty()) {
                    val outside = stripRemember(b)
                    for (h in heavy.findAll(outside)) {
                        if (depthAt(outside, h.range.first) != 1) continue
                        out.add(Finding(file, fn, "A", lineAt(text, bodyStart) + outside.substring(0, h.range.first).count { it == '\n' }, h.groupValues[1]))
                    }
                    for (l in lazyStart.findAll(b)) {
                        val lb = body(b, l.range.last)
                        for (it2 in itemsCall.findAll(lb)) {
                            val close = afterParen(lb, it2.range.last + 1)
                            val head = lb.substring(it2.range.last + 1, minOf(close, lb.length))
                            val first = head.substringBefore(',').trim().trimEnd(')').trim()
                            val line = lineAt(text, bodyStart) + b.substring(0, l.range.last).count { it == '\n' } + lb.substring(0, it2.range.first).count { it == '\n' }
                            if (!head.contains("key") && !countForm.matches(first)) {
                                out.add(Finding(file, fn, "B", line, it2.groupValues[1]))
                            }
                            val ib = body(lb, close)
                            if (ib.isNotEmpty()) {
                                val inner = stripRemember(ib)
                                val c = castInside.findAll(inner).firstOrNull {
                                    depthAt(inner, it.range.first) == 1 && !isFallback(inner, it.range.first)
                                }
                                if (c != null) out.add(Finding(file, fn, "C", line, c.value.trim()))
                            }
                        }
                    }
                }
                m = Regex("@Composable").find(text, m.range.last)
            }
        }
        return out
    }

    private fun sources(): List<Pair<String, String>> {
        val dir = File("src/main/java/com/zadmuslim/app2")
        assertTrue("main sources not found: ${dir.absolutePath}", dir.isDirectory)
        return dir.listFiles { f -> f.name.endsWith(".kt") }!!.sortedBy { it.name }
            .map { Pair(it.name, it.readText()) }
    }

    private fun group(found: List<Finding>): Map<String, Int> =
        found.groupingBy { "${it.file}::${it.fn}::${it.rule}" }.eachCount()

    @Test fun noNewWorkRepeatsEveryRecomposition() {
        val all = sources()
        assertTrue("too few sources scanned (${all.size}) — البوابة كانت هتعدّى من غير فحص", all.size >= 60)
        val found = scan(all)
        val counts = group(found)
        val unexpected = ArrayList<String>()
        for ((key, n) in counts) {
            val known = baseline[key]
            if (known == null) unexpected.add("$key ×$n (جديدة)")
            else if (known.count != n) unexpected.add("$key ×$n (المعلن ${known.count})")
        }
        val lines = found.filter { f -> unexpected.any { it.startsWith("${f.file}::${f.fn}::${f.rule} ") } }
        assertEquals("مخالفات سلاسة جديدة:\n" + lines.joinToString("\n") + "\n" + unexpected.joinToString("\n"),
            emptyList<Finding>(), lines)
    }

    @Test fun aStaleExemptionFailsTheGate() {
        val counts = group(scan(sources()))
        val stale = baseline.keys.filter { it !in counts }
        assertEquals("استثناءات ما بقتش موجودة — شيلها من baseline:\n" + stale.joinToString("\n"),
            emptyList<String>(), stale)
    }

    /** القاعدة A بتسقط عطل مزروع، وبتسمّى السطر. */
    @Test fun ruleACatchesWorkOutsideRemember() {
        val bad = "class F {\n    @Composable\n    fun bad(x: List<Int>) {\n        val n = x.filter { it > 0 }.size\n    }\n}\n"
        val f = scan(listOf(Pair("F.kt", bad)))
        assertEquals("rule A must catch filter outside remember", 1, f.count { it.rule == "A" })
        assertEquals("rule A must name the line", 4, f.first { it.rule == "A" }.line)
        val ok = "class F {\n    @Composable\n    fun ok(x: List<Int>) {\n        val n = remember(x) { x.filter { it > 0 }.size }\n    }\n}\n"
        assertEquals("filter inside remember is fine", 0, scan(listOf(Pair("F.kt", ok))).size)
    }

    /** البوابة ما بتطالبش بحاجة مستحيلة: عمل جوّه لامبدا مش مخالفة A. */
    @Test fun workInsideALambdaIsNotRuleA() {
        val inLazy = "class F {\n    @Composable\n    fun f(x: List<Int>) {\n        LazyColumn {\n            val y = x.filter { it > 0 }\n        }\n    }\n}\n"
        assertEquals("work inside a LazyListScope lambda is not rule A (remember is not legal there)",
            0, scan(listOf(Pair("F.kt", inLazy))).count { it.rule == "A" })
        val inPlain = "class F {\n    @Composable\n    fun f(x: List<Int>) {\n        Plain(x) { v -> v.map { it * 2 } }\n    }\n}\n"
        assertEquals("work inside a non-composable lambda is not rule A",
            0, scan(listOf(Pair("F.kt", inPlain))).count { it.rule == "A" })
    }

    /** القاعدة B بتسقط `items` بلا key، وبتعدّى صيغة العدد. */
    @Test fun ruleBCatchesMissingKeys() {
        val bad = "class F {\n    @Composable\n    fun bad(x: List<Int>) {\n        LazyColumn {\n            items(x) { i -> Text(\"\" + i) }\n        }\n    }\n}\n"
        assertEquals("rule B must catch items without key", 1, scan(listOf(Pair("F.kt", bad))).count { it.rule == "B" })
        val count = "class F {\n    @Composable\n    fun ok(x: List<Int>) {\n        LazyColumn {\n            items(x.size) { i -> Text(\"\" + i) }\n        }\n    }\n}\n"
        assertEquals("items(count) needs no key", 0, scan(listOf(Pair("F.kt", count))).count { it.rule == "B" })
        val keyed = "class F {\n    @Composable\n    fun ok(x: List<Int>) {\n        LazyColumn {\n            items(x, key = { it }) { i -> Text(\"\" + i) }\n        }\n    }\n}\n"
        assertEquals("keyed items pass", 0, scan(listOf(Pair("F.kt", keyed))).size)
    }

    /** احتياطى بعد ?: مش عمل لكل بناء، فمش مخالفة. */
    @Test fun aNullFallbackIsNotPerItemWork() {
        val ok = "class F {\n    @Composable\n    fun f(x: List<Any>, m: Map<String, List<Int>>) {\n        LazyColumn {\n            items(x, key = { it }) { e -> val r = m[\"a\"] ?: emptyList<Int>() }\n        }\n    }\n}\n"
        assertEquals("emptyList after ?: is a fallback, not per-item work", 0, scan(listOf(Pair("F.kt", ok))).count { it.rule == "C" })
    }

    /** القاعدة C بتسقط cast جوّه عنصر، وبتعدّى اللمسة اللى جوّه onClick. */
    @Test fun ruleCCatchesPerItemAllocation() {
        val bad = "class F {\n    @Composable\n    fun bad(x: List<Any>) {\n        LazyColumn {\n            items(x, key = { it }) { e -> val m = e as? Map<*, *> ?: emptyMap<Any?, Any?>() }\n        }\n    }\n}\n"
        assertEquals("rule C must catch a cast in the item body", 1, scan(listOf(Pair("F.kt", bad))).count { it.rule == "C" })
        val handler = "class F {\n    @Composable\n    fun ok(x: List<Any>) {\n        LazyColumn {\n            items(x, key = { it }) { e ->\n                Text(\"x\", Modifier.clickable { val m = e as? Map<*, *> ?: emptyMap<Any?, Any?>() })\n            }\n        }\n    }\n}\n"
        assertEquals("a cast inside an onClick handler is not per-item work", 0, scan(listOf(Pair("F.kt", handler))).count { it.rule == "C" })
    }

    /** لو المسح مالقاش ملفات، البوابة تفشل بدل ما تعدّى من غير فحص. */
    @Test fun anEmptyScanFailsTheGate() {
        assertEquals("an empty source list must find nothing", 0, scan(emptyList()).size)
        val dir = File("src/main/java/com/zadmuslim/app2")
        assertTrue("main sources not found — البوابة ما بتفحصش حاجة", dir.isDirectory)
        assertTrue("too few sources (${dir.listFiles()?.size ?: 0})", (dir.listFiles()?.count { it.name.endsWith(".kt") } ?: 0) >= 60)
    }
}
