/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

/**
 * مقتطف من نص الفقرة حوالي أول كلمة مطابقة، ومداها في المقتطف نفسه عشان الشاشة تلوّنه.
 *
 * المقتطف بيتقص من النص **الأصلي** بحروفه وتشكيله — البحث بيطبّع، والعرض ما بيغيّرش.
 * أول كلمة مطابقة هي اللي بتحدّد النافذة (مش أول حرف في الفقرة)، والنافذة بتتمدّ لحدود الكلمة
 * عشان ما تتقطعش كلمة في النص.
 */
object Snippet {

    class Out(val text: String, val ranges: List<IntRange>)

    /** عرض النافذة الافتراضي بالحروف: ١٨٠ حرف ≈ سطرين على شاشة الموبايل. */
    const val WIDTH = 180

    /**
     * مدايات كل الكلمات المطابقة في [raw] كله — للقراءة في الموضع (الفقرة كاملة) مش للمقتطف.
     * نفس منطق التطبيع، فاللي بيتلوّن هو نفس اللي اتطابق.
     */
    fun ranges(raw: CharSequence, terms: List<String>): List<IntRange> {
        val t = terms.filter { it.isNotEmpty() }
        if (t.isEmpty()) return emptyList()
        val out = ArrayList<IntRange>(4)
        var i = 0
        val n = raw.length
        while (i < n) {
            while (i < n && raw[i].isWhitespace()) i++
            var j = i
            while (j < n && !raw[j].isWhitespace()) j++
            if (j > i) {
                val w = ArabicNorm.normalize(raw.subSequence(i, j).toString())
                if (w.isNotEmpty() && t.any { w.contains(it) }) out.add(i..(j - 1))
            }
            i = j
        }
        return out
    }

    fun of(raw: CharSequence, terms: List<String>, width: Int = WIDTH): Out {
        val len = raw.length
        if (len == 0) return Out("", emptyList())
        val t = terms.filter { it.isNotEmpty() }
        val at = if (t.isEmpty()) -1 else firstMatch(raw, t)
        val from: Int
        val to: Int
        if (len <= width) {
            from = 0; to = len
        } else if (at < 0) {
            from = 0; to = width
        } else {
            var f = (at - width / 3).coerceAtLeast(0)
            if (f > 0) { while (f < at && !raw[f - 1].isWhitespace()) f++ }
            var e = (f + width).coerceAtMost(len)
            if (e < len) { while (e > at && e < len && !raw[e].isWhitespace()) e++ }
            from = f; to = e
        }
        val head = if (from > 0) "…" else ""
        val tail = if (to < len) "…" else ""
        val body = raw.subSequence(from, to).toString().trim()
        val pad = if (head.isEmpty()) 0 else 1
        val out = head + body + tail
        if (t.isEmpty()) return Out(out, emptyList())
        val ranges = ArrayList<IntRange>(4)
        var i = 0
        while (i < body.length) {
            while (i < body.length && body[i].isWhitespace()) i++
            var j = i
            while (j < body.length && !body[j].isWhitespace()) j++
            if (j > i) {
                val w = ArabicNorm.normalize(body.substring(i, j))
                if (w.isNotEmpty() && t.any { w.contains(it) }) ranges.add((i + pad)..(j + pad - 1))
            }
            i = j
        }
        return Out(out, ranges)
    }

    /** مكان أول كلمة مطبَّعة فيها أي كلمة من [terms]، أو `-1`. */
    private fun firstMatch(raw: CharSequence, terms: List<String>): Int {
        var i = 0
        val n = raw.length
        while (i < n) {
            while (i < n && raw[i].isWhitespace()) i++
            var j = i
            while (j < n && !raw[j].isWhitespace()) j++
            if (j > i) {
                val w = ArabicNorm.normalize(raw.subSequence(i, j).toString())
                if (w.isNotEmpty() && terms.any { w.contains(it) }) return i
            }
            i = j
        }
        return -1
    }
}
