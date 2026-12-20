/* © زاد المسلم · 2026 */
package zadcore

import java.text.Normalizer

/**
 * Port of zadNorm() from js/search.js — the normalisation the shipped search index was built with, so a query and the
 * indexed text meet on the same letters. NFKC first (it expands ﷺ and ﷽), then invisible/format characters out, then
 * diacritics and tatweel out, then the unification table (أإآ→ا · ىئؤ→ي · ة→ه · ک→ك · پ→ب …), then digits, then spaces.
 * Any change here must be mirrored in the index builder; the index is shipped data and is not rebuilt by the app.
 */
object SearchNorm {
    private val HON = mapOf(
        '\uFD40' to "رحمه الله", '\uFD41' to "رضي الله عنه", '\uFD42' to "رضي الله عنها",
        '\uFD43' to "رضي الله عنهم", '\uFD44' to "رضي الله عنهما", '\uFD47' to "عليه السلام",
        '\uFD4A' to "عليه الصلاة والسلام", '\uFD4E' to "تبارك وتعالى", '\uFDFF' to "عز وجل")

    private val TBL: Map<Char, String> = buildMap {
        for (c in "أإآٱٲٳٵ") put(c, "ا")
        // 2026-12-12: الهمزة على الواو بترجع واو زي `ArabicNorm` (مسؤول ⇒ مسوول)، مش ياء.
        // قبل كده كان مسؤول ⇒ مسييل، والبحث في الحزمة (ArabicNorm) كان بيلاقيها — يعني نفس الكلمة
        // كانت بتلاقي نتيجة في تبويب وما تلاقاهاش في التاني.
        for (c in "ىيئٶٷ۶") put(c, "ي")
        for (c in "ؤۈۆۉۋ") put(c, "و")
        for (c in "ةهہۃۂۅ") put(c, "ه")
        for (c in "کڪڬڭگڮ") put(c, "ك")
        put('پ', "ب"); put('چ', "ج"); put('ٹ', "ت"); put('ڈ', "د"); put('ڑ', "ر"); put('ں', "ن")
        for (c in "ڤڥڦ") put(c, "ف")
        put('ڧ', "ق"); put('ڨ', "ق")
        for (c in "ﻻﻼﻷﻸﻹﻺﻵﻶ") put(c, "لا")
        for ((i, c) in "٠١٢٣٤٥٦٧٨٩".withIndex()) put(c, "$i")
        for ((i, c) in "۰۱۲۳۴۵۶۷۸۹".withIndex()) put(c, "$i")
    }

    private fun isInvisible(c: Char): Boolean {
        val t = c.code
        return t == 0x200B || t == 0x200C || t == 0x200D || t == 0x200E || t == 0x200F || t == 0x061C ||
            t in 0x2060..0x2064 || t in 0x202A..0x202E || t in 0x2066..0x2069 || t == 0x034F || t == 0x180E ||
            t in 0xFE00..0xFE0F || t == 0x00AD || t == 0xFEFF || t == 0x0000 ||
            t in 0x0001..0x0008 || t == 0x000B || t == 0x000C || t in 0x000E..0x001F || t in 0x007F..0x009F
    }

    private fun isDiacritic(c: Char): Boolean {
        val t = c.code
        return t in 0x0610..0x061A || t in 0x064B..0x065F || t == 0x0670 || t in 0x06D6..0x06ED || t == 0x0640 ||
            t in 0x08D3..0x08FF || t == 0x0653 || t == 0x0654 || t == 0x0655
    }

    fun norm(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        val nfkc = Normalizer.normalize(input, Normalizer.Form.NFKC)
        val sb = StringBuilder(nfkc.length)
        for (c in nfkc) {
            if (isInvisible(c)) continue
            val h = HON[c]
            if (h != null) { sb.append(' ').append(h).append(' '); continue }
            // الألف الخنجرية (U+0670) في الرسم العثماني ألف مقصورة، مش تشكيل:
            // «إِبۡرَٰهِيمَ» = إبراهيم. شيلها بيخلّي الكلمة ٦ حروف بدل ٧ وما تتطابقش مع الإملاء الحديث.
            if (c.code == 0x0670) { sb.append('ا'); continue }
            if (isDiacritic(c)) continue
            val m = TBL[c]
            if (m != null) { sb.append(m); continue }
            sb.append(c)
        }
        /* The keep-filter, the lowercasing, the whitespace collapse and the trim used to be four passes, and the last
           three built a Regex each time this ran - three compiles per paragraph, measured at 376 ms per 1.38 MB of
           text against 134 ms with the patterns built once. Everything outside the kept set became a space anyway, so
           the collapse only ever sees runs of ' ': one pass now does all four and no Regex is compiled per call. */
        val out = StringBuilder(sb.length)
        var pendingSpace = false
        for (c in sb) {
            val k: Char = when {
                c in '\u0621'..'\u064A' -> c
                c in '0'..'9' -> c
                c in 'a'..'z' -> c
                c in 'A'..'Z' -> c + 32
                else -> ' '
            }
            if (k == ' ') { pendingSpace = true; continue }
            if (pendingSpace && out.isNotEmpty()) out.append(' ')
            pendingSpace = false
            out.append(k)
        }
        var s = out.toString()
        s = ALAH_HA.replace(s, "$1اله")
        s = FADAR.replace(s, "فاداراتم")
        return s
    }

