/* © زاد المسلم · 2026 */
package zadcore.search

import java.text.Normalizer

/**
 * التطبيع العربي الواحد: نفس الدالة بتتطبّق على نص الفهرس وعلى كلمة المستخدم، فلو الحرفين اتكتبوا بشكلين
 * مختلفين بيلتقوا في نفس المفتاح.
 *
 * اللي بتعمله بالترتيب:
 *  ١. NFKC — بيوحّد الأشكال المركّبة ويفكّ ليجاتورات زي ﷺ و﷽ لنصّها الكامل.
 *  ٢. بيشيل الحروف الخفية (ZWJ/ZWNJ/علامات الاتجاه/BOM/الشرطة اللينة) والتشكيل والتطويل.
 *  ٣. بيوحّد الحروف: أ إ آ ٱ ← ا · ة ← ه · ى ئ ← ي · ؤ ← و · الک الأفغانية ← ك · پ چ ٹ ڈ ڑ ں ڤ ڧ ← أقرب حرف عربي.
 *  ٤. الأرقام الهندية (٠-٩ والفارسية ۰-۹) ← أرقام لاتينية، والحروف اللاتينية بتصغر.
 *  ٥. كل علامة ترقيم أو رمز بيتحوّل مسافة، والمسافات المتكررة بتتوحّد، والأطراف بتتقص.
 *
 * الدالة نقية: مفيش حالة مخزّنة ولا اعتماد على الترتيب — نفس المدخل بيرجّع نفس المخرج دايمًا،
 * و`normalize(normalize(x)) == normalize(x)` (التطبيع عاطل عن التغيير بعد أول مرة).
 *
 * **مش بتعمل جذع الكلمة** (stemming): «كتاب» و«كتابات» كلمتين مختلفتين، ومفيش هنا أي قصّ للجذور.
 * اللي بتغطّيه [key] هو السوابق بس (ال التعريف وواو/فاء العطف والباء واللام والكاف) — لأن العربية
 * بتكتب «الصلاة» و«صلاة» و«وبالصلاة»، والمستخدم بيكتب أي شكل منهم.
 */
object ArabicNorm {

    /** جدول التوحيد: كل حرف بيرجع النص اللي بيقابله. المفتاح اللي مش في الجدول بيفضل زي ما هو. */
    private val UNIFY: Map<Char, String> = buildMap {
        for (c in "أإآٱٲٳٵٴ") put(c, "ا")
        for (c in "ةہۃۂۿ") put(c, "ه")
        for (c in "ىئۍېٸ") put(c, "ي")
        for (c in "ؤۅ") put(c, "و")
        for (c in "کڪڬڭڮگ") put(c, "ك")
        put('پ', "ب"); put('چ', "ج"); put('ٹ', "ت"); put('ڈ', "د"); put('ڑ', "ر"); put('ں', "ن")
        for (c in "ڤڥڦ") put(c, "ف")
        for (c in "ڧڨ") put(c, "ق")
        for (c in "ﻻﻼﻷﻸﻹﻺﻵﻶ") put(c, "لا")
        for ((i, c) in "٠١٢٣٤٥٦٧٨٩".withIndex()) put(c, "$i")
        for ((i, c) in "۰۱۲۳۴۵۶۷۸۹".withIndex()) put(c, "$i")
    }

    /** حروف مش بتتشال بالتطبيع (مش تشكيل) بس لازم تفضل في الكلمة: همزة مفردة، ألف خنجرية… إلخ. */
    private fun isLetter(c: Char): Boolean {
        val t = c.code
        return (t in 0x0621..0x063A) || (t in 0x0641..0x064A) || (t in 0x066E..0x06D3) ||
            (t in 0x06FA..0x06FC) || (t in 0x0750..0x077F) || (t in 0x08A0..0x08C9)
    }

    private fun isDigit(c: Char): Boolean = c in '0'..'9'

    private fun isInvisible(c: Char): Boolean {
        val t = c.code
        return t == 0x200B || t == 0x200C || t == 0x200D || t == 0x200E || t == 0x200F || t == 0x061C ||
            t in 0x2060..0x2064 || t in 0x202A..0x202E || t in 0x2066..0x2069 || t == 0x034F || t == 0x180E ||
            t in 0xFE00..0xFE0F || t == 0x00AD || t == 0xFEFF || t == 0x0000 ||
            t in 0x0001..0x0008 || t == 0x000B || t == 0x000C || t in 0x000E..0x001F || t in 0x007F..0x009F
    }

