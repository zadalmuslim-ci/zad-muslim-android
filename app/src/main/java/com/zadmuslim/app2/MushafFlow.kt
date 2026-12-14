/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt

/**
 * سطر صفحة المصحف: الكلمة عنصر كامل، والسطر بيتكسر بالقياس مش بقواعد كسر المحرّك.
 *
 * ليه؟ المحرّك بيعتبر U+0670 (الألف الخنجرية) فرصة كسر، فـ«صِرَٰطَ» بتطلع «صِرَ» آخر سطر
 * و«ٰط» أول اللي بعده. الحل الوحيد إن الكسر يبقى عند المسافات بس. وكل سطر بيترسم `softWrap = false`
 * فالمحرّك مش قادر يعيد كسره تاني.
 *
 * العدل: الكشيدة (U+0640) هي اللي بتمطّ السطر، والمسافة بتفضل زي ما هي. لو الخط مش بيمدّ الكشيدة
 * (الفرق بين «بـب» و«بب» أقل من نصف بكسل) السطر بيفضل زي ما هو بدل ما نفتح فراغات.
 *
 * البسملة: بتيجي في سطر لوحدها في نص الصفحة لما سورة جديدة تبدأ، زي المطبوع.
 */

/** آية على الصفحة: السورة ورقم الآية والنص زي ما هو من البيانات. */
class PageAyah(val surah: Int, val ayah: Int, val text: String)

/** سطر جاهز للرسم: نصه، وهل بيتوسّط (سطر البسملة). */
class PageLine(val text: String, val centre: Boolean)

internal const val TATWEEL = '\u0640'
internal const val AYAH_MARK = '\u06DD'
// البسملة بتتقرا من assets/basmala.txt وقت التشغيل (مثبّت في Integrity.kt:26) — مفيش نص تاني في الكود.
internal val BASMALA: String get() = Basmala.text

/** حركة أو علامة قرآنية بتيجي بعد الحرف، فالكشيدة بتتحط بعدها مش قبله. */
internal fun isArabicMark(c: Char): Boolean =
    c in '\u064B'..'\u065F' || c == '\u0670' || c in '\u06D6'..'\u06ED'

/**
 * مواضع الكشيدة في كلمة: بعد كل حرف (متصل أو غير متصل) وبعد حركاته، لو اللي بعده حرف.
 *
 * V94 (مقاسة على الـ٦٠٤ صفحة): الأول كان بعد الحروف الموصولة بس — ٧ مواضع في السطر تقريبًا.
 * المصاحف المطبوعة بتحط الكشيدة كمان بعد الحروف اللي مش بتوصل للي بعدها (ا د ذ ر ز و ژ)،
 * والمواضع بقت ١٠–١٧ في السطر، وده اللي خلّى ص٦٠٤ (نصها قصير) تقدر تتمدّد.
 * النص ما بيتغيّرش: التطويلة بتتحط بين حرفين وبعد الحركة، مش جوّه حرف ولا قبل حركة.
 */
/**
 * الحروف اللي **ما بتوصلش** بالحرف اللي بعدها — الكشيدة بعدها ممنوعة.
 *
 * 2026-12-14 (D-168): `kashidaSites("اب")` كانت ترجّع `[1]`، يعني كشيدة **بعد الألف** — قاعدة
 * مطبعية غلط: الألف والدال والراء والزاي والواو مش بتوصل للي بعدها، فالكشيدة بعدها بتكسر الوصلة
 * بدل ما تطوّلها. القاعدة دي مش رأي: كل الحروف دي نهائية-الاتجاه في العربية.
 */
private val NON_JOINING = "اأإآٱدذرزوؤةىء".toSet()

/** هل الحرف ده بيوصل باللي بعده؟ (شرط وجود موضع كشيدة بعده) */
internal fun connectsForward(c: Char): Boolean = c !in NON_JOINING

fun kashidaSites(word: String): List<Int> {
    val out = ArrayList<Int>(4)
    var i = 0
    while (i < word.length) {
        val c = word[i]
        if (c == ' ' || c == AYAH_MARK || isArabicMark(c)) {
            i++
            continue
        }
        var j = i + 1
        while (j < word.length && isArabicMark(word[j])) j++
        // الموضع عند j معناه «كشيدة بعد الحرف i» ⇒ لازم الحرف i يوصل للي بعده.
        if (j < word.length && word[j] != ' ' && word[j] != AYAH_MARK && connectsForward(c)) out.add(j)
        i = j
    }
    return out
}

object MushafFlow {

