/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.File

/** args: data dir, js-canon dir (files <name>.canon from node), g2h cases file. */
fun main(a: Array<String>) {
    val data = File(a[0]); val canonDir = File(a[1])
    val specs = listOf("asma" to "asma.js", "azkar" to "azkar.js", "duaJami" to "dua_jami107.js", "umalqura" to "hijri.js")
    for ((n, f) in specs) {
        val v = DataJs.load(File(data, f), n); val c = canon(v); val js = File(canonDir, "$n.canon").readText()
        Dbg.p("data $n: kotlinCanonLen=${c.length} jsCanonLen=${js.length} identical=${c == js}")
    }
    val t = Hijri.table(DataJs.load(File(data, "hijri.js"), "umalqura"))
    var n = 0; var bad = 0; var nul = 0
    for (l in File(a[2]).readLines()) { if (l.isBlank()) continue
        val p = l.split(" "); val r = Hijri.g2h(t, p[0].toInt(), p[1].toInt(), p[2].toInt())
        n++; val exp = p[3]; val got = if (r == null) "null" else "${r[0]}-${r[1]}-${r[2]}"
        if (r == null) nul++
        if (exp != got) { bad++; if (bad < 4) Dbg.p("DIFF $l got=$got") }
    }
    Dbg.p("g2h cases=$n mismatches=$bad nullBeforeAnchor=$nul")
    val j = canon(DataJs.load(File(data, "hijri.js"), "umalqura")); Dbg.p("canary_canon_detects_change=" + (j != j.replace("29,30", "30,30")))
}
