/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * التخريج: المستخدم بيكتب حديثًا أو جزءًا منه، والتطبيق يقول له في أي كتب وأبواب ورد وبرقمه في كل كتاب.
 *
 * المحرك هنا نقي ومحصَّن، والبيانات بتيجي من بره ([TakhrijDoc]) فالتست بيقيس المطابقة نفسها.
 * التطبيع هو تطبيع الشجرة نفسه ([SearchNorm]، اللي فهرس البحث المشحون اتبنى بيه)، فالسؤال والنص بيتقابلوا
 * على نفس الحروف: بلا تشكيل، أ/ا واحدة، ى/ي واحدة، ة/ه واحدة.
 *
 * قاعدتان مقصودتان:
 *  - **مطابقة عالية بس**: المطلوب مقطع متصل من كلمات السؤال موجود بنفس الترتيب في المتن (مش كلمات مبعترة)،
 *    وطويل بما يكفي. المقطع القصير اللي بيلاقي نص طويل مش دليل، فبيتحسب «ضعيف» ومش بيظهر كنتيجة.
 *  - **مفيش تخمين**: لو مفيش مطابقة عالية، النتيجة فاضية والنص بيقول «مفيش تطابق موثوق» — مش أقرب حاجة شبهه.
 *    ورقم الحديث بييجي من صفّ البيانات نفسه، مش بيتحسب ولا بيتقدَّر.
 */

/** حديث مرشَّح للتخريج: الكتاب والباب ورقم الحديث ونصّه، ومتنه (بعد السند). */
class TakhrijDoc(
    val book: String,
    val kit: String,
    val bab: String,
    val num: Int,
    val text: String,
    val matn: String,
)

/** مطابقة واحدة: فين ورد الحديث وكام كلمة اتطابقت. */
class TakhrijHit(
    val book: String,
    val kit: String,
    val bab: String,
    val num: Int,
    val onMatn: Boolean,
    val strength: Int,
    val snippet: String,
)

/** نتيجة التخريج: المطابقات القوية بس، وعدد اللي اتشاف وطلع ضعيف، وسبب لو مفيش نتيجة. */
class TakhrijResult(
    val needle: String,
    val hits: List<TakhrijHit>,
    val weak: Int,
    val scanned: Int,
    val reason: String,
) {
    val reliable: Boolean get() = hits.isNotEmpty()
    val bookCount: Int get() = hits.map { it.book }.distinct().size
}

object Takhrij {

    /** أقل عدد كلمات يعتبر المقطع دليلًا. أقل من كده = ضعيف. */
    const val MIN_RUN = 8

    /** سؤال قصير جدًا مسموح لو غطّى أغلب المتن (حديث قصير كامل). */
    const val MIN_SHORT = 4

    /** نسبة تغطية المتن اللي بتخلي السؤال القصير دليلًا. */
    const val COVER_PERCENT = 80

    /** مقطع مطبَّع جوّه نص مطبَّع بحدود كلمات (مش جوّه كلمة أطول). */
    fun phraseIn(needle: String, hay: String): Boolean {
        if (needle.isEmpty() || hay.isEmpty()) return false
        return (" " + hay + " ").contains(" " + needle + " ")
    }

    fun words(s: String): Int {
        var n = 0
        var inWord = false
        for (c in s) {
            if (c.isWhitespace()) inWord = false else if (!inWord) { inWord = true; n++ }
        }
        return n
    }

    /** تطبيع نص للبحث — نفس محرك الشجرة. */
    fun norm(s: String?): String = SearchNorm.norm(s).trim()

    /**
     * المفتاح اللي بيتقاس بيه «ورد في أكتر من كتاب»: أول [n] كلمات مطبَّعة من المتن.
     * بيرجّع "" لو المتن أقصر من كده (وقتها المفتاح مش دليل، فمش بنحسبه).
     */
    fun matnKey(matn: String?, n: Int = 8): String {
        val t = norm(matn).split(' ')
        val w = ArrayList<String>(n)
        for (x in t) { if (x.isNotEmpty()) w.add(x); if (w.size >= n) break }
        return if (w.size < n) "" else w.joinToString(" ")
    }

    private fun snippetOf(text: String, at: Int): String {
        val from = (at - 40).coerceAtLeast(0)
        val to = (at + 160).coerceAtMost(text.length)
        return (if (from > 0) "…" else "") + text.substring(from, to).trim() + (if (to < text.length) "…" else "")
    }

    /**
     * التخريج.
     *
     * لو السؤال فيه سند، بنخرّج بمتنه (السند بيختلف بين الكتب والمتن هو اللي بيتكرر)، ولو مفيش سند بنخرّج
     * بالسؤال نفسه. السؤال الكامل اللي موجود حرفيًا في نص حديث (بسنده) بيتطابق كذلك.
     */
    fun find(query: String, docs: List<TakhrijDoc>, limit: Int = 60): TakhrijResult {
        val q = norm(query)
        if (q.isEmpty()) return TakhrijResult("", emptyList(), 0, docs.size, "اكتب حديثًا أو جزءًا منه")
        val parsed = IsnadParser.parse(query)
        val fromMatn = parsed.narrators.size >= 2 && parsed.matn.isNotBlank()
        val needle = if (fromMatn) norm(parsed.matn) else q
        val nTok = words(needle)
        if (nTok < MIN_SHORT) {
            return TakhrijResult(needle, emptyList(), 0, docs.size,
                "الجزء المكتوب قصير (" + nTok + " كلمات) — مش كفاية لتخريج موثوق")
        }
        val out = ArrayList<TakhrijHit>(16)
        var weak = 0
        var scanned = 0
        for (d in docs) {
            scanned++
            val mn = norm(d.matn)
            val mnTok = words(mn)
            var hit: TakhrijHit? = null
            if (phraseIn(needle, mn)) {
                val strong = nTok >= MIN_RUN || (nTok >= MIN_SHORT && nTok * 100 >= COVER_PERCENT * mnTok)
                if (strong) hit = TakhrijHit(d.book, d.kit, d.bab, d.num, true, nTok, snippetOf(d.matn, 0))
                else weak++
            }
            if (hit == null && fromMatn) {
                // السؤال بسنده: بيطابق نص الحديث كامل، وده دليل أقوى مش أضعف.
                val tn = norm(d.text)
                if (phraseIn(q, tn)) {
                    if (words(q) >= MIN_RUN) {
                        hit = TakhrijHit(d.book, d.kit, d.bab, d.num, false, words(q), snippetOf(d.text, 0))
                    } else weak++
                }
            }
            if (hit != null && out.none { it.book == hit.book && it.num == hit.num }) {
                out.add(hit)
                if (out.size >= limit) break
            }
        }
        out.sortByDescending { it.strength }
        val reason = when {
            out.isNotEmpty() -> ""
            weak > 0 -> "مفيش تطابق موثوق (" + weak + " تشابه ضعيف مش كفاية)"
            else -> "مفيش تطابق موثوق"
        }
        return TakhrijResult(needle, out, weak, scanned, reason)
    }
}