    /**
     * الصفحة المطبوعة ١٥ سطر بالظبط. الرقم مش قابل للتغيير من الكود اللي بيستخدم المحرّك:
     * كل الـ٦٠٤ صفحة بتتخطّط على ١٥ سطر، ومفيش صفحة بتاخد عدد مختلف.
     */
    const val FIXED_LINES = 15

    /**
     * مقاس الخط كنسبة من عرض كتلة النص: fontSize = SIZE_RATIO × عرض الكتلة بالبكسل.
     *
     * ليه نسبة ومش رقم ثابت؟ عشان المقاس يفضل واحد لكل الـ٦٠٤ صفحة على أي عرض شاشة:
     * التخطيط كله نسبي، فالصفحة بتطلع بنفس الشكل على ٣٢٠dp و٤١١dp، والمقاس في الـsp بيتغيّر
     * مع عرض الورقة مش مع محتوى الصفحة.
     *
     * الرقم مقيس على الشجرة دي بخط KFGQPC Uthmanic Hafs بإعادة تنفيذ مطابقة لـ[layoutFixed]
     * ومحرّك HarfBuzz: أكبر نسبة بتخلّي **كل** الـ٦٠٤ صفحة ١٥ سطر بلا تجاوز = ٠٫٠٣٦٥٥
     * (الصفحة الحاكمة ٥٨٥، وبعدها ٥٦٥ عند ٠٫٠٣٦٩٨). الرقم القديم ٠٫٠٤٣٧ كان أكبر من اللازم:
     * ٨٤ صفحة كانت بتنزل ١٦ و١٧ سطر والمسافة بتتضغط فيها، و١٢٢ صفحة بتحتاج احتياطي.
     * ٠٫٠٣٦٣٠ تحته ٠٫٧٪ هامش لتقريب البكسل.
     *
     * عرض الكتلة جاي من [blockWidthDp] (٨٦٪ من عرض الورقة)، مش من رقم مكتوب هنا.
     */
    const val SIZE_RATIO = 0.036000f

    /**
     * الهامش الداخلي للإطار: الشريط + الفراغ الداخلي، **من التوكنز وقت التشغيل**.
     * مش مدخل لحساب كتلة النص — ده حارس بس (شوف [blockInsetDp]).
     */
    fun frameInsetDp(): Float = DesignTokens.PAGE_BAND_DP + DesignTokens.PAGE_INSET_DP

    /** فراغ الأمان بين الحبر وأقرب خط إطار. */
    const val BLOCK_CLEARANCE_DP = 2.5f

    /**
     * نسبة كتلة النص من عرض الورقة — ٨٦٪، الهندسة اللي الصفحة المعتمدة متقاسة عليها:
     * الحبر ٩١٧ من ١٠٨٠ بكسل = ٨٤٫٩١٪، هوامش ٨٨ و٧٤، والكتلة ٨٦٪.
     *
     * **مقصودة إنها ثابتة:** لو الكتلة اتعلّقت بسُمك شريط الزخرفة (PAGE_BAND_DP)، تغيير
     * الشريط من ١٨ لـ٧٫٩٢دب بيوسّع الكتلة من ٣٢٦ لـ٣٤٦دب ويقفّز مقاس خط المصحف من ١٤٫٢٥
     * لـ١٥٫١٣sp — يعني زخرفة الإطار بتغيّر حجم النص. الكتلة نسبة من الورقة، والشريط بيتحرك
     * جوّه الهامش من غير ما يلمسها.
     */
    val BLOCK_FRACTION: Float get() = DesignTokens.PAGE_TEXT_W_F

    /** نسبة عرض الورقة لطولها — من التوكنز، مصدر واحد. الورقة ٣٧٩×٥٨١. */
    val PAPER_RATIO: Float get() = DesignTokens.PAGE_PAPER_RATIO

    /** عرض كتلة النص من عرض الورقة: ٣٧٩ × ٠٫٨٦ = ٣٢٥٫٩٤دب. */
    fun blockWidthDp(paperWidthDp: Float): Float = paperWidthDp * BLOCK_FRACTION

    /**
     * هامش الكتلة من حرف الورقة = (١ − ٠٫٨٦) ÷ ٢ = ٧٪ → ٢٦٫٥٣دب على ورقة ٣٧٩دب.
     * وبيفحص إن الإطار لسه برّه الحبر: الشريط + فراغ الأمان ما يعدّوش الهامش.
     * مع BAND ٧٫٩٢: ١٦٫٤٢ ≤ ٢٦٫٥٣ ✓ · مع BAND ١٨: ٢٦٫٥ ≤ ٢٦٫٥٣ ✓ — بالعافية، وده بيثبت
     * إن ٨٦٪ هي الهندسة الأصلية اللي الإطار اتصمّم عليها.
     */
    fun blockInsetDp(paperWidthDp: Float): Float =
        paperWidthDp * (1f - BLOCK_FRACTION) / 2f

