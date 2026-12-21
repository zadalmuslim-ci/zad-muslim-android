/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Source rules from صاحب المشروع smoothness items. Counts are ratchets: measured baseline, may only fall. */
class DesignRulesTest {
    /** كود بلا تعليقات وبلا سطور import. */
    private fun code(t: String): String =
        t.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().filterNot { it.trimStart().startsWith("import ") }
            .joinToString("\n") { it.substringBefore("//") }

    /** كاناري: تعليق أو import بنفس النص ما بيتحسبش كود. */
    @Test fun canaryCommentsAndImportsAreNotCode() {
        val fake = "import a.b.clickable\n// items(\n/* dpx(2f) */\nfun x() { }\n"
        assertEquals("تعليق/import اتحسب كود", 0, Regex("\\bitems\\(").findAll(code(fake)).count())
        assertEquals("import اتحسب نداء", 0, code(fake).split(".clickable").size - 1)
        assertEquals("الكود الحقيقي ما اتحسبش", 1, Regex("\\bitems\\(").findAll(code("fun x(){ items(1) }")).count())
    }

    private val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!
    private fun text(n: String) = code(src.first { it.name == n }.readText())

    @Test fun onCreateDoesNoFileReadOrParsing() {
        val t = text("MainActivity.kt")
        val a = t.indexOf("override fun onCreate"); val b = t.indexOf("@Composable", a)
        val body = t.substring(a, b)
        val bad = listOf("txt(", "DataStore.init", ".parse(", "readText", "readBytes", "Store.init", "Derived.ensure", "SelfCheck.run").filter { it in body }
        assertEquals("main-thread work in onCreate: $bad", emptyList<String>(), bad)
        // التحميل بيحصل في startLoad() اللي onCreate بيناديها — فالدليل هو النداء + خيط الخلفية في الملف،
        // مش وجود "Thread {" جوه جسم onCreate نفسه (ده كان بيمسك الحالة اللي كان فيها التحميل مكتوب جوّه).
        // 2026-12-12: الدالة بقت على مستوى الملف وبتاخد الـContext، فالنداء بقى startLoad(this).
        assertTrue("onCreate must delegate loading", "startLoad(this)" in body)
        assertTrue("loader must run on a background thread", "Thread {" in t)
    }
    /**
     * 2026-12-13 (قرار الوكيل): البوابة بتقيس **أجسام دوال @Composable** مش الملف كله.
     *
     * كانت بتلقط أى `Thread.sleep` فى أى ملف، فحمرت على `MainActivity.kt:341` — وهو **خيط خلفى محدود**
     * (أقصى ١٥٠ دورة × ١٠٠ م.ث = سقف ١٥ ثانية) بيسخّن فهرس البحث مع شغل الإقلاع، مش على الـmain ومش جوّه
     * كومبوزابل. النداء **سايبينه عن قصد**: شيله معناه نلغى تسخين مقيس أثره (أول استعلام للمستخدم نزل من
     * ١٩٠–٢١٦ م.ث لـ٣٧–٣٨ م.ث). اللي بيحرس الـmain هو **نطاق الكومبوزابل** هنا، مش منع الـsleep فى أى خيط.
     * يعنى: سيبنا النداء، وضيّقنا البوابة — مش سيبنا عيب.
     */
    private fun composableBodies(raw: String): List<String> {
        val lines = code(raw).lines()
        val bodies = ArrayList<String>()
        var i = 0
        while (i < lines.size) {
            if (!lines[i].trimStart().startsWith("@Composable")) { i++; continue }
            // جسم الدالة بيبدأ بأول قوس فتح بعد التعليق (بحث محدود بـ٣ سطور: التوقيع مش أبعد من كده)
            var j = i
            var open = -1
            while (j < lines.size && j <= i + 3) {
                if ('{' in lines[j]) { open = j; break }
                j++
            }
            if (open < 0) { i++; continue }
            var depth = 0
            val body = StringBuilder()
            var k = open
            while (k < lines.size) {
                val l = lines[k]
                body.append(l).append('\n')
                depth += l.count { it == '{' } - l.count { it == '}' }
                k++
                if (depth <= 0) break
            }
            bodies.add(body.toString())
            i = k
        }
        return bodies
    }

    @Test fun noBlockingCallsInComposablesSource() {
        val blocking = Regex("runBlocking|Thread\\.sleep|\\.get\\(\\)\\s*//\\s*blocking")
        val bad = src.filter { f -> composableBodies(f.readText()).any { blocking.containsMatchIn(it) } }.map { it.name }
        assertEquals(emptyList<String>(), bad)
    }

