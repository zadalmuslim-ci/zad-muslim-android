/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * كيف يتقسم نص الحزمة إلى الأقسام اللي فهرس ZSI1 بيرقّمها.
 *
 * الفهرس بيحفظ لكل قسم: مفتاح الحزمة (`olr5`) ورقمه جوه الحزمة (`ordinal`) وعنوانه وطوله — **من غير نص**.
 * عشان الشاشة تفتح القسم اللي الفهرس قصده، لازم تحوّل `ordinal` لنفس النص اللي الباني فهرسه. القاعدة دي
 * هي نفسها اللي في `tools/search_index_build.py` بالحرف، وأي انحراف بينهم = فتح قسم غلط.
 *
 * الإثبات: على الكوربس المشحون (١٢١ مفتاحًا · ١٠٣٬٩٩٦ قسمًا) إعادة بناء النص من أزواج الحزمة بالقاعدة دي
 * طابقت `docs.tsv` في **١٠٣٬٩٩٦ من ١٠٣٬٩٩٦** قسمًا — العنوان والنص، صفر فرق.
 *
 * كتب التراجم (`mizan` · `ojc` · `olr` · `z153`) — **لو المفتاح نفسه** من غير رقم — بتتقطّع على علامة
 * الترجمة `$ nnnn`، وباقي الكتب كل زوج `[عنوان، نص]` قسم واحد.
 */
object ZsiDocs {

    private val H1 = Regex("^\\$\\s*\\d+\\s*\\[\\s*\\d+\\s*\\]\\s*")
    private val H2 = Regex("^-\\s*\\d+\\s*-\\s*")
    private val MARK = Regex("\\$\\s*(?:BIO_MAN\\$|\\d+)\\s*")
    private val SPACE = Regex("[\\t\\r\\n]+")
    private val PAREN = Regex("\\(\\s*[\\d\\.\\s]*[تخمسق]*\\s*\\)")
    private val LEAD = Regex("^[\\s\\-\\$\\d\\(\\)\\[\\]\\.]+")
    private val LEAD2 = Regex("^[\\s\\-\\$\\.]+")

    /** المفاتيح اللي بتتقطّع على علامة الترجمة — بالمفتاح نفسه، مش بجذره. */
    val TARAJIM: Set<String> = setOf("mizan", "ojc", "olr", "z153")

    /** سطر واحد: أي تاب/سطر جديد بيبقى مسافة (زي الباني). */
    fun cl(s: String): String = SPACE.replace(s, " ")

    /** العنوان اللي جوّه أول السطر (`$ 1 [ 2 ] …` أو `- 197 - …`) من غير العلامة. */
    fun heading(t: String): String {
        val x = t.trim()
        for (r in arrayOf(H1, H2)) {
            val m = r.find(x)
            if (m != null && m.range.first == 0) return x.substring(m.range.last + 1).trim()
        }
        return ""
    }

    /** عنوان قصير للعرض: من غير أرقام البداية والأقواس، ٧٠ حرفًا. */
    fun clean(t: String): String {
        var s = LEAD.replace(t, "")
        s = PAREN.replace(s, "")
        return LEAD2.replace(s, "").trim().let { if (it.length > 70) it.substring(0, 70) else it }
    }

    /** عنوان القسم زي ما الفهرس خزّنه. */
    fun title(key: String, t: String, x: String): String {
        if (key in TARAJIM) {
            val body = cl(t + " " + x)
            val seg = body.trim()
            return cl(clean(MARK.replace(seg, "").let { if (it.length > 120) it.substring(0, 120) else it }))
        }
        val h = heading(t).ifEmpty { heading(x) }
        return cl(if (h.isNotEmpty()) h else t)
    }

    /** نص القسم اللي الفهرس فهرسه. */
    fun body(key: String, t: String, x: String): String = cl(t + " " + x)

    /**
     * نص القسم رقم [ordinal] من أزواج الحزمة (بنفس ترتيبها في الملف).
     * `null` لو الرقم بره الحزمة — الشاشة بتقول «القسم مش متاح»، ما بتعرضش نص مقطوع.
     */
    fun pick(key: String, ordinal: Int, pairs: List<Pair<String, String>>): List<String>? {
        if (ordinal < 0) return null
        if (key !in TARAJIM) {
            val p = pairs.getOrNull(ordinal) ?: return null
            return listOf(body(key, p.first, p.second))
        }
        var seen = 0
        for (p in pairs) {
            val b = cl(p.first + " " + p.second)
            val pos = MARK.findAll(b).map { it.range.first }.toList()
            if (pos.isEmpty()) continue
            for (i in pos.indices) {
                val e = if (i + 1 < pos.size) pos[i + 1] else b.length
                val seg = b.substring(pos[i], e).trim()
                if (seg.length < 40) continue
                if (seen == ordinal) return listOf(seg)
                seen++
            }
        }
        return null
    }

    /** أرقام الأقسام اللي [pick] بيرجّعها للمفتاح ده — للتحقق وقت البناء والتست. */
    fun count(key: String, pairs: List<Pair<String, String>>): Int {
        if (key !in TARAJIM) return pairs.size
        var seen = 0
        for (p in pairs) {
            val b = cl(p.first + " " + p.second)
            val pos = MARK.findAll(b).map { it.range.first }.toList()
            for (i in pos.indices) {
                val e = if (i + 1 < pos.size) pos[i + 1] else b.length
                if (b.substring(pos[i], e).trim().length >= 40) seen++
            }
        }
        return seen
    }
}