    /** أقصى كشيدة في موضع واحد — فوق كده السطر بيتشوّه بدل ما يتعدّل. */
    // ٨ (قرار الوالد، مقيس على الـ٦٠٤ صفحة بعد توسيع المواضع): الفرق بين سقف ٨ وسقف ١٢
    // في أقصى نقص ٠٫٧دب على أسوأ الصفحات، ومتوسط الكشيدة في السطر واحد (٤٠٫٩ مقابل ٤٠٫٧).
    // يعني السقف مش اللي بيحدد الشكل — المواضع الموسّعة هي اللي قفلت النقص.
    const val KASHIDA_MAX = 9

    /** حشو الارتفاع اللي الصفحة بتستخدمه من الصندوق، زي ما كان في المحرّك القديم. */
    const val HEIGHT_FILL = 0.94f

    /**
     * V96: السطر اللي عرضه الطبيعي أقل من النسبة دي من عرض السطر بيتوسّط بدل ما يتشد.
     * الرقم من المطبوع: نهايات السور والصحف متوسّطة، مش متمدّدة لآخر السطر.
     */
    const val CENTRE_BELOW = 0.75f

    /**
     * كسر السطور: أطول بادئة كلمات بتدخل العرض، والكلمة ما بتتكسرش.
     * [breaks] مواضع إجبارية لبداية سطر جديد (سطر البسملة). كلمة أعرض من السطر بتاخد سطر لوحدها.
     */
    fun breakLines(
        words: List<String>,
        maxWidth: Float,
        measure: (String) -> Float,
        breaks: Set<Int> = emptySet(),
    ): List<IntRange> {
        val out = ArrayList<IntRange>()
        if (words.isEmpty() || maxWidth <= 0f) return out
        var start = 0
        while (start < words.size) {
            var end = start
            var fit = -1
            while (end < words.size) {
                if (end > start && breaks.contains(end)) break
                val w = measure(words.subList(start, end + 1).joinToString(" "))
                if (w <= maxWidth) {
                    fit = end
                    end++
                } else {
                    break
                }
            }
            if (fit < 0) fit = start
            // V93 (مراجعة المصحف، مقاسة): رمز الربع ۞ وحدة مستقلة، فكان السطر ينكسر بينه وبين كلمته في ٢٣ سطر
            // (ص51 س12، ص74 س12، …). القاعدة المطبوعة إنه ملزوق بالكلمة اللي بعده، فلو طلع آخر السطر بنرجّعه معاها.
            if (fit > start && words[fit] == "\u06DE") fit -= 1
            out.add(start..fit)
            start = fit + 1
        }
        return out
    }

    /** فرق عرض التطويلة الواحدة: بيتقاس مرة واحدة على الخط الفعلي. صفر = الخط مش بيمدّ الكشيدة. */
    fun kashidaDelta(measure: (String) -> Float): Float {
        val withT = measure("ب" + TATWEEL + "ب")
        val plain = measure("بب")
        val d = withT - plain
        return if (d.isFinite()) d else 0f
    }

    /**
     * فرق عرض التطويلة في موضع **بعد حرف غير متصل** (زي «دـد»): أوسع من [kashidaDelta] اللي بيقيس
     * الموضع الموصول («بـب»). V94: المتوسط المقيس على الـ٦٠٤ صفحة ٩٫٢٢px مقابل ٦٫٥٣px.
     * التقدير الأولي لعدد الكشائد في [justify] بيعتمد عليه؛ التقدير الغلط كان بيخلّي حلقة النزول
     * تدور عشرات المرات في السطر (نفس النتيجة، تخطيط أبطأ) ويلخبط تكلفة [splitFixed].
     */
    fun kashidaDeltaWide(measure: (String) -> Float): Float {
        val d = measure("د" + TATWEEL + "د") - measure("دد")
        return if (d.isFinite() && d > 0f) d else kashidaDelta(measure)
    }

    /** عرض المسافة الواحدة على الخط الفعلي. */
    fun spaceWidth(measure: (String) -> Float): Float {
        // V93 (مراجعة المصحف، مقاسة): الطرح القديم measure("ب ب") - measure("بب") غلط لأن «بب» بيتوصلوا
        // فبيقلّوا بمقدار الاتصال، فالفرق بيطلع 688/1000em بدل المسافة الحقيقية 219.7/1000em — ٣٫١٣ ضعف.
        // النتيجة كانت إن التطبيق فاكر السطر ممتلئ 72% وهو مرسوم 59%، و527 صفحة كسور سطورها غلط.
        val d = measure("ب ب") - 2f * measure("ب")
        return if (d.isFinite() && d > 0f) d else 0f
    }