    /** التشكيل والتطويل: حركات، تنوين، شدّة، سكون، مدّة، علامات الوقف القرآنية، والكشيدة. */
    private fun isMark(c: Char): Boolean {
        val t = c.code
        return t in 0x0610..0x061A || t in 0x064B..0x065F || t == 0x0670 || t in 0x06D6..0x06ED ||
            t == 0x0640 || t in 0x08D3..0x08FF
    }

    /**
     * النص المطبَّع: كلمات بحروف موحّدة، بينها مسافة واحدة، بلا تشكيل ولا ترقيم.
     * `null` أو الفراغ بيرجّع `""` (مفيش استثناءات على المدخل).
     */
    fun normalize(input: CharSequence?): String {
        if (input == null || input.isEmpty()) return ""
        return normalize(input, 0, input.length)
    }

    /** نفس التطبيع على مقطع من [cs] بين [from] و[to] — بيتنادى على نص السطر من غير ما نعمل String جديد. */
    fun normalize(cs: CharSequence, from: Int, to: Int): String {
        if (to <= from) return ""
        val nfkc = Normalizer.normalize(cs.subSequence(from, to), Normalizer.Form.NFKC)
        val sb = StringBuilder(nfkc.length)
        for (c in nfkc) {
            if (isInvisible(c) || isMark(c)) continue
            val u = UNIFY[c]
            if (u != null) { sb.append(u); continue }
            sb.append(c)
        }
        // مرور واحد بيعمل الفلترة والتوحيد والمسافات مع بعض: كل حاجة بره الحروف والأرقام بتبقى مسافة،
        // والمسافة المتكررة بتتكتب مرة، والمسافة في الأول ما بتتكتبش أصلًا.
        val out = StringBuilder(sb.length)
        var space = false
        for (c in sb) {
            val k: Char = when {
                isLetter(c) -> c
                isDigit(c) -> c
                c in 'a'..'z' -> c
                c in 'A'..'Z' -> c + 32
                else -> ' '
            }
            if (k == ' ') { space = out.isNotEmpty(); continue }
            if (space) { out.append(' '); space = false }
            out.append(k)
        }
        return out.toString()
    }

    /** كلمات الاستعلام بعد التطبيع، بلا فراغات. الترتيب محفوظ ومفيش تكرار. */
    fun terms(input: CharSequence?): List<String> {
        val n = normalize(input)
        if (n.isEmpty()) return emptyList()
        val out = ArrayList<String>(6)
        for (t in n.split(' ')) if (t.isNotEmpty() && t !in out) out.add(t)
        return out
    }

    /**
     * مفتاح الفهرس لكلمة مطبَّعة: الكلمة من غير سوابقها (و/ف العطف، وبعدهم ال التعريف أو بال/كال/فال/لل).
     * لو اتشال سابق، المفتاح بيبدأ بـ`#` عشان ما يتلخبطش مع كلمة أصلية بنفس الحروف:
     * «الله» بتفضل «الله» (الباقي بعد ال أقل من ٣ حروف)، فمفيش دمج مع «له».
     *
     * ده اللي بيخلّي «صلاة» تلاقي «الصلاة» و«وبالصلاة» — من غير جذع كلمة ومن غير قاموس مرادفات.
     */
    fun key(normalizedToken: String): String {
        val skip = prefixSkip(normalizedToken, 0, normalizedToken.length)
        if (skip == 0) return normalizedToken
        return "#" + normalizedToken.substring(skip)
    }