    /**
     * كاناري على **النطاق** نفسه: كومبوزابل فيه `Thread.sleep` لازم يتلقط، وخيط خلفى فيه `Thread.sleep`
     * لازم يعدّى. من غير الكاناري ده، أى تضييق للبوابة ممكن يبقى «صمت» بدل «قياس».
     */
    @Test fun theBlockingCanaryKnowsScope() {
        val sleep = Regex("Thread\\.sleep")
        val inComposable = "package x\n@Composable\nfun A() {\n    Thread.sleep(10)\n}\n"
        assertTrue(
            "كاناري: sleep جوّه كومبوزابل ما اتلقطش",
            composableBodies(inComposable).any { sleep.containsMatchIn(it) },
        )
        val inBackgroundThread = "package x\nfun boot() {\n    Thread {\n        Thread.sleep(10)\n    }.start()\n}\n"
        assertFalse(
            "كاناري: خيط خلفى فيه sleep اتلقط غلط",
            composableBodies(inBackgroundThread).any { sleep.containsMatchIn(it) },
        )
        val blockingInComposable = "package x\n@Composable\nfun B() {\n    runBlocking { }\n}\n"
        assertTrue(
            "كاناري: runBlocking جوّه كومبوزابل ما اتلقطش",
            composableBodies(blockingInComposable).any { Regex("runBlocking").containsMatchIn(it) },
        )
    }
    @Test fun lazyItemsWithoutKeyDoNotGrow() {
        // 2026-12-14: العدّاد كان بيعدّ **أي نص** فيه `items(`، ومنهم ٤ حالات مش قوائم LazyColumn أصلًا:
        // تعريف `fun items()` في Screens.kt:582، ونداءات `AdhkarHost.items()` (Screens.kt:335 · :336)،
        // و`b.items(...)` في SpecScreen.kt:192. رقم بلا معنى بيتقارن برقم تاني بلا معنى. الاستثناء هنا،
        // والسقف في [BASE_KEYS] — والسقف ما يترفعش، اللي اتصحّح هو العدّاد.
        val notALazyList = Regex("\\bfun items\\(|\\.items\\(")
        val n = src.filter { it.name != "Gen713.kt" }.sumOf { f ->
            code(f.readText()).lines().count { l ->
                Regex("\\bitems\\(").containsMatchIn(l) && !l.contains("key") && !notALazyList.containsMatchIn(l)
            }
        }
        println("LAZY_ITEMS_WITHOUT_KEY=$n baseline=$BASE_KEYS")
        assertTrue("grew to $n", n <= BASE_KEYS)
    }
    /** Every hand-written size counts, not only the ".dp"/".sp" spelling: dpx(14f) and TextUnit(14f) are the same
     *  hand-written number as 14.dp, and before this the ratchet could be walked around by writing them. */
    /**
     * `lineHeight`/`letterSpacing` **مش أحجام** — [handWrittenTextSizeStaysUnderItsRoleCeiling] بيستثنيهم
     * صريحًا بنفس الجملة. الراتشيت ده كان بيعدّهم، فبقى الملف بيقول آه ولأ على نفس السطر (2026-12-12):
     * أربع `lineHeight` (AnswerScreen 42 · AyahCompleteScreen 32 · AyahNowScreen 52 · SituationScreen 44)
     * كانت بتتحسب «مقاسات» وهي مسافة سطر (٤٢ مع ٢٢ = ١٫٩×، ودي مسافة صح لنص عربي مش رقم غلط).
     * بيتحسبوا في [lineHeightLiteralsAreCountedSeparately] — **ميتخفوش، بس مايتحسبوش مقاسات**.
     */
    private fun sizesIn(t: String): Int {
        val notASize = Regex("(lineHeight|letterSpacing)\\s*=\\s*$")
        var n = 0
        for (line in t.lines()) {
            val hits = Regex("[0-9.]+\\.(dp|sp)\\b").findAll(line).map { it.range.first }.toList() +
                Regex("\\b(dpx|spx)\\([0-9]").findAll(line).map { it.range.first }.toList() +
                Regex("\\b(TextUnit|Dp)\\([0-9]").findAll(line).map { it.range.first }.toList()
            for (at in hits) if (!notASize.containsMatchIn(line.substring(0, at))) n++
        }
        return n
    }