    /** كشيدة واحدة في كل موضع بالدور، لحد ما السطر يملأ العرض من غير ما يعدّيه. */
    private fun spread(line: String, sites: List<Int>, k: Int): String {
        if (k <= 0 || sites.isEmpty()) return line
        val add = IntArray(sites.size)
        for (r in 0 until k) add[r % sites.size]++
        return spread(line, sites, add)
    }

    /** نفس التوزيع بعدد كشيدة محدَّد لكل موضع. */
    private fun spread(line: String, sites: List<Int>, add: IntArray): String {
        if (sites.isEmpty()) return line
        val sb = StringBuilder(line.length + 8)
        var s = 0
        for (i in 0..line.length) {
            while (s < sites.size && sites[s] == i) {
                repeat(add[s]) { sb.append(TATWEEL) }
                s++
            }
            if (i < line.length) sb.append(line[i])
        }
        return sb.toString()
    }

    /**
     * عدل السطر بالكشيدة: بيرجّع أطول نسخة ما بتعديش العرض، والسطر الأصلي لو الكشيدة مش متاحة
     * أو مفيش مواضع كشيدة فيه.
     */
    fun justify(
        line: String,
        maxWidth: Float,
        measure: (String) -> Float,
        delta: Float,
        deltaWide: Float = 0f,
    ): String {
        if (delta <= 0.01f) return line
        val natural = measure(line)
        val slack = maxWidth - natural
        if (slack <= 0.5f) return line
        val sites = kashidaSites(line)
        if (sites.isEmpty()) return line
        val cap = KASHIDA_MAX * sites.size
        // V94: التقدير الأولي بمتوسط الكشيدة الأوسع (الموضع بعد حرف غير متصل) لما يبقى متاح،
        // عشان الحلقة تبدأ قريبة من الجواب بدل ما تنزل ٣٠–٤٠ خطوة في كل سطر.
        val step = if (deltaWide > delta) deltaWide else delta
        var k = (slack / step).roundToInt()
        if (k > cap) k = cap
        if (k <= 0) return line
        // (١) delta متوسط: ننزل من التقدير لحد أول عدد كشيدة بيدخل العرض.
        var guard = 0
        while (k > 0 && guard < 64) {
            if (measure(spread(line, sites, k)) <= maxWidth + 0.01f) break
            k--
            guard++
        }
        if (k <= 0) return line
        // (٢) الكشيدة الفعلية أضيق من delta في سطور كتير، فالتقدير بيقلّل: نزوّد لحد آخر عدد بيدخل العرض.
        var up = 0
        while (k < cap && up < 64) {
            if (measure(spread(line, sites, k + 1)) > maxWidth + 0.01f) break
            k++
            up++
        }
        val add = IntArray(sites.size)
        for (r in 0 until k) add[r % sites.size]++
        var best = spread(line, sites, add)
        val bestW = measure(best)
        // (٣) الفراغ الباقي أقل من كشيدة كاملة: الكشيدة الزايدة تروح للموضع اللي زيادته
        //     أصغر من الفراغ، بدل ما تروح للموضع اللي جايب دوره. ده بيقرّب السطر من حافة الكتلة
        //     من غير ما يزوّد كشيدة السطر (متوسطها ٤٨٫١ → ٤٨٫٢).
        if (maxWidth - bestW > 1.2f) {
            var pick = -1
            var pickW = bestW
            for (s in sites.indices) {
                if (add[s] >= KASHIDA_MAX) continue
                add[s]++
                val w = measure(spread(line, sites, add))
                add[s]--
                if (w <= maxWidth + 0.01f && w > pickW) { pickW = w; pick = s }
            }
            if (pick >= 0) {
                add[pick]++
                best = spread(line, sites, add)
            }
        }
        return best
    }

    /**
     * سطور الصفحة: كل آية بتتحوّل كلمات + علامة رقمها، والبسملة بتاخد سطر لوحدها لما سورة تبدأ
     * في نص الصفحة، وكل السطور بتتعدّل ما عدا الأخير.
     */
    fun layout(verses: List<PageAyah>, maxWidth: Float, measure: (String) -> Float): List<PageLine> {
        val tokens = ArrayList<String>(verses.size * 8)
        val breaks = HashSet<Int>()
        val centred = HashSet<Int>()
        for (v in verses) {
            if (Basmala.text.isNotEmpty() && v.ayah == 1 && v.surah != 1 && v.surah != 9) {
                breaks.add(tokens.size)
                centred.add(tokens.size)
                tokens.add(BASMALA)
                breaks.add(tokens.size)
            }
            for (w in v.text.trim().split(" ")) if (w.isNotEmpty()) tokens.add(w)
            tokens.add(ayahToken(v.ayah))
        }
        val delta = kashidaDelta(measure)
        val ranges = breakLines(tokens, maxWidth, measure, breaks)
        return ranges.mapIndexed { i, r ->
            val line = tokens.subList(r.first, r.last + 1).joinToString(" ")
            val isCentre = r.first == r.last && centred.contains(r.first)
            val text = if (i == ranges.lastIndex || isCentre) line else justify(line, maxWidth, measure, delta)
            PageLine(text, isCentre)
        }
    }