    /**
     * عدد الحروف اللي بتتشال من أول الكلمة كسابق (`0` يعني مفيش سابق). منفصلة عن [key] عشان الفهرس
     * يبني المفتاح من النص من غير ما يعمل String لكل كلمة: البناء بيمر على ملايين الكلمات.
     */
    fun prefixSkip(cs: CharSequence, from: Int, to: Int): Int {
        val len = to - from
        if (len < 5) return 0
        var i = 0
        val c0 = cs[from]
        if (len > 4 && (c0 == 'و' || c0 == 'ف')) i = 1
        val rest = len - i
        val j = when {
            rest > 5 && at(cs, from + i, 'ب') && at(cs, from + i + 1, 'ا') && at(cs, from + i + 2, 'ل') -> i + 3
            rest > 5 && at(cs, from + i, 'ك') && at(cs, from + i + 1, 'ا') && at(cs, from + i + 2, 'ل') -> i + 3
            rest > 5 && at(cs, from + i, 'ف') && at(cs, from + i + 1, 'ا') && at(cs, from + i + 2, 'ل') -> i + 3
            rest > 4 && at(cs, from + i, 'ا') && at(cs, from + i + 1, 'ل') -> i + 2
            rest > 4 && at(cs, from + i, 'ل') && at(cs, from + i + 1, 'ل') -> i + 2
            else -> i
        }
        if (j > 0 && len - j >= 3) return j
        return 0
    }

    private fun at(cs: CharSequence, i: Int, c: Char): Boolean = i < cs.length && cs[i] == c

    /**
     * مفاتيح الاستعلام لكلمة: الشكل المجرّد، الشكل المعرَّف، **وكل شكل تاني للكلمة اتكتب في المصدر**
     * ([ArabicVariants]) — فالمستخدم مش لازم يعرف إذا كان الكتاب كتب «مسجد» ولا «المسجد»، ولا «هذا»
     * ولا «هاذا». التوسيع ده **في الاستعلام بس**: الفهرس زي ما هو، فمفيش إعادة بناء ولا تغيير حرف.
     */
    fun keys(normalizedTerm: String): List<String> {
        if (normalizedTerm.isEmpty()) return emptyList()
        val skip = prefixSkip(normalizedTerm)
        val core = if (skip > 0) normalizedTerm.substring(skip) else normalizedTerm
        if (core.isEmpty()) return listOf(normalizedTerm)
        val out = ArrayList<String>(8)
        addKey(out, core)
        for (sp in spellings(normalizedTerm)) {
            addRaw(out, sp)
            val s = prefixSkip(sp)
            if (s > 0) {
                addRaw(out, "#" + sp.substring(s))
                addKey(out, sp.substring(s))
            } else {
                addKey(out, sp)
            }
        }
        return out
    }

    /** بيضيف المفتاح المجرّد ومعه المعرَّف، مرة واحدة لكل شكل. */
    private fun addKey(out: MutableList<String>, core: String) {
        addRaw(out, core)
        if (core.isNotEmpty()) addRaw(out, "#" + core)
    }

    private fun addRaw(out: MutableList<String>, key: String) {
        if (key.isNotEmpty() && key !in out) out.add(key)
    }

    /**
     * أشكال [tok] البديلة: الكلمة نفسها في [ArabicVariants.WORD_ALTS]، وأي شكل بيبدأ/بينتهي بكلمة
     * من الجدول، وأي زوج في [ArabicVariants.SUBST] موجود جوّها — في الاتجاهين.
     */
    private fun spellings(tok: String): List<String> {
        val out = ArrayList<String>(4)
        ArabicVariants.WORD_ALTS[tok]?.let { out.addAll(it) }
        for (w in ArabicVariants.WORD_ALTS.keys) {
            if (tok.length > w.length) {
                if (tok.endsWith(w)) {
                    val head = tok.substring(0, tok.length - w.length)
                    for (v in ArabicVariants.WORD_ALTS.getValue(w)) if (head + v !in out) out.add(head + v)
                } else if (tok.startsWith(w)) {
                    val tail = tok.substring(w.length)
                    for (v in ArabicVariants.WORD_ALTS.getValue(w)) if (v + tail !in out) out.add(v + tail)
                }
            }
        }
        for (p in ArabicVariants.SUBST) {
            if (tok.contains(p[0])) {
                val alt = tok.replace(p[0], p[1])
                if (alt != tok && alt !in out) out.add(alt)
            }
            if (tok.contains(p[1])) {
                val alt = tok.replace(p[1], p[0])
                if (alt != tok && alt !in out) out.add(alt)
            }
        }
        return out
    }

    /** عدد الكلمات في نص مطبَّع (اللي الفهرس بيحسبه لطول الفقرة في BM25). */
    fun wordCount(normalized: String): Int {
        if (normalized.isEmpty()) return 0
        var n = 1
        for (c in normalized) if (c == ' ') n++
        return n
    }
}
