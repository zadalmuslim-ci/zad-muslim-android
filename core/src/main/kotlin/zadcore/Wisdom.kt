/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/** Port of wsList/wsIdx/wsKey from js/wisdom.js. Quran entries only get text here; hadith (h) and Riyad (r) entries need their own data modules (not ported yet). */
class WsEntry(val t: Char, val s: Int, val a: Int, val n: Int) {
    val key get() = if (t == 'q') "q$s:$a" else "$t$n"
}
object Wisdom {
    private fun ints(v: Any?) = (v as List<*>).map { (it as Double).toInt() }
    fun list(q: Any?, h: Any?, r: Any?): List<WsEntry> {
        val qq = (q as List<*>).map { val p = ints(it); WsEntry('q', p[0], p[1], 0) }
        val hh = ints(h).map { WsEntry('h', 0, 0, it) }; val rr = ints(r).map { WsEntry('r', 0, 0, it) }
        val out = ArrayList<WsEntry>()
        for (i in 0 until maxOf(qq.size, hh.size, rr.size)) { if (i < qq.size) out.add(qq[i]); if (i < hh.size) out.add(hh[i]); if (i < rr.size) out.add(rr[i]) }
        return out
    }
    fun idx(n: Int, day: Long, off: Int): Int = (((day + off) % n + n) % n).toInt()
}