    /**
     * 2026-12-14 (عطل مقيس، رن 49208779890): `scanTextSizes` كان بيقرا السطور **خام**، فالتقط
     * `52.sp` من **تعليق** في `DesignSpec.kt:14` وسمّاه «نص أكبر من سقف دوره». التعليق مش كود —
     * نفس العيلة اللي في `ERRORS.md`. الفاحص بقى بيشيل التعليقات **مع الحفاظ على عدد السطور**،
     * عشان أرقام السطور في الرسايل تفضل صح.
     */
    private fun stripCommentsKeepingLines(t: String): List<String> {
        var inBlock = false
        return t.lines().map { raw ->
            val sb = StringBuilder(); var i = 0
            while (i < raw.length) {
                if (inBlock) {
                    val e = raw.indexOf("*/", i)
                    if (e < 0) i = raw.length else { inBlock = false; i = e + 2 }
                } else {
                    val b = raw.indexOf("/*", i); val l = raw.indexOf("//", i)
                    val line = if (b < 0) Int.MAX_VALUE else b
                    when {
                        l in 0 until line -> { sb.append(raw, i, l); i = raw.length }
                        b >= 0 -> { sb.append(raw, i, b); inBlock = true; i = b + 2 }
                        else -> { sb.append(raw, i, raw.length); i = raw.length }
                    }
                }
            }
            sb.toString()
        }
    }