    /**
     * وحدة سطر: كلمة ومعاها علامة رقم آيتها (لو هي آخر آية). العلامة ما بتبدأش سطر لوحدها،
     * والبسملة وحدة لوحدها بسطر لوحدها.
     */
    class Unit(
        val from: Int,
        val to: Int,
        val width: Float,
        val basmala: Boolean,
        /** نص الوحدة — لازمة لدالة التكلفة في [splitFixed] اللي بتقيس السطر بعد التبرير. */
        val text: String = "",
    )

    /** كلمات الصفحة كوحدات، وعلامة الآية بتلزق في آخر كلمة قبلها. */
    fun units(verses: List<PageAyah>, measure: (String) -> Float): List<Unit> {
        val tokens = ArrayList<String>(verses.size * 8)
        for (v in verses) {
            if (Basmala.text.isNotEmpty() && v.ayah == 1 && v.surah != 1 && v.surah != 9) tokens.add(BASMALA)
            for (w in v.text.trim().split(" ")) if (w.isNotEmpty()) tokens.add(w)
            tokens.add(ayahToken(v.ayah))
        }
        val out = ArrayList<Unit>(tokens.size)
        var i = 0
        while (i < tokens.size) {
            if (tokens[i] == BASMALA) {
                out.add(Unit(i, i, measure(tokens[i]), true, tokens[i])); i++; continue
            }
            var j = i
            while (j + 1 < tokens.size && tokens[j + 1].endsWith(AYAH_MARK) && tokens[j + 1] != BASMALA) j++
            val ut = tokens.subList(i, j + 1).joinToString(" ")
            out.add(Unit(i, j, measure(ut), false, ut))
            i = j + 1
        }
        return out
    }

    /**
     * تقسيم الوحدات على [FIXED_LINES] سطر بالظبط: أقل مجموع (العرض − عرض السطر)² بين كل التقسيمات
     * اللي كل سطر فيها بيدخل العرض، والبسملة سطر لوحدها. بيرجّع ١٥ مدى، أو فاضي لو مفيش تقسيم ممكن.
     */
    fun splitFixed(
        units: List<Unit>,
        space: Float,
        maxWidth: Float,
        lines: Int = FIXED_LINES,
        measure: ((String) -> Float)? = null,
    ): List<IntRange> {
        val n = units.size
        if (n == 0 || maxWidth <= 0f) return emptyList()
        val inf = Float.MAX_VALUE / 4f
        val pre = FloatArray(n + 1)
        for (i in 0 until n) pre[i + 1] = pre[i] + units[i].width
        fun width(j: Int, i: Int): Float = pre[i] - pre[j] + space * (i - 1 - j)
        // V94: التكلفة = الفراغ اللي بيفضل **بعد** التبرير، مش قبله. الفراغ قبل التبرير بيقول
        // إن السطر القصير وحش، والكشيدة بتقفله؛ فالتقسيم كان بيختار تقسيمة سطورها ناقصة فعلًا
        // (ص٦٠٤ س١٠ ناقص ٢٢٫١٦دب). القياس على الخط الفعلي مرة واحدة لكل زوج (j,i) ومحفوظ.
        val m = measure
        val dBase = if (m != null) kashidaDelta(m) else 0f
        val dWide = if (m != null) kashidaDeltaWide(m) else 0f
        val memo = Array(n) { FloatArray(n + 1) { Float.NaN } }
        fun cost(j: Int, i: Int, w: Float): Float {
            val cached = memo[j][i]
            if (!cached.isNaN()) return cached
            val slack = maxWidth - w
            val v = if (m == null || i - 1 - j == 0) {
                slack * slack
            } else {
                val text = (j until i).joinToString(" ") { units[it].text }
                val rest = maxWidth - m(justify(text, maxWidth, m, dBase, dWide))
                rest * rest
            }
            memo[j][i] = v
            return v
        }
        val dp = Array(lines + 1) { FloatArray(n + 1) { inf } }
        val par = Array(lines + 1) { IntArray(n + 1) { -1 } }
        dp[0][0] = 0f
        for (k in 1..lines) {
            for (i in 1..n) {
                var j = i - 1
                var hasBasmala = false
                while (j >= 0) {
                    val w = width(j, i)
                    if (w > maxWidth + 0.01f) break
                    if (units[j].basmala) hasBasmala = true
                    if (!(hasBasmala && i - 1 - j > 0) && dp[k - 1][j] < inf) {
                        val c = dp[k - 1][j] + cost(j, i, w)
                        if (c < dp[k][i]) { dp[k][i] = c; par[k][i] = j }
                    }
                    j--
                }
            }
        }
        if (dp[lines][n] >= inf) return emptyList()
        val out = ArrayList<IntRange>(lines)
        var i = n
        for (k in lines downTo 1) {
            val j = par[k][i]
            if (j < 0) return emptyList()
            out.add(j until i)
            i = j
        }
        out.reverse()
        return out
    }

