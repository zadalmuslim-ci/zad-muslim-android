/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.File

private fun d(i: Int) = i.toDouble()
private fun parts(l: List<QTools.Part>, withPart: Boolean) = l.map { LinkedHashMap<String, Any?>().apply { put("n", d(it.n)); put("name", it.name); put("from", d(it.from)); put("to", d(it.to)); if (withPart) put("part", it.part) } }
fun main(a: Array<String>) {
    val data = File(a[0]); val cd = File(a[1])
    val q = Quran.parse(File(data, "quran.js").readText())
    val pg = DataAll.parse(File(data, "pages.js").readText()); val P = QTools.table(pg["pages"]); val J = QTools.table(pg["juz"])
    val out = LinkedHashMap<String, Any?>()
    val t = QTools.totals(q); out["tsAll"] = linkedMapOf<String, Any?>("verses" to d(t.first), "words" to d(t.second), "letters" to d(t.third))
    out["juz"] = (1..30).map { val c = QTools.juz(q, P, J, it); linkedMapOf<String, Any?>("juz" to d(c.juz), "suras" to parts(c.suras, true), "verses" to d(c.verses), "p0" to d(c.p0), "p1" to d(c.p1)) }
    out["cards"] = listOf(1, 2, 100, 287, 604).map { pg0 -> val c = QTools.card(q, P, J, pg0); if (c == null) linkedMapOf<String, Any?>("pg" to d(-1)) else linkedMapOf<String, Any?>("pg" to d(c.pg), "juz" to d(c.juz), "suras" to parts(c.suras, false), "verses" to d(c.verses), "words" to d(c.words)) }
    val ws = QTools.words(q[0].verses[0]).take(3); out["words"] = ws
    out["counts"] = ws.map { val c = QTools.countWord(q, it); linkedMapOf<String, Any?>("exact" to d(c[0]), "inVerses" to d(c[1])) }
    val qs = listOf("", "\u0627\u0644", "1", "\u0662", "\u0646\u0648\u0631"); out["queries"] = qs
    out["filtered"] = qs.map { f -> QTools.filter(q, f).map { d(it) } }
    val c = canon(out); val js = File(cd, "p6.canon").readText()
    File("/tmp/w/kt_p6.canon").writeText(c); Dbg.p("p6 identical=${c == js} len=${c.length}")
    Dbg.p("canary_detects=" + (c != js.replace("\"p1\":", "\"p1x\":")))
}
