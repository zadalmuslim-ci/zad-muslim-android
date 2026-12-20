/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.File
import java.security.MessageDigest

fun main(a: Array<String>) {
    val data = File(a[0])
    val w = DataJs.load(File(data, "wisdom.js"), "wisdomQ")
    val js = File(data, "wisdom.js").readText()
    fun db(n: String) = DataJs.parse(js, n)
    val L = Wisdom.list(db("wisdomQ"), db("wisdomH"), db("wisdomR"))
    val Q = Quran.parse(File(data, "quran.js").readText())
    var n = 0; var bad = 0
    for (l in File(a[1]).readLines()) { if (l.isBlank()) continue
        val p = l.split(" "); val i = Wisdom.idx(L.size, p[0].toLong(), p[1].toInt()); val e = L[i]
        val tx = if (e.t == 'q') MessageDigest.getInstance("SHA-256").digest(Q[e.s - 1].verses[e.a - 1].toByteArray()).joinToString("") { "%02x".format(it) }.take(12) else "-"
        n++; if (i != p[2].toInt() || e.key != p[3] || tx != p[4]) { bad++; if (bad < 4) Dbg.p("DIFF $l got=$i ${e.key} $tx") } }
    Dbg.p("wisdom list=${L.size} cases=$n mismatches=$bad")
    val em = canon(Json(File(a[2]).readText()).parse()); val ex = File(a[3]).readText()
    Dbg.p("emergency canonIdentical=${em == ex} len=${em.length}")
    Dbg.p("canary_wrong_idx_detected=" + (Wisdom.idx(L.size, 20500, 0) != Wisdom.idx(L.size, 20501, 0)))
}