    /**
     * سطور الصفحة بالعقد المطبوع: ١٥ سطر بالظبط، مقاس واحد (بيتحدد من عرض الصفحة مش من محتواها)،
     * والتقسيم بيتظبط بالكشيدة. لو مفيش تقسيم ممكن (مش بيحصل بالمقاس المختار) بيرجع لتقسيم
     * الكسر العادي عشان الصفحة تتعرض زي ما هي بدل ما تختفي.
     */
    fun layoutFixed(verses: List<PageAyah>, maxWidth: Float, lines: Int = FIXED_LINES, measure: (String) -> Float): List<PageLine> {
        val u = units(verses, measure)
        if (u.isEmpty()) return emptyList()
        val space = spaceWidth(measure)
        val delta = kashidaDelta(measure)
        val wide = kashidaDeltaWide(measure)
        var ranges = splitFixed(u, space, maxWidth, lines, measure)
        if (ranges.isEmpty()) {
            // الاحتياطي الأول: نوسّع الحد ٢٪ ونحاول تاني. ده بيفضل ١٥ سطر (العقد المطبوع)،
            // والسطر بيخرج ٢٪ بس — جوّه هامش الكتلة (٧٪ من عرض الورقة) فمش بيلمس الإطار.
            // من غير كده الكود بينزل لكسر جشع بعدد سطور مختلف **بصمت**.
            ranges = splitFixed(u, space, maxWidth * 1.02f, lines, measure)
        }
        if (ranges.isEmpty()) {
            // احتياطي: كسر عادي بأقصى عرض (مش المفروض يوصل هنا، بس الصفحة ما تختفيش)
            val out = ArrayList<IntRange>()
            var start = 0
            while (start < u.size) {
                var end = start
                var fit = -1
                var acc = 0f
                while (end < u.size) {
                    if (end > start && u[end].basmala) break
                    val add = u[end].width + if (end > start) space else 0f
                    if (acc + add <= maxWidth + 0.01f) { acc += add; fit = end; end++ } else break
                }
                if (fit < 0) fit = start
                out.add(start..fit)
                start = fit + 1
            }
            ranges = out
        }
        val tokens = ArrayList<String>()
        for (v in verses) {
            if (Basmala.text.isNotEmpty() && v.ayah == 1 && v.surah != 1 && v.surah != 9) tokens.add(BASMALA)
            for (w in v.text.trim().split(" ")) if (w.isNotEmpty()) tokens.add(w)
            tokens.add(ayahToken(v.ayah))
        }
        return ranges.map { r ->
            val raw = tokens.subList(u[r.first].from, u[r.last].to + 1).joinToString(" ")
            val lone = u[r.first].basmala && r.first == r.last
            // V96 (مراجعة المصحف): السطر القصير بطبيعته — آخر سورة أو آخر الصفحة — بيتوسّط زي المطبوع،
            // مش بيتشدّ بالكشيدة لحد ما يقرب من العرض. قبل كده كان بيطلع ناقص عن الشبكة (ص٦٠٤ س١٠
            // ناقص ٢٢٫١٦دب) لأن الكشيدة عندها سقف KASHIDA_MAX، فالسطر اللي محتاج أكتر من السقف بيفضل ناقص.
            // العتبة ٠٫٧٥ مقاسة على خرائط الصفحات: ١٨٧ سطر من ٨٨٢٠ تحت ٠٫٧٥×وسيط الحروف، وكلهم
            // نهايات سور/صفحات — ودي السطور اللي المطبوع بيوسّطها فعلًا.
            val centre = lone || measure(raw) < maxWidth * CENTRE_BELOW
            PageLine(if (centre) raw else justify(raw, maxWidth, measure, delta, wide), centre)
        }
    }
}

