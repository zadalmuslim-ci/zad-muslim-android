/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.File

private fun d(i: Int) = i.toDouble()
fun main(a: Array<String>) {
    val data = File(a[0]); val cd = File(a[1])
    val q = Quran.parse(File(data, "quran.js").readText())
    val pg = DataAll.parse(File(data, "pages.js").readText()); val P = QTools.table(pg["pages"]); val J = QTools.table(pg["juz"])
    val out = LinkedHashMap<String, Any?>()
    val po = ArrayList<Any?>(); for (n in 1..114) for (x in 1..q[n - 1].verses.size) po.add(d(Mushaf.pageOfAyah(q, P, n, x)))
    out["pageOf"] = po
    out["pages"] = (1..604).map { val g = Mushaf.page(q, P, J, it); linkedMapOf<String, Any?>("p" to d(it), "i0" to d(g.i0), "i1" to d(g.i1), "jz" to d(g.jz), "js" to d(g.js), "v0n" to d(g.v0[0]), "v0a" to d(g.v0[1]), "nb" to d(Mushaf.basmalaCount(q, g))) }
    val c = canon(out); val js = File(cd, "p7.canon").readText()
    Dbg.p("p7 identical=${c == js} len=${c.length}")
    Dbg.p("canary_detects=" + (c != js.replace("\"i1\":", "\"i1x\":")))
}