    private val ALAH_HA = Regex("(^| )الاه(?= |$)")
    private val FADAR = Regex("فادارءتم|فادرءتم|فادراتم|فادرتم")

    /**
     * الشكل التاني لكلمة فيها ألف خنجرية (U+0670): الألف الخنجرية بتعوّض ألف مكتوبة في بعض الكلمات
     * (إِبۡرَٰهِيمَ = إبراهيم) ومش مكتوبة في غيرها (الرحمٰن = الرحمن). فمفيش تطبيع واحد صح للاتنين —
     * بنفهرس الشكلين، والاستعلام بيتولّد بالشكلين برضه. راجع: ٩٬٧٨٧ موضع بس في الكوربس.
     */
    fun daggerForms(raw: String?): List<String> {
        if (raw.isNullOrEmpty() || raw.indexOf('\u0670') < 0) return emptyList()
        val withA = norm(raw)
        val without = norm(raw.replace("\u0670", ""))
        return if (withA == without) emptyList() else listOf(without)
    }

    fun terms(query: String?): List<String> = norm(query).split(' ').filter { it.isNotEmpty() }

    /**
     * وصل «يا» النداء: الرسم العثماني بيكتبها ملزوقة بالكلمة اللي بعدها (`يَٰٓأَبَتِ` = «يا أبت»)،
     * والمستخدم بيكتبها مفصولة. المقاس 2026-12-13 على المصحف: «يا أبت» كان صفر آية و«يا أيها»
     * صفر؛ بالفصل بقوا ٨ و١٤٢، وإجمالي الكلمات فضل ١٤٬٦٣٧/١٤٬٦٣٧.
     */
    private fun yaSplit(s: String): String {
        if (s.indexOf('ي') < 0) return s
        val out = StringBuilder(s.length + 8)
        for (tok in s.split(' ')) {
            if (tok.length >= 4 && tok.startsWith("يا")) {
                if (out.isNotEmpty()) out.append(' ')
                out.append("يا ").append(tok.substring(2))
            } else {
                if (out.isNotEmpty()) out.append(' ')
                out.append(tok)
            }
        }
        return out.toString()
    }

    /**
     * كل الأشكال اللي البحث لازم يقارن بيها نص واحد: المطبَّع · بلا ألف خنجرية · مفصول بعد «يا».
     * المقاس 2026-12-13 على ١٤٬٦٣٧ كلمة قرآنية: بشكل واحد ١٬٥١٧ كلمة (١٠٫٤٪) مش بتتلاقى،
     * بالشكلين صفر — وبالفصل «يا أبت» بقى ٨ آيات بدل صفر.
     */
    fun forms(raw: String?): List<String> {
        val all = LinkedHashSet<String>()
        val a = norm(raw)
        if (a.isNotEmpty()) all.add(a)
        for (d in daggerForms(raw)) if (d.isNotEmpty()) all.add(d)
        for (f in all.toList()) all.add(yaSplit(f))
        return all.toList()
    }

    /** هل النص ده فيه الاستعلام المطبَّع بأي شكل من أشكاله. */
    fun hit(text: String?, queryNorm: String): Boolean {
        if (queryNorm.isEmpty()) return false
        for (f in forms(text)) if (f.contains(queryNorm)) return true
        return false
    }

    /**
     * 2026-12-14 (عطل مقيس): [hit] بيوسّع **النص** بس، والاستعلام بيفضل بشكل واحد. فالمستخدم اللي بينسخ
     * «الرَّحْمَٰن» من المصحف (ألف خنجرية) كان بيدوّر بـ«الرحمان» وما بيلاقيش السطر المكتوب «الرحمن» —
     * والاتجاه التاني كان شغال. البحث لازم يبقى متماثل: **الشكلين في الاتجاهين**.
     *
     * [loose] بيطوي تكرار الحرف (يي→ي · وو→و · اا→ا) لأن رسم «إسرائيل» بيطلع «اسراييل» بعد ما الهمزة على
     * الياء تتحوّل ياء، واللي بيكتبها «اسرائيل» بيطلع «اسرايل» — نفس الكلمة بحرف مكرر.
     *
     * مفيش أي تغيير في [norm]: الفهرس المشحون مبني عليه و`NormParityTest` بيحرس التطابق مع `js/search.js`.
     * التوسيع هنا في **المطابقة** بس.
     */
    fun loose(s: String): String {
        if (s.length < 2) return s
        val out = StringBuilder(s.length)
        var prev = '\u0000'
        for (c in s) {
            if (c == prev && c != ' ') continue
            out.append(c)
            prev = c
        }
        return out.toString()
    }

    /** مطابقة خام: الاستعلام والنص بأشكالهم كلها، والاتنين مطويين. الاستخدام: بحث القارئ والواجهة. */
    fun hitAny(text: String?, rawQuery: String?): Boolean {
        if (text.isNullOrEmpty() || rawQuery.isNullOrEmpty()) return false
        val qs = forms(rawQuery).map { loose(it) }.filter { it.isNotEmpty() }
        if (qs.isEmpty()) return false
        for (t in forms(text)) {
            val lt = loose(t)
            for (q in qs) if (lt.contains(q)) return true
        }
        return false
    }
}