/** علامة الآية ورقمها كعنصر مستقل بين الكلمات، زي المطبوع. */
fun ayahToken(n: Int): String = "" + ar(n) + AYAH_MARK

/**
 * الرقم بلون الذهب، وحرف علامة الآية (U+06DD) نفسه بيترسم بلون الورق — مش بيظهر.
 * ليه؟ الخط بيرسم U+06DD وردة جنب الرقم مش حواليها، فبنرسم الوردة بإيدينا في drawBehind
 * والرقم يفضل فوقها. الحرف سايبه في النص عشان عرض السطر ما يتغيّرش (الكشيدة متحسبش غلط).
 */
private fun colourMarks(line: String, markColor: Color, paper: Color, ink: Color): AnnotatedString = buildAnnotatedString {
    append(line)
    var i = 0
    while (i < line.length) {
        if (line[i] in '\u0660'..'\u0669') {
            var j = i
            while (j < line.length && line[j] in '\u0660'..'\u0669') j++
            addStyle(SpanStyle(color = ink), i, j)
            if (j < line.length && line[j] == AYAH_MARK) addStyle(SpanStyle(color = paper), j, j + 1)
            i = if (j < line.length && line[j] == AYAH_MARK) j + 1 else j
        } else {
            i++
        }
    }
}

/** مواضع أرقام الآيات في السطر (بداية، نهاية) — الوردة بتترسم حواليها. */
private fun ayahNumberRanges(line: String): List<IntArray> {
    val out = ArrayList<IntArray>(4)
    var i = 0
    while (i < line.length) {
        if (line[i] in '\u0660'..'\u0669') {
            var j = i
            while (j < line.length && line[j] in '\u0660'..'\u0669') j++
            out.add(intArrayOf(i, j))
            i = j
        } else i++
    }
    return out
}

/** وردة الآية: نجمة ٢٤ رأس، جوّفا خط رفيع — زي علامة المصحف المطبوع. */
private fun DrawScope.drawAyahRosette(centre: androidx.compose.ui.geometry.Offset, r: Float, colour: Color) {
    val path = androidx.compose.ui.graphics.Path()
    val pts = 12
    for (k in 0 until pts * 2) {
        val a = (-Math.PI / 2) + k * (Math.PI / pts)
        val rr = if (k % 2 == 0) r else r * 0.86f
        val x = centre.x + (rr * kotlin.math.cos(a)).toFloat()
        val y = centre.y + (rr * kotlin.math.sin(a)).toFloat()
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, colour, style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.055f))
}

/**
 * أعداد أسطر الصفحات مقيسة من صور المطبوع (app/src/main/assets/data/content-lines.json).
 * الصفحة اللي مش في الجدول بترجع null — يعني رقمها **مش متحقق**، والواجهة بتعلن ده بدل ما تسكت.
 */
object MushafLineCounts {
    private var table: Map<Int, Int>? = null

    fun load(ctx: android.content.Context): Map<Int, Int> {
        table?.let { return it }
        val m = HashMap<Int, Int>(700)
        try {
            val txt = AssetIo.open(ctx, "data/content-lines.json").use { String(SafeRead.bytesOrNull(it, SafeRead.MAX_CONTENT) ?: ByteArray(0), Charsets.UTF_8) }
            val o = org.json.JSONObject(txt)
            for (k in o.keys()) {
                val p = k.toIntOrNull() ?: continue
                if (p in 1..604) m[p] = o.getInt(k)
            }
        } catch (e: Exception) {
            // الجدول مش موجود أو تالف: مفيش أرقام متحققة، وكل صفحة هتعلن إنها راجعة لـ١٥
            Faults.bad("mushaf.lines", Faults.MSG_CONTENT, e)
        }
        table = m
        return m
    }

    fun of(ctx: android.content.Context, page: Int): Int? = load(ctx)[page]
}

/**
 * نص الصفحة: عدد أسطر الصفحة من جدول المطبوع، مقاس الخط واحد لكل الصفح على أي شاشة، وارتفاع السطر
 * = المساحة المتاحة ÷ ١٥ فالسطور بتملأ الصفحة وما بتركبش على التذييل.
 *
 * المقاس: fontSize = SIZE_RATIO × عرض الصندوق، وlineHeight = 0.94 × ارتفاع الصندوق ÷ ١٥.
 * مفيش بحث ثنائي ولا تصغير لكل صفحة — الصفحة ما بتصغّرش عشان تدخل، التقسيم هو اللي بيتظبط.
 */
