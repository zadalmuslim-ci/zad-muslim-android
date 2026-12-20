/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

/**
 * مقطع من نص فصل: [line] هو رقم السطر جوه نص الفصل (نفس ترقيم القارئ `text.split("\n")`)،
 * والكلام من [start] لـ[end] جوه السطر نفسه.
 *
 * السطر هو وحدة العرض في القارئ، فهو وحدة الفقرة في الفهرس كمان: النتيجة اللي بتشاور على «الفقرة ١٧»
 * لازم تفتح السطر ١٧ اللي المستخدم شايفه، مش سطر من عند الفهرس.
 */
class Chunk(val line: Int, val start: Int, val end: Int) {
    val length: Int get() = end - start
    override fun toString(): String = "سطر $line [$start,$end)"
}

/**
 * تقطيع نص الفصل فقرات من غير ما نغيّر النص ولا ترقيمه.
 *
 * قاعدة واحدة: كل سطر = فقرة، زي ما القارئ بيعرضه بالحرف. السطر الطويل جدًا (بعض الكتب بتخزّن الباب كله
 * في سطر واحد) بيتقطّع نوافذ من [maxChars] عند حدود الكلمة، وكل نافذة بتفضل شاورة على نفس رقم السطر —
 * فالبحث بيلاقي الكلام في آخر السطر زي أوله، والقارئ بيفتح المكان الصح.
 *
 * السطور الفاضية بتتخطّى (مش بتتحسب فقرة)، لكن رقم السطر بيفضل متزايد عليها، فالترقيم مطابق للقارئ.
 */
object Paragraphs {

    /** أقصى طول نافذة في الفهرس: أطول من كده بيتقطّع، عشان فقرة واحدة ما تبلعش استعلام كامل. */
    const val MAX_CHUNK = 1200

    /** سطر أقصر من كده (علامة ترقيم أو رقم صفحة) مش بيتفهرس: مش بيضيف كلمة للبحث. */
    const val MIN_LINE = 2

    /** كل مقاطع النص. النتيجة مرتبة بترتيب القراءة، ومفيش مقطع فاضي. */
    fun split(text: String, maxChars: Int = MAX_CHUNK): List<Chunk> {
        val out = ArrayList<Chunk>(maxOf(8, text.length / 80))
        var line = 0
        var i = 0
        val n = text.length
        while (i <= n) {
            var j = text.indexOf('\n', i)
            if (j < 0) j = n
            chunksOfLine(text, line, i, j, maxChars, out)
            line++
            if (j >= n) break
            i = j + 1
        }
        return out
    }

    /** مقاطع سطر واحد بين [from] و[to]، بتتضاف على [out]. السطر اللي كله فراغات مابيضيفش حاجة. */
    fun chunksOfLine(text: CharSequence, line: Int, from: Int, to: Int, maxChars: Int, out: MutableList<Chunk>) {
        val limit = if (maxChars < 64) 64 else maxChars
        var a = from
        var b = to
        while (a < b && text[a].isWhitespace()) a++
        while (b > a && text[b - 1].isWhitespace()) b--
        if (b - a < MIN_LINE) return
        var s = a
        while (s < b) {
            var e = s + limit
            if (e >= b) {
                e = b
            } else {
                // نرجع لآخر مسافة في النص التاني من النافذة، ولو مفيش (كلمة واحدة طويلة) بنقطع عند الحد.
                val floor = s + limit / 2
                var k = e
                while (k > floor && !text[k - 1].isWhitespace()) k--
                if (k > floor) e = k
            }
            var ea = e
            while (ea > s && text[ea - 1].isWhitespace()) ea--
            if (ea - s >= MIN_LINE) out.add(Chunk(line, s, ea))
            s = e
            while (s < b && text[s].isWhitespace()) s++
        }
    }
}
