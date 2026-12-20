/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * تقسيم النص للقراءة الصوتية وتتبّع الكلمة.
 *
 * كل مقطع بيحمل **إزاحته في النص الأصلي** ([Piece.start] و[Piece.end])، فالكلمة اللي محرك الصوت
 * بيقول إنه وصلها (`onRangeStart`) بتترجم لموضع في النص المعروض من غير ما نلمس حرف منه.
 * التقسيم نفسه هو اللي كان في `ReadAloud.chunks` (جمل لحد ٣٨٠ حرف، والقفزة على حدود جملة).
 */
object Speech {
    const val MAX_CHUNK = 380
    private val DELIMS = charArrayOf('۔', '،', '.', '؟', '!', '\n')

    data class Piece(val text: String, val start: Int, val end: Int)

    /** مقاطع النص بحد أقصى [max] حرف، بلا كسر جملة لو الجملة أقصر من السقف، وإزاحات في النص الأصلي. */
    fun pieces(text: String, max: Int = MAX_CHUNK): List<Piece> {
        if (text.isEmpty() || max <= 0) return emptyList()
        val parts = ArrayList<Piece>()
        var i = 0
        var from = 0
        while (i <= text.length) {
            if (i == text.length || text[i] in DELIMS) {
                var s = from
                var e = i
                while (s < e && text[s].isWhitespace()) s++
                while (e > s && text[e - 1].isWhitespace()) e--
                if (e > s) parts.add(Piece(text.substring(s, e), s, e))
                from = i + 1
            }
            i++
        }
        val out = ArrayList<Piece>(parts.size)
        val sb = StringBuilder(max)
        var pStart = -1
        var pEnd = -1
        fun flush() {
            if (sb.isNotEmpty()) {
                out.add(Piece(sb.toString(), pStart, pEnd))
                sb.setLength(0)
                pStart = -1
                pEnd = -1
            }
        }
        for (p in parts) {
            if (p.text.length > max) {
                flush()
                var k = 0
                while (k < p.text.length) {
                    val e = minOf(k + max, p.text.length)
                    out.add(Piece(p.text.substring(k, e), p.start + k, p.start + e))
                    k = e
                }
                continue
            }
            if (sb.isNotEmpty() && sb.length + 1 + p.text.length > max) flush()
            if (sb.isEmpty()) pStart = p.start
            else sb.append(' ')
            sb.append(p.text)
            pEnd = p.end
        }
        flush()
        return out
    }

    fun chunks(text: String, max: Int = MAX_CHUNK): List<String> = pieces(text, max).map { it.text }

    /**
     * حدود الكلمة اللي فيها [offset]. الفراغ بيرجع الكلمة اللي بعده، وآخر النص بيرجع الكلمة الأخيرة.
     * ترجع `null` للنص الفاضي أو اللي كله فراغات.
     */
    fun wordAt(text: String, offset: Int): IntRange? {
        if (text.isEmpty()) return null
        var o = offset.coerceIn(0, text.length - 1)
        if (text[o].isWhitespace()) {
            var j = o
            while (j < text.length && text[j].isWhitespace()) j++
            if (j >= text.length) {
                j = o
                while (j > 0 && text[j].isWhitespace()) j--
                if (text[j].isWhitespace()) return null
            }
            o = j
        }
        var s = o
        var e = o
        while (s > 0 && !text[s - 1].isWhitespace()) s--
        while (e < text.length - 1 && !text[e + 1].isWhitespace()) e++
        return s..e
    }
}