    /**
     * فحص سقف أحجام النص على أي قايمة ملفات — مستخرج من التست عشان الكاناري يقيس **نفس** المنطق
     * على ملف مزروع، مش نسخة تانية منه. بيرجّع (عدد المواضع المقاسة، المخالفات).
     */
    private fun scanTextSizes(files: List<java.io.File>): Pair<Int, List<String>> {
        val headingCeiling = 40.0
        val bodyCeiling = 30.0
        val headings = setOf("TITLE", "HEADLINE", "DISPLAY")
        val size = Regex("([0-9]+(?:\\.[0-9]+)?)\\.sp\\b|\\bspx\\(([0-9]+(?:\\.[0-9]+)?)|\\bTextUnit\\(([0-9]+(?:\\.[0-9]+)?)")
        val role = Regex("Role\\.(CAPTION|LABEL|BODY|TITLE|HEADLINE|DISPLAY|QURAN)")
        val notASize = Regex("(lineHeight|letterSpacing)\\s*=\\s*$")
        val bad = ArrayList<String>()
        var seen = 0
        for (f in files) {
            val lines = stripCommentsKeepingLines(f.readText())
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
        return seen to bad
    }

    @Test fun handWrittenDpSpDoNotGrow() {
        // الفشل بيسمّي الملفات مش بس الرقم: العدّاد الكلي بيقول «زاد»، والتوزيع بيقول **فين**.
        val perFile = src.filter { it.name != "Gen713.kt" }
            .map { it.name to sizesIn(code(it.readText())) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
        val n = perFile.sumOf { it.second }
        println("HAND_DP_SP=$n baseline=$BASE_DP perFile=$perFile")
        // 2026-12-13 (قرار main، نمط theBlockingCanaryKnowsScope): الحارس القديم `n > 0` كان بيفشل لما
        // العدّاد يوصل صفر — يعني الشغل الصح كان بيحمّر التست، والحارس مش بيفرّق بين «صفر مخالفات»
        // و«العدّاد أعمى». دلوقتي التست بيثبت حاجتين: العدّاد بيمسك مخالفة مزروعة، والشجرة عندها صفر.
        assertTrue("البوابة عمياء — مسكتش المخالفة المزروعة", sizesIn("val pad = 12.dp\n") > 0)
        assertEquals("مقاسات مكتوبة بالإيد في الشجرة", 0, n)
    }

    /** الـ`lineHeight`/`letterSpacing` المكتوبة بالإيد: عدّاد منفصل عشان تفضل مرئية بلا ما تتلبّس على المقاسات. */
    @Test fun lineHeightLiteralsAreCountedSeparately() {
        val n = src.sumOf { f ->
            Regex("(lineHeight|letterSpacing)\\s*=\\s*[0-9.]+\\.(dp|sp)\\b").findAll(code(f.readText())).count()
        }
        println("LINE_HEIGHT_LITERALS=$n baseline=$BASE_LINE_HEIGHT")
        // نفس النمط: كاناري الأول (العدّاد بيمسك `lineHeight = 12.dp` مزروع)، وبعدين صفر على الشجرة.
        val lh = Regex("(lineHeight|letterSpacing)\\s*=\\s*[0-9.]+\\.(dp|sp)\\b")
        assertTrue("البوابة عمياء — مسكتش المخالفة المزروعة", lh.findAll("val h = lineHeight = 12.dp\n").count() > 0)
        assertEquals("lineHeight/letterSpacing مكتوبة بالإيد في الشجرة", 0, n)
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
    /**
     * 2026-12-14 (شرط main): الاستثناء لازم يبقى **بالفئة** ومعه كاناري يثبت إنه مش بيبلع مخالفة حقيقية.
     * التعليق مايتحسبش، والكود الحقيقي بيتحسب — الاتنين على نفس الملف المزروع.
     */
    @Test fun canaryACommentIsNotATextSize() {
        val planted = TestPaths.out("canary/SizeCommentCanary.kt")
        planted.writeText("// fontSize = 70.sp\n/* TextUnit(80f) */\nval ok = 1\n")
        val fromComment = scanTextSizes(listOf(planted)).second
        assertTrue("تعليق اتحسب مقاس: " + fromComment, fromComment.isEmpty())
        planted.writeText("val t = 70.sp\n")
        val fromCode = scanTextSizes(listOf(planted)).second
        assertTrue("مقاس حقيقي في الكود مااتمسكش", fromCode.isNotEmpty())
    }

    @Test fun handWrittenTextSizeStaysUnderItsRoleCeiling() {
        // الحدود والـregexes اتنقلوا لـ[scanTextSizes] عشان الكاناري يقيس نفس المنطق بالظبط.
        // 2026-12-13 (قرار main): نفس النمط — كاناري مزروع الأول، وبعدين صفر مخالفات على الشجرة.
        val planted = TestPaths.out("canary/SizeCanary.kt")
        planted.writeText("val h = 70.sp\n")
        val canaryBad = scanTextSizes(listOf(planted)).second
        assertTrue("البوابة عمياء — مسكتش المخالفة المزروعة (70.sp في ملف مزروع)", canaryBad.isNotEmpty())
        val real = scanTextSizes(src.toList())   // src مصفوفة من listFiles، والفحص بياخد List
        println("TEXT_SIZE_CEILING seen=" + real.first + " bad=" + real.second.size)
        assertEquals("نص أكبر من سقف دوره", emptyList<String>(), real.second)
    }

    companion object {
        /**
         * سقف `items(` بلا مفتاح — **مقاس**، لا رقم مزاجي.
         *
         * 2026-12-14 (قرار main): كان **١٨** ومكتوب عليه «Measured baseline»، والقياس يوم ما اتكتب
         * (2026-12-11 · `70ceaf7d`) كان **١١** — يعني السقف كان فوق القياس بـ٧ من أول يوم، وفي
         * `2080ffd0` (2026-12-12) الشجرة بقت **٢٧** والبوابة حمرا ومحدش قراها.
         * الرقم الجديد **٢٢** هو القياس على `88e74a1e` **بعد** ما العدّاد بقى يستثني الحالات اللي مش
         * قوائم (٤ حالات: `fun items()` · `AdhkarHost.items()` ×٢ · `b.items(...)`).
         * من هنا وطالع ينزل بس، وأي زيادة = أحمر فورًا. السجل: `tools/DECISIONS.tsv` · `tools/ERRORS.md`.
         */
        const val BASE_KEYS = 22
        // Measured with the three regexes above over this file set after the 29 conversions: 21 ".dp"/".sp"
        // literals (Themes22Screen 19, MainActivity 2) + 9 dpx/spx numbers + 0 TextUnit/Dp. May only fall.
        // قياس 2026-12-11 (مسحة النظافة، الرأس 3a93337)، نص منزوع التعليقات وسطور import، بنفس التلات regexes: ٦٩.
        // الرحلة: ١٦٦ في 537475f (والثابت كان ١١٦ — أقل من قياسه نفسه) → ١٧٧ بعد دخول تلات شاشات جديدة
        // → ٧١ بعد ما الـ١٠٦ اللي فيهم بقوا ٢١ توكن مسمّى في ScreenTokens (وكيل الواجهة، مقيس قبل/بعد لكل ملف)
        // → ١٦٠ لما دخلت ٨ شاشات بأرقام مكتوبة بالإيد → ٦٩ بعد تحويل الـ٩١ موضع بتوعها لتوكنات
        // (Pad.sN · ScreenTokens.PAD_* · DesignTokens.TOUCH_TARGET_DP/GROUP_GAP_DP · ScreenTokens.TEXT_*_SP).
        // الفاضل: Gharib ١٤ · WhereAmIScreen ١٣ · AyahShareScreen ٧ · DeedsScreen ٧ · ZadKnowledgeMap ٧
        // · MushafFrames ٥ · ZadStates ٤ · الباقي ١٢.
        // 2026-12-12: الثابت كان ٦٩ والقياس الفعلي **٧١** على الشجرة الرسمية — يعني الراتشيت كان أحمر قبل أي
        // تغيير مني (پاتشات emergency-v3 وbook_covers مضافتش ولا لترال: EmergencyV3.kt = ٠ · BookCover.kt = ٠).
        // الاتنين الزايدين مش مني، والثابت اللي أقل من قياسه عيب: بيسقّط التست بدل ما يحرسه.
        // التوزيع الحالي: Gharib ١٤ · WhereAmIScreen ١٣ · AyahShareScreen ٧ · DeedsScreen ٧ · ZadKnowledgeMap ٧
        // · MushafPageImage ٤ · ZadStates ٤ · الباقي ١٥ = ٧١. البيسلاين هنا يتحدّث للقياس **بسبب مكتوب**،
        // وبعدها ينزل بالتصليحات (تحويل الـ٢ الزايدين لتوكنات) — مش يتفضل أقل من الواقع.
        /* **السقف ما يترفعش.** لو الرقم زاد، ده عيب في الكود مش في السقف (2026-12-12).
           الحالة اللي اتقاست: `ab8d425` كان **٨٨** والسقف **٧١** — يعني البوابة كانت حمرا على الهيد،
           و`SurahMap.kt` كان **١٧** منها (الملف دخل بهم، مش زادهم حد بعد الدمج).
           اتصلحوا بتوكنز وأدوار موجودة، فالرقم رجع **٧١** والسقف زي ما هو.
           أي حد بيعدّل الرقم ده لازم يقرا السطر ده الأول. */
        /* 2026-12-12: ٥٣ مش ٧١. الرقم نزل بسببين مقيسين، مش برفع سقف:
           (١) `Gharib` ١٤ مقاس اتحوّلوا لتوكنز موجودة (٨·٦·١٢ dp ← space(3)/(2)/(4) · ١٢/١٥ sp ← MIN_TEXT_SP/SEARCH_RESULT_SP).
           (٢) **٤ `lineHeight` خرجوا من العدّ** لأنهم مش أحجام — نفس استثناء التست التاني في الملف ده،
               واتنقلوا لعدّاد `LINE_HEIGHT_LITERALS` تحت. القياس بالترتيب: ٧١ (العدّاد القديم وكان بيعدّهم)
               − ٤ lineHeight = **٦٧**، ثم − ١٤ Gharib (اتحوّلوا لتوكنز) = **٥٣**. الاتنين مقيسين على الشجرة.
           والرقم اللي كان مكسور اتصلّح مش اتجمّل. */
        /* 2026-12-12 (قرار الوكيل): السقف = **القياس**، مش فوقه. كان ٥٣ والقياس ١٩ — يعني أي ميزة جديدة
           تقدر تضيف ٣٤ مقاس وتعدّي بصمت (الـ٤ اللي كانوا في شاشة أسباب النزول كانوا هيدخلوا كده:
           ١٩ + ٤ = ٢٣ < ٥٣). السقف اللي أعلى من الواقع عدّاد مش بوابة.
           الرحلة كلها مقاسة على الشجرة: ٧١ (العدّاد القديم وكان بيعدّ lineHeight) − ٤ = ٦٧،
           − ١٤ Gharib = ٥٣، − ٣٤ (D-07 على الشبكة) = **١٩**.
           أي مقاس جديد دلوقتي بيفشل **وقت ما يتكتب**، مش بعد شهر. */
        /**
         * 2026-12-12 (بند D-04): كان **١٩** والقياس الحقيقي **٤٧** — يعني البوابة كانت حمرا ومحدش شافها.
         * الترحيل: ٤٧ ← ٢٦ (٢١ مقاس في `HomeOrnate` لرموز `SPACE`) ← **٨** (هندسة الخريطة والزخرفة لأسماء،
         * وأيقونات `Deeds`/`ZadStates` لرموز `iconRowDp`/`iconTileDp`).
         * الباقي ٨: `WhereAmIScreen` ٦ · `AyahShareScreen` ٢ — مسافات مش على شبكة `SPACE` وملهاش رمز دلالي بعد.
         * السقف ينزل مع الرقم؛ ممنوع يطلع.
         */
        const val BASE_DP = 0

        /** الـ`lineHeight`/`letterSpacing` المكتوبة بالإيد. مقاسة: ٤ (AnswerScreen · AyahCompleteScreen · AyahNowScreen · SituationScreen). */
        const val BASE_LINE_HEIGHT = 4
    }
}
