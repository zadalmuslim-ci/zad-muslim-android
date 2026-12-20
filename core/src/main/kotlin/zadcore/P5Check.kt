/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.File

fun main(a: Array<String>) {
    val data = File(a[0]); val cd = File(a[1])
    val content = LinkedHashMap<String, Any?>()
    for (f in listOf("content1.js", "content2.js", "content3.js")) DataAll.parse(File(data, f).readText(), content)
    val c = canon((content["content"]))
    val js = File(cd, "content.canon").readText()
    Dbg.p("content keys=${((content["content"] as Map<*, *>).keys)} identical=${c == js} len=${c.length}")
    val cities = DataAll.parse(File(data, "cities.js").readText())["cities"]
    Dbg.p("cities n=${(cities as List<*>).size} identical=${canon(cities) == File(cd, "cities.canon").readText()}")
    val ry = DataAll.parse(File(data, "riyad.js").readText())["riyad"]
    val r = ry as Map<*, *>
    Dbg.p("riyad keys=${r.keys} chapters=${(r["chapters"] as List<*>).size} hadiths=${(r["hadiths"] as List<*>).size} identical=${canon(ry) == File(cd, "riyad.canon").readText()}")
    Dbg.p("canary_canon_detects=" + (canon(ry) != File(cd, "riyad.canon").readText().replace("باب", "بابx")))
}
