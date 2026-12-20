/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * بحث نصّي في كل المكتبة.
 *
 * التطبيع هو [SearchNorm] نفسه اللي الفهرس المشحون اتبنى بيه، فالتشكيل وأشكال الحروف (أ/ا · ة/ه · ى/ي)
 * ما بيمنعوش اللقاء. المطابقة **على نسخة مطبَّعة**، واللي بيترجع للعرض [Hit.snippet] مقطوع من النص
 * الأصلي بحروفه وتشكيله — البحث ما بيغيّرش المعروض.
 *
 * كل المستندات بتتمر بترتيب: كتاب ← فصل ← فقرة. المطابقة فقرة كاملة، وكل كلمات الاستعلام لازم تكون فيها (AND)،
 * والفقرة اللي فيها العبارة كاملة بتتقدّم على اللي فيها الكلمات متفرقة.
 */
object LibSearch {
    data class Doc(val book: String, val section: String, val paras: List<String>)
    data class Hit(val book: String, val section: String, val para: Int, val phrase: Boolean, val snippet: String)
    data class Plan(val terms: List<String>, val phrase: String)

    /** خطة الاستعلام، أو `null` لو الاستعلام كله فراغات/تشكيل بلا حروف. */
    fun plan(q: String?): Plan? {
        val terms = SearchNorm.terms(q)
        if (terms.isEmpty()) return null
        return Plan(terms, terms.joinToString(" "))
    }

    /** كل كلمات الخطة موجودة في النص المطبَّع. */
    fun match(normalized: String, plan: Plan): Boolean {
        for (t in plan.terms) if (!normalized.contains(t)) return false
        return true
    }

    /** الفقرة اللي فيها العبارة كاملة. */
    fun phrase(normalized: String, plan: Plan): Boolean = normalized.contains(plan.phrase)

    /**
     * مقتطف من النص الأصلي حوالي أول كلمة مطابقة، بسقف [width] حرف. الحروف هي حروف المصدر
     * (بتشكيلها)، وعلامة «…» بتتحط لو الكلام مقطوع.
     */
    fun snippet(text: String, plan: Plan, width: Int = 120): String {
        val t = text.trim()
        if (t.length <= width) return t
        var at = -1
        var i = 0
        while (i < t.length) {
            while (i < t.length && t[i].isWhitespace()) i++
            var j = i
            while (j < t.length && !t[j].isWhitespace()) j++
            if (j > i) {
                val w = SearchNorm.norm(t.substring(i, j))
                if (plan.terms.any { w.contains(it) }) { at = i; break }
            }
            i = j
        }
        val from = if (at < 0) 0 else (at - width / 3).coerceAtLeast(0)
        val to = (from + width).coerceAtMost(t.length)
        val head = if (from > 0) "…" else ""
        val tail = if (to < t.length) "…" else ""
        return head + t.substring(from, to).trim() + tail
    }

    /**
     * مرور تدريجي على المستندات: كل مستند ينتهي تتسلّم نتائجه في دفعة، و[isCancelled] بيتفحص **بين المستندات**
     * فالبحث القديم يتوقف عند أول حد. بيرجع عدد النتائج اللي اتسلّمت.
     */
    fun scan(docs: Sequence<Doc>, q: String?, limit: Int = 50, isCancelled: () -> Boolean = { false },
             onBatch: (List<Hit>) -> Unit = {}): Int {
        val plan = plan(q) ?: return 0
        if (limit <= 0) return 0
        var emitted = 0
        for (d in docs) {
            if (isCancelled() || emitted >= limit) break
            val batch = ArrayList<Hit>()
            for ((idx, para) in d.paras.withIndex()) {
                if (para.isBlank()) continue
                val n = SearchNorm.norm(para)
                if (n.isEmpty() || !match(n, plan)) continue
                batch.add(Hit(d.book, d.section, idx, phrase(n, plan), snippet(para, plan)))
            }
            if (batch.isEmpty()) continue
            batch.sortWith(compareByDescending<Hit> { it.phrase }.thenBy { it.para })
            val room = limit - emitted
            val take = if (batch.size <= room) batch else ArrayList(batch.subList(0, room))
            onBatch(take)
            emitted += take.size
        }
        return emitted
    }
}