@Composable
fun MushafPageText(
    verses: List<PageAyah>,
    style: TextStyle,
    ink: Color,
    markColor: Color,
    paper: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    tag: String = "mpage",
    page: Int = 0,
) {
    val measurer: TextMeasurer = rememberTextMeasurer()
    // عدد أسطر الصفحة من جدول المطبوع. null = الصفحة مش في الجدول ⇒ ١٥ + إعلان إنها غير متحققة.
    val ctx = LocalContext.current
    val tableLines = if (page > 0) MushafLineCounts.of(ctx, page) else null
    val wantLines = tableLines ?: MushafFlow.FIXED_LINES
    val verified = tableLines != null
    var zoom by remember { mutableStateOf(1f) }
    val zoomState = rememberTransformableState { zoomChange, _, _ ->
        zoom = (zoom * zoomChange).coerceIn(1f, 3f)
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val maxPx = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val fit = remember(verses, style, maxPx, maxH, wantLines) {
            val sizePx = maxPx * MushafFlow.SIZE_RATIO
            // المقاس ما بيتغيّرش أبدًا: نسبة من عرض الكتلة. المسافة بس هي اللي بتتظبط.
            val provPitch = if (maxH > 0f) maxH * MushafFlow.HEIGHT_FILL / wantLines
            else sizePx * 1.56f
            val st0 = style.copy(
                fontSize = with(density) { sizePx.toSp() },
                lineHeight = with(density) { provPitch.toSp() },
            )
            // ارتفاع السطر مش بيأثر على عرض الحرف، فالقياس بالمسافة المؤقتة سليم.
            val lines = MushafFlow.layoutFixed(verses, maxPx, wantLines) { x -> measurer.measure(x, st0).size.width.toFloat() }
            // ١٥ سطر: المسافة زي ما هي (٢٧٫٥دب). ١٦ أو ١٧ (احتياطي نظري): المسافة تضغط
            // (٢٥٫٨ / ٢٤٫٣دب) بدل ما سطر يخرج برّه الورقة — والخط يفضل زي ما هو.
            val pitchPx = if (maxH > 0f) maxH * MushafFlow.HEIGHT_FILL / maxOf(wantLines, lines.size)
            else provPitch
            st0.copy(lineHeight = with(density) { pitchPx.toSp() }) to lines
        }
        val style2 = fit.first
        val lines = fit.second
        // التكبير تحويل بصري على نفس التخطيط — مفيش إعادة قياس، فالكسر ما بيتغيّرش.
        Box(
            Modifier
                .fillMaxWidth()
                .transformable(zoomState)
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                }
                .semantics(mergeDescendants = true) {}
                .testTag(if (verified) tag else tag + "_lines_unverified"),
        ) {
        Column(
            Modifier.fillMaxWidth(),
            // المطبوع بيبدأ من فوق: الصفحات اللي أسطرها أقل من ١٥ ما بتتوسّطش، الفراغ بيفضل تحت.
            verticalArrangement = if (lines.size < MushafFlow.FIXED_LINES) {
                androidx.compose.foundation.layout.Arrangement.Top
            } else {
                androidx.compose.foundation.layout.Arrangement.Center
            },
        ) {
            if (lines.isEmpty()) {
                // صفحة بيضاء بلا رسالة = عيب. لو التخطيط رجع فاضي، المستخدم لازم يشوف السبب.
                Text(
                    "تعذّر عرض الصفحة. اقفل المصحف وافتحه تاني.",
                    style = ZadStyle(ZadIdentity.Role.BODY),
                    color = ink,
                    modifier = Modifier.testTag(tag + "_empty"),
                )
            }
            for (line in lines) {
                val ranges = remember(line.text) { ayahNumberRanges(line.text) }
                var lr by remember(line.text) { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                Text(
                    text = colourMarks(line.text, markColor, paper, ink),
                    style = style2,
                    color = ink,
                    softWrap = false,
                    maxLines = 1,
                    overflow = TextOverflow.Visible,
                    textAlign = if (line.centre) TextAlign.Center else TextAlign.Start,
                    onTextLayout = { lr = it },
                    modifier = Modifier.fillMaxWidth().drawBehind {
                        val lay = lr ?: return@drawBehind
                        // نصف قطر وردة الآية من مقاس الخط مش من ارتفاع السطر: ارتفاع السطر بقى كبير
                        // (المساحة ÷ ١٥) فالوردة لو اتحسبت منه هتبقى أكبر من النص.
                        val r = with(density) { style2.fontSize.toPx() } * 0.55f
                        for (rg in ranges) {
                            if (rg[0] >= lay.layoutInput.text.length) continue
                            val b = lay.getBoundingBox(rg[0])
                            drawAyahRosette(
                                androidx.compose.ui.geometry.Offset(b.left + b.width / 2f, b.top + b.height / 2f),
                                r, markColor,
                            )
                        }
                    },
                )
            }
        }
        }
    }
}
