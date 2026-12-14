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
 * الترجمة `$ nnnn` لو موجودة، وباقي الأزواج تفضل صفوف أصلية. وينطبق ده على أجزاء `ojc` كل جزء بمفتاحه.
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
        return LEAD2.replace(s, "").trim().let { it.substring(0, it.offsetByCodePoints(0, minOf(70, it.codePointCount(0, it.length)))) }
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

    private val OJC_VOLUME = Regex("ojc[1-9][0-9]*")
    private fun isTarajim(key: String): Boolean = key in TARAJIM || OJC_VOLUME.matches(key)

    data class Row(val title: String, val body: String, val raw: Boolean)

    // BIO contract: marked pairs emit only spans >=40; unmarked pairs emit one explicit RAW row.
    fun rows(key: String, pairs: Sequence<Pair<String, String>>): Sequence<Row> = sequence {
        val bio = isTarajim(key)
        for ((t, x) in pairs) {
            val b = body(key, t, x)
            val marks = if (bio) MARK.findAll(b).map { it.range.first }.toList() else emptyList()
            if (marks.isEmpty()) {
                val h = heading(t).ifEmpty { heading(x) }
                yield(Row(cl(h.ifEmpty { t }), b, raw = bio))
                continue
            }
            for (i in marks.indices) {
                val end = marks.getOrElse(i + 1) { b.length }
                val seg = b.substring(marks[i], end).trim()
                if (seg.codePointCount(0, seg.length) < 40) continue
                val plain = MARK.replace(seg, "")
                val prefix = plain.substring(0, plain.offsetByCodePoints(0, minOf(120, plain.codePointCount(0, plain.length))))
                yield(Row(cl(clean(prefix)), seg, raw = false))
            }
        }
    }

    /**
     * 2026-12-14: العنوان الخام عند رقم معيّن — نفس اختيار [pick] بالحرف، بلا تحويل عرض.
     * الفهرس بيخزّن عنوان كل قسم (مقطوع عند سقف الباني)، فمقارنة العنوان اللي بيتبني من الحزمة
     * بالعنوان اللي الفهرس شايله هي اللي بتمسك انحراف الرقم: رقم صحيح على حزمة اتغيرت = قسم تاني.
     */
    fun titleOf(key: String, ordinal: Int, pairs: List<Pair<String, String>>): String? {
        if (ordinal < 0) return null
        if (!isTarajim(key)) return pairs.getOrNull(ordinal)?.let { title(key, it.first, it.second) }
        return rows(key, pairs.asSequence()).elementAtOrNull(ordinal)?.title
    }

    fun pick(key: String, ordinal: Int, pairs: List<Pair<String, String>>): List<String>? {
        if (ordinal < 0) return null
        if (!isTarajim(key)) return pairs.getOrNull(ordinal)?.let { listOf(body(key, it.first, it.second)) }
        return rows(key, pairs.asSequence()).elementAtOrNull(ordinal)?.let { listOf(it.body) }
    }

    fun count(key: String, pairs: List<Pair<String, String>>): Int =
        if (isTarajim(key)) rows(key, pairs.asSequence()).count() else pairs.size
}
